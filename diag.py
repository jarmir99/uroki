import pyaudiowpatch as pa, numpy as np, time, threading
from pycaw.pycaw import AudioUtilities
d = next(x for x in AudioUtilities.GetAllDevices() if x.FriendlyName and "Scream" in x.FriendlyName); v = d.EndpointVolume
A = pa.PyAudio(); w = A.get_host_api_info_by_type(pa.paWASAPI); devs = [A.get_device_info_by_index(i) for i in range(A.get_device_count())]; outs = [x for x in devs if x["hostApi"] == w["index"] and x["maxOutputChannels"]]; print([x["name"] for x in outs], "default", devs[w["defaultOutputDevice"]]["name"])
o = next(x for x in outs if "Scream" in x["name"])
lb = next(x for x in A.get_loopback_device_info_generator() if o["name"] in x["name"]); print(lb["name"], lb["maxInputChannels"], lb["defaultSampleRate"])
def test(order, mute, vol):
    v.SetMute(mute, None); v.SetMasterVolumeLevelScalar(vol, None)
    n = [0]
    def cb(_, f, t, s):
        x = (.4 * np.sin(2 * np.pi * 440 * (np.arange(f) + n[0]) / 48000)).astype("float32"); n[0] += f
        return np.repeat(x, 2).tobytes(), pa.paContinue
    got = []
    def rc(b, f, t, s): got.append(np.frombuffer(b, "float32")); return None, pa.paContinue
    def play(): return A.open(format=pa.paFloat32, channels=2, rate=48000, output=True, output_device_index=o["index"], stream_callback=cb)
    def cap(): return A.open(format=pa.paFloat32, channels=lb["maxInputChannels"], rate=int(lb["defaultSampleRate"]), input=True, input_device_index=lb["index"], stream_callback=rc)
    if order == "play": p = play(); time.sleep(.5); c = cap()
    else: c = cap(); time.sleep(.5); p = play()
    time.sleep(1.5); k = len(got)
    if mute: v.SetMute(0, None); time.sleep(1.5)
    a = np.abs(np.concatenate(got[:k])).max() if k else None; b = np.abs(np.concatenate(got[k:])).max() if got[k:] else None
    c.close(); p.close(); print(order, "mute", mute, "vol", vol, "-> peak", a, "after unmute", b, "blocks", len(got))
for t in (("play", 0, 1), ("play", 0, .7), ("cap", 0, 1), ("play", 1, 1), ("cap", 1, .7)): test(*t)
