#!/usr/bin/env bash
# Signs an APK with the private key of the releases: android/sign.sh <built.apk> <signed.apk>
#
# $ANDROID_SIGNING_KEY has the private key and its certificate, both as PEM. See docs/BUILDING.md.
# Builds used to be signed with ci-debug.keystore, which is public. That key vouches for the private one
# here, so the signed game installs over those builds. After that, Android 9 and newer only accept
# the private key. Older ones don't know about changed keys and still go by the public one.
set -euo pipefail
umask 077

[ -n "${ANDROID_SIGNING_KEY:-}" ] || { echo "ANDROID_SIGNING_KEY is empty" >&2; exit 1; }
tools=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
public=(--ks "$(dirname "$0")/ci-debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android)

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
printf '%s\n' "$ANDROID_SIGNING_KEY" | tr -d '\r' > "$work/key.txt"
openssl pkcs8 -topk8 -nocrypt -in "$work/key.txt" -outform DER -out "$work/key.pk8" 2>/dev/null \
  || { echo "ANDROID_SIGNING_KEY has no usable private key in it" >&2; exit 1; }
openssl x509 -in "$work/key.txt" -out "$work/cert.pem" 2>/dev/null \
  || { echo "ANDROID_SIGNING_KEY has no usable certificate in it" >&2; exit 1; }
[ "$(openssl pkey -in "$work/key.txt" -pubout)" = "$(openssl x509 -in "$work/cert.pem" -noout -pubkey)" ] \
  || { echo "the key and the certificate in ANDROID_SIGNING_KEY don't belong together" >&2; exit 1; }
private=(--key "$work/key.pk8" --cert "$work/cert.pem")

"$tools/apksigner" rotate --out "$work/lineage" --old-signer "${public[@]}" --new-signer "${private[@]}"
"$tools/apksigner" sign --lineage "$work/lineage" --rotation-min-sdk-version 28 --out "$work/signed.apk" \
  "${public[@]}" --next-signer "${private[@]}" "$1"

wanted=$(openssl x509 -in "$work/cert.pem" -outform DER | sha256sum | cut -d' ' -f1)
found=$("$tools/apksigner" verify --min-sdk-version 28 --print-certs "$work/signed.apk" \
  | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u)
[ "$found" = "$wanted" ] || { echo "signed with $found instead of $wanted" >&2; exit 1; }
"$tools/apksigner" verify "$work/signed.apk" > /dev/null
cp "$work/signed.apk" "$2"
chmod 644 "$2"
echo "signed $2 with $wanted"
