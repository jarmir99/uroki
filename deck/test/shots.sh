set -x
mkdir -p shots
python3 deck/test/fake_pc.py > shots/fake.log 2>&1 &
sleep 2
adb install -r deck/build/outputs/apk/debug/deck-debug.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put system screen_off_timeout 1800000
shot() { adb exec-out screencap -p > shots/$1.png; }
adb shell am start -W -n com.deck.app/.MainActivity; sleep 8; shot 1_pair
adb shell am force-stop com.deck.app
cat > p.xml <<'X'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="pc_host">10.0.2.2</string><int name="pc_port" value="47801" /><string name="pc_token">x</string><string name="pc_name">KATANA</string><string name="tiles">[&quot;a&quot;,&quot;b&quot;,&quot;c&quot;,&quot;d&quot;,&quot;e&quot;,&quot;f&quot;]</string></map>
X
adb push p.xml /data/local/tmp/p.xml; adb shell chmod 644 /data/local/tmp/p.xml
adb shell "run-as com.deck.app sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/p.xml shared_prefs/deck2.xml'"
adb shell am start -W -n com.deck.app/.MainActivity; sleep 8; shot 2_home
adb logcat -d -b crash > shots/crash.txt
python3 - <<'P'
import subprocess,re,time
def tap(desc,name):
    for _ in range(3):
        subprocess.run("adb shell uiautomator dump /sdcard/u.xml",shell=True)
        x=subprocess.run("adb shell cat /sdcard/u.xml",shell=True,capture_output=True,text=True).stdout
        m=re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%desc,x)
        if m: break
    if not m: print("no",desc); return
    a,b,c,d=map(int,m.groups()); subprocess.run(f"adb shell input tap {(a+c)//2} {(b+d)//2}",shell=True); time.sleep(3)
    if name: open(f"shots/{name}.png","wb").write(subprocess.run("adb exec-out screencap -p",shell=True,capture_output=True).stdout)
tap("Проводник",None); tap("Добавить программу","3_picker"); tap("Назад",None); tap("Настройки","4_settings"); tap("Назад",None); tap("Принтер[^\"]*","5_printer"); tap("Назад",None); tap("Оформление","7_look")
subprocess.run("adb shell input swipe 1200 900 1200 200 500",shell=True); time.sleep(2); open("shots/8_look2.png","wb").write(subprocess.run("adb exec-out screencap -p",shell=True,capture_output=True).stdout)
tap("Назад",None)
P
S=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${S%x*}; H=${S#*x}; [ $W -lt $H ] && { t=$W; W=$H; H=$t; }
adb shell input swipe $((W-130)) $((H*5/10)) $((W-130)) $((H*2/10)) 600; sleep 1
python3 -c "import socket;socket.create_connection(('127.0.0.1',47999)).recv(1)"; sleep 2; shot 6_claude
adb logcat -d -b crash > shots/crash.txt; cat shots/fake.log shots/crash.txt

look() { # палитра часы плитки
  adb shell am force-stop com.deck.app
  sed "s#</map>#<string name=\"look_palette\">$1</string><string name=\"look_clock\">$2</string><string name=\"look_tiles\">$3</string></map>#" p.xml > q.xml
  adb push q.xml /data/local/tmp/q.xml; adb shell chmod 644 /data/local/tmp/q.xml
  adb shell "run-as com.deck.app cp /data/local/tmp/q.xml shared_prefs/deck2.xml"
  adb shell am start -W -n com.deck.app/.MainActivity; sleep 6; shot look_$1
}
look PINE BOLD ICONS; look ICE DOTS CIRCLES; look CHERRY ANALOG LARGE; look DAY FLIP LIST; look NIGHT WORDS CARDS
sleep 3
adb shell input swipe 1400 960 500 960 900; adb shell input swipe 1400 975 1650 975 500; adb exec-out screencap -p > shots/snow_1.png
sleep 12; adb shell input swipe 1400 960 600 960 900; sleep 1; shot snow_2; sleep 11
adb shell input swipe 1400 960 700 960 900; sleep 12; shot snow_3
adb shell input swipe 1450 960 1500 500 150; adb exec-out screencap -p > shots/snow_4.png
adb shell am force-stop com.deck.app; adb shell am start -W -n com.deck.app/.MainActivity; sleep 75; shot snow_auto
adb logcat -d -b crash
