# where things are. SCENES_WORK=/some/folder puts the big files (renders, about 1 GB per picture) somewhere else
import os

HERE = os.path.dirname(os.path.abspath(__file__))
GAME = os.path.join(HERE, "../../core/src/main/assets/")
WORK = os.path.join(os.path.abspath(os.environ.get("SCENES_WORK", os.path.join(HERE, "work"))), "")
TEX = WORK + "tex/"
RENDER = WORK + "render/"
OUT = WORK + "out/"
for d in (TEX, RENDER, OUT):
    os.makedirs(d, exist_ok=True)
