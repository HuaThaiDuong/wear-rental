"""Xử lý ảnh sản phẩm RentWear theo skills/images.json. Cách dùng xem skills/SKILL.md."""
import argparse
import json
import sys
import time
from pathlib import Path

from PIL import Image, ImageChops, ImageOps

SIZE = 800
MAX_BYTES = 150 * 1024
QUALITIES = (85, 80, 75, 70, 65, 60)  # 85 trước, chỉ giảm khi file >= 150KB
# Chặn ảnh quá lớn (40MP RGBA ~160MB) để giữ bộ nhớ dưới ~2GB.
Image.MAX_IMAGE_PIXELS = 40_000_000
try:  # Linux/macOS: giới hạn cứng 2GB. Windows không có module resource, chỉ dựa vào MAX_IMAGE_PIXELS.
    import resource
    resource.setrlimit(resource.RLIMIT_AS, (2 << 30, 2 << 30))
except (ImportError, ValueError, OSError):
    pass


def load(src_dir, spec):
    im = Image.open(src_dir / spec["src"])
    im.seek(0)  # ảnh động: chỉ lấy khung đầu
    im = im.convert("RGBA")
    white = Image.new("RGBA", im.size, "white")
    white.alpha_composite(im)
    im = white.convert("RGB")
    if "crop" in spec:
        im = im.crop(tuple(spec["crop"]))
    if spec.get("trim"):  # cắt khoảng trắng thừa (vd bảng size nhỏ trên nền rộng)
        box = ImageChops.difference(im, Image.new("RGB", im.size, "white")).getbbox()
        if box:
            im = ImageOps.expand(im.crop(box), border=24, fill="white")
    return im


def pad_square(im):
    """Pad về 1:1 nền trắng, không crop mất người."""
    side = max(im.size)
    canvas = Image.new("RGB", (side, side), "white")
    canvas.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
    return canvas.resize((SIZE, SIZE), Image.LANCZOS)


def compose(parts):
    """Ghép các ảnh cạnh nhau trên khung 800x800 (ảnh combo)."""
    canvas = Image.new("RGB", (SIZE, SIZE), "white")
    cell = SIZE // len(parts)
    for i, im in enumerate(parts):
        im = ImageOps.contain(im, (cell - 8, SIZE), Image.LANCZOS)
        canvas.paste(im, (i * cell + (cell - im.width) // 2, (SIZE - im.height) // 2))
    return canvas


def save(im, out):
    for q in QUALITIES:
        im.save(out, "WEBP", quality=q, method=6)
        if out.stat().st_size < MAX_BYTES:
            return q
    raise RuntimeError(f"{out.name} vẫn >= 150KB ở quality {QUALITIES[-1]}")


def check(out):
    with Image.open(out) as im:
        assert im.size == (SIZE, SIZE), f"{out.name}: {im.size}"
    assert out.stat().st_size < MAX_BYTES, f"{out.name}: {out.stat().st_size} bytes"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", default="skills/images.json")
    ap.add_argument("--src", default="manual-images")
    ap.add_argument("--out", default="backend/src/main/resources/static/images/products")
    ap.add_argument("--log", default="state/run.log")
    ap.add_argument("--force", action="store_true", help="xử lý lại cả ảnh đã có")
    args = ap.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")  # console Windows mặc định cp1252

    src_dir, out_dir = Path(args.src), Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    entries = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
    done = skipped = 0
    with open(args.log, "a", encoding="utf-8") as log:
        for e in entries:
            out = out_dir / e["out"]
            if out.exists() and not args.force:  # resume: ảnh đã xử lý thì bỏ qua
                skipped += 1
            else:
                im = compose([load(src_dir, p) for p in e["compose"]]) if "compose" in e else pad_square(load(src_dir, e))
                q = save(im, out)
                done += 1
                log.write(f"{time.strftime('%Y-%m-%dT%H:%M:%S')} process_images {out.name} q={q} {out.stat().st_size // 1024}KB\n")
                log.flush()
            check(out)
    print(f"ok: {done} xử lý, {skipped} bỏ qua (đã có), {len(entries)} ảnh đạt 800x800 < 150KB")


if __name__ == "__main__":
    sys.exit(main())
