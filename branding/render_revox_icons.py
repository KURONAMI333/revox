#!/usr/bin/env python3
"""ReVox MOD Icon Candidates — Round 1 (512x512 + 96px/48px inset contact sheet).

Follows kuronami-mods/knowledge/LOGO_PLAYBOOK.md strictly:
- Classification: BRAND (premise voxel/physics engine) -> flat/subtle-slope ground + bold pixel mark
- Pure pixel art ONLY: explicit discrete pixel grids scaled by integer NEAREST
- NO PIL vector line-art, smooth ellipses/polygons, baked rounded corners, rings, or radial glows
- Strong 48px legibility with 18-25% margin / clean silhouette
"""

from __future__ import annotations

from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BRANDING = ROOT / "branding"
SIZE = 512


def make_subtle_bg(top_rgb: tuple[int, int, int], bot_rgb: tuple[int, int, int]) -> Image.Image:
    """Sodium/Lithium-style subtle vertical value slope, full sharp square to corners."""
    bg = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 255))
    px = bg.load()
    for y in range(SIZE):
        t = y / (SIZE - 1)
        r = round(top_rgb[0] * (1 - t) + bot_rgb[0] * t)
        g = round(top_rgb[1] * (1 - t) + bot_rgb[1] * t)
        b = round(top_rgb[2] * (1 - t) + bot_rgb[2] * t)
        for x in range(SIZE):
            px[x, y] = (r, g, b, 255)
    return bg


def draw_pixel_grid(rows: list[str], palette: dict[str, tuple[int, int, int, int]]) -> Image.Image:
    h = len(rows)
    w = len(rows[0])
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        if len(row) != w:
            raise ValueError(f"Row {y} length {len(row)} != {w}")
        for x, ch in enumerate(row):
            if ch in palette:
                px[x, y] = palette[ch]
            else:
                raise KeyError(f"Unknown palette symbol {ch!r} at ({x}, {y})")
    return img


def compose_pixel_mark(
    sprite: Image.Image,
    bg: Image.Image,
    scale: int,
    shadow_rgba: tuple[int, int, int, int] | None = (8, 12, 20, 140),
    shadow_offset_cells: tuple[int, int] = (0, 1),
) -> Image.Image:
    """Scale pixel-art grid by integer NEAREST and center cleanly on bg."""
    canvas = bg.copy()
    sw, sh = sprite.size
    big = sprite.resize((sw * scale, sh * scale), Image.NEAREST)
    x0 = (SIZE - big.width) // 2
    y0 = (SIZE - big.height) // 2

    if shadow_rgba is not None:
        alpha = big.split()[3]
        sh_img = Image.new("RGBA", big.size, shadow_rgba)
        sh_img.putalpha(alpha.point(lambda a: round(a * shadow_rgba[3] / 255)))
        canvas.alpha_composite(
            sh_img,
            (x0 + shadow_offset_cells[0] * scale, y0 + shadow_offset_cells[1] * scale),
        )

    canvas.alpha_composite(big, (x0, y0))
    return canvas


def build_cand_a_wave_cube() -> Image.Image:
    """A: Rippling 3D Voxel Cube (18x18 grid x 18 = 324px) on Deep Indigo."""
    pal = {
        ".": (0, 0, 0, 0),
        "O": (12, 18, 36, 255),     # deep navy outline
        "W": (244, 252, 255, 255),  # crisp top face white-cyan
        "C": (108, 232, 242, 255),  # bright cyan wave / highlight
        "M": (42, 174, 202, 255),   # mid teal left face
        "D": (22, 102, 136, 255),   # dark teal right face
        "G": (176, 248, 255, 255),  # luminous trailing voxel
    }
    grid = [
        "......OOOOOO......",
        "....OOWWWWWWO.....",
        "..OOWWWWWWWCCOO...",
        ".OWWWWWWWCCCCWWO..",
        ".OMMWWWCCCCWWDDDO.",
        ".OMMMWWCCCMMDDDDO.",
        ".OMMMMMWWMMMDDDDO.",
        ".OMMMCCMMMDDDDDDO.",
        ".OMMCCCMDDDDDDDOGG",
        ".OMMMCCDDDDDDDOGGG",
        ".OMMMMMDDDDDDDOO..",
        ".OMMMMMDDDDDDDO...",
        "..OOMMMDDDDDOO..OO",
        "....OOMDDDDO...OGG",
        "......OODDO.....OO",
        "........OO........",
    ]
    spr = draw_pixel_grid(grid, pal)
    spr = spr.crop(spr.getbbox())
    bg = make_subtle_bg((24, 34, 66), (36, 52, 94))
    return compose_pixel_mark(spr, bg, scale=18, shadow_rgba=(8, 12, 28, 170), shadow_offset_cells=(0, 1))


