#!/usr/bin/env bash
# لقطات محور ٣ (المشاريع والمهام) على إيموليتور واحد.
# الاستخدام: bash .github/scripts/shots-axis3.sh phone|tablet
# ملاحظة: الـrunner بينفّذ script بتاع reactivecircus سطر سطر، عشان كده كل المنطق هنا
# في ملف واحد والـworkflow بينده عليه بأمر واحد.
set -x

DEV="${1:-phone}"
PKG=com.commandcenter.nativeapp
OUT=docs/native-screens
mkdir -p "$OUT"

shot() {
  local name="$1"
  shift
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" "$@" >/dev/null 2>&1
  sleep 6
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

# إغلاق مهمة من الواجهة نفسها: ضغط حقيقي على «إغلاق» ثم «أقفلها» عبر uiautomator.
adb shell am force-stop "$PKG" >/dev/null 2>&1
adb shell am start -n "$PKG/.MainActivity" -e tab tasks >/dev/null 2>&1
sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null
COORDS=$(python3 .github/scripts/tap_target.py /tmp/ui.xml "إغلاق")
echo "close coords: [$COORDS]"
if [ -n "$COORDS" ]; then
  adb shell input tap $COORDS
  sleep 3
  adb shell uiautomator dump /sdcard/ui2.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui2.xml > /tmp/ui2.xml 2>/dev/null
  CONFIRM=$(python3 .github/scripts/tap_target.py /tmp/ui2.xml "أقفلها")
  echo "confirm coords: [$CONFIRM]"
  if [ -n "$CONFIRM" ]; then
    adb shell input tap $CONFIRM
    sleep 3
  fi
fi
adb exec-out screencap -p > "$OUT/$DEV-tasks-closed.png"
ls -l "$OUT/$DEV-tasks-closed.png"

adb shell wm size || true
adb shell wm density || true
ls -l "$OUT" || true
