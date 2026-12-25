"""Packs the add-on into build/cram_dungeon.ankiaddon, which Anki installs when it is opened."""

import zipfile
from pathlib import Path

here = Path(__file__).parent
out = here / "build" / "cram_dungeon.ankiaddon"
out.parent.mkdir(exist_ok=True)
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for f in sorted((here / "cram_dungeon").iterdir()):
        # Anki keeps its own files (meta.json, __pycache__) next to these once it is installed
        if f.suffix in (".py", ".json", ".md") and f.name != "meta.json":
            z.write(f, f.name)
print(out)
