#!/usr/bin/env python3
"""Generate the Android palette styles from the seven hand-picked seed palettes.

The app keeps its original seven palettes (vivid). Three derived styles are added
so every seed can be used as vivid, tinted, soft or monochrome. A pure-black
variant exists for every dark style, mirroring FlClash's toPureBlack: surfaces
collapse to black, containers keep only a small tone lift, accents are unchanged.

Run from anywhere:
    python android/tools/gen_theme_styles.py
"""

from __future__ import annotations

import colorsys
import math
import re
from pathlib import Path

STYLES = Path(__file__).resolve().parents[1] / "app/src/main/res/values/styles.xml"
STYLE_RESOLVER = Path(__file__).resolve().parents[1] / "app/src/main/kotlin/com/tstc/zstangshi/ui/ThemeStyles.kt"

PRESETS = [
    ("sky_blue", "SkyBlue"),
    ("tang_red", "TangRed"),
    ("dusk_purple", "DuskPurple"),
    ("sakura", "Sakura"),
    ("sunset", "Sunset"),
    ("forest", "Forest"),
    ("apple", "Apple"),
]

ROLES = [
    "colorBrand",
    "colorBrandDeep",
    "colorBrandSoft",
    "colorBrandOnSoft",
    "colorBgPage",
    "colorBgSurface",
    "colorBgSunken",
    "colorTextPrimary",
    "colorTextSecondary",
    "colorTextTertiary",
    "colorBorderSubtle",
    "colorCourse0Soft",
    "colorCourse1Soft",
    "colorCourse2Soft",
    "colorCourse3Soft",
    "colorCourse4Soft",
    "colorCourse5Soft",
    "colorCourse6Soft",
    "colorCourse7Soft",
]

VIVID, TINTED, SOFT, MONO = range(4)


def hex_to_rgb(value: str) -> tuple[int, int, int]:
    value = value.lstrip("#")
    if len(value) == 8:
        value = value[2:]
    return int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16)


def rgb_hex(rgb: tuple[int, int, int]) -> str:
    return "#%02X%02X%02X" % tuple(max(0, min(255, round(v))) for v in rgb)


def rgb_to_hls(rgb: tuple[int, int, int]) -> tuple[float, float, float]:
    return colorsys.rgb_to_hls(*(v / 255.0 for v in rgb))


def hls_to_rgb(h: float, l: float, s: float) -> tuple[int, int, int]:
    rgb = colorsys.hls_to_rgb(h % 1.0, max(0.0, min(1.0, l)), max(0.0, min(1.0, s)))
    return tuple(round(v * 255) for v in rgb)  # type: ignore[return-value]


def with_hue_sat(rgb, hue=None, sat=None, light=None):
    h, l, s = rgb_to_hls(rgb)
    return hls_to_rgb(h if hue is None else hue, l if light is None else light,
                      s if sat is None else sat)


def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def desaturate(rgb, factor):
    h, l, s = rgb_to_hls(rgb)
    return hls_to_rgb(h, l, s * factor)


def shift_light(rgb, delta):
    h, l, s = rgb_to_hls(rgb)
    return hls_to_rgb(h, l + delta, s)


def lab_l(rgb):
    def linear(v):
        x = v / 255.0
        return x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4

    y = 0.2126 * linear(rgb[0]) + 0.7152 * linear(rgb[1]) + 0.0722 * linear(rgb[2])
    f = y ** (1 / 3) if y > 0.008856 else 7.787 * y + 16 / 116
    return 116 * f - 16


def gray_with_l(l_value):
    if l_value > 8:
        y = ((l_value + 16) / 116) ** 3
    else:
        y = l_value / 903.3
    s = 12.92 * y if y <= 0.0031308 else 1.055 * (y ** (1 / 2.4)) - 0.055
    v = round(s * 255)
    return v, v, v


def gray(rgb):
    return gray_with_l(lab_l(rgb))


