#!/usr/bin/env bash
set -euo pipefail
test "$GITHUB_ACTIONS" = true
mkdir -p evidence
report() {
  printf '%s\n' "$1" | tee -a evidence/report.md "$GITHUB_STEP_SUMMARY"
}
report "### Sekat · $VARIANT · API 36 · x86_64 · $EMULATOR_GPU · $GITHUB_SHA"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_USER_HOME="$RUNNER_TEMP/android-user"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd --name sekat \
  --package "system-images;android-36;google_apis;x86_64" --device pixel_6 <<<no
if [[ ! -f "$ANDROID_AVD_HOME/sekat.ini" ]]; then
  # Some command-line tools use the XDG config directory even with ANDROID_USER_HOME.
  config=$(find "$HOME" "$RUNNER_TEMP" -type f -name sekat.ini -print -quit)
  test -n "$config"
  export ANDROID_AVD_HOME
  ANDROID_AVD_HOME=$(dirname "$config")
fi
emulator -list-avds | grep -Fx sekat
adb start-server
emulator -avd sekat -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu "$EMULATOR_GPU" -feature -Vulkan -accel on -cores 2 -memory 3072 -camera-back none -camera-front none \
  > "$RUNNER_TEMP/boot.log" 2>&1 &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT
for attempt in {1..180}; do
  if ! kill -0 "$emulator_pid" 2>/dev/null; then
    grep -iE 'error|fatal|panic' "$RUNNER_TEMP/boot.log" | head -12
    exit 1
  fi
  booted=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [[ "$booted" == 1 ]]; then break; fi
  sleep 2
done
test "$booted" = 1
adb shell wm dismiss-keyguard
adb shell settings put system screen_off_timeout 1800000
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
  if [[ "$VARIANT" == benchmark ]]; then value=1; else value=0; fi
  adb shell settings put global "$scale" "$value"
done
adb shell svc wifi disable
adb shell svc data disable
provider=$(adb shell dumpsys webviewupdate | grep -m1 'Current WebView package' | tr -d '\r')
report "- $provider"
report "- CPU host $(nproc) · AVD $(adb shell nproc) · RAM 3072 MiB"
report "- $(adb shell wm size) · $(adb shell wm density)"
report "- $(adb shell dumpsys SurfaceFlinger | grep 'GLES:' | head -1 || true)"
package=id.sekat.app
if [[ "$VARIANT" == release ]]; then
  test -s "$RELEASE_APK"
  test -s "$RUNNER_TEMP/previous.apk"
  launch_release() {
    adb shell am force-stop "$package"
    timeout 60s adb shell am start -W -n "$package/.MainActivity" | grep -F 'Status: ok'
    python3 .github/scripts/check_release_ui.py "$1"
  }
  # The clean-install case runs before any upgrade data is created.
  adb install "$RELEASE_APK"
  for attempt in 1 2; do
    launch_release fresh
    report "- PASS · release launch $attempt · dashboard and settings"
  done
  adb uninstall "$package"
  adb install "$RUNNER_TEMP/previous.apk"
  launch_release seed
  report "- PASS · 0.3.0 · grid enabled, A pinned, B unpinned"
  adb shell am force-stop "$package"
  adb install -r "$RELEASE_APK"
  for attempt in 1 2; do
    launch_release upgraded
    report "- PASS · after upgrade $attempt · grid and both pin states retained"
  done
  exit 0
