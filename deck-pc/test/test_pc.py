"""Проверка настоящего DeckPC.exe на Windows: доступ, программы, иконки, запуск, оповещение."""
import base64, json, os, socket, subprocess, sys, time
exe = sys.argv[1]; d = os.path.join(os.environ["LOCALAPPDATA"], "DeckPC")
os.makedirs(d, exist_ok=True); json.dump({"Tokens": ["testtoken"]}, open(os.path.join(d, "settings.json"), "w"))
# старая версия ставит камеру, новая должна её убрать
import urllib.request, winreg
def cam():
    try: winreg.CloseKey(winreg.OpenKey(winreg.HKEY_CLASSES_ROOT, r"CLSID\{6D1F2A84-3C0B-4E6D-9A57-D2417E08B35C}")); return True
    except OSError: return False
urllib.request.urlretrieve("https://github.com/jarmir99/uroki/releases/download/deck-v3/DeckPC_v3.exe", "old.exe")
subprocess.run(["old.exe", "--install-camera"]); print("old camera installed", cam()); assert cam()
subprocess.run([exe, "--remove-camera"]); print("old camera left", cam(), os.path.exists(r"C:\Program Files\DeckPC")); assert not cam()
p = subprocess.Popen([exe])
def conn(first):
    for _ in range(40):
        try: s = socket.create_connection(("127.0.0.1", 47801), 3); break
        except OSError: time.sleep(1)
    s.settimeout(40); f = s.makefile("rw", encoding="utf8", newline="\n"); send(f, first); return f
def send(f, o): f.write(json.dumps(o) + "\n"); f.flush()
def wait(f, t):
    while True:
        m = json.loads(f.readline())
        if m["t"] == t: return m
def running(n): return n in subprocess.run(["tasklist"], capture_output=True, text=True, errors="ignore").stdout.lower()
try:
    assert json.loads(conn({"t": "hello", "token": "bad"}).readline())["t"] == "denied"; print("bad token denied")
    assert json.loads(conn({"t": "pair", "code": "x"}).readline())["t"] == "denied"; print("bad code denied")
    u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); u.settimeout(5); u.sendto(b"DECK?", ("127.0.0.1", 47800)); print("discovery", u.recv(999))
    f = conn({"t": "hello", "token": "testtoken"}); print(wait(f, "welcome"), wait(f, "state"))
    apps = wait(f, "apps")["items"]; print(len(apps), "apps:", [a["name"] for a in apps][:25]); assert apps
    ok = 0
    for a in apps[:10]:
        send(f, {"t": "icon", "id": a["id"]}); m = wait(f, "icon"); b = base64.b64decode(m["png"]); ok += b[:4] == b"\x89PNG"
        if ok == 1 and b: open("icon.png", "wb").write(b)
    print("icons ok", ok); assert ok
    try:
        from PIL import ImageGrab; ImageGrab.grab().save("desktop.png")
    except Exception as e: print("shot", e)
    for v in (.3, .7):
        send(f, {"t": "vol", "v": v})
        try: print("volume", v, wait(f, "state"))
        except Exception as e: print("VOLUME FAIL", e)
    send(f, {"t": "mute"}); print("mute", wait(f, "state")); send(f, {"t": "mute"}); print("unmute", wait(f, "state"))
    calc = next(a for a in apps if "character map" in a["name"].lower() or "wordpad" in a["name"].lower() or a["name"].lower() in ("notepad", "registry editor", "paint"))
    print("launch", calc); before = subprocess.run(["tasklist"], capture_output=True, text=True, errors="ignore").stdout
    send(f, {"t": "launch", "id": calc["id"]}); time.sleep(6)
    after = subprocess.run(["tasklist"], capture_output=True, text=True, errors="ignore").stdout
    print("new processes", {l.split()[0] for l in after.splitlines() if l} - {l.split()[0] for l in before.splitlines() if l})
    send(f, {"t": "media", "k": "play"}); send(f, {"t": "vol", "v": 0.5}); send(f, {"t": "ping"}); wait(f, "pong"); print("commands ok")
    subprocess.run([exe, "--claude", "hook"]); print("pipe", wait(f, "claude"))
    ps = r'''[void][Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime]
[void][Windows.Data.Xml.Dom.XmlDocument,Windows.Data.Xml.Dom.XmlDocument,ContentType=WindowsRuntime]
$x=New-Object Windows.Data.Xml.Dom.XmlDocument
$x.LoadXml('<toast><visual><binding template="ToastGeneric"><text>Claude</text><text>Claude finished</text></binding></visual></toast>')
[Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('MSEdge').Show([Windows.UI.Notifications.ToastNotification]::new($x))'''
    print(subprocess.run(["powershell", "-NoProfile", "-Command", ps], capture_output=True, text=True))
    try:
        end = time.time() + 12
        while time.time() < end:
            send(f, {"t": "ping"}); m = json.loads(f.readline())
            if m["t"] == "claude": print("TOAST CAUGHT", m); break
            time.sleep(.5)
        else: print("TOAST NOT CAUGHT")
    except Exception as e: print("toast", e)
finally:
    print(open(os.path.join(d, "log.txt"), encoding="utf8").read()); p.kill()
