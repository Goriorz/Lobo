#!/usr/bin/env python3
"""Generate Windows (.ico), macOS (.icns), and PNG icons for Lobo Desktop from docs/brand/lobo-logo-1024.png."""

import os
import platform
import shutil
import subprocess
import sys
from pathlib import Path

from PIL import Image


def main() -> None:
    repo_root = Path(__file__).resolve().parents[2]
    src = repo_root / "docs" / "brand" / "lobo-logo-1024.png"
    out_dir = repo_root / "desktop" / "build-resources"
    out_dir.mkdir(parents=True, exist_ok=True)

    img = Image.open(src).convert("RGBA")

    # Base 512x512 PNG
    png_512 = out_dir / "icon.png"
    img.resize((512, 512), Image.Resampling.LANCZOS).save(png_512, format="PNG")

    # Multi-resolution Windows ICO
    ico_path = out_dir / "icon.ico"
    img.save(
        ico_path,
        format="ICO",
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )

    # macOS ICNS (native iconutil on macOS, Pillow fallback elsewhere)
    icns_path = out_dir / "icon.icns"
    if platform.system() == "Darwin" and shutil.which("iconutil"):
        iconset = out_dir / "icon.iconset"
        if iconset.exists():
            shutil.rmtree(iconset)
        iconset.mkdir(parents=True)
        for sz in (16, 32, 128, 256, 512):
            img.resize((sz, sz), Image.Resampling.LANCZOS).save(iconset / f"icon_{sz}x{sz}.png")
            img.resize((sz * 2, sz * 2), Image.Resampling.LANCZOS).save(iconset / f"icon_{sz}x{sz}@2x.png")
        subprocess.run(["iconutil", "-c", "icns", str(iconset), "-o", str(icns_path)], check=True)
        shutil.rmtree(iconset)
    else:
        img.resize((512, 512), Image.Resampling.LANCZOS).save(icns_path, format="ICNS")

    print(f"Generated desktop icons in {out_dir}")


if __name__ == "__main__":
    main()
