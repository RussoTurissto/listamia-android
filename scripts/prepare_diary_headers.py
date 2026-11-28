#!/usr/bin/env python3
"""Build original cropped/color-graded header assets using CC0 photographic source material.
Runtime has no network dependency. Fail rather than publish an APK with missing pictures.
Source titles and CC0 licensing are recorded in the shipped attribution file.
"""
import hashlib
import io
from pathlib import Path
import time
from urllib.parse import quote
from urllib.request import Request, urlopen
from PIL import Image, ImageOps, ImageEnhance

SOURCES = {
    "mountains": ("Mountains Landscape.jpg", 1.09, 0.5),
    "lake": ("Lake Mountain Landscape.jpg", 1.05, 0.5),
    "lavender": ("Purple lavender field (Unsplash).jpg", 1.10, 0.54),
    "sakura": ("Cherry blossom trees during the spring..jpg", 1.06, 0.45),
    "coast": ("Sunset over beach (Unsplash).jpg", 1.08, 0.5),
    "stars": ("Milky Way Night Sky (Unsplash).jpg", 1.08, 0.5),
    "autumn": ("Autumn leaves, Valea Morilor park.jpg", 1.09, 0.5),
    "library": ("Chantilly library study (Unsplash).jpg", 1.03, 0.48),
    "japanese": ("The Japanese Garden (Unsplash).jpg", 1.06, 0.52),
    "gold": ("Interior view - Hakasalmi Villa - DSC04424.JPG", 1.04, 0.5),
}
root = Path(__file__).resolve().parents[1] / "app/src/main/assets/diary_headers"
root.mkdir(parents=True, exist_ok=True)
credits = ["Listamia 0.6.2 — header artwork", "CC0 1.0 source photographs; cropped, resized and color graded for Listamia.",
           "License: https://creativecommons.org/publicdomain/zero/1.0/"]
for name, (title, saturation, center) in SOURCES.items():
    file = title.replace(" ", "_")
    md5 = hashlib.md5(file.encode("utf-8")).hexdigest()
    url = f"https://upload.wikimedia.org/wikipedia/commons/{md5[0]}/{md5[:2]}/{quote(file)}"
    page = "https://commons.wikimedia.org/wiki/File:" + quote(file)
    credits.append(f"{name}: {page}")
    out = root / (name + ".webp")
    if out.is_file() and out.stat().st_size > 2000:
        with Image.open(out) as im:
            im.verify()
        continue
    for attempt in range(5):
        try:
            with urlopen(Request(url, headers={"User-Agent": "Listamia-Android/0.6.2 (https://github.com/RussoTurissto/listamia-android)"}), timeout=45) as response:
                payload = response.read(30 * 1024 * 1024 + 1)
            if len(payload) > 30 * 1024 * 1024:
                raise RuntimeError("Source photograph too large")
            with Image.open(io.BytesIO(payload)) as source:
                image = ImageOps.exif_transpose(source).convert("RGB")
            image = ImageOps.fit(image, (1440, 720), Image.Resampling.LANCZOS, centering=(0.5, center))
            image = ImageEnhance.Color(image).enhance(saturation)
            image = ImageEnhance.Contrast(image).enhance(1.025)
            image.save(out, "WEBP", quality=84, method=6)
            with Image.open(out) as check:
                check.verify()
            print(name, out.stat().st_size, "bytes")
            break
        except Exception as exc:
            out.unlink(missing_ok=True)
            if attempt == 4:
                raise RuntimeError(f"Cannot prepare {name} from {page}") from exc
            time.sleep(3 * (attempt + 1))
(root / "CREDITS.txt").write_text("\n".join(credits) + "\n", encoding="utf-8")
assert len(list(root.glob("*.webp"))) == 10
