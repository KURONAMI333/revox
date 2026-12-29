#!/usr/bin/env python3
"""ReVox Official MOD Icon Generator (Final — Confirmed Candidate R3-A).

Pure 32x32 pixel art scaled by exact integer NEAREST factors:
  - branding/revox_icon_512.png  (16x)
  - branding/revox_icon_256.png  (8x)
  - branding/revox_icon_128.png  (4x)
  - branding/revox_icon_64.png   (2x)
  - common/src/main/resources/revox.png           (256x256 in-jar icon, MC 1.21.1)
  - mc-1.20.1/common/src/main/resources/revox.png (256x256 in-jar icon, MC 1.20.1)
  - mc-26.3/common/src/main/resources/revox.png   (256x256 in-jar icon, MC 26.3)

Sharp square output (no baked rounded corners, no vector strokes, no radial glow).
"""

from __future__ import annotations

import hashlib
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
BRANDING = ROOT / "branding"
GRID = 32

RGB = tuple[int, int, int]

PAL_CYAN: dict[str, RGB] = {
    "spec":    (246, 255, 255),
    "top_hi":  (208, 250, 255),
    "top":     (160, 238, 255),
    "top_lo":  (116, 214, 244),
    "left_hi": (86, 228, 246),
    "left":    (42, 194, 232),
    "left_lo": (28, 152, 204),
    "left_dk": (20, 118, 176),
    "right_hi":(34, 138, 202),
    "right":   (22, 100, 172),
    "right_lo":(15, 70, 138),
    "right_dk":(11, 48, 104),
}

PAL_MINT: dict[str, RGB] = {
    "spec":    (244, 255, 250),
    "top_hi":  (192, 254, 232),
    "top":     (138, 244, 210),
    "top_lo":  (90, 216, 184),
    "left_hi": (72, 232, 192),
    "left":    (36, 198, 162),
    "left_lo": (24, 154, 134),
    "left_dk": (16, 118, 110),
    "right_hi":(28, 142, 136),
    "right":   (18, 102, 110),
    "right_lo":(13, 72, 86),
    "right_dk":(9, 48, 66),
}

PAL_ICE: dict[str, RGB] = {
    "spec":    (255, 255, 255),
    "top_hi":  (234, 250, 255),
    "top":     (198, 238, 254),
    "top_lo":  (156, 214, 244),
    "left_hi": (168, 230, 250),
    "left":    (118, 198, 240),
    "left_lo": (80, 158, 212),
    "left_dk": (56, 122, 184),
    "right_hi":(88, 156, 212),
    "right":   (58, 114, 180),
    "right_lo":(40, 82, 144),
    "right_dk":(26, 56, 112),
}


def put_px(px, x: int, y: int, rgb: RGB) -> None:
    if 0 <= x < GRID and 0 <= y < GRID:
        px[x, y] = (rgb[0], rgb[1], rgb[2], 255)


def make_bg_32(top_rgb: RGB, bot_rgb: RGB) -> Image.Image:
    img = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 255))
    px = img.load()
    for y in range(GRID):
        t = y / (GRID - 1)
        r = round(top_rgb[0] * (1 - t) + bot_rgb[0] * t)
        g = round(top_rgb[1] * (1 - t) + bot_rgb[1] * t)
        b = round(top_rgb[2] * (1 - t) + bot_rgb[2] * t)
        for x in range(GRID):
            px[x, y] = (r, g, b, 255)
    return img


