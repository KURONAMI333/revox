#!/usr/bin/env python3
"""ReVox MOD Icon Candidates — Round 2 (32x32 Mastercrafted Pixel Art -> 512x512).

Direction locked to Round 1 A + D aesthetic:
  Dark engineering ground (deep indigo / charcoal slate) + luminous cyan / aqua / mint
  3D re-voxelizing cubes and wind-sheared voxel matrices.

Craft discipline (LOGO_PLAYBOOK.md BRAND):
- Pure 32x32 discrete pixel art scaled 16x NEAREST -> 512x512 sharp square (no baked rounding).
- Zero smooth vector curves, zero anti-aliasing, zero radial glows or ring badges.
- Exact 2:1 isometric pixel geometry (width = 4*rx + 2) with crisp Y-axis specular ridges,
  hand-tuned 6x6 & 4x4 micro-cube primitives (sharp corners, never rounded blobs),
  hue-shifted 3-face lighting, selective outlines (sel-out), and balanced breathing margins
  for instant 48px readability.
- Generates 6 distinct candidates (R2-A through R2-F) and presents ALL 6 without culling.
"""

from __future__ import annotations

from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BRANDING = ROOT / "branding"
GRID = 32
SCALE = 16
SIZE = GRID * SCALE  # 512

RGB = tuple[int, int, int]


# ---------------------------------------------------------------------------
# Hue-shifted pixel-art palettes (Cool deep shadow -> Vivid cyan/mint -> Ice highlight)
# ---------------------------------------------------------------------------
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

PAL_DEEP_TEAL: dict[str, RGB] = {
    "spec":    (176, 246, 236),
    "top_hi":  (112, 222, 208),
    "top":     (76, 194, 186),
    "top_lo":  (52, 158, 160),
    "left_hi": (56, 180, 174),
    "left":    (36, 144, 148),
    "left_lo": (24, 112, 124),
    "left_dk": (18, 86, 102),
    "right_hi":(26, 104, 120),
    "right":   (18, 76, 98),
    "right_lo":(13, 54, 76),
    "right_dk":(10, 38, 58),
}

PAL_SLATE_CUBE: dict[str, RGB] = {
    "spec":    (226, 244, 255),
    "top_hi":  (182, 214, 242),
    "top":     (142, 180, 218),
    "top_lo":  (108, 146, 192),
    "left_hi": (118, 160, 206),
    "left":    (80, 120, 174),
    "left_lo": (54, 90, 144),
    "left_dk": (38, 66, 116),
    "right_hi":(62, 98, 152),
    "right":   (44, 72, 122),
    "right_lo":(30, 50, 92),
    "right_dk":(20, 34, 66),
}


def make_bg_32(top_rgb: RGB, bot_rgb: RGB) -> Image.Image:
    """Subtle vertical slope quantized cleanly onto the 32x32 pixel grid."""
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


def put_px(px, x: int, y: int, rgb: RGB) -> None:
    if 0 <= x < GRID and 0 <= y < GRID:
        px[x, y] = (rgb[0], rgb[1], rgb[2], 255)