def build_cand_b_r_monogram() -> Image.Image:
    """B: Re-Voxelizing 'R' Monogram (16x16 grid x 20 = 320px, 62.5% bbox) on Vibrant Ocean Teal."""
    pal = {
        ".": (0, 0, 0, 0),
        "W": (248, 252, 255, 255),  # crisp pure off-white face
        "I": (196, 240, 248, 255),  # ice cyan bevel / lower step
        "C": (132, 224, 238, 255),  # detached re-voxelized accent blocks
    }
    grid = [
        "WWWWWWWWW...CCC.",
        "WWWWWWWWWW..CCC.",
        "WWWWWWWWWWW.....",
        "WWW.....WWW..CCC",
        "WWW.....WWW..CCC",
        "WWW.....WWW.....",
        "WWWWWWWWWWW.....",
        "WWWWWWWWWW......",
        "WWWWWWWW........",
        "WWW..WWWW.......",
        "WWW...WWWW......",
        "WWW....WWWW.....",
        "WWW.....WWWW....",
        "WWW......WWWW...",
        "WWW.......WWWW..",
        "III........IIII.",
    ]
    spr = draw_pixel_grid(grid, pal)
    bg = make_subtle_bg((24, 152, 168), (34, 178, 194))
    return compose_pixel_mark(spr, bg, scale=20, shadow_rgba=(12, 74, 86, 165), shadow_offset_cells=(0, 1))


def build_cand_c_cloth_wave() -> Image.Image:
    """C: Voxelized Hanging Banner / Cloth Wave (16x16 grid x 20 = 320px) on Warm Amber."""
    pal = {
        ".": (0, 0, 0, 0),
        "B": (88, 42, 14, 255),     # dark timber crossbar
        "b": (146, 78, 28, 255),    # mid timber highlight
        "W": (255, 250, 242, 255),  # bright cloth voxel
        "L": (255, 224, 172, 255),  # sunlit cloth fold
        "S": (228, 160, 92, 255),   # shaded cloth fold
    }
    grid = [
        ".BBBBBBBBBBBBBB.",
        ".bbbbbbbbbbbbbb.",
        "...WWWWWWWWWW...",
        "...WWWWLLWWWW...",
        "...WWWWLLWWWW...",
        "....WWWWLLWWWW..",
        "....WWWWLLWWWW..",
        "....SSSSLLSSSS..",
        "...WWWWLLWWWW...",
        "...WWWWLLWWWW...",
        "..WWWWLLWWWW....",
        "..WWWWLLWWWW....",
        "...SSSSLLSSSS...",
        "...WWWW..WWWW...",
        "....WW....WW....",
        "................",
    ]
    raw = draw_pixel_grid(grid, pal)
    spr = raw.crop(raw.getbbox())
    bg = make_subtle_bg((218, 114, 30), (236, 138, 46))
    return compose_pixel_mark(spr, bg, scale=20, shadow_rgba=(92, 38, 8, 160), shadow_offset_cells=(0, 1))


def build_cand_d_wind_matrix() -> Image.Image:
    """D: Wind-Sheared 3x3 Voxel Matrix (16x16 grid x 20 = 320px) on Dark Charcoal."""
    pal = {
        ".": (0, 0, 0, 0),
        "M": (62, 242, 184, 255),   # electric mint-cyan
        "H": (176, 255, 232, 255),  # bright leading highlight
        "D": (24, 168, 128, 255),   # deep emerald shadow edge
        "W": (244, 255, 252, 255),  # pure white peak voxel
    }
    grid = [
        "....HHH.HHH.WWW.",
        "....MMM.MMM.HHH.",
        "....DDD.DDD.MMM.",
        "................",
        "..HHH.HHH.HHH...",
        "..MMM.WWW.MMM...",
        "..DDD.MMM.DDD...",
        "................",
        "HHH.HHH.HHH.....",
        "MMM.MMM.MMM..WW.",
        "DDD.DDD.DDD..HH.",
        "................",
        "..HHH.HHH.......",
        "..MMM.MMM...HH..",
        "..DDD.DDD...DD..",
        "................",
    ]
    spr = draw_pixel_grid(grid, pal).crop(draw_pixel_grid(grid, pal).getbbox())
    bg = make_subtle_bg((28, 32, 42), (40, 46, 60))
    return compose_pixel_mark(spr, bg, scale=20, shadow_rgba=(6, 10, 16, 180), shadow_offset_cells=(0, 1))


