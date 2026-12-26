"""Presses the game's sync button on an Android emulator, with the real AnkiDroid and a sync server of our own.

check-sync.py <game.apk> <AnkiDroid.apk> <folder for the pictures>
Needs the anki package (for the server) and an emulator with root (an image without Google Play).
"""
import http.client
import http.server
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

import zstandard
from anki.collection import Collection
from PIL import Image

GAME_APK, ANKI_APK, SHOTS = sys.argv[1], sys.argv[2], Path(sys.argv[3])
ANKI = "com.ichi2.anki"
SERVER, PROXY = 9650, 9651
WIDTH = 720
WORK = Path(tempfile.mkdtemp())
SHOTS.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=120, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, timeout=timeout).stdout
    return out if binary else out.decode(errors="replace").strip()


def shell(command, **kw):
    return adb("shell", command, **kw)


# --- the server, behind a proxy that can be slow

class Proxy(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    delay = 0.0
    ahead = 0  # seconds the phone's clock is ahead: Anki doesn't sync with a wrong clock
    seen = []

    def do_POST(self):
        if "chunked" in self.headers.get("Transfer-Encoding", ""):
            body = b""
            while True:
                size = int(self.rfile.readline().strip() or b"0", 16)
                body += self.rfile.read(size)
                self.rfile.readline()
                if not size:
                    break
        else:
            body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        Proxy.seen.append(self.path)
        time.sleep(Proxy.delay)
        own = ("host", "transfer-encoding", "content-length", "connection", "date")
        server = http.client.HTTPConnection("127.0.0.1", SERVER)
        server.request("POST", self.path, body, {k: v for k, v in self.headers.items() if k.lower() not in own})
        reply = server.getresponse()
        data = reply.read()
        if self.path == "/sync/meta" and reply.status == 200 and Proxy.ahead:
            meta = json.loads(zstandard.ZstdDecompressor().decompressobj().decompress(data))
            meta["ts"] += Proxy.ahead
            text = json.dumps(meta).encode()
            data = zstandard.ZstdCompressor().compress(text)
            reply.headers.replace_header("anki-original-size", str(len(text)))
        self.send_response(reply.status)
        for k, v in reply.getheaders():
            if k.lower() not in own:
                self.send_header(k, v)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


def start_server():
    env = dict(os.environ, SYNC_USER1="u:p", SYNC_BASE=str(WORK / "server"), SYNC_HOST="127.0.0.1",
               SYNC_PORT=str(SERVER))
    process = subprocess.Popen([sys.executable, "-m", "anki.syncserver"], env=env, stdout=subprocess.DEVNULL,
                               stderr=subprocess.DEVNULL)
    proxy = http.server.ThreadingHTTPServer(("127.0.0.1", PROXY), Proxy)
    threading.Thread(target=proxy.serve_forever, daemon=True).start()
    time.sleep(2)
    return process


class Computer:
    """The same collection in Anki on a computer."""

    def __init__(self, notes):
        self.col = Collection(str(WORK / "computer.anki2"))
        self.deck = self.col.decks.id("Test")
        self.empty_deck = self.col.decks.id("Empty")
        for i in range(notes):
            self.add(f"word {i}")
        url = f"http://127.0.0.1:{SERVER}/"
        self.auth = self.col.sync_login("u", "p", url)
        self.auth.endpoint = url
        self.col.sync_collection(self.auth, False)
        self.col.close_for_full_sync()
        self.col.full_upload_or_download(auth=self.auth, server_usn=None, upload=True)
        self.col.reopen(after_full_sync=True)

    def add(self, front):
        note = self.col.new_note(self.col.models.by_name("Basic"))
        note["Front"], note["Back"] = front, "meaning"
        self.col.add_note(note, self.deck)

    def sync(self):
        self.col.sync_collection(self.auth, False)

    def has(self, front):
        return bool(self.col.find_notes(f'"Front:{front}"'))


# --- the phone

def picture(name):
    # a busy emulator sometimes sends nothing
    data = next((d for d in (adb("exec-out", "screencap", "-p", binary=True) for _ in range(5)) if d), b"")
    image = Image.open(io.BytesIO(data)).convert("RGB")
    image.save(SHOTS / f"{name}.png")
    return image


def put(text_or_path, target, package):
    source = text_or_path
    if not os.path.exists(str(source)[:200]):
        source = WORK / "push"
        source.write_text(text_or_path)
    shell(f"mkdir -p {os.path.dirname(target)}")
    adb("push", str(source), target)
    shell(f"chown -R $(stat -c %u:%g /data/data/{package}) /data/data/{package}; restorecon -R /data/data/{package}")


def anki_settings(hkey, metered=True):
    return (f"<map><string name='deckPath'>/data/data/{ANKI}/files/AnkiDroid</string>"
            f"<boolean name='IntroductionSlidesShown' value='true'/><string name='hkey'>{hkey}</string>"
            f"<string name='username'>u</string><boolean name='syncBaseUrl_switch' value='true'/>"
            f"<string name='syncBaseUrl'>http://10.0.2.2:{PROXY}/</string>"
            f"<boolean name='allowMetered' value='{str(metered).lower()}'/></map>")


def phone_sql(where):
    """What the collection on the phone says, through AnkiDroid."""
    out = shell(f'content query --uri content://{ANKI}.flashcards/notes_v2 --projection _id --where "{where}"')
    return re.findall(r"_id=(-?\d+)", out)


def buttons(image):
    """The red buttons in the top right corner, left to right: sync, journal, menu."""
    w, h = image.size
    for y in range(int(h * 0.02), int(h * 0.12), 2):
        found, start = [], None
        for x in range(w // 2, w):
            r, g, b = image.getpixel((x, y))
            red = abs(r - 153) < 12 and abs(g - 46) < 12 and abs(b - 46) < 12
            if red and start is None:
                start = x
            elif not red and start is not None:
                if x - start > w * 0.05:
                    found.append(((start + x) // 2, y))
                start = None
        if len(found) >= 3:
            return found[-3:]
    return None


def tap(x, y, wait=1.0):
    shell(f"input tap {int(x)} {int(y)}")
    time.sleep(wait)


def choose_hero():
    w, h = picture("0-title").size
    tap(w * 0.5, h * 0.54, 3)
    picture("1-heroes")
    for y in (0.985, 0.97, 0.95, 0.93):
        tap(w * 0.06, h * y, 0.7)
    picture("2-hero")


def enter_dungeon(spots=None):
    h = 1600
    for y in (0.955, 0.94, 0.925, 0.91, 0.895):
        tap(WIDTH * 0.5, h * y, 0.7)


def find_buttons():
    for i in range(15):
        spots = buttons(picture("3-dungeon"))
        if spots:
            return spots
        time.sleep(2)
    sys.exit("never got into the dungeon")


def frames_without_game(name, spots):
    """How long the game's buttons were out of sight in the film, in ms."""
    folder = WORK / name
    folder.mkdir()
    subprocess.run(["ffmpeg", "-v", "error", "-i", str(SHOTS / f"{name}.mp4"), "-vf", "fps=30,scale=360:-1",
                    f"{folder}/%04d.png"])
    gone = []
    for file in sorted(folder.iterdir()):
        frame = Image.open(file).convert("RGB")
        k = frame.width / WIDTH
        if not all(r > 100 and g < 90 and b < 90 for r, g, b in
                   (frame.getpixel((int(x * k), int(y * k) + 1)) for x, y in spots)):
            gone.append(frame)
    if gone:
        images = gone[:: max(1, len(gone) // 8)][:8]
        sheet = Image.new("RGB", (images[0].width * len(images), images[0].height))
        for i, image in enumerate(images):
            sheet.paste(image, (i * image.width, 0))
        sheet.save(SHOTS / f"{name}-away.png")
    return round(len(gone) * 1000 / 30)


def anki_in_sight(name):
    """How long the film shows AnkiDroid's blue bar at the top, dimmed or not, in ms."""
    film = subprocess.run(["ffmpeg", "-v", "error", "-i", str(SHOTS / f"{name}.mp4"), "-vf", "fps=30,scale=90:200",
                           "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
    size = 90 * 200 * 3
    seen = 0
    for start in range(0, len(film) - size + 1, size):
        bar = [film[start + (22 * 90 + x) * 3:][:3] for x in (4, 45, 60, 86)]
        seen += all(b > 60 and b > r * 4 and b > g * 1.2 for r, g, b in bar)
    return round(seen * 1000 / 30)


def hidden():
    """Whether this Android closes AnkiDroid before it is on the screen."""
    return int(shell("getprop ro.build.version.sdk")) >= 34


number = 0
failures = []


def press_button(spots):
    time.sleep(1.5)
    x, y = spots[0]
    shell(f"input swipe {x} {y + 8} {x} {y + 8} 150")


def search(spots):
    """Asks for a card, and the game's deck has none: the game says so, and syncs by itself."""
    time.sleep(1.5)
    shell("input swipe 152 1534 152 1534 1000")


def press(name, spots, computer, synced=True, seconds=8, closed=False, act=press_button):
    """Something new on both sides, one press; checks what arrived where."""
    global number
    number += 1
    computer.add(f"pc{number}")
    computer.sync()
    model = computer.col.models.by_name("Basic")["id"]
    for attempt in range(5):  # one that comes while AnkiDroid is starting can get lost
        shell(f"content insert --uri content://{ANKI}.flashcards/notes --bind mid:l:{model} "
              f"--bind flds:s:phone{number}$(printf '\\037')x")
        if phone_sql(f"sfld = 'phone{number}'"):
            break
        time.sleep(2)
    else:
        sys.exit(f"{name}: AnkiDroid didn't take the test's note")
    if closed:
        shell(f"am force-stop {ANKI}")
    Proxy.seen.clear()
    adb("logcat", "-c")
    recorder = subprocess.Popen(["adb", "shell", f"screenrecord --time-limit {seconds} /sdcard/{name}.mp4"])
    act(spots)
    recorder.wait()
    adb("pull", f"/sdcard/{name}.mp4", str(SHOTS / f"{name}.mp4"))
    picture(f"{name}-after")
    events = adb("logcat", "-d", "-b", "events", "-v", "epoch")
    (SHOTS / f"{name}-events.txt").write_text("\n".join(line for line in events.split("\n") if "wm_" in line))
    log = adb("logcat", "-d", "-v", "epoch")
    (SHOTS / f"{name}-log.txt").write_text(log)
    if synced and "act=com.ichi2.anki.DO_SYNC" not in log:
        print(f"{name}: the game didn't ask AnkiDroid for anything", flush=True)
        (SHOTS / f"{name}-input.txt").write_text(shell("dumpsys input; dumpsys window windows"))
    computer.sync()
    front = re.findall(r"(?:topResumedActivity|mResumedActivity).*?u0 ([^ /]+)", shell("dumpsys activity activities"))
    result = {
        "to phone": bool(phone_sql(f"sfld = 'pc{number}'")),
        "to computer": computer.has(f"phone{number}"),
        "game in front": bool(front) and front[0].startswith("com.cramdungeon"),
        "crash": "FATAL EXCEPTION" in log,
        "AnkiDroid seen": anki_in_sight(name) if hidden() else 0,
    }
    expected = {
        "to phone": synced,
        "to computer": synced,
        "game in front": True,
        "crash": False,
        "AnkiDroid seen": 0,
    }
    wrong = {k: v for k, v in result.items() if v != expected[k]}
    print(f"{name:14} {'ok' if not wrong else 'WRONG ' + str(wrong):40}"
          f" {f'game out of sight for {frames_without_game(name, spots)} ms' if spots else 'loading screen'},"
          f" AnkiDroid seen for {anki_in_sight(name)} ms, {len(Proxy.seen)} requests"
          f"{', pictures and sounds too' if any('/msync/' in path for path in Proxy.seen) else ''}", flush=True)
    failures.extend([name] if wrong else [])


def later(minutes=3):
    """AnkiDroid takes a sync only every two minutes: move the clock on."""
    Proxy.ahead += minutes * 60
    shell(f"date @{int(time.time()) + Proxy.ahead}; am broadcast -a android.intent.action.TIME_SET >/dev/null")


def main():
    server = start_server()
    try:
        computer = Computer(notes=int(os.environ.get("NOTES", "5000")))
        adb("root")
        adb("wait-for-device")
        print("Android", shell("getprop ro.build.version.release"), flush=True)
        shell("settings put global hide_error_dialogs 1; settings put global auto_time 0;"
              "cmd overlay enable com.android.internal.systemui.navbar.gestural;"
              "settings put secure immersive_mode_confirmations confirmed")
        print(adb("install", "-g", "-r", ANKI_APK), adb("install", "-g", "-r", GAME_APK))
        # otherwise the game first says that it was updated
        version_code = re.search(r"appVersionCode = (\d+)", Path(__file__).parents[1].joinpath("build.gradle").read_text())[1]
        game = shell("pm list packages com.cramdungeon").replace("package:", "")
        computer.col.close()
        phone = WORK / "phone.anki2"
        shutil.copy(WORK / "computer.anki2", phone)
        computer.col.reopen()
        put(anki_settings(computer.auth.hkey), f"/data/data/{ANKI}/shared_prefs/{ANKI}_preferences.xml", ANKI)
        put(phone, f"/data/data/{ANKI}/files/AnkiDroid/collection.anki2", ANKI)
        put(f"<map><boolean name='intro' value='false'/><boolean name='anki_enabled' value='true'/>"
            f"<long name='anki_deck_id' value='{computer.empty_deck}'/><string name='anki_deck_name'>Empty</string>"
            f"<int name='version' value='{version_code}'/></map>",
            f"/data/data/{game}/shared_prefs/ShatteredPixelDungeon.xml", game)
        shell(f"am start -W -n {game}/com.shatteredpixel.shatteredpixeldungeon.android.AndroidLauncher")
        time.sleep(6)
        choose_hero()
        later(11)  # the collection says it was synced just now
        press("automatic", None, computer, synced=hidden(), seconds=25, act=enter_dungeon)
        spots = find_buttons()
        time.sleep(5)
        later(10)

        press("first", spots, computer)
        for i in range(4):
            later()
            press(f"again{i + 1}", spots, computer)
        later()
        press("anki-closed", spots, computer, closed=True)
        later()
        Proxy.delay = 1.5
        press("slow-server", spots, computer, seconds=25)
        Proxy.delay = 0.0
        press("too-soon", spots, computer, synced=False, seconds=5)
        later()
        press("no-cards-left", spots, computer, seconds=10, act=search)
        shell("input keyevent 4")  # closes the question what to do now
        time.sleep(1)
        later()
        shell("svc wifi disable; svc data disable")
        time.sleep(4)
        press("offline", spots, computer, synced=False, seconds=5)
        shell("svc data enable")
        time.sleep(8)
        later()
        shell(f"am force-stop {ANKI}")
        put(anki_settings(computer.auth.hkey, metered=False),
            f"/data/data/{ANKI}/shared_prefs/{ANKI}_preferences.xml", ANKI)
        press("mobile-data", spots, computer, synced=False)
    finally:
        server.kill()
    if failures:
        sys.exit("failed: " + ", ".join(failures))


main()
