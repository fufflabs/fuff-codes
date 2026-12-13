#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_PLATFORM_JAR:?}
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
json=${JSON_JAR:-"$build/json.jar"}
if [[ ! -f "$json" ]]; then
    curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"
fi
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $json" | sha256sum --check
pkg=id/fuff/authenticator
javac --release 8 -encoding UTF-8 -cp "$json:$sdk" -d "$build" \
    src/$pkg/{Totp,Entry,Codes,Vault}.java tests/$pkg/*.java
for test in TotpVectors CodesTest BackupRoundTrip; do
    java -cp "$build:$json:$sdk" "id.fuff.authenticator.$test"
done
