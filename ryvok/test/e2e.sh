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
adb shell input keyevent WAKEUP; sleep 2; shot 3_locked; adb shell input swipe 500 1800 500 500 200; sleep 2; shot 4_pin
adb shell input text 1234; adb shell input keyevent ENTER; sleep 3; echo "UNLOCKED: $(locked | tr '\n' ' ')"; shot 5_history
adb shell run-as app.ryvok cat shared_prefs/guard.xml
adb reboot; adb wait-for-device; for i in $(seq 40); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell input keyevent WAKEUP; adb shell input swipe 500 1800 500 500 200; sleep 2; adb shell input text 1234; adb shell input keyevent ENTER; sleep 25
echo "AFTER BOOT service: $(adb shell dumpsys activity services app.ryvok | grep -c 'isForeground=true')"
adb logcat -d -b crash