def make_tinted(base, dark):
    brand = base["colorBrand"]
    hue = rgb_to_hls(brand)[0]
    out = dict(base)
    if dark:
        out["colorBgPage"] = with_hue_sat(base["colorBgPage"], hue, 0.18)
        out["colorBgSurface"] = with_hue_sat(base["colorBgSurface"], hue, 0.18)
        out["colorBgSunken"] = with_hue_sat(base["colorBgSunken"], hue, 0.18)
        out["colorBorderSubtle"] = with_hue_sat(base["colorBorderSubtle"], hue, 0.20)
        out["colorTextSecondary"] = with_hue_sat(base["colorTextSecondary"], hue, 0.12)
        out["colorTextTertiary"] = with_hue_sat(base["colorTextTertiary"], hue, 0.14)
    else:
        out["colorBgPage"] = with_hue_sat(base["colorBgPage"], hue, 0.10)
        out["colorBgSurface"] = with_hue_sat(base["colorBgSurface"], hue, 0.05, 0.986)
        out["colorBgSunken"] = with_hue_sat(base["colorBgSunken"], hue, 0.12)
        out["colorBorderSubtle"] = with_hue_sat(base["colorBorderSubtle"], hue, 0.14)
        out["colorTextSecondary"] = with_hue_sat(base["colorTextSecondary"], hue, 0.10)
        out["colorTextTertiary"] = with_hue_sat(base["colorTextTertiary"], hue, 0.12)
    return out


def make_soft(base, dark):
    out = dict(base)
    brand = desaturate(base["colorBrand"], 0.58)
    out["colorBrand"] = brand
    out["colorBrandDeep"] = shift_light(desaturate(base["colorBrandDeep"], 0.58), -0.03)
    out["colorBrandSoft"] = desaturate(base["colorBrandSoft"], 0.78)
    out["colorBrandOnSoft"] = brand if not dark else shift_light(brand, 0.09)
    for role in ("colorBgPage", "colorBgSurface", "colorBgSunken", "colorBorderSubtle"):
        out[role] = with_hue_sat(base[role], None, 0.035)
    if not dark:
        out["colorBgPage"] = with_hue_sat(base["colorBgPage"], None, 0.05, 0.93)
    for role in ("colorTextPrimary", "colorTextSecondary", "colorTextTertiary"):
        out[role] = with_hue_sat(base[role], None, 0.035)
    for i in range(8):
        role = f"colorCourse{i}Soft"
        out[role] = desaturate(base[role], 0.72)
    return out


# Monochrome roles use fixed L* values, not the seed luminance: every seed should
# give the same quiet grey scale and every role must stay distinguishable.
MONO_LIGHT = {
    "colorBrand": 35, "colorBrandDeep": 25, "colorBrandSoft": 91, "colorBrandOnSoft": 35,
    "colorBgPage": 94, "colorBgSurface": 100, "colorBgSunken": 88, "colorBorderSubtle": 77,
    "colorTextPrimary": 6, "colorTextSecondary": 42, "colorTextTertiary": 58,
    "colorCourse0Soft": 84, "colorCourse1Soft": 86, "colorCourse2Soft": 83,
    "colorCourse3Soft": 87, "colorCourse4Soft": 85, "colorCourse5Soft": 81,
    "colorCourse6Soft": 89, "colorCourse7Soft": 82,
}
MONO_DARK = {
    "colorBrand": 80, "colorBrandDeep": 68, "colorBrandSoft": 18, "colorBrandOnSoft": 90,
    "colorBgPage": 4, "colorBgSurface": 8, "colorBgSunken": 12, "colorBorderSubtle": 20,
    "colorTextPrimary": 95, "colorTextSecondary": 70, "colorTextTertiary": 55,
    "colorCourse0Soft": 24, "colorCourse1Soft": 26, "colorCourse2Soft": 23,
    "colorCourse3Soft": 27, "colorCourse4Soft": 25, "colorCourse5Soft": 28,
    "colorCourse6Soft": 22, "colorCourse7Soft": 29,
}


def make_mono(base, dark):
    levels = MONO_DARK if dark else MONO_LIGHT
    out = dict(base)
    for role in ROLES:
        out[role] = gray_with_l(levels[role])
    return out


def make_pure_black(base, tinted):
    out = dict(base)
    if tinted:
        hue = rgb_to_hls(base["colorBrand"])[0]
        out["colorBgSurface"] = with_hue_sat((7, 7, 7), hue, 0.16)
        out["colorBgSunken"] = with_hue_sat((20, 20, 20), hue, 0.18)
        out["colorBorderSubtle"] = with_hue_sat((38, 38, 38), hue, 0.18)
    else:
        out["colorBgSurface"] = (7, 7, 7)
        out["colorBgSunken"] = (20, 20, 20)
        out["colorBorderSubtle"] = (38, 38, 38)
    out["colorBgPage"] = (0, 0, 0)
    return out


