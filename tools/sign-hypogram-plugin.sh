#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <plugin.zip> <publisher-private-rsa.pem>" >&2
  exit 2
fi

PACKAGE="$1"
PRIVATE_KEY="$2"
TMP_SIGNATURE="$(mktemp)"
trap 'rm -f "$TMP_SIGNATURE"' EXIT

openssl pkey -in "$PRIVATE_KEY" -pubout -outform DER >/dev/null
openssl dgst -sha256 -sign "$PRIVATE_KEY" -out "$TMP_SIGNATURE" "$PACKAGE"

SHA256="$(sha256sum "$PACKAGE" | awk '{print $1}')"
SIGNATURE="$(base64 < "$TMP_SIGNATURE" | tr -d '\r\n')"
PUBLIC_KEY="$(openssl pkey -in "$PRIVATE_KEY" -pubout -outform DER | base64 | tr -d '\r\n')"

cat <<EOF
Plugin package: $PACKAGE
sha256: $SHA256
signature: $SIGNATURE

Pin this publisher key in HypoGram (Base64 X.509 DER):
$PUBLIC_KEY
EOF