fi
install_suite() {
  adb install -t "app/build/outputs/apk/$VARIANT/app-$VARIANT.apk"
  adb install -t "app/build/outputs/apk/androidTest/$VARIANT/app-$VARIANT-androidTest.apk"
}
apply_profile() {
  adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE \
    "$package/androidx.profileinstaller.ProfileInstallReceiver" | tee "$RUNNER_TEMP/profile-status"
  grep -Eq 'result=1[[:space:]]*$' "$RUNNER_TEMP/profile-status"
  adb shell am force-stop "$package"
  adb shell cmd package compile -f -m speed-profile "$package" | grep -F 'Success'
  adb shell pm art dump "$package" | grep -F 'status=speed-profile'
}
cold_starts() {
  local key="$1" timing
  for launch in {1..10}; do
    adb shell am force-stop "$package"
    # Let the launcher finish the previous close animation before starting a fresh process.
    sleep 2
    adb logcat -c
    echo "Launching $key $launch/10"
    if ! timeout -k 5s 60s adb shell am start -W -n "$package/.MainActivity" >/dev/null; then
      report "- FAIL · $key $launch/10 · Activity launch"
      return 1
    fi
    timing=""
    for attempt in {1..50}; do
      timing=$(adb logcat -d -s SekatTiming:I | grep -oE 'ready_ms=[0-9]+' | tail -1 || true)
      [[ -n "$timing" ]] && break
      sleep 0.2
    done
    if [[ -z "$timing" ]]; then
      report "- FAIL · $key $launch/10 · missing dashboard frame"
      return 1
    fi
    local stages
    stages=$(adb logcat -d -s SekatTiming:I | grep -oE 'activity_ms=[0-9]+ data_ms=[0-9]+ compose_ms=[0-9]+ cpu_ms=[0-9]+' | tail -1)
    echo "$key=${timing#*=} $stages" | tee -a "$RUNNER_TEMP/timings"
  done
}
exercise() {
  local method="$1" result="$RUNNER_TEMP/instrumentation.txt"
  local suite=WebViewJourneyTest
  if [[ "$method" == transitions ]]; then suite=MotionTest; fi
  shift
  adb shell am force-stop "$package"
  # am instrument can exit zero after an assertion failure. Require exactly one pass.
  local status=0 deadline=150
  if [[ "$method" == seedFiftyContexts || "$method" == verifyFiftyContexts ]]; then
    deadline=420
  fi
  echo "Starting $suite.$method"
  adb logcat -c
  timeout -k 5s "${deadline}s" adb shell am instrument -w "$@" -e class "$package.$suite#$method" \
      "$package.test/androidx.test.runner.AndroidJUnitRunner" > "$result" || status=$?
  if [[ "$status" == 0 ]] && grep -qE '^OK \(1 test\)[[:space:]]*$' "$result"; then
    report "- PASS · $method"
  else
    report "- FAIL · $method · adb exit $status"
    timeout 10s adb logcat -d -s SekatJourney:I | grep -oE 'stage=[a-z]+$' | tail -1 || true
    if [[ "$status" == 124 || "$status" == 137 ]]; then
      report "- Instrumentation timeout · $deadline s"
      timeout 10s adb shell am force-stop "$package" || true
    fi
    grep -E 'Exception|Error|FAILURES|INSTRUMENTATION_|WebViewJourneyTest.kt|MotionTest.kt|Process crashed' "$result" | head -24 || true
    return 1
  fi
}
if [[ "$VARIANT" == benchmark ]]; then
  # ANGLE regressed with fewer host CPUs for its renderer. Keep its default scheduling.
  if [[ "$EMULATOR_GPU" == swiftshader ]]; then
    python3 .github/scripts/benchmark_cpus.py "$emulator_pid" | tee -a evidence/report.md "$GITHUB_STEP_SUMMARY"
  else
    report "- Default scheduling · $EMULATOR_GPU"
  fi
  # Keep the first fresh-install sample, but let OS provisioning settle first.
  sleep 30
  adb shell dumpsys battery unplug
  adb install -t app/build/outputs/apk/startup/app-startup.apk
  cold_starts plain_ms
  adb uninstall "$package"
  adb install -t app/build/outputs/apk/startup/app-startup.apk
  apply_profile
  cold_starts ready_ms
  adb uninstall "$package"
  install_suite
  apply_profile
  exercise warmSwitches
  grep 'SEKAT_METRIC' "$RUNNER_TEMP/instrumentation.txt" | tee -a "$RUNNER_TEMP/timings"
  exercise transitions
  grep 'SEKAT_METRIC' "$RUNNER_TEMP/instrumentation.txt" | tee -a "$RUNNER_TEMP/timings"
  for size in 1 3 5; do
    exercise monitorLoad -e pages "$size"
    grep 'SEKAT_METRIC' "$RUNNER_TEMP/instrumentation.txt" | tee -a "$RUNNER_TEMP/timings"
  done
  adb shell dumpsys battery reset
  python3 .github/scripts/metrics.py "$RUNNER_TEMP/timings" | tee -a evidence/report.md "$GITHUB_STEP_SUMMARY"
  exit 0
fi
test "$VARIANT" = debug
install_suite
exercise isolateAndSwitch
for shot in dashboard preview; do
  adb exec-out run-as "$package" cat "cache/$shot.png" > "evidence/$shot.png"
  file "evidence/$shot.png" | grep -q 'PNG image data'
done
exercise linkTabsAndBack
exercise childLogoutClearsProfileFrames
failed=0
exercise serviceWorkers || failed=1
permission=android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant "$package" "$permission"
adb shell cmd location set-location-enabled true
# The AVD has no network. Coarse location needs a source beyond the GPS receiver.
adb shell appops set 2000 android:mock_location allow
for provider in network fused; do
  adb shell cmd location providers add-test-provider "$provider"
  adb shell cmd location providers set-test-provider-enabled "$provider" true
done
while true; do
  for provider in network fused; do
    adb shell cmd location providers set-test-provider-location "$provider" --location 0.1,0.1
  done
  sleep 1
done &
gps=$!
trap 'kill "$gps" "$emulator_pid" 2>/dev/null || true' EXIT
exercise locationIsolation || failed=1
exercise locationReversed || failed=1
kill "$gps"
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT
for provider in network fused; do
  adb shell cmd location providers remove-test-provider "$provider"
done
adb shell appops set 2000 android:mock_location default
adb shell pm revoke "$package" "$permission"
adb shell pm set-permission-flags "$package" "$permission" user-fixed
exercise locationRevoked || failed=1
test "$failed" = 0
exercise restartAndErase
exercise replaceAndVerify
exercise removeProfile
exercise beginInterruptedCleanup
exercise finishInterruptedCleanup
exercise migrateProfileMetadata
exercise monitorJourney
adb exec-out run-as "$package" cat cache/monitor.png > evidence/monitor.png
file evidence/monitor.png | grep -q 'PNG image data'
exercise memoryPressure
exercise devicePrivacy
exercise createBatch
exercise restoreFifty
exercise seedFiftyContexts
exercise verifyFiftyContexts
exercise appearanceAndPrivacy
exercise recreateActiveBrowser
adb shell am force-stop "$package"
adb shell settings put system font_scale 2.0
exercise largeTextDashboard
adb exec-out run-as "$package" cat cache/large-text.png > evidence/large-text.png
file evidence/large-text.png | grep -q 'PNG image data'
report "- 23 instrumentation runs passed on the same installation."
# Provider-only observation, separate from the 50 real document journeys above.
exercise seedUnvisited
exercise measureUnvisited
diagnostic=$(grep -oE 'unvisited=50 missing_names=[0-9]+ empty_stores=[0-9]+ retained=[0-9]+' "$RUNNER_TEMP/instrumentation.txt")
report "- $diagnostic"
if [[ "$diagnostic" != *" retained=50" ]]; then
  report "- Unvisited profile persistence not met. See provider-only observation."
  echo "::warning::WebView did not retain every unvisited context across immediate force-stop."
fi