def build_cand_e_split_isometric() -> Image.Image:
    """E: Split Two-Tier Isometric Voxel Cube (18x18 grid x 18 = 324px) on Cobalt Blue."""
    pal = {
        ".": (0, 0, 0, 0),
        "O": (16, 30, 74, 255),     # crisp cobalt-navy outline
        "W": (248, 252, 255, 255),  # white top face
        "L": (182, 214, 255, 255),  # periwinkle left face
        "D": (108, 158, 238, 255),  # deeper blue right face
        "C": (110, 244, 255, 255),  # bright cyan re-voxelization seam
    }
    grid = [
        ".......OOOO.......",
        ".....OOWWWWO......",
        "...OOWWWWWWWWO....",
        "..OWWWWWWWWWWWWO..",
        ".OWWWWWWWWWWWWWWO.",
        ".OLLLLWWWWWWDDDDO.",
        ".OLLLLLLWWDDDDDDO.",
        ".OLLLLLLWWDDDDDDO.",
        ".OOCCCCCWWCCCCCOO.",
        ".OCCCCCCWWCCCCCCDO",
        ".OLLLLCCCCCCCCDDDO",
        ".OLLLLLLCCDDDDDDDO",
        ".OLLLLLLDDDDDDDDDO",
        "..OOLLLLDDDDDDDOO.",
        "....OOLLDDDDDOO...",
        "......OOLDDOO.....",
        "........OOO.......",
    ]
    spr = draw_pixel_grid(grid, pal)
    spr = spr.crop(spr.getbbox())
    bg = make_subtle_bg((42, 74, 156), (56, 94, 184))
    return compose_pixel_mark(spr, bg, scale=18, shadow_rgba=(12, 24, 64, 175), shadow_offset_cells=(0, 1))


def build_cand_f_emerald_core() -> Image.Image:
    """F: Symmetric Voxel Core + 4 Engine Brackets (16x16 grid x 20 = 320px) on Emerald."""
    pal = {
        ".": (0, 0, 0, 0),
        "W": (246, 254, 250, 255),  # bright cream-white brackets
        "M": (152, 246, 208, 255),  # mint inner facet
        "Y": (255, 218, 102, 255),  # warm gold kinetic core
        "A": (255, 176, 62, 255),   # amber core shadow
    }
    grid = [
        "WWWW........WWWW",
        "WWWW........WWWW",
        "WW............WW",
        "WW...MMMMMM...WW",
        "....MWWWWWWM....",
        "....MWYYYYWM....",
        "....MWYWWYWM....",
        "....MWYWWYWM....",
        "....MWYWWYWM....",
        "....MWYAAYWM....",
        "....MWAAAAWM....",
        "....MMMMMMMM....",
        "WW............WW",
        "WW............WW",
        "WWWW........WWWW",
        "WWWW........WWWW",
    ]
    spr = draw_pixel_grid(grid, pal)
    bg = make_subtle_bg((18, 108, 90), (26, 136, 114))
    return compose_pixel_mark(spr, bg, scale=20, shadow_rgba=(6, 46, 38, 175), shadow_offset_cells=(0, 1))


def build_candidates() -> list[tuple[str, str, str, Image.Image]]:
    return [
        ("revox_cand_1_512.png", "A: Wave Voxel Cube", "Indigo + Cyan Rippling Cube (16x16->512)", build_cand_a_wave_cube()),
        ("revox_cand_2_512.png", "B: Voxel 'R' Monogram", "Ocean Teal + Off-White 'R' (16x16->512)", build_cand_b_r_monogram()),
        ("revox_cand_3_512.png", "C: Voxel Cloth Wave", "Amber + Rippling Banner Grid (16x16->512)", build_cand_c_cloth_wave()),
        ("revox_cand_4_512.png", "D: Wind-Shear Matrix", "Charcoal + Mint 3x3 Voxels (16x16->512)", build_cand_d_wind_matrix()),
        ("revox_cand_5_512.png", "E: Split Isometric Voxel", "Cobalt + Cyan-Seam Cube (18x18->512)", build_cand_e_split_isometric()),
        ("revox_cand_6_512.png", "F: Engine Voxel Core", "Emerald + Gold/White Core (16x16->512)", build_cand_f_emerald_core()),
    ]