def style_name(name, style, night, pure):
    suffix = {VIVID: "", TINTED: "Tinted", SOFT: "Soft", MONO: "Mono"}[style]
    out = f"Palette{name}{suffix}"
    if night:
        out += "Night"
    if pure:
        out += "Pure"
    return out


def parse_base_styles(text):
    bases = {}
    for name in [f"Palette{n}" for _, n in PRESETS] + [f"Palette{n}Night" for _, n in PRESETS]:
        match = re.search(r'<style name="%s">(.*?)</style>' % re.escape(name), text, re.S)
        if not match:
            raise SystemExit(f"missing base style: {name}")
        attrs = {}
        for key, value in re.findall(r'<item name="([^"]+)">([^<]+)</item>', match.group(1)):
            if key in ROLES:
                attrs[key] = hex_to_rgb(value)
        missing = [r for r in ROLES if r not in attrs]
        if missing:
            raise SystemExit(f"{name} is missing {missing}")
        bases[name] = attrs
    return bases


def render_style(name, attrs):
    lines = [f"    <style name=\"{name}\">"]
    brand = rgb_hex(attrs["colorBrand"])
    lines.append(f"        <item name=\"android:colorPrimary\">{brand}</item>")
    lines.append(f"        <item name=\"android:colorAccent\">{brand}</item>")
    for role in ROLES:
        lines.append(f"        <item name=\"{role}\">{rgb_hex(attrs[role])}</item>")
    lines.append("    </style>")
    return "\n".join(lines)


def write_style_resolver():
    lines = [
        "package com.tstc.zstangshi.ui",
        "",
        "import com.tstc.zstangshi.R",
        "import com.tstc.zstangshi.ui.ThemeColors.APPLE",
        "import com.tstc.zstangshi.ui.ThemeColors.DUSK_PURPLE",
        "import com.tstc.zstangshi.ui.ThemeColors.FOREST",
        "import com.tstc.zstangshi.ui.ThemeColors.SAKURA",
        "import com.tstc.zstangshi.ui.ThemeColors.SKY_BLUE",
        "import com.tstc.zstangshi.ui.ThemeColors.SUNSET",
        "import com.tstc.zstangshi.ui.ThemeColors.TANG_RED",
        "",
        "/** Generated by android/tools/gen_theme_styles.py. Do not edit by hand. */",
        "internal object ThemeStyles {",
        "    fun styleRes(preset: String, style: Int, night: Boolean, pure: Boolean): Int {",
        "        return when {",
        "            !night -> day(preset, style)",
        "            pure -> nightPure(preset, style)",
        "            else -> night(preset, style)",
        "        }",
        "    }",
        "",
        "    private fun day(preset: String, style: Int): Int = when (preset) {",
    ]
    for key, name in PRESETS:
        lines.append(f"        {key.upper()} -> when (style) {{")
        lines.append(f"            TINTED -> R.style.Palette{name}Tinted")
        lines.append(f"            SOFT -> R.style.Palette{name}Soft")
        lines.append(f"            MONO -> R.style.Palette{name}Mono")
        lines.append(f"            else -> R.style.Palette{name}")
        lines.append("        }")
    lines += [
        "        else -> R.style.PaletteSkyBlue",
        "    }",
        "",
        "    private fun night(preset: String, style: Int): Int = when (preset) {",
    ]
    for key, name in PRESETS:
        lines.append(f"        {key.upper()} -> when (style) {{")
        lines.append(f"            TINTED -> R.style.Palette{name}TintedNight")
        lines.append(f"            SOFT -> R.style.Palette{name}SoftNight")
        lines.append(f"            MONO -> R.style.Palette{name}MonoNight")
        lines.append(f"            else -> R.style.Palette{name}Night")
        lines.append("        }")
    lines += [
        "        else -> R.style.PaletteSkyBlueNight",
        "    }",
        "",
        "    private fun nightPure(preset: String, style: Int): Int = when (preset) {",
    ]
    for key, name in PRESETS:
        lines.append(f"        {key.upper()} -> when (style) {{")
        lines.append(f"            TINTED -> R.style.Palette{name}TintedNightPure")
        lines.append(f"            SOFT -> R.style.Palette{name}SoftNightPure")
        lines.append(f"            MONO -> R.style.Palette{name}MonoNightPure")
        lines.append(f"            else -> R.style.Palette{name}NightPure")
        lines.append("        }")
    lines += [
        "        else -> R.style.PaletteSkyBlueNightPure",
        "    }",
        "}",
        "",
        "private const val TINTED = 1",
        "private const val SOFT = 2",
        "private const val MONO = 3",
        "",
    ]
    STYLE_RESOLVER.write_text("\n".join(lines), encoding="utf-8")