def draw_iso_cube(px, cx: int, cy: int, rx: int, h: int, pal: dict[str, RGB], mask_fn) -> None:
    for r in range(2 * rx + 1):
        y = cy - 2 * rx + r
        half = rx - abs(r - rx)
        x0 = cx - (2 * half + 1)
        x1 = cx + 2 * half
        for x in range(x0, x1 + 1):
            if not mask_fn(x, y, "top"):
                continue
            on_front_edge = (r >= rx) and (x in (x0, x0 + 1, x1 - 1, x1))
            if on_front_edge:
                if r == 2 * rx:
                    col = pal["spec"]
                elif x in (x0, x1):
                    col = pal["top_hi"]
                else:
                    col = pal["spec"] if r >= 2 * rx - 1 else pal["top_hi"]
            elif r < rx and x < cx:
                col = pal["top_hi"]
            elif r > rx and x >= cx:
                col = pal["top_lo"]
            else:
                col = pal["top"]
            put_px(px, x, y, col)

    for dx in range(-(2 * rx + 1), 0):
        dist_from_left = dx + (2 * rx + 1)
        y_start = (cy - rx + 1) + (dist_from_left // 2)
        for row in range(h):
            x = cx + dx
            y = y_start + row
            if not mask_fn(x, y, "left"):
                continue
            if dx == -1 and row < h - 1:
                col = pal["spec"] if row == 0 else pal["left_hi"]
            elif row == 0:
                col = pal["left_hi"]
            elif row == h - 1:
                col = pal["left_dk"] if (dx == -1 or dist_from_left <= 1) else pal["left_lo"]
            elif dist_from_left <= 1:
                col = pal["left_hi"] if row < max(1, h // 2) else pal["left"]
            else:
                col = pal["left"] if row < max(1, (h * 2) // 3) else pal["left_lo"]
            put_px(px, x, y, col)

    for dx in range(0, 2 * rx + 1):
        dist_from_right = (2 * rx) - dx
        y_start = (cy - rx + 1) + (dist_from_right // 2)
        for row in range(h):
            x = cx + dx
            y = y_start + row
            if not mask_fn(x, y, "right"):
                continue
            if dx == 0:
                col = pal["right_hi"] if row < max(1, h // 2) else pal["right"]
            elif row == 0:
                col = pal["right_hi"]
            elif row == h - 1:
                col = pal["right_dk"]
            elif dist_from_right <= 1:
                col = pal["right_lo"] if row >= max(1, h // 2) else pal["right"]
            else:
                col = pal["right"] if row < max(1, (h * 2) // 3) else pal["right_lo"]
            put_px(px, x, y, col)


def draw_crisp_cube_6px(px, cx: int, cy: int, pal: dict[str, RGB]) -> None:
    put_px(px, cx - 1, cy - 2, pal["top_hi"])
    put_px(px, cx,     cy - 2, pal["top"])
    put_px(px, cx - 3, cy - 1, pal["top_hi"])
    put_px(px, cx - 2, cy - 1, pal["top"])
    put_px(px, cx - 1, cy - 1, pal["top"])
    put_px(px, cx,     cy - 1, pal["top"])
    put_px(px, cx + 1, cy - 1, pal["top_lo"])
    put_px(px, cx + 2, cy - 1, pal["top_lo"])
    put_px(px, cx - 1, cy,     pal["spec"])
    put_px(px, cx,     cy,     pal["top_hi"])

    put_px(px, cx - 3, cy,     pal["left_hi"])
    put_px(px, cx - 2, cy,     pal["left_hi"])
    put_px(px, cx - 3, cy + 1, pal["left"])
    put_px(px, cx - 2, cy + 1, pal["left"])
    put_px(px, cx - 1, cy + 1, pal["left_hi"])
    put_px(px, cx - 3, cy + 2, pal["left_lo"])
    put_px(px, cx - 2, cy + 2, pal["left_lo"])
    put_px(px, cx - 1, cy + 2, pal["left"])
    put_px(px, cx - 1, cy + 3, pal["left_dk"])

    put_px(px, cx + 1, cy,     pal["right_hi"])
    put_px(px, cx + 2, cy,     pal["right"])
    put_px(px, cx,     cy + 1, pal["right_hi"])
    put_px(px, cx + 1, cy + 1, pal["right"])
    put_px(px, cx + 2, cy + 1, pal["right_lo"])
    put_px(px, cx,     cy + 2, pal["right"])
    put_px(px, cx + 1, cy + 2, pal["right_lo"])
    put_px(px, cx + 2, cy + 2, pal["right_dk"])
    put_px(px, cx,     cy + 3, pal["right_dk"])


def render_master_32() -> Image.Image:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    cx, cy, rx, h = 12, 17, 4, 9
    bite_x_hi, bite_x_lo, bite_y_hi, bite_y_lo = 4, 2, 1, -2

    def iso_bite_mask(x: int, y: int, face: str) -> bool:
        if x >= cx + bite_x_hi and y <= cy + bite_y_hi:
            return False
        if x >= cx + bite_x_lo and y <= cy + bite_y_lo:
            return False
        return True

    draw_iso_cube(px, cx, cy, rx=rx, h=h, pal=PAL_CYAN, mask_fn=iso_bite_mask)

    for sx in range(cx + bite_x_lo, cx + bite_x_hi):
        sy = cy + bite_y_lo + 1
        put_px(px, sx, sy, PAL_CYAN["top_hi"])
        put_px(px, sx, sy + 1, PAL_CYAN["left_hi"])
    for sx in range(cx + bite_x_hi, cx + 2 * rx):
        sy = cy + bite_y_hi + 1
        if px[sx, sy][3] > 0:
            put_px(px, sx, sy, PAL_CYAN["spec"] if sx <= cx + bite_x_hi + 1 else PAL_CYAN["top_hi"])
    for sy in range(cy - 2 * rx + 2, cy + bite_y_lo + 1):
        wx = cx + bite_x_lo - 1
        if px[wx, sy][3] > 0:
            put_px(px, wx, sy, PAL_CYAN["spec"] if sy >= cy + bite_y_lo - 2 else PAL_CYAN["top_hi"])
    for sy in range(cy + bite_y_lo + 1, cy + bite_y_hi + 1):
        wx = cx + bite_x_hi - 1
        if px[wx, sy][3] > 0:
            put_px(px, wx, sy, PAL_CYAN["spec"])

    span_l = 2 * rx
    for i in range(1, span_l):
        wx = cx - span_l + i - 1
        wy = cy + 1 + (1 if (i % 4 in (2, 3)) else 0)
        if px[wx, wy][3] > 0:
            put_px(px, wx, wy, PAL_ICE["top_hi"])
            if wy + 1 < GRID and px[wx, wy + 1][3] > 0:
                put_px(px, wx, wy + 1, PAL_CYAN["left_hi"])

    for px_c, py_c, pal in [
        (21, 6,  PAL_ICE),
        (26, 10, PAL_CYAN),
        (19, 13, PAL_MINT),
        (25, 17, PAL_CYAN),
    ]:
        draw_crisp_cube_6px(px, px_c, py_c, pal)

    bg = make_bg_32((21, 33, 72), (13, 21, 48))
    fpx = fg.load()
    bpx = bg.load()
    out_hi, out_lo, shadow_rgb = (32, 54, 104), (8, 14, 34), (9, 14, 34)

    for y in range(GRID - 1, -1, -1):
        for x in range(GRID):
            if fpx[x, y][3] == 0 and y >= 2 and fpx[x, y - 2][3] > 0 and fpx[x, y - 1][3] == 0:
                bpx[x, y] = (shadow_rgb[0], shadow_rgb[1], shadow_rgb[2], 255)

    outline = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    opx = outline.load()
    for y in range(GRID):
        for x in range(GRID):
            if fpx[x, y][3] == 0:
                neighbors = []
                for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                    if 0 <= nx < GRID and 0 <= ny < GRID and fpx[nx, ny][3] > 0:
                        neighbors.append((nx, ny, fpx[nx, ny]))
                if neighbors:
                    below_bright = any(ny == y + 1 and (c[0] + c[1] + c[2]) > 470 for _, ny, c in neighbors)
                    col = out_hi if below_bright else out_lo
                    opx[x, y] = (col[0], col[1], col[2], 255)

    bg.alpha_composite(outline)
    bg.alpha_composite(fg)
    return bg


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> None:
    BRANDING.mkdir(parents=True, exist_ok=True)
    master = render_master_32()

    # Verify pixel-exact match against approved R3-A candidate if present
    img_512 = master.resize((512, 512), Image.Resampling.NEAREST)
    ref_r3a = BRANDING / "revox_r3_a_512.png"
    if ref_r3a.exists():
        ref_img = Image.open(ref_r3a).convert("RGBA")
        if img_512.tobytes() != ref_img.tobytes():
            raise RuntimeError("Pixel mismatch against approved R3-A candidate!")

    for size in (512, 256, 128, 64):
        out = BRANDING / f"revox_icon_{size}.png"
        master.resize((size, size), Image.Resampling.NEAREST).save(out)
        print(f"Wrote {out.relative_to(ROOT)} ({size}x{size}) sha256={sha256(out)[:16]}")

    in_jar_targets = [
        ROOT / "common/src/main/resources/revox.png",
        ROOT / "mc-1.20.1/common/src/main/resources/revox.png",
        ROOT / "mc-26.3/common/src/main/resources/revox.png",
    ]
    icon_256 = master.resize((256, 256), Image.Resampling.NEAREST)
    for target in in_jar_targets:
        target.parent.mkdir(parents=True, exist_ok=True)
        icon_256.save(target)
        print(f"Synced in-jar {target.relative_to(ROOT)} (256x256) sha256={sha256(target)[:16]}")


if __name__ == "__main__":
    main()
