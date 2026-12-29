#!/usr/bin/env python3
"""ReVox MOD Icon Candidates — Round 3 (R2-A Cube + R2-D Structured 3D Voxel Wave Particles).

Responds directly to Round 2 feedback:
  Fusion of R2-A's bold 2:1 isometric dissolving cube with R2-D's structured,
  uniform, mint-to-cyan-to-ice 3D isometric wave voxel clusters.

Craft discipline (LOGO_PLAYBOOK.md BRAND):
- Pure 32x32 discrete pixel art scaled 16x NEAREST -> 512x512 sharp square (no baked rounding).
- Zero smooth vector curves, zero anti-aliasing, zero radial glows or ring badges.
- Generates 4 focused high-craft candidates (R3-A through R3-D) and presents ALL 4 without culling.
"""

from __future__ import annotations

from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

import render_revox_icons_r2 as r2

ROOT = Path(__file__).resolve().parent.parent
BRANDING = ROOT / "branding"
GRID = r2.GRID
SIZE = r2.SIZE


def draw_r2a_body(
    px,
    cx: int,
    cy: int,
    rx: int,
    h: int,
    *,
    bite_x_hi: int = 4,
    bite_x_lo: int = 2,
    bite_y_hi: int = 1,
    bite_y_lo: int = -2,
    mint_accent: bool = False,
) -> None:
    """Draw R2-A's iconic full-bodied 2:1 dissolving cyan cube (exact R2-A silhouette weight)."""
    def iso_bite_mask(x: int, y: int, face: str) -> bool:
        if x >= cx + bite_x_hi and y <= cy + bite_y_hi:
            return False
        if x >= cx + bite_x_lo and y <= cy + bite_y_lo:
            return False
        return True

    r2.draw_iso_cube(px, cx, cy, rx=rx, h=h, pal=r2.PAL_CYAN, y_specular=True, mask_fn=iso_bite_mask)

    # Recessed 3D inner step floor & luminous fracture crease matching R2-A
    for sx in range(cx + bite_x_lo, cx + bite_x_hi):
        sy = cy + bite_y_lo + 1
        if 0 <= sx < GRID and 0 <= sy < GRID:
            r2.put_px(px, sx, sy, r2.PAL_CYAN["top_hi"])
            if sy + 1 < GRID:
                r2.put_px(px, sx, sy + 1, r2.PAL_CYAN["left_hi"])
    for sx in range(cx + bite_x_hi, cx + 2 * rx):
        sy = cy + bite_y_hi + 1
        if 0 <= sx < GRID and 0 <= sy < GRID and px[sx, sy][3] > 0:
            r2.put_px(px, sx, sy, r2.PAL_CYAN["spec"] if sx <= cx + bite_x_hi + 1 else r2.PAL_CYAN["top_hi"])
    for sy in range(cy - 2 * rx + 2, cy + bite_y_lo + 1):
        wx = cx + bite_x_lo - 1
        if 0 <= wx < GRID and 0 <= sy < GRID and px[wx, sy][3] > 0:
            r2.put_px(px, wx, sy, r2.PAL_CYAN["spec"] if sy >= cy + bite_y_lo - 2 else r2.PAL_CYAN["top_hi"])
    for sy in range(cy + bite_y_lo + 1, cy + bite_y_hi + 1):
        wx = cx + bite_x_hi - 1
        if 0 <= wx < GRID and 0 <= sy < GRID and px[wx, sy][3] > 0:
            r2.put_px(px, wx, sy, r2.PAL_CYAN["spec"])

    # Sweeping wave highlight across left face
    wave_pal_hi = r2.PAL_MINT["top_hi"] if mint_accent else r2.PAL_ICE["top_hi"]
    wave_pal_lo = r2.PAL_MINT["left_hi"] if mint_accent else r2.PAL_CYAN["left_hi"]
    span_l = 2 * rx
    for i in range(1, span_l):
        wx = cx - span_l + i - 1
        wy = cy + 1 + (1 if (i % 4 in (2, 3)) else 0)
        if 0 <= wx < GRID and 0 <= wy < GRID and px[wx, wy][3] > 0:
            r2.put_px(px, wx, wy, wave_pal_hi)
            if wy + 1 < GRID and px[wx, wy + 1][3] > 0:
                r2.put_px(px, wx, wy + 1, wave_pal_lo)


