"""Lets an old version of the game find the newest release on an Android emulator, and installs that over it.

check-update.py <old game.apk> <the release's game.apk> <its version> <folder for the pictures>
Needs an emulator with root (an image without Google Play) and internet.
The game has to offer the release and hand it to the browser. What the browser does then isn't pressed
here; the same file is installed with adb instead.
"""
import io
import re
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

APK, NEW_APK, WANTED, SHOTS = sys.argv[1], sys.argv[2], sys.argv[3], Path(sys.argv[4])
SHOTS.mkdir(parents=True, exist_ok=True)
PREFS = "shared_prefs/ShatteredPixelDungeon.xml"
START = "com.shatteredpixel.shatteredpixeldungeon.android.AndroidLauncher"
shots = 0


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, timeout=120).stdout
    return out if binary else out.decode(errors="replace").strip()


def shell(command):
    return adb("shell", command)


def picture(name):
    global shots
    # a busy emulator sometimes sends nothing
    data = next((d for d in (adb("exec-out", "screencap", "-p", binary=True) for _ in range(5)) if d), b"")
    image = Image.open(io.BytesIO(data)).convert("RGB")
    image.save(SHOTS / f"{shots:02}-{name}.png")
    shots += 1
    return image


def red_buttons(image):
    """The wide red buttons of the game's window, top to bottom."""
    w, h = image.size
    found, start = [], None
    for y in range(0, h, 2):
        red = all(r > 140 and g < 70 and b < 70 for r, g, b in
                  (image.getpixel((int(w * x), y)) for x in (0.25, 0.3, 0.7, 0.75)))
        if red and start is None:
            start = y
        elif not red and start is not None:
            if y - start > h * 0.015:
                found.append((start + y) // 2)
            start = None
    return found


def version(game):
    return re.search(r"versionName=([\d.]*\d)", shell(f"dumpsys package {game}"))[1]


def main():
    adb("root")
    adb("wait-for-device")
    print("Android", shell("getprop ro.build.version.release"))
    shell("settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed")
    print(adb("install", "-r", APK))
    game = shell("pm list packages com.cramdungeon").replace("package:", "")
    old = version(game)
    code = re.search(r"versionCode=(\d+)", shell(f"dumpsys package {game}"))[1]
    data = f"/data/data/{game}"
    shell(f"mkdir -p {data}/shared_prefs; echo \"<map><boolean name='intro' value='false'/><string name='kept'>yes"
          f"</string><int name='version' value='{code}'/></map>\" > {data}/{PREFS};"
          f"chown -R $(stat -c %u:%g {data}) {data}/shared_prefs; restorecon -R {data}")
    shell(f"am start -W -n {game}/{START}")
    print("starting with", old, flush=True)

    offered = False
    for i in range(40):
        time.sleep(2)
        focus = shell("dumpsys window | grep mCurrentFocus")
        if f"{game}/{START}" not in focus:
            if offered:
                break
            # a slow emulator says that something of its own isn't responding
            print("in front:", focus)
            shell("input keyevent 4")
            continue
        image = picture("game")
        buttons = red_buttons(image)
        if len(buttons) == 3:
            print("the game offers it" + ("" if i < 15 else ", after its button was pressed"), flush=True)
            offered = True
            shell(f"input tap {image.size[0] // 2} {buttons[0]}")
        elif i >= 15 and i % 5 == 0 and not offered:
            # Updates, at the bottom right
            shell(f"input tap {int(image.size[0] * 0.74)} {int(image.size[1] * 0.777)}")
    if not offered:
        sys.exit("the game didn't offer the release")
    time.sleep(3)
    picture("browser")
    opened = re.findall(r"dat=(https://\S+)", shell("dumpsys activity activities"))
    print("the browser got", opened[:1], flush=True)
    if not opened or "github.com" not in opened[0]:
        sys.exit("the browser didn't get the file's address")

    print(adb("install", "-r", NEW_APK))
    new = version(game)
    print("now it is", new)
    if new != WANTED:
        sys.exit(f"it isn't {WANTED}")

    shell(f"am start -W -n {game}/{START}")
    time.sleep(8)
    picture("new-version")
    if ">yes<" not in shell(f"cat {data}/{PREFS}"):
        sys.exit("the settings are gone")
    if not shell(f"pidof {game}"):
        sys.exit("the new version doesn't start")
    print("the settings are still there, and the new version runs")


main()