def main():
    source = STYLES.read_text(encoding="utf-8")
    bases = parse_base_styles(source)
    begin_marker = "    <!-- PALETTE-SECTION:BEGIN -->"
    end_marker = "    <!-- PALETTE-SECTION:END -->"
    begin = source.find(begin_marker)
    end = source.find(end_marker)
    if begin != -1 and end > begin:
        head = source[:begin].rstrip() + "\n\n"
        tail = source[end + len(end_marker):]
        tail = tail[tail.find("</resources>"):] if "</resources>" in tail else "</resources>\n"
    else:
        first = source.find("<style name=\"Palette")
        if first == -1:
            raise SystemExit("missing palette section")
        head = source[:first].rstrip() + "\n\n"
        tail = "</resources>\n"

    blocks = [
        "    <!--\n"
        "      ===== 84 套调色板（7 个种子 × 4 种风格 × 明暗 / 纯黑）=====\n"
        "      由 android/tools/gen_theme_styles.py 生成，勿手改。\n"
        "      鲜明保留原配色；氛围给中性色染上主色；柔和降低主色饱和度；\n"
        "      单色使用固定灰阶；纯黑只作用于深色，把页面压到纯黑并保留容器层次。\n"
        "    -->",
    ]

    for key, name in PRESETS:
        light = bases[f"Palette{name}"]
        dark = bases[f"Palette{name}Night"]
        blocks.append(f"    <!-- {name} -->")
        for style in (VIVID, TINTED, SOFT, MONO):
            if style == VIVID:
                l_attrs, d_attrs = light, dark
            elif style == TINTED:
                l_attrs, d_attrs = make_tinted(light, False), make_tinted(dark, True)
            elif style == SOFT:
                l_attrs, d_attrs = make_soft(light, False), make_soft(dark, True)
            else:
                l_attrs, d_attrs = make_mono(light, False), make_mono(dark, True)
            blocks.append(render_style(style_name(name, style, False, False), l_attrs))
            blocks.append(render_style(style_name(name, style, True, False), d_attrs))
            pure = make_pure_black(d_attrs, style == TINTED)
            blocks.append(render_style(style_name(name, style, True, True), pure))

    STYLES.write_text(
        head + "    <!-- PALETTE-SECTION:BEGIN -->\n"
        + "\n".join(blocks)
        + "\n    <!-- PALETTE-SECTION:END -->\n"
        + tail,
        encoding="utf-8"
    )
    write_style_resolver()

    # Report cross-role collisions. Same-colour aliases inside brand roles are
    # intentional; anything else deserves a look before shipping.
    owners = {}
    for key, name in PRESETS:
        light = bases[f"Palette{name}"]
        dark = bases[f"Palette{name}Night"]
        for style in (VIVID, TINTED, SOFT, MONO):
            if style == VIVID:
                pairs = [(False, light), (True, dark)]
            elif style == TINTED:
                pairs = [(False, make_tinted(light, False)), (True, make_tinted(dark, True))]
            elif style == SOFT:
                pairs = [(False, make_soft(light, False)), (True, make_soft(dark, True))]
            else:
                pairs = [(False, make_mono(light, False)), (True, make_mono(dark, True))]
            pairs += [(True, make_pure_black(d, style == TINTED)) for _, d in pairs if _]
            for night, attrs in pairs:
                tag = f"{name}/{style}/{'dark' if night else 'light'}"
                for role in ROLES:
                    owners.setdefault(rgb_hex(attrs[role]), set()).add((tag, role))

    collisions = {c: v for c, v in owners.items()
                  if len({r for _, r in v}) > 1 and not {r for _, r in v} <= {"colorBrand", "colorBrandOnSoft"}}
    if collisions:
        print(f"cross-role colour collisions: {len(collisions)}")
        for color, where in sorted(collisions.items())[:20]:
            print(" ", color, sorted(where)[:6])
    else:
        print("no cross-role colour collisions")


if __name__ == "__main__":
    main()