def draw_iso_cube(
    px,
    cx: int,
    cy: int,
    rx: int,
    h: int,
    pal: dict[str, RGB],
    *,
    grid_step: int = 0,
    y_specular: bool = True,
    mask_fn=None,
) -> None:
    """Draw an exact 2:1 pixel-art isometric cube/prism (width = 4*rx + 2).

    For rx == 1, delegates to a hand-tuned crisp 6x6 isometric cube with sharp
    three-face separation so small cubes never read as rounded spheres.
    """
    if rx == 1 and h == 3 and mask_fn is None:
        draw_crisp_cube_6px(px, cx, cy, pal)
        return

    def allowed(x: int, y: int, face: str) -> bool:
        return mask_fn is None or mask_fn(x, y, face)

    # 1. Top diamond (rows r = 0..2*rx, where r=rx is widest row)
    for r in range(2 * rx + 1):
        y = cy - 2 * rx + r
        dist_from_mid = abs(r - rx)
        half = rx - dist_from_mid
        x0 = cx - (2 * half + 1)
        x1 = cx + 2 * half
        for x in range(x0, x1 + 1):
            if not allowed(x, y, "top"):
                continue
            on_front_edge = (r >= rx) and (x in (x0, x0 + 1, x1 - 1, x1))
            if y_specular and on_front_edge:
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

            if grid_step > 0 and col != pal["spec"]:
                dx = x - cx
                dy = y - (cy - 2 * rx)
                u = (2 * dy + dx) // 2
                v = (2 * dy - dx) // 2
                if (u % grid_step == 0 and u > 0) or (v % grid_step == 0 and v > 0):
                    col = pal["top_lo"]
            put_px(px, x, y, col)

    # 2. Left face: dx in [-(2*rx+1) .. -1]
    for dx in range(-(2 * rx + 1), 0):
        dist_from_left = dx + (2 * rx + 1)
        y_start = (cy - rx + 1) + (dist_from_left // 2)
        for row in range(h):
            x = cx + dx
            y = y_start + row
            if not allowed(x, y, "left"):
                continue
            if y_specular and dx == -1 and row < h - 1:
                col = pal["spec"] if row == 0 else pal["left_hi"]
            elif row == 0:
                col = pal["left_hi"]
            elif row == h - 1:
                col = pal["left_dk"] if (dx == -1 or dist_from_left <= 1) else pal["left_lo"]
            elif dist_from_left <= 1:
                col = pal["left_hi"] if row < max(1, h // 2) else pal["left"]
            else:
                col = pal["left"] if row < max(1, (h * 2) // 3) else pal["left_lo"]
                if grid_step > 0 and (dist_from_left % grid_step == 0 or (row > 0 and row % grid_step == 0)):
                    col = pal["left_lo"]
            put_px(px, x, y, col)

    # 3. Right face: dx in [0 .. 2*rx]
    for dx in range(0, 2 * rx + 1):
        dist_from_right = (2 * rx) - dx
        y_start = (cy - rx + 1) + (dist_from_right // 2)
        for row in range(h):
            x = cx + dx
            y = y_start + row
            if not allowed(x, y, "right"):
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
                if grid_step > 0 and (dist_from_right % grid_step == 0 or (row > 0 and row % grid_step == 0)):
                    col = pal["right_dk"]
            put_px(px, x, y, col)


def draw_crisp_cube_6px(px, cx: int, cy: int, pal: dict[str, RGB]) -> None:
    """Hand-tuned 6x6 pixel-art isometric cube with unmistakable flat faces & sharp Y-corner."""
    # Top diamond (exact 2:1): rows cy-2, cy-1, cy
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

    # Left face (vivid mid-tone, clearly darker than top & brighter than right)
    put_px(px, cx - 3, cy,     pal["left_hi"])
    put_px(px, cx - 2, cy,     pal["left_hi"])
    put_px(px, cx - 3, cy + 1, pal["left"])
    put_px(px, cx - 2, cy + 1, pal["left"])
    put_px(px, cx - 1, cy + 1, pal["left_hi"])
    put_px(px, cx - 3, cy + 2, pal["left_lo"])
    put_px(px, cx - 2, cy + 2, pal["left_lo"])
    put_px(px, cx - 1, cy + 2, pal["left"])
    put_px(px, cx - 1, cy + 3, pal["left_dk"])

    # Right face (deep cool shadow)
    put_px(px, cx + 1, cy,     pal["right_hi"])
    put_px(px, cx + 2, cy,     pal["right"])
    put_px(px, cx,     cy + 1, pal["right_hi"])
    put_px(px, cx + 1, cy + 1, pal["right"])
    put_px(px, cx + 2, cy + 1, pal["right_lo"])
    put_px(px, cx,     cy + 2, pal["right"])
    put_px(px, cx + 1, cy + 2, pal["right_lo"])
    put_px(px, cx + 2, cy + 2, pal["right_dk"])
    put_px(px, cx,     cy + 3, pal["right_dk"])


def draw_crisp_cube_4px(px, cx: int, cy: int, pal: dict[str, RGB]) -> None:
    """Hand-tuned 4x4 micro isometric voxel cube with clean 3-face shading (never star-like)."""
    # Top face (row cy-1: 2px, row cy: 4px)
    put_px(px, cx - 1, cy - 1, pal["top_hi"])
    put_px(px, cx,     cy - 1, pal["top"])
    put_px(px, cx - 2, cy,     pal["top_hi"])
    put_px(px, cx - 1, cy,     pal["spec"])
    put_px(px, cx,     cy,     pal["top"])
    put_px(px, cx + 1, cy,     pal["top_lo"])
    # Left face (2x2)
    put_px(px, cx - 2, cy + 1, pal["left_hi"])
    put_px(px, cx - 1, cy + 1, pal["left"])
    put_px(px, cx - 2, cy + 2, pal["left_lo"])
    put_px(px, cx - 1, cy + 2, pal["left_dk"])
    # Right face (2x2)
    put_px(px, cx,     cy + 1, pal["right"])
    put_px(px, cx + 1, cy + 1, pal["right_lo"])
    put_px(px, cx,     cy + 2, pal["right_lo"])
    put_px(px, cx + 1, cy + 2, pal["right_dk"])


def draw_tiny_chip_2px(px, x: int, y: int, pal: dict[str, RGB]) -> None:
    """Ultra-crisp 2x2 drifting voxel spark."""
    put_px(px, x,     y,     pal["spec"])
    put_px(px, x + 1, y,     pal["top"])
    put_px(px, x,     y + 1, pal["left"])
    put_px(px, x + 1, y + 1, pal["right"])


def draw_bevel_tile_3d(px, x: int, y: int, w: int, h: int, pal: dict[str, RGB], *, glow_top: bool = False) -> None:
    """Crafted 3D pixel-art block tile with specular top bevel, luminous front face, and right/bottom depth."""
    for dy in range(h):
        for dx in range(w):
            if dy == 0 and dx == 0:
                col = pal["spec"]
            elif dy == 0 and dx < w - 1:
                col = pal["spec"] if glow_top else pal["top_hi"]
            elif dy == 0 and dx == w - 1:
                col = pal["top"]
            elif dx == 0 and dy < h - 1:
                col = pal["top"] if dy == 1 else pal["left_hi"]
            elif dx == w - 1 and dy < h - 1:
                col = pal["right"] if dy < h - 2 else pal["right_lo"]
            elif dy == h - 1:
                col = pal["right_dk"] if dx >= w - 2 else pal["right_lo"]
            elif dy == 1:
                col = pal["top_hi"] if glow_top else pal["left_hi"]
            elif dy == h - 2:
                col = pal["left_lo"]
            else:
                col = pal["left"]
            put_px(px, x + dx, y + dy, col)


def apply_selout_and_shadow(
    fg: Image.Image,
    bg_top: RGB,
    bg_bot: RGB,
    out_hi: RGB,
    out_lo: RGB,
    shadow_rgb: RGB,
    *,
    drop_shadow: bool = True,
) -> Image.Image:
    """Composite foreground onto 32x32 background with selective outlining (sel-out) and 1px pixel shadow."""
    bg = make_bg_32(bg_top, bg_bot)
    fpx = fg.load()
    bpx = bg.load()

    if drop_shadow:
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
    return bg.resize((SIZE, SIZE), Image.Resampling.NEAREST)


def measure_fg_stats(fg: Image.Image) -> str:
    bbox = fg.getbbox()
    if not bbox:
        return "empty"
    x0, y0, x1, y1 = bbox
    w, h = x1 - x0, y1 - y0
    return f"bbox=({x0},{y0})-({x1},{y1}) {w}x{h} ({w/GRID*100:.0f}%x{h/GRID*100:.0f}%) L={x0} R={GRID-x1} T={y0} B={GRID-y1}"


# ===========================================================================
# R2-A: Mastercrafted Dissolving Isometric Cube (Direct Glow-Up of Round 1 A)
# Exact 2:1 18x18 cyan cube with a clean isometric voxel-stepped corner recess
# on the upper-right + crisp inner ledge + luminous wave ribbon + 4 cleanly
# separated 3D mini voxels drifting outward on deep midnight indigo ground.
# ===========================================================================
def build_r2_a() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    cx, cy = 13, 16

    # Clean isometric-stepped corner removal on upper-right corner (2:1 slope!)
    def iso_bite_mask(x: int, y: int, face: str) -> bool:
        # Remove a clean 3D rectangular sub-cube from the (+X, +Y, -Z) corner
        if x >= cx + 4 and y <= cy + 1:
            return False
        if x >= cx + 2 and y <= cy - 2:
            return False
        return True

    draw_iso_cube(px, cx, cy, rx=4, h=9, pal=PAL_CYAN, y_specular=True, mask_fn=iso_bite_mask)

    # Paint a crisp recessed 3D inner step floor & glowing re-voxelization seam on the carved nook
    # Inner horizontal shelf at y = cy - 1 (x = cx+2..cx+3) and y = cy + 2 (x = cx+4..cx+7)
    for sx in (cx + 2, cx + 3):
        put_px(px, sx, cy - 1, PAL_CYAN["top_hi"])
        put_px(px, sx, cy,     PAL_CYAN["left_hi"])
    for sx in (cx + 4, cx + 5, cx + 6):
        if px[sx, cy + 2][3] > 0:
            put_px(px, sx, cy + 2, PAL_CYAN["spec"] if sx <= cx + 5 else PAL_CYAN["top_hi"])
    # Vertical specular crease along the cut back-wall (x = cx+1, y = cy-6..cy-2; x = cx+3, y = cy-1..cy+1)
    for sy in range(cy - 6, cy - 1):
        if px[cx + 1, sy][3] > 0:
            put_px(px, cx + 1, sy, PAL_CYAN["spec"] if sy >= cy - 4 else PAL_CYAN["top_hi"])
    for sy in range(cy - 1, cy + 2):
        if px[cx + 3, sy][3] > 0:
            put_px(px, cx + 3, sy, PAL_CYAN["spec"])

    # Subtle icy wave highlight sweeping across the left face (echoes Round 1 A's wave cube)
    wave_left = [
        (cx - 8, cy + 1), (cx - 7, cy + 1), (cx - 6, cy + 2), (cx - 5, cy + 2),
        (cx - 4, cy + 1), (cx - 3, cy + 1), (cx - 2, cy + 2),
    ]
    for wx, wy in wave_left:
        if px[wx, wy][3] > 0:
            put_px(px, wx, wy, PAL_ICE["top_hi"])
            if wy + 1 < GRID and px[wx, wy + 1][3] > 0:
                put_px(px, wx, wy + 1, PAL_CYAN["left_hi"])

    # Cleanly separated 3D mini voxels drifting outward (minimum 2px dark breathing gap!)
    # 1) Hero detached 6x6 isometric mini-cube floating off the carved upper-right corner
    draw_crisp_cube_6px(px, cx + 10, cy - 5, PAL_ICE)
    # 2) Mid 4x4 crisp isometric mini-cube drifting right
    draw_crisp_cube_4px(px, cx + 13, cy + 2, PAL_CYAN)
    # 3) Lower-right 4x4 trailing mini-cube (clean gap from main cube!)
    draw_crisp_cube_4px(px, cx + 11, cy + 8, PAL_MINT)
    # 4) Crisp 2x2 micro spark high-right
    draw_tiny_chip_2px(px, cx + 13, cy - 10, PAL_ICE)

    img = apply_selout_and_shadow(
        fg,
        bg_top=(21, 33, 72),
        bg_bot=(13, 21, 48),
        out_hi=(32, 54, 104),
        out_lo=(8, 14, 34),
        shadow_rgb=(9, 14, 34),
    )
    return img, measure_fg_stats(fg)


# ===========================================================================
# R2-B: 3D Beveled Wind-Shear Matrix (Direct Mastergrade Glow-Up of Round 1 D)
# Crisp charcoal ground + 3x3 sculpted 3D mint/cyan beveled voxel tiles with
# clean 2px dark channels everywhere, progressively shearing right with wind,
# plus 3 cleanly separated trailing wind chips (zero outline collisions!).
# ===========================================================================
def build_r2_b() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    # Shifted 1px left from draft so trailing chips on the right have generous 2px dark channels!
    row_specs = [
        (21, 3, [PAL_DEEP_TEAL, PAL_DEEP_TEAL, PAL_MINT], False),
        (14, 5, [PAL_MINT, PAL_MINT, PAL_CYAN], False),
        (7,  7, [PAL_MINT, PAL_CYAN, PAL_ICE], True),
    ]
    for ry, rx0, pals, gtop in row_specs:
        for col_i, pal in enumerate(pals):
            tx = rx0 + col_i * 7
            ty = ry - (1 if (col_i == 2 and ry == 7) else 0)
            draw_bevel_tile_3d(px, tx, ty, 5, 5, pal, glow_top=(gtop and col_i >= 1))

    # Cleanly separated detached trailing mini-voxels (>= 2px dark gap from every tile!)
    draw_bevel_tile_3d(px, 26, 14, 3, 3, PAL_CYAN, glow_top=True)
    draw_tiny_chip_2px(px, 28, 7, PAL_ICE)
    draw_tiny_chip_2px(px, 25, 22, PAL_MINT)

    img = apply_selout_and_shadow(
        fg,
        bg_top=(27, 32, 43),
        bg_bot=(18, 22, 30),
        out_hi=(42, 54, 68),
        out_lo=(10, 13, 19),
        shadow_rgb=(12, 15, 22),
    )
    return img, measure_fg_stats(fg)


# ===========================================================================
# R2-C: Rippling Strata Cube (3-Layer Wave-Sheared Isometric Cube)
# Centered cleanly vertically (T=5, B=5); 3 bold horizontal 3D strata riding
# a standing wave with subtle 1/16 top micro-facets and cleanly separated chips.
# ===========================================================================
def build_r2_c() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    # Centered vertically: shifted down +2px from draft!
    draw_iso_cube(px, cx=15, cy=23, rx=4, h=3, pal=PAL_CYAN, y_specular=True)
    draw_iso_cube(px, cx=17, cy=18, rx=4, h=3, pal=PAL_MINT, y_specular=True)
    draw_iso_cube(px, cx=14, cy=13, rx=4, h=3, pal=PAL_ICE, grid_step=4, y_specular=True)

    # Cleanly separated drifting micro-voxels (zero outline collision with slabs!)
    draw_crisp_cube_4px(px, 27, 10, PAL_CYAN)
    draw_tiny_chip_2px(px, 26, 22, PAL_MINT)
    draw_tiny_chip_2px(px, 3, 18, PAL_ICE)

    img = apply_selout_and_shadow(
        fg,
        bg_top=(18, 29, 64),
        bg_bot=(11, 18, 42),
        out_hi=(34, 52, 98),
        out_lo=(7, 12, 30),
        shadow_rgb=(8, 12, 30),
    )
    return img, measure_fg_stats(fg)


# ===========================================================================
# R2-D: 3D Isometric Wave Matrix (Pure Fusion of Round 1 A + Round 1 D)
# Single clean 3x3 array of 9 crisp hand-tuned 6x6 3D cubes riding a smooth
# diagonal sine wave, centered vertically with unmistakable flat cube faces.
# ===========================================================================
def build_r2_d() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    ox, oy = 16, 11  # Shifted down +1px for exact vertical balance (T=7, B=7)
    heights = [
        [2, 3, 1],
        [1, 2, 0],
        [0, 1, 2],
    ]
    pals_grid = [
        [PAL_ICE,       PAL_ICE,  PAL_CYAN],
        [PAL_CYAN,      PAL_MINT, PAL_CYAN],
        [PAL_DEEP_TEAL, PAL_MINT, PAL_MINT],
    ]
    coords = sorted([(gx, gz) for gx in range(3) for gz in range(3)], key=lambda p: (p[0] + p[1], p[0]))
    for gx, gz in coords:
        sx = ox + (gx - gz) * 5
        sy = oy + (gx + gz) * 3 - heights[gz][gx]
        draw_crisp_cube_6px(px, sx, sy, pals_grid[gz][gx])

    img = apply_selout_and_shadow(
        fg,
        bg_top=(17, 32, 42),
        bg_bot=(11, 21, 29),
        out_hi=(32, 56, 70),
        out_lo=(7, 14, 20),
        shadow_rgb=(8, 14, 20),
    )
    return img, measure_fg_stats(fg)


# ===========================================================================
# R2-E: Macro-to-Micro Split Cube (Literal "ReVox" Re-Voxelization Emblem)
# Left 55%: recognizable isometric cube silhouette (shows top + left + crisp
# cyan scan-plane cut); Right 45%: 4 crisp separated 3D mini-cubes completing
# and bursting out of the isometric hexagon silhouette!
# ===========================================================================
def build_r2_e() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    cx, cy = 14, 16

    # Keep the full left face + central spine + 1px into top-right so it reads unmistakably as a CUBE half!
    def split_mask(x: int, y: int, face: str) -> bool:
        if face == "top":
            return x <= cx + 1
        return x <= cx

    draw_iso_cube(px, cx, cy, rx=4, h=9, pal=PAL_SLATE_CUBE, y_specular=False, mask_fn=split_mask)

    # Radiant cyan re-voxelization scan plane along the exposed cut edge
    for y in range(cy - 8, cy + 10):
        edge_x = cx + 1 if y <= cy else cx
        if px[edge_x, y][3] > 0:
            put_px(px, edge_x, y, PAL_CYAN["spec"] if y <= cy + 2 else PAL_CYAN["left_hi"])
        if px[edge_x - 1, y][3] > 0:
            put_px(px, edge_x - 1, y, PAL_CYAN["top_hi"] if y <= cy else PAL_CYAN["left"])

    # Right half: cleanly separated crisp 3D mini-voxels continuing the cube outline & drifting outward!
    # Clean 2px+ dark gaps between every piece so none merge together
    draw_crisp_cube_6px(px, cx + 6, cy - 4, PAL_ICE)
    draw_crisp_cube_6px(px, cx + 11, cy + 1, PAL_CYAN)
    draw_crisp_cube_6px(px, cx + 5, cy + 5, PAL_MINT)
    draw_crisp_cube_4px(px, cx + 11, cy + 8, PAL_CYAN)
    draw_tiny_chip_2px(px, cx + 12, cy - 7, PAL_ICE)

    img = apply_selout_and_shadow(
        fg,
        bg_top=(19, 28, 58),
        bg_bot=(12, 18, 38),
        out_hi=(34, 48, 92),
        out_lo=(7, 11, 26),
        shadow_rgb=(8, 12, 26),
    )
    return img, measure_fg_stats(fg)


# ===========================================================================
# R2-F: Split-Core Isometric Voxel Engine (Precision Core Awakening)
# Centered cleanly (T=4, B=4): heavy slate-blue pedestal + recessed dark chamber
# + hovering radiant cyan inner voxel core + lifted icy cap + cleanly floating
# wind-drifting micro-voxels on the upper-right.
# ===========================================================================
def build_r2_f() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    # Shifted down +2px from draft for exact vertical balance (T=4, B=4)!
    # 1) Lower heavy isometric pedestal (rx=4, h=5)
    draw_iso_cube(px, cx=16, cy=22, rx=4, h=5, pal=PAL_SLATE_CUBE, y_specular=True)

    # Dark recessed socket on the pedestal top so the hovering core pops with depth
    for dy in (-3, -2, -1, 0):
        span = { -3: 2, -2: 4, -1: 3, 0: 1 }[dy]
        for dx in range(-span - 1, span + 1):
            put_px(px, 16 + dx, 22 + dy, (11, 19, 44))

    # 2) Hovering radiant cyan inner voxel core (rx=2, h=4) cleanly floating above the dark socket
    draw_iso_cube(px, cx=16, cy=17, rx=2, h=4, pal=PAL_CYAN, y_specular=True)

    # 3) Floating lifted icy cap (rx=4, h=2) hovering cleanly above the core
    draw_iso_cube(px, cx=16, cy=12, rx=4, h=2, pal=PAL_ICE, grid_step=4, y_specular=True)

    # 4) Two cleanly separated orbiting micro-voxels with generous breathing gap (no touching!)
    draw_tiny_chip_2px(px, 3, 14, PAL_MINT)
    draw_tiny_chip_2px(px, 27, 14, PAL_CYAN)

    img = apply_selout_and_shadow(
        fg,
        bg_top=(18, 30, 62),
        bg_bot=(11, 19, 42),
        out_hi=(34, 52, 96),
        out_lo=(7, 12, 28),
        shadow_rgb=(8, 13, 28),
    )
    return img, measure_fg_stats(fg)


def make_contact_sheet(candidates: list[tuple[str, str, str, str, Image.Image]], out_path: Path) -> None:
    cols, rows = 3, 2
    card_w, card_h = 460, 460
    pad = 24
    header_h = 84
    sheet_w = pad + cols * (card_w + pad)
    sheet_h = header_h + pad + rows * (card_h + pad)

    sheet = Image.new("RGBA", (sheet_w, sheet_h), (24, 26, 33, 255))
    draw = ImageDraw.Draw(sheet)

    try:
        font_title = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 28)
        font_sub = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 16)
        font_label = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 18)
        font_small = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 13)
    except Exception:
        font_title = font_sub = font_label = font_small = ImageFont.load_default()

    draw.text((pad, 16), "ReVox MOD Icon Candidates — Round 2 (32x32 Mastercrafted Pixel Art)", fill=(240, 245, 252, 255), font=font_title)
    draw.text((pad, 52), "Direction Locked: A + D Atmosphere | Exact 2:1 Isometric & 3D Bevel Pixel Art | 16x NEAREST -> 512px", fill=(160, 174, 198, 255), font=font_sub)

    for idx, (code, slug, title, subtitle, img) in enumerate(candidates):
        c = idx % cols
        r = idx // cols
        x0 = pad + c * (card_w + pad)
        y0 = header_h + pad + r * (card_h + pad)

        draw.rectangle((x0, y0, x0 + card_w, y0 + card_h), fill=(32, 36, 46, 255), outline=(58, 66, 84, 255), width=1)

        preview = img.resize((288, 288), Image.Resampling.NEAREST)
        sheet.alpha_composite(preview, (x0 + 18, y0 + 18))

        ins96 = img.resize((96, 96), Image.Resampling.LANCZOS)
        sheet.alpha_composite(ins96, (x0 + 324, y0 + 18))
        draw.text((x0 + 324, y0 + 120), "96px", fill=(168, 178, 196, 255), font=font_small)

        ins48 = img.resize((48, 48), Image.Resampling.LANCZOS)
        draw.rectangle((x0 + 324, y0 + 148, x0 + 324 + 58, y0 + 148 + 58), fill=(18, 20, 26, 255), outline=(72, 80, 96, 255))
        sheet.alpha_composite(ins48, (x0 + 329, y0 + 153))

        draw.rectangle((x0 + 388, y0 + 148, x0 + 388 + 58, y0 + 148 + 58), fill=(242, 244, 248, 255), outline=(180, 186, 198, 255))
        sheet.alpha_composite(ins48, (x0 + 393, y0 + 153))
        draw.text((x0 + 324, y0 + 212), "48px (dark / light)", fill=(168, 178, 196, 255), font=font_small)

        draw.text((x0 + 18, y0 + 322), f"{code}: {title}", fill=(242, 246, 252, 255), font=font_label)
        draw.text((x0 + 18, y0 + 350), subtitle, fill=(148, 186, 214, 255), font=font_small)
        draw.text((x0 + 18, y0 + 374), f"file: revox_r2_{slug}_512.png (32x32 -> 512x512)", fill=(120, 132, 152, 255), font=font_small)

    sheet.save(out_path)


