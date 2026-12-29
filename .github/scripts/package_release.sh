#!/usr/bin/env bash
set -euo pipefail
test "$GITHUB_ACTIONS" = true
test "$GITHUB_REF" = refs/heads/main
umask 077
tools="$ANDROID_HOME/build-tools/36.0.0"
analyzer="$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"
apk=app/build/outputs/apk/release/app-release-unsigned.apk
bundle=app/build/outputs/bundle/release/app-release.aab
test -s "$apk"
test -s "$bundle"
"$analyzer" manifest print "$apk" > "$RUNNER_TEMP/release.xml"
python3 .github/scripts/release_manifest.py "$RUNNER_TEMP/release.xml"
version=$("$analyzer" manifest version-name "$apk")
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
code=$("$analyzer" manifest version-code "$apk")
[[ "$code" =~ ^[1-9][0-9]*$ ]]
mkdir -p dist
base="dist/Sekat-$version"
signed="$base-release-internal.apk"
cp "$apk" "$base-unsigned.apk"
cp "$bundle" "$base-unsigned.aab"
unzip -tq "$bundle"
"$tools/zipalign" -c -P 16 4 "$apk"

# A disposable identity is only for installing this exact build on a clean device.
# Keep all signing material outside the checkout and never upload the key.
(
  keydir=$(mktemp -d "$RUNNER_TEMP/sekat-key.XXXXXXXX")
  trap 'rm -f "$keydir/internal.p12"; rmdir "$keydir"' EXIT
  export SEKAT_PASS
  SEKAT_PASS=$(openssl rand -hex 32)
  keytool -genkeypair -noprompt -alias internal -keyalg RSA -keysize 3072 \
    -validity 365 -dname "CN=Sekat Internal Test" -storetype PKCS12 \
    -keystore "$keydir/internal.p12" -storepass:env SEKAT_PASS
  "$tools/apksigner" sign --ks "$keydir/internal.p12" --ks-key-alias internal \
    --ks-pass env:SEKAT_PASS --key-pass env:SEKAT_PASS --out "$signed" "$apk"
)
"$tools/apksigner" verify --verbose --print-certs "$signed"
"$tools/zipalign" -c -P 16 4 "$signed"
printf '%s\n' "$GITHUB_SHA" > dist/SOURCE
(cd dist && sha256sum ./*.apk ./*.aab > SHA256SUMS && sha256sum -c SHA256SUMS)
printf 'version=%s\napk=%s\n' "$version" "$signed" >> "$GITHUB_OUTPUT"
{
  echo "- Version $version ($code) · internal test signature only"
  echo "- Unsigned APK and bundle require the owner's permanent key"
  echo '~~~'
  cat dist/SHA256SUMS
  echo '~~~'
} >> "$GITHUB_STEP_SUMMARY"
