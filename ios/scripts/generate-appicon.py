#!/usr/bin/env python3
"""Generate a 1024 App Icon from the website illustration."""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "website" / "assets" / "icon.jpg"
OUT_DIR = ROOT / "ios" / "Kemaolife" / "Assets.xcassets" / "AppIcon.appiconset"
OUT = OUT_DIR / "AppIcon.png"
CONTENTS = OUT_DIR / "Contents.json"

OUT_DIR.mkdir(parents=True, exist_ok=True)
subprocess.check_call(["sips", "-s", "format", "png", "-z", "1024", "1024", str(SRC), "--out", str(OUT)])
CONTENTS.write_text(
    """{
  "images" : [
    {
      "filename" : "AppIcon.png",
      "idiom" : "universal",
      "platform" : "ios",
      "size" : "1024x1024"
    }
  ],
  "info" : { "author" : "xcode", "version" : 1 }
}
""",
    encoding="utf-8",
)
print(OUT)
