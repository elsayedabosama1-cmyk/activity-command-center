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
    sleep 8
    if adb exec-out screencap -p > "$OUT/${PREFIX:+$PREFIX-}$t.png" && [ -s "$OUT/${PREFIX:+$PREFIX-}$t.png" ]; then
      echo "shot ok: $t"
      break
    fi
    echo "retry $t ($try)"
    sleep 5
  done
done
ls -l "$OUT"