# ===========================================================================
# R3-A: Exact R2-A Full Cube + R2-D 2:1 Diagonal 6x6 Wave Cluster (4 pcs)
# Restores exact R2-A full cube proportions (h=9, solid right flank) and pairs
# it with 4 uniform 6x6 R2-D cubes arranged on a true 2:1 diagonal wave!
# ===========================================================================
def build_r3_a() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    # Exact R2-A cube silhouette shifted 1px left (cx=12, cy=17 -> x=3..20, y=9..26)
    draw_r2a_body(px, cx=12, cy=17, rx=4, h=9, bite_x_hi=4, bite_x_lo=2, bite_y_hi=1, bite_y_lo=-2, mint_accent=False)

    # 4 uniform 6x6 R2-D cubes on a true 2:1 isometric diagonal wave (not stacked vertically!)
    # Check envelopes:
    #   (20, 7)  -> x=17..22, y=5..10   PAL_ICE   (clear of main top x<=13!)
    #   (26, 10) -> x=23..28, y=8..13   PAL_CYAN  (R2-D +5/+6, +3 step)
    #   (21, 14) -> x=18..23, y=12..17  PAL_MINT  (shifted +1x vs top-left, nested neatly in the carved bay!)
    #   (26, 18) -> x=23..28, y=16..21  PAL_MINT  (trailing lower-right wave crest; main bottom ends x=20, y=19..24)
    # Let's make an unmistakable 2:1 slanted R2-D diamond rhythm:
    #   top-back:   (21, 6)  [x=18..23, y=4..9]   PAL_ICE
    #   right-mid:  (26, 10) [x=23..28, y=8..13]  PAL_CYAN
    #   inner-mid:  (19, 13) [x=16..21, y=11..16] PAL_MINT  (2px clear of cut wall x=15, 2px clear above floor y=18!)
    #   front-low:  (25, 17) [x=22..27, y=15..20] PAL_MINT  (2px clear of main right edge x=20!)
    for px_c, py_c, pal in [
        (21, 6,  r2.PAL_ICE),
        (26, 10, r2.PAL_CYAN),
        (19, 13, r2.PAL_MINT),
        (25, 17, r2.PAL_CYAN),
    ]:
        r2.draw_crisp_cube_6px(px, px_c, py_c, pal)

    img = r2.apply_selout_and_shadow(
        fg,
        bg_top=(21, 33, 72),
        bg_bot=(13, 21, 48),
        out_hi=(32, 54, 104),
        out_lo=(8, 14, 34),
        shadow_rgb=(9, 14, 34),
    )
    return img, r2.measure_fg_stats(fg)


# ===========================================================================
# R3-B: Exact R2-A Full Cube + R2-D Structured 4x4 Micro-Voxel Wave (6 pcs)
# Full-bodied R2-A cube + 6 uniform 4x4 crisp 3D cubes in a true R2-D 2:1 wave
# with balanced L=3 / R=3 margins!
# ===========================================================================
def build_r3_b() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    draw_r2a_body(px, cx=12, cy=17, rx=4, h=9, bite_x_hi=4, bite_x_lo=2, bite_y_hi=1, bite_y_lo=-2, mint_accent=False)

    # 6 uniform 4x4 3D cubes (occupy [cx-2..cx+1, cy-1..cy+2]) in exact 2:1 R2-D wave lattice
    # All kept inside x <= 28 (R=3 margin!) and cleanly clear of main cube (cut removes x>=14 y<=15, x>=16 y<=18)
    wave_4px = [
        (22, 6,  r2.PAL_ICE),   # x=20..23, y=5..8
        (27, 9,  r2.PAL_ICE),   # x=25..28, y=8..11
        (18, 10, r2.PAL_CYAN),  # x=16..19, y=9..12
        (23, 13, r2.PAL_CYAN),  # x=21..24, y=12..15
        (27, 17, r2.PAL_MINT),  # x=25..28, y=16..19
        (24, 22, r2.PAL_MINT),  # x=22..25, y=21..24 (2px clear of main right edge x=20!)
    ]
    for wx, wy, pal in wave_4px:
        r2.draw_crisp_cube_4px(px, wx, wy, pal)

    img = r2.apply_selout_and_shadow(
        fg,
        bg_top=(21, 33, 72),
        bg_bot=(13, 21, 48),
        out_hi=(32, 54, 104),
        out_lo=(8, 14, 34),
        shadow_rgb=(9, 14, 34),
    )
    return img, r2.measure_fg_stats(fg)


