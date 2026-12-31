"""Generate the Android index from a local LaunchBox Metadata.zip. No scans are bundled."""
from pathlib import Path
from xml.etree import ElementTree
from zipfile import ZipFile
import re
import sys

target = Path(__file__).resolve().parents[1] / "app/src/main/assets/cartridges.tsv"
games = {}
rows = []
with ZipFile(sys.argv[1]) as archive, archive.open("Metadata.xml") as stream:
    events = ElementTree.iterparse(stream, ("start", "end"))
    _, root = next(events)
    depth = 0
    for event, element in events:
        if event == "start":
            depth += 1
            continue
        depth -= 1
        if depth != 0:
            continue
        key = element.findtext("DatabaseID")
        if element.tag == "Game" and element.findtext("Platform") == "VTech V.Smile":
            games[key] = element.findtext("Name")
        if (element.tag == "GameImage" and key in games
                and element.findtext("Type") == "Cart - Front"):
            filename = element.findtext("FileName")
            if re.fullmatch(r"[a-zA-Z0-9_-]+\.(?:png|jpg|webp)", filename):
                rows.append((games[key], element.findtext("Region") or "Unknown", filename))
        root.clear()
if not rows:
    raise ValueError("No V.Smile cartridge fronts found")
target.parent.mkdir(exist_ok=True)
target.write_text("".join("\t".join(row) + "\n" for row in sorted(set(rows))), encoding="utf-8")
print(len(rows), "cartridge records")
