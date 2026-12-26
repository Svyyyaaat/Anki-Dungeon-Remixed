# make.py HERO [tall|wide] [--quick] [--no-render] [--copy]: a hero's place (or entrance, the one without a hero) from nothing to the files of the game, in work/out/HERO/
#   --quick      small and rough renders, to try something out
#   --no-render  the renders are there already, only the light, the colours and what moves
#   --copy       puts the files into the game
import argparse
import os
import shutil
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor

if "--quick" in sys.argv:  # in a folder of its own, so that nothing rough gets into the game
    work = os.path.join(os.path.dirname(os.path.abspath(__file__)), "work")
    os.environ["SCENES_WORK"] = os.path.join(os.environ.get("SCENES_WORK", work), "quick")
from paths import GAME, HERE, OUT, WORK
from settings import HEROES, sizes

PARTS = dict(
    mage=["place", "still", "moving", "fire"],
    oni=["place", "still", "moving"],
    cleric=["place", "still", "moving"],
    kitsune=["place", "still", "moving"],
)
FLAMES = ("mage", "rogue", "cleric", "entrance")


def run(*what):
    subprocess.run([sys.executable, *map(str, what)], cwd=HERE, check=True)


def render(hero, shape, quick):  # two at once
    jobs, threads = [], max(1, (os.cpu_count() or 2) // 2)
    for part in PARTS.get(hero, ["place", "still"]):
        low, high, samples = sizes(hero, shape, part)
        if quick:
            low, high, samples = low // 4, high // 2, 4
        for kind in ("large", "small", "cold", "warm") + (("moon",) if hero == "entrance" else ()):
            jobs.append((hero, shape, part, kind, high if kind == "large" else low))
            jobs[-1] += (1 if kind in ("small", "large") else samples, threads)

    def one(job):
        name, started = "_".join(job[:4]), time.time()
        with open(WORK + name + ".log", "w") as log:
            command = [sys.executable, HERE + "/render.py", *map(str, job)]
            if subprocess.run(command, cwd=HERE, stdout=log, stderr=log).returncode:
                raise SystemExit("%s failed, see %s.log" % (name, WORK + name))
        print("    rendered %s, %.0f s" % (name, time.time() - started), flush=True)

    with ThreadPoolExecutor(2) as pool:
        list(pool.map(one, jobs))


def finish(hero, shape):  # everything after the renders, for one picture
    import light, glow, parts, flames, fire, stills

    place = light.Place(hero, shape)
    glow.make(place)
    parts.Parts(place)
    if hero in FLAMES:
        flames.make(place)
    if hero == "mage":
        if shape == "wide":
            fire.make(place)
        elif not os.path.exists(OUT + "mage/fire.bin"):  # it comes from the wide picture
            shutil.copy(GAME + "splashes/mage/fire.bin", OUT + "mage/fire.bin")
    if hero == "entrance":
        stills.unlit(place)
    stills.make(hero, shape)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("hero", choices=HEROES)
    a.add_argument("shape", nargs="?", choices=("tall", "wide"), help="both if you leave it out")
    a.add_argument("--quick", action="store_true", help="small and rough renders, to try something out")
    a.add_argument("--no-render", action="store_true", help="only what comes after the renders")
    a.add_argument("--copy", action="store_true", help="put the files into the game")
    a.add_argument("--finish", action="store_true", help=argparse.SUPPRESS)
    a = a.parse_args()
    if a.finish:
        return finish(a.hero, a.shape)
    if a.copy and a.quick:
        raise SystemExit("--quick is only for looking at it, not for the game")
    started = time.time()
    os.makedirs(OUT + a.hero, exist_ok=True)
    run("textures.py")
    shapes = [a.shape] if a.shape else ["wide", "tall"]
    for shape in shapes:
        print("%s %s" % (a.hero, shape), flush=True)
        if not a.no_render:
            render(a.hero, shape, a.quick)
        run("make.py", a.hero, shape, "--finish")  # on its own, so that its memory is free again afterwards
    import sheets

    sheets.make(a.hero)
    if a.copy:
        made = ["hero.png", "air.png", *shapes] + ["plain.jpg", "fire.bin"] * ("wide" in shapes)
        for f in os.listdir(OUT + a.hero):
            if f.startswith(tuple(made)):
                shutil.copy(OUT + a.hero + "/" + f, GAME + "splashes/" + a.hero + "/" + f)
    print("%d min. %s" % ((time.time() - started) / 60, GAME + "splashes/" + a.hero if a.copy else OUT + a.hero))


if __name__ == "__main__":
    main()