# ===========================================================================
# R3-C: 50:50 Cube-to-R2-D-Wave Flow (Hero Fusion — Exact R2-D 6-Piece Wave)
# Compact solid R2-A cube seamlessly spawning a true 6-piece R2-D 6x6 isometric
# wave sheet across the upper-right sky with balanced 3px margins all around!
# ===========================================================================
def build_r3_c() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    # Solid compact R2-A cube (rx=3, h=8) with robust lower-right flank
    draw_r2a_body(px, cx=10, cy=19, rx=3, h=8, bite_x_hi=3, bite_x_lo=1, bite_y_hi=1, bite_y_lo=-2, mint_accent=True)

    # Exact 6-piece R2-D isometric wave lattice (stride (+5, +3) and (-5, +3))
    ox, oy = 21, 9
    cells = [
        (0, 0, 2, r2.PAL_ICE),
        (1, 0, 1, r2.PAL_CYAN),
        (0, 1, 2, r2.PAL_ICE),
        (1, 1, 1, r2.PAL_MINT),
        (2, 1, 0, r2.PAL_CYAN),
        (2, 2, 0, r2.PAL_MINT),
    ]
    cells.sort(key=lambda t: (t[0] + t[1], t[0]))
    for gx, gz, lift, pal in cells:
        sx = ox + (gx - gz) * 5
        sy = oy + (gx + gz) * 3 - lift
        r2.draw_crisp_cube_6px(px, sx, sy, pal)

    img = r2.apply_selout_and_shadow(
        fg,
        bg_top=(21, 33, 72),
        bg_bot=(13, 21, 48),
        out_hi=(32, 54, 104),
        out_lo=(8, 14, 34),
        shadow_rgb=(9, 14, 34),
    )
    return img, r2.measure_fg_stats(fg)


# ===========================================================================
# R3-D: Deep Slate-Teal Ground + Mint-Harmonized Full R2-A Cube + 5-Piece D Wave
# Pairs full R2-A cube silhouette (mint-ice wave) with R2-D's deep slate-teal
# ground and 5 diagonally stepped R2-D 6x6 cubes (ice -> cyan -> mint -> teal).
# ===========================================================================
def build_r3_d() -> tuple[Image.Image, str]:
    fg = Image.new("RGBA", (GRID, GRID), (0, 0, 0, 0))
    px = fg.load()

    draw_r2a_body(px, cx=12, cy=17, rx=4, h=9, bite_x_hi=4, bite_x_lo=2, bite_y_hi=1, bite_y_lo=-2, mint_accent=True)

    # 5 crisp 6x6 R2-D cubes in true 2:1 diagonal wave steps (zero vertical stacking!)
    pts = [
        (21, 6,  r2.PAL_ICE),        # x=18..23, y=4..9
        (26, 9,  r2.PAL_CYAN),       # x=23..28, y=7..12
        (19, 13, r2.PAL_MINT),       # x=16..21, y=11..16
        (25, 16, r2.PAL_MINT),       # x=22..27, y=14..19
        (24, 23, r2.PAL_DEEP_TEAL),  # x=21..26, y=21..26 (trailing dark teal echo of R2-D)
    ]
    for sx, sy, pal in pts:
        r2.draw_crisp_cube_6px(px, sx, sy, pal)

    img = r2.apply_selout_and_shadow(
        fg,
        bg_top=(17, 32, 46),
        bg_bot=(11, 21, 32),
        out_hi=(32, 56, 74),
        out_lo=(7, 14, 22),
        shadow_rgb=(8, 14, 22),
    )
    return img, r2.measure_fg_stats(fg)


