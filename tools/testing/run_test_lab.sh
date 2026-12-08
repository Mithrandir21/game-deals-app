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
#   tools/testing/run_test_lab.sh --wave 1          # December sweep, one day's five real phones (waves 1 to 6, virtual1/2)
#   tools/testing/run_test_lab.sh --device model=F01L,version=27 --skip-mockk   # Android 11 or older
#   tools/testing/run_test_lab.sh --device model=a16,version=35 --class pm.bam.gamedeals.widget.WidgetRenderTest
#   tools/testing/run_test_lab.sh --no-build        # reuse the APKs already built
#   tools/testing/run_test_lab.sh --dry-run         # print the gcloud command only
#   tools/testing/run_test_lab.sh --swipe-benchmark  # swipe smoothness in the optimised build, on the budget phones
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
benchmark=0

pilot=("model=houji,version=35")                                    # Xiaomi 14, HyperOS: the one most likely to hang
set1=("model=a16,version=35" "model=TECNO-BG6,version=33" "model=OP5759L1,version=34" "model=cuscoi,version=35")
set2=("model=a06,version=35" "model=m1q,version=36" "model=TECNO-KI5k,version=31" "model=Infinix-X6525,version=33" "model=OP5958L1,version=34")
old=("model=MediumPhone.arm,version=26" "model=MediumPhone.arm,version=28" "model=MediumPhone.arm,version=30")

# December 2026 sweep: one real phone per maker skin, Android version (8.1 to 17), price class and shape, five a day
# (the free plan's limit). Waves 1 and 2 are users' own phones and makers; 4 is Android 8.1 to 11, so it skips MockK.
wave1=("model=a16,version=35" "model=houji,version=35" "model=cuscoi,version=35" "model=OP5759L1,version=34" "model=a06,version=35")
wave2=("model=m1q,version=36" "model=OP5958L1,version=34" "model=bluejay,version=32" "model=RE58C2,version=35" "model=A402SO,version=34")
wave3=("model=cubs,version=37" "model=h8q,version=37" "model=b6q,version=34" "model=Frogger,version=36" "model=a03su,version=33")
wave4=("model=F01L,version=27" "model=SH-01L,version=28" "model=a10,version=29" "model=aruba,version=30" "model=RMX3231,version=30")
wave5=("model=shiba,version=36" "model=a12,version=31" "model=SO-41A,version=31" "model=lion,version=34" "model=OP4F39L1,version=33")
wave6=("model=tangorpro,version=36" "model=gts10pwifi,version=36" "model=q7mq,version=36" "model=TB330FU,version=35" "model=gta7lite,version=34")
# Virtual phones, ten a day; the "-old" halves are Android 8 to 11 and skip MockK. The full suite stops with "Internal
# System Error 3" on virtual Android 16 (MediumPhone 36, three attempts on 4 and 5 Dec); real Android 16 phones run it.
virtual1=("model=MediumPhone.arm,version=33" "model=MediumPhone.arm,version=35" "model=SmallPhone.arm,version=35"
  "model=MediumTablet.arm,version=35" "model=MediumPhone_ps16k.arm,version=37")
virtual1_old=("model=MediumPhone.arm,version=26" "model=MediumPhone.arm,version=28" "model=MediumPhone.arm,version=30"
  "model=AndroidTablet270dpi.arm,version=30")
virtual2=("model=MediumPhone.arm,version=31" "model=MediumPhone.arm,version=32" "model=MediumPhone.arm,version=34"
  "model=MediumTablet.arm,version=31")
