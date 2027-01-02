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
for t in home projects tasks engagement maps indicators intel monitor assistant more videos repos audit; do
  for try in 1 2 3; do
    adb wait-for-device || true
    adb shell am force-stop com.commandcenter.nativeapp || true
    adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab "$t" -e assist_id cc-emu-01 || true
    sleep 5
    # اقفل أي مربع نظام ظاهر، وتأكد إن تطبيقنا هو اللي في المقدمة
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
    adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab "$t" -e assist_id cc-emu-01 >/dev/null 2>&1 || true
    # وقت ثابت للمصادر: الإيموليتور بطيء والتحميل بياخد ثواني
    sleep 22
    echo "focus: $(adb shell dumpsys window | grep -m1 mCurrentFocus || true)"
    if adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}$t.png" && [ -s "$OUT/${PREFIX:+$PREFIX-}$t.png" ]; then
      echo "shot ok: $t"
      break
    fi
    echo "retry $t ($try)"
    sleep 5
  done
done
# لقطة بحث الاستخبارات: بنفتح الشاشة وبحث جاهز فيها (مصر) عشان النتايج تبان
adb shell am force-stop com.commandcenter.nativeapp >/dev/null 2>&1 || true
adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab intel -e q "مصر" >/dev/null 2>&1 || true
sleep 18
adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}intel-search.png" || true

# لقطة شاشة التحديث: بنفتح التطبيق بطلب «اعرض التحديث» (update_demo=1) عشان نافذة
# التحديث تظهر ببيانات آخر إصدار منشور فعلًا.
adb shell am force-stop com.commandcenter.nativeapp >/dev/null 2>&1 || true
adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab home -e update_demo 1 >/dev/null 2>&1 || true
sleep 16
adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}update.png" || true

# لقطة شاشة «عن التطبيق»: بننزل لآخر «المزيد» عشان الشعار الكامل يبان
adb shell am force-stop com.commandcenter.nativeapp >/dev/null 2>&1 || true
adb shell am start -n com.commandcenter.nativeapp/.MainActivity -e tab more >/dev/null 2>&1 || true
sleep 10
adb shell input swipe 540 1300 540 300 300 >/dev/null 2>&1 || true
sleep 2
adb shell input swipe 540 1300 540 300 300 >/dev/null 2>&1 || true
sleep 3
adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}about.png" || true

# لقطات تثبت الأيقونة على الجهاز نفسه: الشاشة الرئيسية + شاشة التطبيقات الأخيرة
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
sleep 6
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}launcher.png" || true
adb shell input keyevent KEYCODE_APP_SWITCH >/dev/null 2>&1 || true
sleep 5
adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}recents.png" || true

ls -l "$OUT"