def make_contact_sheet_r3(candidates: list[tuple[str, str, str, str, Image.Image]], out_path: Path) -> None:
    cols, rows = 2, 2
    card_w, card_h = 520, 440
    pad = 24
    header_h = 84
    sheet_w = pad + cols * (card_w + pad)
    sheet_h = header_h + pad + rows * (card_h + pad)

    sheet = Image.new("RGBA", (sheet_w, sheet_h), (24, 26, 33, 255))
    draw = ImageDraw.Draw(sheet)

    try:
        font_title = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 28)
        font_sub = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 16)
        font_label = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 19)
        font_small = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 13)
    except Exception:
        font_title = font_sub = font_label = font_small = ImageFont.load_default()

    draw.text((pad, 16), "ReVox MOD Icon Candidates — Round 3 (R2-A Cube + R2-D Wave Voxels)", fill=(240, 245, 252, 255), font=font_title)
    draw.text((pad, 52), "32x32 Pure Pixel Art (16x NEAREST -> 512px) | Uniform Crisp 3D Wave Particles | 96px & 48px Insets", fill=(160, 174, 198, 255), font=font_sub)

    for idx, (code, slug, title, subtitle, img) in enumerate(candidates):
        c = idx % cols
        r = idx // cols
        x0 = pad + c * (card_w + pad)
        y0 = header_h + pad + r * (card_h + pad)

        draw.rectangle((x0, y0, x0 + card_w, y0 + card_h), fill=(32, 36, 46, 255), outline=(58, 66, 84, 255), width=1)

        preview = img.resize((320, 320), Image.Resampling.NEAREST)
        sheet.alpha_composite(preview, (x0 + 18, y0 + 18))

        ins96 = img.resize((96, 96), Image.Resampling.LANCZOS)
        sheet.alpha_composite(ins96, (x0 + 356, y0 + 18))
        draw.text((x0 + 356, y0 + 120), "96px", fill=(168, 178, 196, 255), font=font_small)

        ins48 = img.resize((48, 48), Image.Resampling.LANCZOS)
        draw.rectangle((x0 + 356, y0 + 150, x0 + 356 + 58, y0 + 150 + 58), fill=(18, 20, 26, 255), outline=(72, 80, 96, 255))
        sheet.alpha_composite(ins48, (x0 + 361, y0 + 155))

        draw.rectangle((x0 + 422, y0 + 150, x0 + 422 + 58, y0 + 150 + 58), fill=(242, 244, 248, 255), outline=(180, 186, 198, 255))
        sheet.alpha_composite(ins48, (x0 + 427, y0 + 155))
        draw.text((x0 + 356, y0 + 214), "48px (dark / light)", fill=(168, 178, 196, 255), font=font_small)

        draw.text((x0 + 18, y0 + 352), f"{code}: {title}", fill=(242, 246, 252, 255), font=font_label)
        draw.text((x0 + 18, y0 + 380), subtitle, fill=(148, 186, 214, 255), font=font_small)
        draw.text((x0 + 18, y0 + 402), f"file: revox_r3_{slug}_512.png (32x32 -> 512x512)", fill=(120, 132, 152, 255), font=font_small)

    sheet.save(out_path)


def main() -> None:
    BRANDING.mkdir(parents=True, exist_ok=True)
    builders = [
        ("R3-A", "a", "Full R2-A Cube + 4-Piece D-Wave", "Exact R2-A Cube + 4 Slanted 6x6 R2-D Mint/Cyan/Ice Cubes", build_r3_a),
        ("R3-B", "b", "Full R2-A Cube + 6-Piece 4x4 Wave", "Exact R2-A Cube + 6 Uniform 4x4 Micro-Voxels in 2:1 Wave", build_r3_b),
        ("R3-C", "c", "50:50 Cube-to-D-Wave Flow", "Compact Cube Spawning a 6-Piece True R2-D Isometric Wave", build_r3_c),
        ("R3-D", "d", "Teal-Harmonized A+D Fusion", "Deep Slate-Teal Ground + Mint-Wave Cube + 5-Piece D-Wave", build_r3_d),
    ]
    specs = []
    for code, slug, title, subtitle, fn in builders:
        img, stats = fn()
        out = BRANDING / f"revox_r3_{slug}_512.png"
        img.save(out)
        print(f"{code} -> {out.name} | {stats}")
        specs.append((code, slug, title, subtitle, img))

    sheet_path = BRANDING / "revox_contact_sheet_r3.png"
    make_contact_sheet_r3(specs, sheet_path)
    print(f"Wrote {sheet_path}")


if __name__ == "__main__":
    main()