def main() -> None:
    BRANDING.mkdir(parents=True, exist_ok=True)
    for stale in BRANDING.glob("revox_r2_r2-*_512.png"):
        stale.unlink()

    builders = [
        ("R2-A", "a", "Dissolving Voxel Cube", "A Glow-Up: Sharp 2:1 Cyan Cube + Drifting 3D Mini-Voxels", build_r2_a),
        ("R2-B", "b", "3D Wind-Shear Matrix", "D Glow-Up: Charcoal Ground + Sculpted 3D Mint/Cyan Tiles", build_r2_b),
        ("R2-C", "c", "Rippling Strata Cube", "3-Layer Wave-Sheared Isometric Cube + Floating Chips", build_r2_c),
        ("R2-D", "d", "3D Isometric Wave Grid", "A+D Hybrid: 3x3 Spaced 3D Cubes Riding a Sine Wave", build_r2_d),
        ("R2-E", "e", "Macro-to-Micro Split", "Solid Left Block Re-Voxelizing Across Cyan Scan Seam", build_r2_e),
        ("R2-F", "f", "Split-Core Voxel Engine", "Lifted Ice Cap + Radiant Cyan 3D Core Chamber", build_r2_f),
    ]
    specs = []
    for code, slug, title, subtitle, fn in builders:
        img, stats = fn()
        out = BRANDING / f"revox_r2_{slug}_512.png"
        img.save(out)
        print(f"{code} -> {out.name} | {stats}")
        specs.append((code, slug, title, subtitle, img))

    sheet_path = BRANDING / "revox_contact_sheet_r2.png"
    make_contact_sheet(specs, sheet_path)
    print(f"Wrote {sheet_path}")


if __name__ == "__main__":
    main()
