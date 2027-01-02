#!/bin/sh
# لقطات مركز القيادة من الإيموليتور. لازم يبقى ملف مش سطور في الـworkflow،
# لأن reactivecircus بينفّذ كل سطر لوحده (الـloop متعدد الأسطر بيتقطع).
set -u
OUT=${1:-docs/native-screens}
PREFIX=${2:-}
mkdir -p "$OUT"
adb wait-for-device
adb kill-server; adb start-server; adb wait-for-device
sleep 5
echo "=== devices:"; adb devices
# إخفاء مربعات النظام (ANR/crash) قبل التصوير — التابلت بيطلع فيها على الإموليتور
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global anr_show_background 0 || true
echo "=== install:"
adb install -r android/app/build/outputs/apk/debug/app-debug.apk || adb install -r -d android/app/build/outputs/apk/debug/app-debug.apk
echo "=== package:"; adb shell pm list packages | grep commandcenter || echo "NOT INSTALLED"
echo "=== launch probe:"
adb shell am start -W -n com.commandcenter.nativeapp/.MainActivity -e tab home || true
sleep 6
echo "=== pid:"; adb shell pidof com.commandcenter.nativeapp || echo "no process"
echo "=== logcat crash lines:"
adb logcat -d -v brief | grep -iE "AndroidRuntime|FATAL EXCEPTION" | tail -40 || true
for t in home projects tasks engagement more; do
  for try in 1 2 3; do
    adb wait-for-device || true
    adb shell am force-stop com.commandcenter.nativeapp || true
    adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab "$t" || true
    sleep 5
    # اقفل أي مربع نظام ظاهر، وتأكد إن تطبيقنا هو اللي في المقدمة
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
    adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab "$t" >/dev/null 2>&1 || true
    # استنى لحد ما المصادر تحمّل (الشاشة بتقول «بيحدث المصادر» في الأول)
    for w in 1 2 3 4 5 6; do
      sleep 4
      adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
      ui=$(adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb shell cat /sdcard/ui.xml 2>/dev/null || true)
      echo "wait $w: $(echo "$ui" | grep -c 'بيحدث المصادر' || true) loading markers"
      echo "$ui" | grep -q 'بيحدث المصادر' || break
    done
    sleep 2
    echo "focus: $(adb shell dumpsys window | grep -m1 mCurrentFocus || true)"
    if adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}$t.png" && [ -s "$OUT/${PREFIX:+$PREFIX-}$t.png" ]; then
      echo "shot ok: $t"
      break
    fi
    echo "retry $t ($try)"
    sleep 5
  done
done
ls -l "$OUT"