virtual2_old=("model=MediumPhone.arm,version=27" "model=MediumPhone.arm,version=29" "model=SmallPhone.arm,version=26")
# The five worst phones over the 10% janky-frame bar while swiping in the debug build (December sweep), for
# --swipe-benchmark. The other three over it: --swipe-benchmark --device model=SO-41A,version=31
# --device model=OP4F39L1,version=33 --device model=a16,version=35. The Fujitsu F-01L (Android 8.1) is left out:
# the benchmark module needs Android 9.
budget=("model=a03su,version=33" "model=SH-01L,version=28" "model=a10,version=29" "model=RMX3231,version=30"
  "model=a12,version=31")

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
    --wave)
      case "$2" in
        1) devices+=("${wave1[@]}") ;;
        2) devices+=("${wave2[@]}") ;;
        3) devices+=("${wave3[@]}") ;;
        4) devices+=("${wave4[@]}"); skip_mockk=1 ;;
        5) devices+=("${wave5[@]}") ;;
        6) devices+=("${wave6[@]}") ;;
        virtual1) devices+=("${virtual1[@]}") ;;
        virtual1-old) devices+=("${virtual1_old[@]}"); skip_mockk=1 ;;
        virtual2) devices+=("${virtual2[@]}") ;;
        virtual2-old) devices+=("${virtual2_old[@]}"); skip_mockk=1 ;;
        *) echo "--wave must be 1 to 6, virtual1, virtual1-old, virtual2 or virtual2-old" >&2; exit 64 ;;
      esac
      shift 2 ;;
    --skip-mockk) skip_mockk=1; shift ;;
    --device)   devices+=("$2"); shift 2 ;;
    --class)    classes="$2"; shift 2 ;;
    --no-build) build=0; shift ;;
    --swipe-benchmark) benchmark=1; shift ;;
    --dry-run)  dry_run=1; shift ;;
    *) echo "unknown option $1" >&2; exit 64 ;;
  esac
done
[[ $benchmark -eq 1 && ${#devices[@]} -eq 0 ]] && devices=("${budget[@]}")
[[ ${#devices[@]} -gt 0 ]] || { echo "pick --pilot, --set or --device" >&2; exit 64; }
stamp="$(date -u +%Y%m%d-%H%M%S)"

# Swipe smoothness in the optimised build (benchmarkRelease: R8, not debuggable), measured by
# :baselineprofile's SwipeDeckBenchmark. Results: its log lines (tag SwipeDeckBenchmark) and the benchmark JSON,
# pulled from /sdcard/Download.
if [[ $benchmark -eq 1 ]]; then
  if [[ $build -eq 1 && $dry_run -eq 0 ]]; then
    (cd "$root" && ./gradlew :app:assembleBenchmarkRelease :baselineprofile:assembleBenchmarkRelease --max-workers=3 -q)
  fi
  command=(gcloud firebase test android run --quiet --project "$project"
    --type instrumentation
    --app "$root/app/build/outputs/apk/benchmarkRelease/app-benchmarkRelease.apk"
    --test "$root/baselineprofile/build/outputs/apk/benchmarkRelease/baselineprofile-benchmarkRelease.apk"
    --test-runner-class androidx.test.runner.AndroidJUnitRunner
    --test-targets "class pm.bam.gamedeals.baselineprofile.SwipeDeckBenchmark"
    --timeout 30m
    --environment-variables additionalTestOutputDir=/sdcard/Download,no-isolated-storage=true
    --directories-to-pull /sdcard/Download
    --results-history-name "Game Deals swipe benchmark"
    --results-dir "game-deals/$stamp")
  for device in "${devices[@]}"; do command+=(--device "$device"); done
  if [[ $dry_run -eq 1 ]]; then printf '%q ' "${command[@]}"; echo; exit 0; fi
  mkdir -p "$root/build"
  "${command[@]}" 2>&1 | tee "$root/build/test-lab-$stamp.log"
  exit "${PIPESTATUS[0]}"
fi

if [[ $build -eq 1 && $dry_run -eq 0 ]]; then
  (cd "$root" && ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -Pgamedeals.allDeviceTests=true --max-workers=3 -q)
fi
app_apk="$root/app/build/outputs/apk/debug/app-debug.apk"
test_apk="$root/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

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
