#!/usr/bin/env bash
# لقطات محور ٣ (المشاريع والمهام) على إيموليتور واحد.
# الاستخدام: bash .github/scripts/shots-axis3.sh phone|tablet
# الـrunner بينفّذ script بتاع reactivecircus سطر سطر، فكل المنطق هنا في ملف واحد.
set -x

DEV="${1:-phone}"
PKG=com.commandcenter.nativeapp
APK="android/app/build/outputs/apk/debug/app-debug.apk"
OUT=docs/native-screens
LOG=docs/native-screens/logs/$DEV
rm -f "$OUT"/*.png
mkdir -p "$OUT" "$LOG"

if [ ! -f "$APK" ]; then
  echo "APK مش موجود في $APK — بدوّر عليه"
  FOUND=$(find . -name "app-debug.apk" -type f | head -1)
  if [ -n "$FOUND" ]; then APK="$FOUND"; fi
fi
echo "APK: $APK"
ls -l "$APK" || true

adb install -r "$APK" > "$LOG/$DEV-install.txt" 2>&1
cat "$LOG/$DEV-install.txt"
adb shell pm list packages | grep -i commandcenter > "$LOG/$DEV-packages.txt" 2>&1
cat "$LOG/$DEV-packages.txt"

shot() {
  local name="$1"
  shift
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$LOG/$DEV-$name-start.txt" 2>&1
  sleep 6
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" >> "$LOG/$DEV-$name-start.txt"
  adb exec-out screencap -p > "$OUT/$DEV-$name.png"
  ls -l "$OUT/$DEV-$name.png"
}

shot projects-list    -e tab projects
shot project-detail   -e tab projects -e route project:P01
shot decisions        -e tab projects -e route decisions
shot tasks-all        -e tab tasks
shot tasks-overdue    -e tab tasks -e route tasks:overdue
shot tasks-add-dialog -e tab tasks -e route tasks:new

# إضافة مهمة من نفس مسار الكتابة الحقيقي (WorkStore.addTask) ثم إعادة تشغيل لإثبات الحفظ.
shot tasks-added   -e tab tasks -e demo_add "مراجعة أرقام فيديو الأسبوع قبل النشر" -e demo_project P17
shot tasks-restart -e tab tasks

# إغلاق مهمة من الواجهة نفسها: ضغط حقيقي على «إغلاق» ثم «أقفلها» عبر uiautomator،
# مع تحقق من إن عدد المهام المفتوحة قل فعلًا، وإعادة محاولة لو الضغطة ما اشتغلتش.
header() {
  grep -o 'text="[^"]*مهمة · [^"]*"' "$1" 2>/dev/null | head -1
}

BEFORE=""
for attempt in 1 2 3; do
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell am start -W -n "$PKG/.MainActivity" -e tab tasks >/dev/null 2>&1
  sleep 6
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > "$LOG/$DEV-ui.xml" 2>/dev/null
  BEFORE=$(header "$LOG/$DEV-ui.xml")
  echo "attempt $attempt — before: $BEFORE"
  COORDS=$(python3 .github/scripts/tap_target.py "$LOG/$DEV-ui.xml" "إغلاق")
  echo "close coords: [$COORDS]"
  if [ -z "$COORDS" ]; then continue; fi
  adb shell input tap $COORDS
  sleep 4
  adb shell uiautomator dump /sdcard/ui2.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui2.xml > "$LOG/$DEV-ui2.xml" 2>/dev/null
  CONFIRM=$(python3 .github/scripts/tap_target.py "$LOG/$DEV-ui2.xml" "أقفلها")
  echo "confirm coords: [$CONFIRM]"
  if [ -z "$CONFIRM" ]; then continue; fi
  adb shell input tap $CONFIRM
  sleep 4
  adb shell uiautomator dump /sdcard/ui3.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui3.xml > "$LOG/$DEV-ui3.xml" 2>/dev/null
  AFTER=$(header "$LOG/$DEV-ui3.xml")
  echo "after: $AFTER"
  if [ -n "$AFTER" ] && [ "$AFTER" != "$BEFORE" ]; then
    echo "close verified: $BEFORE -> $AFTER"
    break
  fi
  echo "close not applied yet, retrying"
done
adb exec-out screencap -p > "$OUT/$DEV-tasks-closed.png"
ls -l "$OUT/$DEV-tasks-closed.png"

# تشخيصات: أي انهيار أو خطأ في التشغيل بيتحفظ مع اللقطات.
adb logcat -d -v brief > "$LOG/$DEV-logcat.txt" 2>&1 || true
grep -iE "FATAL|AndroidRuntime|commandcenter" "$LOG/$DEV-logcat.txt" | tail -120 || true
adb shell wm size || true
adb shell wm density || true
ls -l "$OUT" || true
