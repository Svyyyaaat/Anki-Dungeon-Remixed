"""Checks on an Android emulator that the change to the private key keeps the player's saved games.

check-signing.py <folder with the APKs> <folder for the pictures>
The same game, signed differently: public.apk with the shared test key, release.apk and next.apk with
the private one (by sign.sh), fake.apk with somebody else's key in the same way.
Needs an emulator with root (an image without Google Play).
"""
import subprocess
import sys
import time
from pathlib import Path

APKS, SHOTS = Path(sys.argv[1]), Path(sys.argv[2])
SHOTS.mkdir(parents=True, exist_ok=True)
START = "com.shatteredpixel.shatteredpixeldungeon.android.AndroidLauncher"


def adb(*args, binary=False):
    run = subprocess.run(["adb", *args], capture_output=True, timeout=180)
    return run.stdout if binary else (run.stdout + run.stderr).decode(errors="replace").strip()


def shell(command):
    return adb("shell", command)


def install(name):
    result = adb("install", "-r", str(APKS / f"{name}.apk"))
    print(f"{name}: {result.splitlines()[-1]}", flush=True)
    return result.splitlines()[-1] == "Success"


def runs(game, name):
    shell(f"am force-stop {game}; am start -W -n {game}/{START}")
    time.sleep(8)
    (SHOTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
    if not shell(f"pidof {game}"):
        sys.exit(f"{name} doesn't start")


def main():
    # adb starts again for this, which can take a while
    for _ in range(20):
        adb("root")
        time.sleep(2)
        adb("wait-for-device")
        if shell("id -u") == "0":
            break
    else:
        sys.exit("no root: " + shell("id"))
    sdk = int(shell("getprop ro.build.version.sdk"))
    print("Android", shell("getprop ro.build.version.release"), flush=True)
    if not install("public"):
        sys.exit("the old game can't be installed")
    game = shell("pm list packages com.cramdungeon").replace("package:", "")
    runs(game, "public")
    save = f"/data/data/{game}/files/game1/kept"
    shell(f"mkdir -p {save[:-5]}; echo yes > {save}; chown -R $(stat -c %u:%g /data/data/{game}) {save[:-5]}")
    written = shell(f"cat {save}")
    if written != "yes":
        sys.exit(f"can't write a saved game: {written}")

    for name in ("release", "next"):
        if not install(name):
            sys.exit(f"{name} doesn't install over the game before it")
        runs(game, name)
        if shell(f"cat {save}") != "yes":
            sys.exit(f"{name} lost the saved games")
    print("both installed over the old game, and the saved game is still there")

    for name in ("public", "fake"):
        # before Android 9 there's no way to change a key, so it's still the public one there
        if install(name) and sdk >= 28:
            sys.exit(f"{name} installed over the release")
    if sdk >= 28:
        print("nothing with another key installs over it")

    adb("uninstall", game)
    if not install("release"):
        sys.exit("the release can't be installed on a phone without the game")
    runs(game, "new-phone")
    print("it also installs on a phone that never had the game")


main()
