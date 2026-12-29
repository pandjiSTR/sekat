#!/usr/bin/env bash
# Run on an isolated GitHub runner. Only the signed outputs may leave the job.
set -euo pipefail
test "$GITHUB_ACTIONS" = true
test "$GITHUB_REF" = refs/heads/main
umask 077
input=$1
output=$2
[[ "$SEKAT_CERT_SHA256" =~ ^[[:xdigit:]]{64}$ ]]
: "${SEKAT_KEYSTORE_BASE64:?Missing keystore}" "${SEKAT_KEY_ALIAS:?Missing alias}"
: "${SEKAT_STORE_PASSWORD:?Missing store password}" "${SEKAT_KEY_PASSWORD:?Missing key password}"
tools="$ANDROID_HOME/build-tools/36.0.0"
key=$(mktemp "$RUNNER_TEMP/signing.XXXXXXXX")
trap 'rm -f "$key"' EXIT
printf '%s' "$SEKAT_KEYSTORE_BASE64" | base64 --decode > "$key"
unset SEKAT_KEYSTORE_BASE64
"$tools/apksigner" sign --ks "$key" --ks-key-alias "$SEKAT_KEY_ALIAS" \
  --ks-pass env:SEKAT_STORE_PASSWORD --key-pass env:SEKAT_KEY_PASSWORD \
  --out "$output.apk" "$input.apk"
digest=$("$tools/apksigner" verify --print-certs "$output.apk" |
  awk '/^Signer #[0-9]+ certificate SHA-256 digest:/ { print $NF }')
test "${digest,,}" = "${SEKAT_CERT_SHA256,,}"
"$tools/zipalign" -c -P 16 4 "$output.apk"
jarsigner -keystore "$key" -storepass:env SEKAT_STORE_PASSWORD -keypass:env SEKAT_KEY_PASSWORD \
  -signedjar "$output.aab" "$input.aab" "$SEKAT_KEY_ALIAS"
jarsigner -verify -strict -keystore "$key" -storepass:env SEKAT_STORE_PASSWORD \
  "$output.aab" "$SEKAT_KEY_ALIAS"
echo "- Verified APK fingerprint, alignment and AAB signer" >> "$GITHUB_STEP_SUMMARY"
