"""Lets an old version of the game update itself on an Android emulator, all the way through Android's installer.

check-update.py <old game.apk> <version it should end up with> <folder for the pictures>
Needs an emulator with root (an image without Google Play) and internet.
"""
import io
import re
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

APK, WANTED, SHOTS = sys.argv[1], sys.argv[2], Path(sys.argv[3])
SHOTS.mkdir(parents=True, exist_ok=True)
PREFS = "shared_prefs/ShatteredPixelDungeon.xml"
START = "com.shatteredpixel.shatteredpixeldungeon.android.AndroidLauncher"
# what to press in Android's own windows: the first of these that is there
ANDROID = ("Settings", "Allow from this source", "Update", "Install", "Open")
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


def screen():
    """The texts Android itself shows, with their places. The game's own windows are only pictures."""
    shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
    texts = {}
    for node in re.findall(r"<node [^>]*>", shell("cat /sdcard/ui.xml")):
        text = re.search(r' text="([^"]*)"', node)[1]
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        if text:
            texts[text.capitalize()] = ((x1 + x2) // 2, (y1 + y2) // 2, 'checked="true"' in node)
    return texts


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

    allowed, pressed, stuck = False, [], 0
    end = time.time() + 300
    while time.time() < end and version(game) != WANTED and stuck < 15:
        time.sleep(2)
        if f"{game}/{START}" in shell("dumpsys window | grep mCurrentFocus"):
            image = picture("game")
            buttons = red_buttons(image)
            # one button is the download's Cancel
            if len(buttons) > 1:
                pressed.append(f"game, 1 of {len(buttons)}")
                shell(f"input tap {image.size[0] // 2} {buttons[0]}")
            continue
        picture("android")
        texts = screen()
        if "Allow from this source" in texts and allowed:
            pressed.append("back")
            shell("input keyevent 4")
            continue
        for text in ANDROID:
            if text in texts:
                allowed |= text == "Allow from this source"
                pressed.append(text)
                shell(f"input tap {texts[text][0]} {texts[text][1]}")
                stuck = 0
                break
        else:
            stuck += 1
            print("nothing to press in", sorted(texts))
    print("pressed:", ", ".join(pressed))
    picture("installed")
    new = version(game)
    print("ended with", new)
    if new != WANTED:
        sys.exit(f"it didn't update to {WANTED}")

    shell(f"am start -W -n {game}/{START}")
    time.sleep(8)
    picture("new-version")
    if ">yes<" not in shell(f"cat {data}/{PREFS}"):
        sys.exit("the settings are gone")
    left = shell(f"ls {data}/cache/updates")
    if left:
        sys.exit(f"the download is still there: {left}")
    if not shell(f"pidof {game}"):
        sys.exit("the new version doesn't start")
    print("the settings are still there, the download is gone, the new version runs")


main()
