#!/usr/bin/env bash
# Isolated Android route only: explicit manual dispatch or same-repo diagnostic draft.
set -euo pipefail
umask 077
case "${GITHUB_EVENT_NAME:-}" in
  workflow_dispatch) ;;
  pull_request)
    test "${GITHUB_HEAD_REF:-}" = fix/buddy-rag-pipeline-rca
    test "${GITHUB_BASE_REF:-}" = main
    node -e 'const e=require(process.argv[1]);const p=e.pull_request;if(!p||p.draft!==true||p.head.ref!=="fix/buddy-rag-pipeline-rca"||p.base.ref!=="main"||p.head.repo.full_name!==process.env.GITHUB_REPOSITORY)process.exit(1)' "$GITHUB_EVENT_PATH"
    ;;
  *) echo "::error::QA route requires an isolated reviewed event"; exit 1 ;;
esac
test -f "$RUNNER_TEMP/buddy-status.json"
test ! -e app/google-services.json
test -z "${SUPABASE_ACCESS_TOKEN:-}${SUPABASE_URL:-}${DATABASE_URL:-}${GROQ_API_KEY:-}${OPENAI_API_KEY:-}${VIETTEL_AI_API_KEY:-}"
test -n "${ANDROID_HOME:-}"
test -c /dev/kvm || { echo "::error::KVM missing, Android route test not run"; exit 1; }
sudo chmod 0666 /dev/kvm
test -r /dev/kvm && test -w /dev/kvm || { echo "::error::KVM unavailable"; exit 1; }
# ubuntu-latest may install SDK command-line tools without adding them to PATH.
sdk_tools=""
for candidate in "$ANDROID_HOME/cmdline-tools/latest/bin" "$ANDROID_HOME"/cmdline-tools/*/bin; do
  if [ -x "$candidate/sdkmanager" ] && [ -x "$candidate/avdmanager" ]; then
    sdk_tools="$candidate"
    break
  fi
done
test -n "$sdk_tools" || { echo "::error::Android SDK command-line tools missing"; exit 1; }
export PATH="$sdk_tools:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
"$sdk_tools/sdkmanager" --install emulator platform-tools 'system-images;android-35;google_apis;x86_64' >/dev/null
test -x "$ANDROID_HOME/platform-tools/adb" && test -x "$ANDROID_HOME/emulator/emulator"
printf 'no\n' | "$sdk_tools/avdmanager" create avd --name buddy-android-local --package 'system-images;android-35;google_apis;x86_64' --force >/dev/null
# Never run against any preexisting device, including a physical phone.
adb start-server >/dev/null
test -z "$(adb devices | awk 'NR>1 && NF>=2 {print $1}')" || { echo "::error::Unexpected preexisting ADB device"; exit 1; }
export ANDROID_SERIAL=emulator-5554
emulator -avd buddy-android-local -port 5554 -no-window -no-audio -no-snapshot -gpu swiftshader_indirect > "$RUNNER_TEMP/buddy-emulator.log" 2>&1 &
emulator_pid=$!
proxy_pid=''
qa_dir="$RUNNER_TEMP/buddy-android-local"
mkdir -m 700 "$qa_dir"
cleanup() {
  if [ -n "$proxy_pid" ]; then kill "$proxy_pid" 2>/dev/null || true; fi
  kill "$emulator_pid" 2>/dev/null || true
  rm -f "$qa_dir/ca.key" "$qa_dir/server.key" "$qa_dir/fixture.json" app/src/buddyQa/res/raw/buddy_qa_ca.pem
}
trap cleanup EXIT
timeout 150 adb -s "$ANDROID_SERIAL" wait-for-device
assert_emulator() {
  local devices
  devices=$(adb devices | awk 'NR>1 && NF>=2 {print $1}')
  test "$devices" = "$ANDROID_SERIAL" || { echo "::error::Expected exactly one runner emulator"; exit 1; }
  test "$(adb -s "$ANDROID_SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 || { echo "::error::Not a verified emulator"; exit 1; }
}
assert_emulator
for n in $(seq 1 120); do
  kill -0 "$emulator_pid" || { echo "::error::Emulator exited before boot"; exit 1; }
  if [ "$(adb -s "$ANDROID_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then break; fi
  sleep 2
done
test "$(adb -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')" = 1
adb -s "$ANDROID_SERIAL" shell input keyevent 82 >/dev/null
adb -s "$ANDROID_SERIAL" shell settings put global window_animation_scale 0
adb -s "$ANDROID_SERIAL" shell settings put global transition_animation_scale 0
adb -s "$ANDROID_SERIAL" shell settings put global animator_duration_scale 0

# Fail closed unless this is the actual isolated project bootstrapped by the preceding job.
api_port=$(node -e 'const s=require(process.argv[1]);const u=new URL(s.API_URL);if(u.protocol!=="http:"||!["127.0.0.1","localhost"].includes(u.hostname)||!u.port||u.username||u.password||u.search||u.hash||u.pathname!=="/")process.exit(1);process.stdout.write(u.port)' "$RUNNER_TEMP/buddy-status.json")
code=$(curl -s --max-time 5 -o /dev/null -w '%{http_code}' "http://127.0.0.1:$api_port/functions/v1/student-assistant" || :)
case "$code" in 401|403|405) ;; *) echo "::error::Isolated Edge gateway is unavailable"; exit 1 ;; esac
node .github/qa/buddy-android-fixture.mjs "$RUNNER_TEMP/buddy-status.json" "$qa_dir/fixture.json"
python3 .github/qa/buddy_android_local_proxy_test.py
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj '/CN=Buddy isolated ephemeral QA CA' \
  -addext 'basicConstraints=critical,CA:TRUE' -addext 'keyUsage=critical,keyCertSign,cRLSign' \
  -keyout "$qa_dir/ca.key" -out "$qa_dir/ca.pem" >/dev/null 2>&1
openssl req -newkey rsa:2048 -nodes -subj '/CN=10.0.2.2' \
  -keyout "$qa_dir/server.key" -out "$qa_dir/server.csr" >/dev/null 2>&1
printf 'basicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName=IP:10.0.2.2\n' > "$qa_dir/server.ext"
openssl x509 -req -in "$qa_dir/server.csr" -CA "$qa_dir/ca.pem" -CAkey "$qa_dir/ca.key" \
  -CAcreateserial -days 1 -sha256 -extfile "$qa_dir/server.ext" -out "$qa_dir/server.pem" >/dev/null 2>&1
openssl verify -CAfile "$qa_dir/ca.pem" "$qa_dir/server.pem" >/dev/null
mkdir -p app/src/buddyQa/res/raw
cp "$qa_dir/ca.pem" app/src/buddyQa/res/raw/buddy_qa_ca.pem
qa_port=18443
python3 .github/qa/buddy_android_local_proxy.py --listen-port "$qa_port" --supabase-port "$api_port" \
  --cert "$qa_dir/server.pem" --key "$qa_dir/server.key" > "$qa_dir/proxy.log" 2>&1 &
proxy_pid=$!
for n in $(seq 1 15); do
  if openssl s_client -connect 127.0.0.1:"$qa_port" -CAfile "$qa_dir/ca.pem" \
     -verify_ip 10.0.2.2 -verify_return_error </dev/null >/dev/null 2>&1; then break; fi
  kill -0 "$proxy_pid" || exit 1
  sleep 1
done
openssl s_client -connect 127.0.0.1:"$qa_port" -CAfile "$qa_dir/ca.pem" -verify_ip 10.0.2.2 -verify_return_error </dev/null >/dev/null 2>&1
# Negative hostname check: TLS certificate must not validate another IP.
if openssl s_client -connect 127.0.0.1:"$qa_port" -CAfile "$qa_dir/ca.pem" -verify_ip 192.0.2.1 -verify_return_error </dev/null >/dev/null 2>&1; then
  echo "::error::QA certificate unexpectedly validates another IP"; exit 1
fi
publishable=$(node -p 'require(process.argv[1]).publishableKey' "$qa_dir/fixture.json")
email=$(node -p 'require(process.argv[1]).a.email' "$qa_dir/fixture.json")
password=$(node -p 'require(process.argv[1]).a.password' "$qa_dir/fixture.json")
second_email=$(node -p 'require(process.argv[1]).b.email' "$qa_dir/fixture.json")
second_password=$(node -p 'require(process.argv[1]).b.password' "$qa_dir/fixture.json")
printf '::add-mask::%s\n' "$publishable" "$email" "$password" "$second_email" "$second_password"
chmod +x gradlew
# First prove normal debug build can be assembled without inclusion of QA code/resources.
# This ordinary artifact uses a nonresolving example origin and is never installed.
./gradlew :app:assembleDebug -PsupabaseUrl=https://example.invalid -PsupabasePublishableKey=sb_publishable_qa_noninstallable
# Normal source-set report must not include opt-in QA, including release.
./gradlew :app:sourceSets -PsupabaseUrl=https://example.invalid -PsupabasePublishableKey=sb_publishable_qa_noninstallable > "$qa_dir/normal-sources.txt"
if grep -qi 'buddyQa' "$qa_dir/normal-sources.txt"; then
  echo "::error::Opt-in QA source set found in ordinary configuration"; exit 1
fi
debug_apk=app/build/outputs/apk/debug/app-debug.apk
test -f "$debug_apk"
apkanalyzer="$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"
test -x "$apkanalyzer" || { echo "::error::APK manifest analyzer missing"; exit 1; }
"$apkanalyzer" manifest print "$debug_apk" > "$qa_dir/normal-manifest.xml"
if grep -Ei 'buddyQaActivity|buddy_qa_network_security|\.buddyqa' "$qa_dir/normal-manifest.xml" >/dev/null; then
  echo "::error::QA-only component found in ordinary debug manifest"; exit 1
fi
if unzip -p "$debug_apk" 'classes*.dex' | LC_ALL=C grep -aE 'BuddyQaActivity|buddy_qa_login_pending|https://10\.0\.2\.2:18443' >/dev/null; then
  echo "::error::QA-only classes or endpoint found in ordinary debug"; exit 1
fi
if unzip -l "$debug_apk" | grep -E 'buddy_qa_ca|buddy_qa_network_security' >/dev/null; then
  echo "::error::QA trust resources leaked into ordinary debug"; exit 1
fi
assert_emulator
# Remove only generated runner instrumentation results; never accept stale XML.
rm -rf -- app/build/outputs/androidTest-results/connected
touch "$qa_dir/test-start"
./gradlew :app:connectedBuddyQaAndroidTest \
  -PbuddyQaLocal=true -PsupabaseUrl="https://10.0.2.2:$qa_port" -PsupabasePublishableKey="$publishable" \
  -Pandroid.testInstrumentationRunnerArguments.class=com.giathinh.uthconnect.qa.BuddyQaActualRouteTest \
  -Pandroid.testInstrumentationRunnerArguments.buddyQaEmail="$email" \
  -Pandroid.testInstrumentationRunnerArguments.buddyQaPassword="$password" \
  -Pandroid.testInstrumentationRunnerArguments.buddyQaSecondEmail="$second_email" \
  -Pandroid.testInstrumentationRunnerArguments.buddyQaSecondPassword="$second_password"
unset email password publishable second_email second_password
qa_apk=app/build/outputs/apk/buddyQa/app-buddyQa.apk
test -f "$qa_apk"
sha256sum "$qa_apk"
"$apkanalyzer" manifest print "$qa_apk" > "$qa_dir/qa-manifest.xml"
grep -q 'com.giathinh.uthconnect.buddyqa' "$qa_dir/qa-manifest.xml"
grep -q 'BuddyQaActivity' "$qa_dir/qa-manifest.xml"
echo 'Ordinary configuration/source sets and debug APK checked; signed/unsigned release APK was not built in this isolated job.'
# Refuse a successful Gradle exit if no relevant test case actually ran.
python3 - "$qa_dir/test-start" <<'PY'
import sys
from pathlib import Path
import xml.etree.ElementTree as ET
paths=list(Path('app/build/outputs/androidTest-results/connected').rglob('*.xml'))
marker=Path(sys.argv[1]).stat().st_mtime_ns
assert paths and all(p.stat().st_mtime_ns >= marker for p in paths), 'Expected fresh instrumentation XML'
cases=[]
for p in paths:
    cases.extend(ET.parse(p).findall('.//testcase'))
actual=[c for c in cases if c.attrib.get('classname','')=='com.giathinh.uthconnect.qa.BuddyQaActualRouteTest' and c.attrib.get('name')=='tuitionEnrollmentAndCohortFollowUp']
assert len(actual)==1 and actual[0].find('failure') is None and actual[0].find('error') is None and actual[0].find('skipped') is None
print('Actual isolated Android route test: 1/1. No real LLM or MainActivity/Firebase gate claim.')
PY
