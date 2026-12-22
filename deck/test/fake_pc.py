"""Поддельный DeckPC для скриншотов на эмуляторе."""
import base64, io, json, socketserver, threading, time
from PIL import Image, ImageDraw
A = [("a","Проводник","#e8b84a"),("b","Музыка","#58b368"),("c","Bambu Studio","#3fa37a"),("d","Android Studio","#5b8def"),("e","Minecraft Launcher","#7a5c3e"),("f","Блокнот","#6fa8c9"),("g","Калькулятор","#777"),("h","Paint","#c96f9e")]
clients = []
class H(socketserver.StreamRequestHandler):
    def send(s, o): s.wfile.write((json.dumps(o)+"\n").encode()); s.wfile.flush()
    def media(s, kind):
        import struct
        s.send({"t":"ready","problem":""}); n = 0; t = time.time(); d = b""; z = 0
        try:
            while True:
                k = struct.unpack("<I", s.rfile.read(4))[0]; d = s.rfile.read(k); n += 1; z += k
                if kind == "audio": s.wfile.write(struct.pack("<I", k) + bytes(k)); s.wfile.flush()
                if kind == "video" and k and n == 30: im = Image.open(io.BytesIO(d)); print("VIDEO", im.size, flush=True); im.save("shots/9_sent.png")
        except Exception: pass
        print("MEDIA END", kind, "frames", n, "per sec", round(n/(time.time()-t),1), "bytes", z, flush=True)
    def handle(s):
        h = json.loads(s.rfile.readline()); print(h, flush=True)
        if "media" in h: return s.media(h["media"])
        s.send({"t":"welcome","name":"KATANA"}); s.send({"t":"state","vol":.62,"muted":False})
        s.send({"t":"apps","items":[{"id":i,"name":n} for i,n,_ in A]}); clients.append(s)
        for l in s.rfile:
            print(l, flush=True); m = json.loads(l)
            if m["t"]=="ping": s.send({"t":"pong"})
            if m["t"]=="icon":
                im = Image.new("RGBA",(128,128)); ImageDraw.Draw(im).rounded_rectangle((8,8,120,120),28,fill=next(c for i,_,c in A if i==m["id"]))
                b = io.BytesIO(); im.save(b,"PNG"); s.send({"t":"icon","id":m["id"],"png":base64.b64encode(b.getvalue()).decode()})
class T(socketserver.StreamRequestHandler):
    def handle(s):
        for c in clients:
            try: c.send({"t":"claude","text":"Deck v2 готов, можно ставить"})
            except Exception: pass
class S(socketserver.ThreadingTCPServer): allow_reuse_address = True; daemon_threads = True
threading.Thread(target=S(("127.0.0.1",47999),T).serve_forever,daemon=True).start()
S(("0.0.0.0",47801),H).serve_forever()
