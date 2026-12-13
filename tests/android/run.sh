#!/usr/bin/env bash
# Build a private, test-only package. The release manifest, signature and Android data are not used.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_SERIAL:?Choose an Android emulator with ANDROID_SERIAL first}"
if [[ $ANDROID_SERIAL != emulator-* ]] || [[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') != 1 ]]; then
    echo "This suite uses an Android emulator with disposable test data." >&2
    exit 2
fi
package=id.fuff.tests.codes
build=$(mktemp -d)
installed=0
cleanup() {
    if (( installed )); then adb uninstall "$package" >/dev/null || true; fi
    rm -rf "$build"
}
trap cleanup EXIT
cp -R build.sh assets res src "$build/"
cp tests/android/AndroidManifest.xml "$build/"
cp tests/android/*.java "$build/src/id/fuff/authenticator/"
# Compile the production sources unchanged apart from their isolated package namespace.
find "$build/src" -name '*.java' -exec sed -i \
    -e "s/^package id\.fuff\.authenticator;/package $package;/" \
    -e "s/^import static id\.fuff\.authenticator\./import static $package./" {} +
export FUFF_SIGNING_DIR="$build/keys"
mkdir -p "$FUFF_SIGNING_DIR"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj '/CN=Fuff Codes UI Tests' \
    -keyout "$build/test.pem" -out "$FUFF_SIGNING_DIR/cert.pem" 2>"$build/keygen.log"
openssl pkcs8 -topk8 -nocrypt -in "$build/test.pem" -outform DER -out "$FUFF_SIGNING_DIR/key.pkcs8"
bash "$build/build.sh"
adb install -t --no-incremental "$build/dist/Fuff-Codes.apk"
installed=1
if (( $# == 0 )); then set -- links standard flows gestures organize compact privacy sheets files; fi
capture=false
if [[ -n ${FUFF_TEST_IMAGES:-} ]]; then
    capture=true
    mkdir -p "$FUFF_TEST_IMAGES"
fi
for phase in "$@"; do
    case "$phase" in
        links|standard|flows|gestures|organize|compact|files|auth|privacy|sheets|motion) ;;
        *) echo "Unknown test suite $phase" >&2; exit 2 ;;
    esac
    echo "Testing $phase"
    adb shell am instrument -w -e type "$phase" -e capture "$capture" "$package/.UiTest" \
        | tr -d '\r' | tee "$build/$phase.log"
    if [[ $capture == true ]]; then
        adb shell run-as "$package" mkdir -p files
        adb exec-out run-as "$package" tar cf - files | tar -xf - -C "$FUFF_TEST_IMAGES" --strip-components=1
    fi
    grep -qx PASSED "$build/$phase.log"
done
