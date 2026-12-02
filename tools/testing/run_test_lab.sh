#!/usr/bin/env bash
# Runs every device test (the app's and every library module's, in one test APK) on real phones in Firebase Test Lab.
#
# The Game Deals Firebase project (gamedeals-1337) is on the free Spark plan with billing off: 5 real-phone and 10 virtual
# runs a day, where each phone in a run counts once. That's why the build packs all device tests into one APK
# (-Pgamedeals.allDeviceTests=true in :app/build.gradle.kts).
#
# Phones come from Sentry's device data for Game Deals users (2026-11-25): budget Samsung A, Tecno, Xiaomi, OPPO, Motorola,
# Infinix, OnePlus and a current Galaxy S.
#
#   tools/testing/run_test_lab.sh --pilot           # one phone first, whenever this script or the runner changed
#   tools/testing/run_test_lab.sh --set 1           # five phones (sets 1 and 2)
#   tools/testing/run_test_lab.sh --set old         # old Android on virtual phones (API 26, 28, 30); skips the MockK tests
#   tools/testing/run_test_lab.sh --device model=a16,version=35 --class pm.bam.gamedeals.widget.WidgetRenderTest
#   tools/testing/run_test_lab.sh --no-build        # reuse the APKs already built
#   tools/testing/run_test_lab.sh --dry-run         # print the gcloud command only
#
# Results: the Firebase console's Test Lab page and its results bucket (JUnit XML, logcat, video, and the pictures the
# tests save: widget-shots/ and forced-dark/); the run's log goes to build/test-lab-<time>.log.
set -euo pipefail

project="gamedeals-1337"
root="$(cd "$(dirname "$0")/../.." && pwd)"
build=1
dry_run=0
devices=()
classes=""
skip_mockk=0

pilot=("model=houji,version=35")                                    # Xiaomi 14, HyperOS: the one most likely to hang
set1=("model=a16,version=35" "model=TECNO-BG6,version=33" "model=OP5759L1,version=34" "model=cuscoi,version=35")
set2=("model=a06,version=35" "model=m1q,version=36" "model=TECNO-KI5k,version=31" "model=Infinix-X6525,version=33" "model=OP5958L1,version=34")
old=("model=MediumPhone.arm,version=26" "model=MediumPhone.arm,version=28" "model=MediumPhone.arm,version=30")

while [[ $# -gt 0 ]]; do
  case "$1" in
    --pilot)    devices+=("${pilot[@]}"); shift ;;
    --set)
      case "$2" in
        1) devices+=("${set1[@]}") ;;
        2) devices+=("${set2[@]}") ;;
        old) devices+=("${old[@]}"); skip_mockk=1 ;;
        *) echo "--set must be 1, 2 or old" >&2; exit 64 ;;
      esac
      shift 2 ;;
    --device)   devices+=("$2"); shift 2 ;;
    --class)    classes="$2"; shift 2 ;;
    --no-build) build=0; shift ;;
    --dry-run)  dry_run=1; shift ;;
    *) echo "unknown option $1" >&2; exit 64 ;;
  esac
done
[[ ${#devices[@]} -gt 0 ]] || { echo "pick --pilot, --set or --device" >&2; exit 64; }

if [[ $build -eq 1 && $dry_run -eq 0 ]]; then
  (cd "$root" && ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -Pgamedeals.allDeviceTests=true --max-workers=3 -q)
fi
app_apk="$root/app/build/outputs/apk/debug/app-debug.apk"
test_apk="$root/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
stamp="$(date -u +%Y%m%d-%H%M%S)"

command=(gcloud firebase test android run --quiet --project "$project"
  --type instrumentation --app "$app_apk" --test "$test_apk"
  --test-runner-class pm.bam.gamedeals.KoinTestRunner
  --timeout 45m
  # Each test gets three minutes at most, so one stuck test can't eat the whole run.
  --environment-variables timeout_msec=180000
  --directories-to-pull /sdcard/Android/data/pm.bam.gamedeals/files
  --results-history-name "Game Deals device pass"
  --results-dir "game-deals/$stamp")
# gcloud splits --test-targets on commas, so each class needs its own "class " prefix.
[[ -n "$classes" ]] && command+=(--test-targets "class ${classes//,/,class }")
# MockK can't mock final classes before Android 9, and on Android 9 to 11 its class rewriting makes the app crash as
# soon as an activity is printed (it looks for an Android 12 class). Tests that use it run on the newer phones only.
if [[ $skip_mockk -eq 1 && -z "$classes" ]]; then
  skipped=()
  while IFS= read -r file; do
    package="$(sed -n 's/^package \([a-zA-Z0-9_.]*\).*/\1/p' "$file" | head -1)"
    skipped+=("notClass $package.$(basename "$file" .kt)")
  done < <(cd "$root" && grep -rlE '^import io\.mockk' --include='*Test.kt' app/src/androidTest common/ui/src/androidDeviceTest feature/*/src/androidDeviceTest)
  [[ ${#skipped[@]} -gt 0 ]] && command+=(--test-targets "$(IFS=,; echo "${skipped[*]}")")
fi
for device in "${devices[@]}"; do command+=(--device "$device"); done

if [[ $dry_run -eq 1 ]]; then printf '%q ' "${command[@]}"; echo; exit 0; fi
mkdir -p "$root/build"
"${command[@]}" 2>&1 | tee "$root/build/test-lab-$stamp.log"
