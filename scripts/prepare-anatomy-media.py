"""Optimize the three licensed anatomical images already committed as original JPEGs.
No network needed. Run from any directory: py -m pip install Pillow; py scripts/prepare-anatomy-media.py
"""
from pathlib import Path
import csv, json, os, tempfile
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
MEDIA = ROOT / "docs" / "optimization-labs" / "evidence" / "media"
RES = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
MAX_SIDE = 1280

def main():
    rows = []
    items = json.loads((MEDIA / "sources.json").read_text(encoding="utf-8"))
    for item in items:
        original = MEDIA / "originals" / item["filename"]
        out = RES / ("atlas_" + item["key"] + ".webp")
        old_jpeg = out.with_suffix(".jpg")
        source_bytes = original.stat().st_size
        with Image.open(original) as src:
            img = ImageOps.exif_transpose(src).convert("RGB")
            source_size = img.size
            img.thumbnail((MAX_SIDE, MAX_SIDE), Image.Resampling.LANCZOS)
            with tempfile.NamedTemporaryFile(dir=RES, suffix=".webp", delete=False) as tmp:
                tmp_name = Path(tmp.name)
            try:
                img.save(tmp_name, "WEBP", quality=90, method=6)
                with Image.open(tmp_name) as check:
                    check.load()
                    if check.size != img.size:
                        raise ValueError("Unexpected image size")
                os.replace(tmp_name, out)
            finally:
                tmp_name.unlink(missing_ok=True)
            result_size = img.size
        if old_jpeg.exists():
            old_jpeg.unlink()
        final_bytes = out.stat().st_size
        rows.append(dict(key=item["key"], source_width=source_size[0], source_height=source_size[1],
            source_bytes=source_bytes, webp_width=result_size[0], webp_height=result_size[1],
            webp_bytes=final_bytes, reduction_percent=round(100*(1-final_bytes/source_bytes),2),
            quality=90, source=item["license_page"]))
    with (MEDIA / "measurements.csv").open("w", newline="", encoding="utf-8") as f:
        writer=csv.DictWriter(f, fieldnames=list(rows[0]))
        writer.writeheader(); writer.writerows(rows)
    for row in rows:
        print(row)
    print("Inspect all three WebP images for legible labels before committing.")

if __name__ == "__main__":
    main()
