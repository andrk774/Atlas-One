#!/usr/bin/env bash
set -euo pipefail
: "${ATLAS_TEST_CP:?Provide the full application and Robolectric android-all classpath}"
umask 077
work=$(mktemp -d)
trap 'rm -f -- "$work/server.p12" "$work/ru/volna/LocalHttps.class"; rmdir "$work/ru/volna" "$work/ru" "$work" 2>/dev/null || true' EXIT
export ATLAS_LOCAL_TLS_PIN
ATLAS_LOCAL_TLS_PIN=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
keytool -genkeypair -alias local -keyalg EC -groupname secp256r1 -keystore "$work/server.p12" \
  -storepass:env ATLAS_LOCAL_TLS_PIN -dname CN=localhost -validity 1 -ext SAN=IP:127.0.0.1
javac -proc:none -cp "$ATLAS_TEST_CP" -d "$work" tests/speakers0391/LocalHttps.java
java -cp "$work:$ATLAS_TEST_CP" ru.volna.LocalHttps "$work/server.p12"
