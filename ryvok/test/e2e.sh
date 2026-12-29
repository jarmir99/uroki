set -x; mkdir -p shots
shot() { adb exec-out screencap -p > shots/$1.png; }
locked() { adb shell dumpsys window | grep -m1 -oE "(isKeyguardShowing|mIsShowing|showing)=(true|false)"; adb shell dumpsys trust | grep -m1 -oE "deviceLocked=[01]"; adb shell dumpsys power | grep -m1 "mWakefulness="; }
adb shell cmd uimode night yes
adb install -r ryvok/build/outputs/apk/debug/ryvok-debug.apk
adb shell pm grant app.ryvok android.permission.POST_NOTIFICATIONS
adb shell settings put system screen_off_timeout 1800000
adb shell am start -W -n app.ryvok/.MainActivity; sleep 5; shot 1_off
adb shell locksettings set-pin 1234
adb shell dpm set-active-admin app.ryvok/.AdminReceiver
echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="on" value="true" /></map>' > g.xml
adb shell am force-stop app.ryvok; adb push g.xml /data/local/tmp/; adb shell chmod 644 /data/local/tmp/g.xml
adb shell "run-as app.ryvok sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/g.xml shared_prefs/guard.xml'"
adb shell am start -W -n app.ryvok/.MainActivity; sleep 5; shot 2_on
adb shell dumpsys sensorservice | grep -iE "linear|ryvok" | head
echo "BEFORE: $(locked | tr '\n' ' ')"
cat > snatch.py <<'P'
import socket,os,time,sys
s=socket.create_connection(("localhost",5554)); f=s.makefile("rw")
def rd():
    while True:
        l=f.readline()
        if l.startswith(("OK","KO")): return l
rd(); f.write("auth "+open(os.path.expanduser("~/.emulator_console_auth_token")).read().strip()+"\n"); f.flush(); rd()
def a(x): f.write(f"sensor set acceleration {x}:9.8:0\n"); f.flush(); rd(); time.sleep(.01)
if sys.argv[1]=="soft": seq=[3]*15+[-3]*15
else: seq=[32]*30+[-10]*10
for x in seq+[0]: a(x)
P
python3 snatch.py soft; sleep 3; echo "AFTER SOFT: $(locked | tr '\n' ' ')"
python3 snatch.py hard; sleep 3; echo "AFTER SNATCH: $(locked | tr '\n' ' ')"
unlock() { adb shell input keyevent WAKEUP; sleep 2; adb shell input keyevent 82; sleep 3; adb shell input text 1234; sleep 1; adb shell input keyevent ENTER; sleep 4; }
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | python3 -c "
import re,sys; m=re.search(r'text=\"$1\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.stdin.read()); print(*( [(int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2] if m else [0,0]))" | xargs adb shell input tap; sleep 2; }
adb shell input keyevent WAKEUP; sleep 2; adb shell input keyevent 82; sleep 3; shot 4_pin
unlock; echo "UNLOCKED: $(locked | tr '\n' ' ')"; shot 5_history
tap "Начать проверку"; python3 snatch.py hard; sleep 2; echo "AFTER TEST MODE: $(locked | tr '\n' ' ')"; shot 6_test; tap "Закончить проверку"
adb shell input keyevent HOME; sleep 2; python3 snatch.py hard; sleep 3; echo "AFTER SNATCH IN BACKGROUND: $(locked | tr '\n' ' ')"
adb reboot; sleep 5; adb wait-for-device; for i in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 20
unlock; sleep 25; echo "AFTER BOOT: $(locked | tr '\n' ' ') service $(adb shell dumpsys activity services app.ryvok | grep -c 'isForeground=true')"
python3 snatch.py hard; sleep 3; echo "AFTER BOOT SNATCH: $(locked | tr '\n' ' ')"
adb logcat -d -b crash