def make_contact_sheet(cands: list[tuple[str, str, str, Image.Image]]) -> Path:
    cols = 3
    rows = 2
    cell_w, cell_h = 460, 420
    header = 74
    sheet = Image.new("RGBA", (cols * cell_w + 32, rows * cell_h + header + 24), (20, 22, 28, 255))
    draw = ImageDraw.Draw(sheet)

    try:
        font_title = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 22)
        font_sub = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 14)
        font_sm = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 12)
    except Exception:
        font_title = font_sub = font_sm = ImageFont.load_default()

    draw.text((24, 16), "ReVox MOD Icon Candidates — Round 1 (BRAND / Pixel Art)", fill=(244, 246, 252, 255), font=font_title)
    draw.text(
        (24, 44),
        "Pure Integer NEAREST Pixel Grids | Sharp Square 512x512 | 96px & 48px (Dark/Light) Insets",
        fill=(164, 174, 192, 255),
        font=font_sub,
    )

    for idx, (fname, title, subtitle, img) in enumerate(cands):
        out_file = BRANDING / fname
        img.save(out_file)

        r, c = divmod(idx, cols)
        x0 = 16 + c * cell_w
        y0 = header + r * cell_h

        draw.rectangle(
            [x0 + 6, y0 + 6, x0 + cell_w - 6, y0 + cell_h - 6],
            fill=(30, 33, 42, 255),
            outline=(58, 64, 78, 255),
        )

        # 280x280 main preview (exact NEAREST or LANCZOS; since it's 512->280, LANCZOS mimics store preview)
        mx, my, msz = x0 + 22, y0 + 22, 280
        sheet.alpha_composite(img.resize((msz, msz), Image.LANCZOS), (mx, my))

        # 96px inset (top right)
        ix = mx + msz + 22
        iy96 = my + 10
        sheet.alpha_composite(img.resize((96, 96), Image.LANCZOS), (ix, iy96))
        draw.text((ix, iy96 + 102), "96px", fill=(176, 184, 198, 255), font=font_sm)

        # 48px insets on dark and light swatches
        iy48 = iy96 + 134
        draw.rectangle([ix - 6, iy48 - 6, ix + 54, iy48 + 54], fill=(18, 20, 26, 255))
        sheet.alpha_composite(img.resize((48, 48), Image.LANCZOS), (ix, iy48))
        draw.rectangle([ix + 60, iy48 - 6, ix + 120, iy48 + 54], fill=(238, 240, 244, 255))
        sheet.alpha_composite(img.resize((48, 48), Image.LANCZOS), (ix + 66, iy48))
        draw.text((ix, iy48 + 60), "48px (dark / light)", fill=(176, 184, 198, 255), font=font_sm)

        draw.text((mx, my + msz + 18), title, fill=(246, 248, 254, 255), font=font_sub)
        draw.text((mx, my + msz + 40), subtitle, fill=(154, 186, 218, 255), font=font_sm)
        draw.text((mx, my + msz + 58), f"file: {fname}", fill=(130, 140, 158, 255), font=font_sm)

    sheet_path = BRANDING / "revox_contact_sheet.png"
    sheet.save(sheet_path)
    return sheet_path


def deploy_provisional_injar(cand1_img: Image.Image) -> None:
    icon_256 = cand1_img.resize((256, 256), Image.NEAREST)
    for rel in (
        "common/src/main/resources/revox.png",
        "mc-1.20.1/common/src/main/resources/revox.png",
        "mc-26.3/common/src/main/resources/revox.png",
    ):
        dest = ROOT / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        icon_256.save(dest)


if __name__ == "__main__":
    cands = build_candidates()
    sheet_path = make_contact_sheet(cands)
    deploy_provisional_injar(cands[0][3])
    print(f"Generated {len(cands)} candidates + {sheet_path} + 3 provisional revox.png")
