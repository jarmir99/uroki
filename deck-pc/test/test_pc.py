"""Проверка настоящего DeckPC.exe на Windows: доступ, программы, иконки, запуск, оповещение."""
import base64, json, os, socket, subprocess, sys, time
exe = sys.argv[1]; d = os.path.join(os.environ["LOCALAPPDATA"], "DeckPC")
os.makedirs(d, exist_ok=True); json.dump({"Tokens": ["testtoken"]}, open(os.path.join(d, "settings.json"), "w"))
print("install camera", subprocess.run([exe, "--install-camera"]).returncode)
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
    import math, struct, threading, io, imageio_ffmpeg
    from PIL import Image, ImageDraw
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    print(subprocess.run([ff, "-hide_banner", "-list_devices", "true", "-f", "dshow", "-i", "x"], capture_output=True, text=True, errors="ignore").stderr)
    def media(kind):
        s = socket.create_connection(("127.0.0.1", 47801), 5); s.sendall((json.dumps({"t": "hello", "token": "testtoken", "media": kind}) + "\n").encode())
        l = b""
        while not l.endswith(b"\n"): l += s.recv(1)
        print(kind, l); return s
    im = Image.new("RGB", (1280, 720), "white"); d2 = ImageDraw.Draw(im); d2.rectangle((0, 0, 640, 360), fill="red"); d2.rectangle((640, 360, 1280, 720), fill="blue")
    b = io.BytesIO(); im.save(b, "JPEG"); jpg = b.getvalue()
    v, a = media("video"), media("audio"); run = True; got = []
    def vs():
        while run: v.sendall(struct.pack("<I", len(jpg)) + jpg); time.sleep(.04)
    def aus():
        i = 0; t = time.time()
        while run:
            pcm = b"".join(struct.pack("<h", int(12000 * math.sin(2 * math.pi * 440 * (i + k) / 48000))) for k in range(960)); i += 960
            a.sendall(struct.pack("<I", len(pcm)) + pcm); t += .02; time.sleep(max(0, t - time.time()))
    def ar():
        fr = a.makefile("rb")
        try:
            while run: got.append(fr.read(struct.unpack("<I", fr.read(4))[0]))
        except Exception as e: print("ar", e)
    for x in (vs, aus, ar): threading.Thread(target=x, daemon=True).start()
    time.sleep(2)
    def freq(pcm):
        n = len(pcm) // 2; x = struct.unpack("<%dh" % n, pcm[:n * 2]); z = sum(1 for q, w in zip(x, x[1:]) if q < 0 <= w); return round(z * 48000 / n), max(map(abs, x))
    print(subprocess.run([ff, "-hide_banner", "-y", "-f", "dshow", "-i", "video=Deck Camera", "-frames:v", "1", "camera.png"], capture_output=True, text=True, errors="ignore", timeout=30).stderr[-600:])
    c = Image.open("camera.png").convert("RGB"); print("CAMERA", c.size, c.getpixel((100, 100)), c.getpixel((1200, 100)), c.getpixel((1200, 700)))
    import sounddevice as sd
    print(sd.query_devices())
    m = None
    for i, q in enumerate(sd.query_devices()):
        if q["max_input_channels"] and "CABLE Output" in q["name"] and m is None:
            try:
                r = sd.rec(96000, samplerate=48000, channels=1, dtype="int16", device=i); sd.wait(); m = r.tobytes()
                print("MIC", q["hostapi"], "hz,peak", freq(m[48000:]))
            except Exception as e: print("rec", i, e)
    assert m, "no mic"
    import numpy as np
    def state():
        f = conn({"t": "hello", "token": "testtoken"}); wait(f, "welcome"); return wait(f, "state")
    print("during call", state()); assert state()["muted"]
    import wave, winsound
    with wave.open("t.wav", "wb") as wv:
        wv.setnchannels(1); wv.setsampwidth(2); wv.setframerate(48000); wv.writeframes((9000 * np.sin(2 * np.pi * 660 * np.arange(240000) / 48000)).astype("<i2").tobytes())
    winsound.PlaySound("t.wav", winsound.SND_FILENAME | winsound.SND_ASYNC); time.sleep(1); got.clear(); t0 = time.time(); time.sleep(3)
    lb = b"".join(got); x = np.frombuffer(lb, "<i2").astype(float); el = time.time() - t0
    print("PC SOUND hz,peak", freq(lb), "received sec", len(x) / 48000, "of", round(el, 2), "clicks", int((np.abs(np.diff(x)) > 1600).sum()), "zeros", int((x == 0).sum()))
    assert abs(freq(lb)[0] - 660) < 10
    run = False; v.close(); a.close(); time.sleep(4); print("after call", state(), "alive", p.poll() is None)
finally:
    print(open(os.path.join(d, "log.txt"), encoding="utf8").read()); p.kill()
