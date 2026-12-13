#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_PLATFORM_JAR:?}
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
bcprov=${BCPROV_JAR:-"$build/bcprov.jar"}
if [[ ! -f "$bcprov" ]]; then
    curl -fsSL https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk15to18/1.83/bcprov-jdk15to18-1.83.jar -o "$bcprov"
fi
echo "048f19e51557d7c08ae9de683cf5ce2b32fda49304afa968ec3737850e228c54  $bcprov" | sha256sum --check

json=${JSON_JAR:-"$build/json.jar"}
if [[ ! -f "$json" ]]; then
    curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"
fi
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $json" | sha256sum --check
pkg=id/fuff/authenticator
javac --release 8 -encoding UTF-8 -cp "$json:$sdk:$bcprov" -d "$build" \
    src/$pkg/{Totp,Entry,RollTiming,Codes,Vault,ProtonExport,CodeOrganization}.java tests/$pkg/*.java
for test in RollTimingTest TotpVectors CodesTest BackupRoundTrip ProtonExportTest CodeOrganizationTest; do
    java -cp "$build:$json:$sdk:$bcprov" "id.fuff.authenticator.$test"
done
