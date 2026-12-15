"""Rebuild KHPlay's four lakeside scenes with Python and Pillow."""

import json
from math import cos, pi, sin, tau
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

MAIN = Path(__file__).resolve().parents[1] / "app/src/main"
DRAWABLE = MAIN / "res/drawable-nodpi"
W, H = 288, 176
DAWN, DAY, DUSK, NIGHT = range(4)
NAMES = ("dawn", "day", "dusk", "night")


def colors(values):
    return ["#" + value for value in values.split()]


# Palette columns run from first light to midnight.
def palette(morning, noon, evening, moon):
    return colors((morning, noon, evening, moon)[phase])


def mix(a, b, amount):
    return "#" + "".join(
        f"{round(int(a[i : i + 2], 16) * (1 - amount) + int(b[i : i + 2], 16) * amount):02x}"
        for i in (1, 3, 5)
    )


def box(x, y, w, h, color):
    pen.rectangle((x, y, x + w - 1, y + h - 1), color)


def oval(x, y, rx, ry, color):
    pen.ellipse((x - rx, y - ry, x + rx, y + ry), color)


def line(points, color):
    pen.line(points, color)


def poly(points, color):
    pen.polygon(points, color)


def fade(top, bottom, a, b):
    for y in range(top, bottom):
        box(0, y, W, 1, mix(a, b, (y - top) / (bottom - top)))


def stamp(x, y, pixels, inks):
    for j, row in enumerate(pixels.split()):
        for i, key in enumerate(row):
            if key != ".":
                box(x + i, y + j, 1, 1, inks[key])


def spark(x, y, r, color):
    box(x - r, y, r * 2 + 1, 1, color)
    box(x, y - r, 1, r * 2 + 1, color)


def sky():
    upper, middle, horizon, cloud, rim = palette(
        "805997 ee8b94 ffe8aa eb948c ffd298",
        "4385c8 65c5ef fff4ca 9edfff ffffe5",
        "542d78 e56973 ffcb71 b84c77 ff9562",
        "131638 353579 a084ba 53458d 8566a7",
    )
    fade(0, 60, upper, middle)
    fade(60, 104, middle, horizon)
    if dark:
        for i in range(132 if phase == NIGHT else 44):
            x, y = rng.randrange(W), rng.randrange(3, 68)
            if x < 111 and y < 40:
                continue
            spark(x, y, int(i % 11 == 0), rng.choice([rim, "#fde4c1", "#bbadfc"]))

    # Sky, clouds and terrain are separate so a storm can hide the sun
    # without obscuring the mountain silhouettes.
    image.save(DRAWABLE / f"{NAMES[phase]}_sky.png")
    image.paste(0, (0, 0, W, H))
    for x, y, w in [(8, 55, 38), (91, 65, 41), (165, 52, 21), (261, 44, 37), (227, 77, 29), (30, 77, 38)]:
        # Sunlit caps and broken edges on the undersides of cloud banks.
        for i in range(11):
            a = rng.randint(-w, w)
            r = rng.randint(3, 8) + (w - abs(a)) // 5
            oval(x + a, y - r // 2, r, r // 2, rim)
            oval(x + a - 1, y - r // 2 + 2, r, r // 2, cloud)
        box(x - w - 6, y, w * 2 + 11, 3, cloud)
        for i in range(7):
            box(x + rng.randint(-w - 12, w), y + rng.randint(3, 8), rng.randint(4, 26), 1, rim)
    image.save(DRAWABLE / f"{NAMES[phase]}_clouds.png")
    image.paste(0, (0, 0, W, H))


def pine(x, y, h, shade, edge):
    if h < 13:
        poly([(x, y - h), (x - 2, y), (x + 2, y)], shade)
        return
    box(x - 1, y - h + 3, 3, h - 2, shade)
    for i in range(6):
        top = y - h + i * h // 8
        r = max(2, (i + 3) * h // 42)
        for side, color in [(1, shade), (-1, edge)]:
            poly([(x, top), (x + side * r, top + h // 4), (x, top + h // 5)], color)
            for j in range(1, r + 1):
                box(x + side * j, top + h // 5 + j * h // (15 * r), 1, rng.randint(1, max(2, h // 16)), color)
            if h > 42:
                line([(x, top + 3), (x + side * (r - 1), top + h // 4)], edge)
                line([(x, top + 4), (x + side * (r - 1), top + h // 4 + 1)], edge)
            if winter and h > 25:
                tip = (x + side * (r - 1), top + h // 4)
                line([(x, top), tip], frost if side < 0 else blue)
                if season == "snow":
                    poly([(x, top), tip, (x, top + h // 9)], frost if side < 0 else blue)


def mountains():
    far, lit, shadow, snow, ice, ridge, woods = palette(
        "e89b90 f69c84 b96f8a fff1be f6b5b0 925779 67466e",
        "99c9e6 71b1cf 577eaf fff9e7 b1dae9 448c9e 286978",
        "dd6c68 e97558 96456d ffcd88 f48d72 713962 4b315f",
        "7964aa 56548f 39376d bcb9ed 837acd 302d5d 20214a",
    )
    for x in range(W):
        y = round(84 + 7 * sin(x / 12) + 5 * sin(x / 6) + rng.random() * 2)
        box(x, y, 1, 118 - y, far)
    for x, y, w in [(44, 52, 67), (243, 63, 59), (161, 72, 48), (125, 56, 60), (92, 74, 43)]:
        peaks = [
            (x - w, 110),
            (x - w // 2, y + 20),
            (x - 16, y + 14),
            (x - 6, y + 4),
            (x - 4, y + 5),
            (x, y),
            (x + 10, y + 11),
            (x + 15, y + 12),
            (x + w, 110),
        ]
        poly(peaks, lit)
        poly(
            [
                (x, y),
                (x + 10, y + 11),
                (x + 15, y + 12),
                (x + w, 110),
                (x - 6, 110),
                (x + 4, y + 26),
                (x - 2, y + 21),
                (x + 2, y + 12),
                (x - 2, y + 12),
            ],
            shadow,
        )
        poly(
            [
                (x - 22, y + 19),
                *peaks[2:6],
                (x + 2, y + 8),
                (x - 4, y + 14),
                (x - 3, y + 9),
                (x - 16, y + 24),
                (x - 12, y + 15),
            ],
            snow,
        )
        poly(
            [
                peaks[5],
                *peaks[6:8],
                (x + 23, y + 19),
                (x + 10, y + 14),
                (x + 12, y + 18),
                (x + 2, y + 8),
                (x + 4, y + 15),
                (x - 1, y + 8),
            ],
            ice,
        )
        for i in range(9):
            a = rng.randint(-15, 12)
            b = rng.randint(17, 26) + abs(a) // 2
            line([(x + a, y + b), (x + a - 6, y + b + 6)], rng.choice([shadow, lit]))
    for x in range(W):
        y = round(96 + 6 * sin(x / 24) - 3 * cos(x / 11) + rng.random() * 2)
        box(x, y, 1, 118 - y, ridge)
        y = round(106 + 4 * sin(x / 14))
        box(x, y, 1, 118 - y, woods)
        if x % 2 == 0:
            pine(x, y + 1, rng.randint(4, 11), woods, woods)
    # A distant village across the lake.
    for x in (132, 141, 148, 159, 168, 230, 241):
        y = rng.randint(106, 110)
        box(x, y, 8, 7, ridge)
        poly([(x - 1, y), (x + 3, y - 4), (x + 8, y)], woods)
        for i in (1, 5):
            box(x + i, y + 2, 1, 2, window)
    for x in range(162, 266, 13):
        box(x, 108, 3, 11, tree)
        box(x - 1, 109, 5, 3, tree)
        box(x - 2, 108, 7, 2, tree)
        box(x, 110, 1, 8, woods)
    box(162, 107, 105, 2, tree)
    box(162, 106, 105, 1, ridge)


def lake():
    top, bottom, pale = palette(
        "f8ae99 774575 ffe1aa", "81e0e0 216187 e5ffff", "ff9963 62326c ffde86", "796cb2 25255a ffe7be"
    )
    if winter:
        top, bottom = mix(top, blue, .65), mix(bottom, deep, .45)
    fade(118, 166, top, bottom)
    for y in range(118, 161):
        for i in range(9):
            x = rng.randint(95, 270)
            box(x, y, rng.randint(2, 13), 1, mix(top, bottom, rng.random()))
        r = (y - 118) // 2 + 3
        box(202 + rng.randint(-r, r) - 6, y, rng.randint(3, 14), 1, mix(top, pale, rng.random()))
    for x in (112, 124, 145, 151, 154, 163, 176, 189, 228, 241, 249):
        for j in range(7):
            box(x + rng.randint(-2, 1), 118 + j, rng.randint(2, 6), 1, mix(top, tree, 0.6 - j * 0.06))
    for side in (-1, 1):
        for i in range(46):
            a = rng.randint(0, 68 if side < 0 else 47)
            x = 68 + a if side < 0 else 288 - a
            h = rng.randint(6, 19) + (61 - a) // 3
            pine(x, 120, h, tree, tree)
        poly(
            [(0, 108), (107, 110), (147, 121), (0, 128)]
            if side < 0
            else [(288, 108), (257, 112), (230, 121), (288, 127)],
            tree,
        )
    for x, h in [(40, 72), (50, 56), (59, 40), (114, 38), (124, 29), (258, 44), (278, 72), (268, 55)]:
        pine(x, 124, h, deep, tree)


def cabin():
    # Shingles, beams, brick chimney and a little vinyl sign under the gable.
    roof, tile, shine, wood, boards, trim = palette(
        "87344f e26353 ffab74 a34951 d57559 ffb578",
        "743251 cd4240 ff8153 98474a d9724c ffbb66",
        "702742 c8433c ff773f 923248 c35943 ff9a4a",
        "411f48 883155 d85556 642e54 904053 cd6855",
    )
    box(51, 99, 63, 34, ink)
    box(54, 101, 57, 28, wood)
    for y in range(105, 129, 4):
        box(54, y, 57, 3, boards)
    for x in (53, 78, 109):
        box(x, 101, 3, 30, roof)
    box(95, 77, 10, 19, ink)
    box(96, 77, 7, 18, wood)
    for j in range(4):
        box(97 + j % 2 * 2, 77 + j * 3, 4, 2, boards)
    box(93, 74, 14, 4, ink)
    box(94, 74, 12, 2, shine)
    poly([(43, 104), (64, 78), (105, 78), (122, 104)], ink)
    poly([(64, 80), (104, 80), (118, 101), (82, 101)], roof)
    for j in range(7):
        x = 66 + j * 2
        y = 80 + j * 3
        box(x, y, 38, 2, tile)
        for a in range(5):
            box(x + a * 7 + (j % 2) * 2, y, 4, 1, shine)
            box(x + a * 7 + (j % 2) * 2, y + 1, 1, 1, roof)
    box(63, 78, 43, 2, shine)
    poly([(43, 105), (64, 77), (86, 105)], ink)
    poly([(50, 105), (64, 85), (79, 105)], wood)
    for j in range(3):
        line([(44, 103 + j), (64, 78 + j), (84, 103 + j)], (shine, tile, roof)[j])
    if winter:
        for i in range(3 if season == "snow" else 1):
            line([(44, 102+i), (64, 77+i), (105, 77+i), (120, 101+i)], frost)
            line([(64, 77+i), (84, 102+i), (119, 102+i)], blue)
        if season == "snow":
            poly([(65, 78), (104, 78), (117, 98), (83, 98)], frost)
            for x in range(84, 118, 3):
                box(x, 98, 3, 1 + x % 4, blue)
        for x in (86, 93, 95, 107, 114):
            box(x, 103, 1, 2+x%4, frost)
    for x in (56, 74):
        box(x, 101, 2, 6, roof)
    oval(64, 97, 6, 6, trim)
    oval(64, 97, 5, 5, ink)
    oval(64, 97, 2, 2, tile)
    box(64, 97, 1, 1, window)
    line([(60, 97), (63, 93)], cream)
    box(60, 110, 11, 20, ink)
    box(62, 112, 7, 16, roof)
    box(63, 113, 5, 7, window)
    box(65, 113, 1, 7, wood)
    box(68, 123, 1, 2, cream)
    for x in (82, 97):
        box(x, 107, 11, 14, roof)
        box(x + 1, 108, 9, 11, window)
        box(x + 1, 108, 9, 2, trim)
        box(x + 5, 108, 1, 11, wood)
        box(x + 1, 113, 9, 1, wood)
        box(x - 1, 120, 13, 2, ink)
        box(x, 122, 11, 2, roof)
        for j in range(8):
            box(x + rng.randrange(10), rng.randint(118, 120), 2, 2, rng.choice([grass, leaf, flower]))
    for j in range(3):
        box(58 - j * 2, 130 + j * 2, 15 + 4 * j, 2, roof)
        box(58 - j * 2, 130 + j * 2, 15 + 4 * j, 1, trim)
    # A porch lamp and a little stack of cut timber.
    box(72, 110, 5, 7, ink)
    box(73, 111, 3, 4, "#ffb44d")
    box(74, 112, 1, 3, cream)
    for x, y in [(104, 129), (110, 129), (116, 129), (107, 124), (113, 124)]:
        oval(x, y, 3, 3, ink)
        oval(x, y, 2, 2, boards)
        box(x, y, 1, 1, roof)


def shrub(x, y, r):
    oval(x, y, r, r, deep)
    for j in range(13):
        dx = rng.randint(-r, r)
        dy = rng.randint(-r // 2, r // 2)
        oval(x + dx, y + dy, 3, 3, grass if dy < 0 else tree)
        if dy < 0:
            box(x + dx - 1, y + dy - 3, 3, 1, leaf)


def shore():
    poly([(0, 119), (88, 120), (123, 130), (108, 138), (130, 145), (88, 159), (0, 162)], deep)
    poly([(0, 119), (88, 120), (120, 130), (104, 138), (125, 144), (83, 155), (0, 157)], grass)
    for i in range(82):
        box(rng.randint(6, 102), rng.randint(128, 152), rng.randint(1, 5), 1, rng.choice([tree, leaf]))
    poly(
        [(61, 132), (72, 132), (87, 139), (108, 140), (109, 145), (80, 143), (58, 138), (37, 152), (27, 150)],
        path,
    )
    cabin()
    for x, y in [(33, 127), (44, 129), (53, 131), (118, 129), (124, 131), (254, 128), (264, 127)]:
        shrub(x, y, 5)
    for x in range(29, 55, 10):
        box(x, 126, 3, 14, ink)
        box(x, 126, 3, 2, path)
    for y in (129, 134):
        box(27, y, 26, 2, tree)
    # Jetty and reflection.
    for x in (112, 137, 160):
        box(x, 137, 4, 16, ink)
        for j in range(3):
            box(x + rng.randint(-2, 1), 154 + j * 2, 4, 1, tree)
    box(104, 141, 62, 7, ink)
    for x in range(105, 166, 6):
        box(x, 140, 5, 5, path)
        box(x, 143, 5, 2, tree)
        box(x, 140, 5, 1, leaf)
    for x in (109, 159):
        box(x, 136, 5, 8, ink)
        box(x, 136, 5, 2, path)

    if dark:
        return
    # A plaid blanket folds over the edge of the jetty.
    checks = ("#304675", "#557baa", "#c2eeff") if winter else ("#963c50", "#e36a56", "#ffd099")
    for j in range(7):
        for i in range(24):
            shade = (i % 6 < 2) + (j in (1, 2, 5))
            box(130 + i, 139 + j, 1, 1, checks[shade])
    for x in range(131, 154, 3):
        box(x, 146, 1, 2, checks[2])
    stamp(158, 130, ".cccccc.. .cbbbbccc .ccccc..c .cccccccc .cssssc.. ..cccc...",
          {"c": cream, "b": ink, "s": "#e79360"})


def foreground():
    for x, h in [(4, 111), (21, 90), (32, 64), (279, 99), (288, 121)]:
        pine(x, 146, h, ink, deep)
    for x in range(0, 97, 9):
        shrub(x, 155 + round(sin(x / 20) * 5), rng.randint(5, 11))
    for x in range(240, 305, 10):
        shrub(x, 148 + round(sin(x / 17) * 6), rng.randint(8, 13))
    for x in range(W):
        y = round(162 + 5 * sin(x / 25) - max(0, 68 - x) * 0.24 - max(0, x - 214) * 0.29)
        box(x, y, 1, H - y, ink)
        if rng.random() < 0.64:
            line([(x, y), (x + rng.randint(-3, 3), y - rng.randint(1, 6))], ink)
    if winter:
        # Frost follows the bank, leaving the water open on clear days.
        for x in range(W):
            y = round(162 + 5 * sin(x / 25) - max(0, 68 - x) * .24 - max(0, x - 214) * .29)
            box(x, y, 1, 2 if season == "snow" else 1, blue)
            if x % 8 < 5:
                box(x, y, 1, 1, frost)
        for x, y in [(17, 148), (42, 154), (76, 158), (235, 155), (272, 145)]:
            for i in range(6):
                a, b = rng.randint(-9, 9), rng.randint(4, 15)
                line([(x, y), (x+a, y-b)], blue)
                oval(x+a, y-b, 2, 1, "#e65a53" if i % 2 else frost)
        return
    for x, y in [(184, 155), (193, 160), (223, 151), (229, 147)]:
        oval(x, y, 5, 1, tree)
        box(x - 3, y - 1, 5, 1, grass)
        if x % 2:
            box(x - 1, y - 3, 4, 2, flower)
            box(x, y - 4, 2, 2, cream)
    for x, y in [(256, 142), (264, 143), (19, 138)]:
        for i in range(-2, 3):
            h = rng.randint(8, 18)
            line([(x, y), (x + i * 3, y - h)], grass)
            box(x + i * 3 - 1, y - h - 5, 2, 6, path)
            box(x + i * 3 - 1, y - h - 5, 1, 2, leaf)
    for x, y in [
        (8, 151),
        (17, 156),
        (43, 157),
        (56, 163),
        (79, 162),
        (104, 160),
        (222, 162),
        (244, 157),
        (268, 151),
        (284, 150),
    ]:
        for i in range(12):
            a = rng.randint(-10, 10)
            b = rng.randint(3, 14)
            color = rng.choice([deep, grass, tree])
            poly([(x, y), (x + a, y - b), (x + a // 2 + 2, y - b // 2)], color)
            if i % 3 == 0:
                oval(x + a, y - b, 2, 1, flower)
                box(x + a, y - b - 1, 1, 3, flower)
                box(x + a, y - b, 1, 1, cream)
    for x, y in [(27, 157), (37, 160), (233, 162)]:
        stamp(
            x,
            y - 8,
            """
            ...rrr...
            ..rhrrr..
            .rrrrhrr.
            rrhrrrrrr
            .mmmmmmm.
            ...chh...
            ...chh...
            ..cchh...
        """,
            {"r": "#ef5453" if phase != NIGHT else "#54ced7", "h": cream, "m": tree, "c": path},
        )


def deciduous(x, y):
    # A flowering cherry in spring, copper leaves in autumn, bare twigs in winter.
    for side in (-1, 1):
        for i in range(3):
            a, b = x + side * (8 + 4*i), y - 52 + i*9
            line([(x, y-15), (x+side*5, b+11), (a, b), (a+side*2, b-8)], deep)
            line([(a, b), (a+side*7, b-5)], deep)
            if winter:
                line([(a, b-1), (a+side*7, b-6)], blue)
                continue
            for _ in range(16):
                u, v = a+rng.randint(-9,9), b+rng.randint(-8,8)
                oval(u, v, 5, 4, tree)
                oval(u, v-2, 5, 3, flower if v < b else grass)
                box(u-2, v-5, 4, 1, leaf)
    box(x-1, y-37, 3, 37, deep)


def background(hour, style):
    global phase, dark, rng, image, pen, ink, deep, tree, grass, leaf, flower, path, window, cream
    global season, winter, frost, blue
    season = style
    winter = season in ("winter", "snow")
    phase = hour
    dark = hour in (DUSK, NIGHT)
    ink, deep, tree, grass, leaf, flower, path, window, cream = palette(
        "382947 4a325e 704471 9e576d f39579 ffa5ba d5816c ffe098 fff8d8",
        "12363b 104648 146056 30915c 92d960 ffa698 c98756 9be1e6 fffdd8",
        "2a1c39 412040 59254e 893953 e7774d ff9861 b6564b ffde63 fff6b0",
        "12152d 1b2041 252855 363e78 5869a1 c885ff 784169 ffb54b fff5c2",
    )
    frost, blue = palette("fff2e1 bcb8d8", "f0fbff 9cc5de", "ffd6ba b283a5", "c4c9ff 656ba0")
    if winter:
        if phase == DAY:
            ink = "#183043"
        deep, tree, grass, leaf, flower = palette(
            "45385b 635782 978cac d5d0e7 cb6681", "233959 385978 7898b0 bdd9ed dd6561",
            "403055 634269 926482 c490a0 ef8361", "1a2243 2b3763 46578e 818fbe cc5471")
        if season == "snow":
            grass, leaf = blue, frost
        window = "#ffca62"
    elif season in ("spring", "autumn"):
        colors = ("487a69 ffaac5 ffe3df" if season == "spring" else "ac4937 e98136 ffd16b").split()
        grass, flower, leaf = [mix("#"+c, ink, (.18, 0, .28, .54)[phase]) for c in colors]
    image = Image.new("RGBA", (W, H))
    pen = ImageDraw.Draw(image)
    if season == "summer":
        rng = Random(21)
        sky()
    rng = Random(31)
    mountains()
    if season == "summer":
        image.save(DRAWABLE / f"{NAMES[phase]}_peaks.png")
    image.paste(0, (0, 0, W, H))
    lake()
    if season != "summer":
        deciduous(259, 126)
        deciduous(26, 117)
        rng = Random(45)
    shore()
    foreground()
    return image


# Each yield finishes one independently moving sprite. The exporter crops it
# and reuses the same atlas entry wherever it appears during the loop.
FRAMES = 192


WOOL = {"k": "#381f40", "r": "#d43146", "p": "#fa5960", "b": "#85223f",
        "c": "#fff3c9", "s": "#e9ab8a", "t": "#278891", "d": "#195374"}


def winter_coat(t):
    # The pompom bobs with the listener's head. Leave the gold earcups exposed.
    head = 120 - int(t % 48 < 11)
    stamp(134, head - 6, """
        ......kkk......
        .....kccck.....
        .....kccsk.....
        ....kkssskk....
        ...kppprrrbk...
        ..kpprrrrrrbk..
        ..kprcrrcrrbk..
        .kprcrccrcrrbk.
        .krrrrrrrrrbbk.
        kccccccccccccsk
        kcsscsscsscsssk
        .kkkkkkkkkkkkk.
    """, WOOL)
    stamp(134, 132, """
        ..krrrrrrrrbk..
        .kpppccrrccrbk.
        .krrrrrrrrrbbk.
        .kttdddddddddk.
        .ktttttttttddk.
        .kddttttttdddk.
        .ksccccccccssk.
        ..kkkkkkkkkkk..
    """, WOOL)
    for i in range(9):
        y = 133 - round((1.5 + sin(t*tau/24 - i*.45))*i/5)
        box(147+i, y, 1, 4, WOOL["k"])
        box(147+i, y+1, 1, 2, WOOL["c" if i in (3, 6, 8) else "r"])
    yield "coat"


def cat(t):
    if phase == NIGHT:
        for i in range(24):
            for j in range(7):
                shade = (i % 6 < 2) + (j in (1, 2, 5))
                box(130+i,139+j,1,1,("#503871", "#92609a", "#ffe4c1")[shade])
        stamp(158,130,".cccccc.. .cbbbbccc .ccccc..c .cccccccc .cssssc.. ..cccc...",
              {"c": cream, "b": ink, "s": "#e79360"})
        yield
    # The listener on the jetty wears the same gold headphones at every hour.
    x, y = 134, 120
    fur, patch, paw = "#f79347", "#c75d3e", "#ffe4af"
    flick = (0, 1, 2, 1, 0, 0, 0, 0)[t // 4 % 8]
    line([(146, 137), (151, 137), (154, 135 - flick), (155, 133 - flick)], ink)
    line([(146, 138), (152, 138), (155, 135 - flick), (156, 133 - flick)], fur)
    line([(146, 139), (152, 139), (156, 135 - flick), (157, 133 - flick)], patch)
    box(155, 132 - flick, 3, 3, paw)
    stamp(
        x,
        y + 10,
        """
        ....kkkkkkk....
        ...kfffffffk...
        ...kppppfffk...
        ..kffffffpppk..
        ..kppfffffffk..
        ..kffppfffppk..
        .kfffffffppppk.
        .kccffffpppppk.
        kccccffpppppppk
        .kkkkkkkkkkkkk.
    """,
        {"k": ink, "f": fur, "p": patch, "c": paw},
    )
    stamp(
        x - 1,
        y - int(t % 48 < 11),
        """
        .....kkkkkkk.....
        ...kkgggggggkk...
        ..kggkkkykkkggk..
        ..kkk.......kkk..
        ..kfk.......kfk..
        ..kcfk.....kfck..
        ..kccfkkkkkfcck..
        .kkfffppfppfffkk.
        kyykfffpffpffkyyk
        kggkfffffffffkggk
        kggkppfffffppkggk
        kggkfffffffffkggk
        .kkkccfffffcckkk.
        ....kkccccckk....
        ......kkkkk......
    """,
        {"k": ink, "f": fur, "p": patch, "c": paw, "g": "#ffb332", "y": cream},
    )
    yield
    # Steam curls above the mug on the right-hand post.
    for i in range(8):
        x = 161 + round(1.3 * sin(t * tau / 16 + i * .8))
        box(x, 128 - i, 1, 1, (255, 245, 213, 210 - i * 22))
    yield
    # Mini cassette deck with two speakers and dancing level meter.
    box(116, 131, 13, 9, ink)
    box(117, 132, 11, 6, "#d35c4f")
    for x in (119, 125):
        oval(x, 135, 2, 2, ink)
        box(x, 135, 1, 1, path)
    box(119, 129, 7, 3, ink)
    box(120, 130, 5, 1, cream)
    box(122, 134, 1, 1 + t % 3, cream)
    yield
    for i in (0, 1):
        a = (t + 12 * i) % 32
        if a < 18:
            stamp(
                118 + round(sin(a * 0.45) * 2) + i * 5,
                122 - a // 2,
                "..n.. ..nn. ..n.n ..n.. nnn.. nn...",
                {"n": cream if i == 0 else "#ffad6e"},
            )
            yield


def home(t):
    # A lit bay window with curtains and a wide cushion on the sill.
    box(78, 104, 35, 23, ink)
    box(80, 105, 31, 20, "#b34042")
    for j in range(17):
        box(82, 106+j, 27, 1, mix("#ffae4f", "#fff1ac", j/17))
    for x, side in ((80, 1), (110, -1)):
        for y in range(17):
            w = 3 + abs(y-10)//2
            line([(x,106+y),(x+w*side,106+y)], "#8c314a")
            box(x+(w-1)*side,106+y,1,1,"#e35e49")
        box(x if side == 1 else x-3, 116, 4, 2, cream)
    oval(95, 122, 12, 2, "#d94e54")
    box(77, 124, 37, 3, ink)
    box(78, 124, 35, 1, "#ffe199")
    yield

    fur = {"k":"#46203b", "o":"#ff9345", "s":"#c35436", "c":"#ffe9b9",
           "p":"#f37663", "y":"#ffcd42"}
    if phase == DUSK:
        stamp(86, 106, """
            ......kkkkkk......
            ....kkyyyyyykk....
            ...kyykkkkkkyyk...
            ..kkk........kkk..
            ..kok........kok..
            ..koook....koook..
            ..kokkkkkkkkkkok..
            ..koosoosoosoook..
            .kkooooooooooookk.
            kykookooooookookyk
            kykookoocccokookyk
            kykopoockkccopokyk
            .kkcooccccccoockk.
            ...kkcccccccckk...
            ....kkkkkkkkkk....
        """, fur)
        if t % 40 in (12, 13):
            for x in (91, 98):
                box(x, 115, 1, 1, fur["o"])
                box(x-1, 116, 3, 1, fur["k"])
        for x in (88, 97):
            stamp(x,120,".kkkk. kcccck .kkkk.",fur)
        yield
        a = t % 24
        if a < 16:
            stamp(105, 109-a//2, "..kk ..kk ..k. kkk. kk..",{"k":ink})
            yield
    else:
        # The back rises a pixel on each breath, independently of the face.
        oval(99, 118, 7, 4 + int(t%32 < 14), fur["k"])
        oval(99, 118, 6, 3 + int(t%32 < 14), fur["o"])
        stamp(84, 112, """
            .k.......k...
            .kok....kok..
            .kookkkkook..
            .koosoosook..
            kooooooooook.
            kokkkookkkok.
            kcooockcoock.
            .kcccccccck..
            ..kkkkkkkk...
        """,fur)
        stamp(90,119,"....kkkkkkkkk.. ..kkccosoososkk .kcccoooosooook ..kkkkkkkkkkkk.",fur)
        yield
        for i in (0, 1):
            a = (t + 16*i)%32
            if a < 24:
                stamp(97+a//4, 111-a//3, "kkkk ...k ..k. .k.. kkkk",{"k":ink})
                yield

    # A lantern and its broken reflection take the listener's place on the pier.
    glow = 64 + round(14*sin(t*tau/16))
    oval(140,132,11,10,(255,148,52,glow))
    stamp(135,123,"...kkkk... ..k....k.. ..k....k.. .kkkkkkkk. kkkkkkkkkk .kooooook. .koyyyyok. .koyccyok. .koyccyok. .koyccyok. .koyyyyok. .kooooook. .kkkkkkkk. kkkkkkkkkk",
          {"k":ink,"o":"#ff792f","y":"#ffbd42","c":cream})
    box(134,137,12,3,ink)
    yield
    for i in range(4):
        box(139+round(sin(t*pi/16+i)*3),149+i*3,6-i,1,"#ffc465")
    yield


def fishing(t):
    # A nibble tugs on the line twice per loop.
    bite = max(0, 4-abs(t%96-72))
    tip = 107 + round(sin(t*pi/16)) + bite
    line([(146,135), (158,118), (166,110), (177,tip)], ink)
    line([(146,134), (158,117), (166,109), (177,tip-1)], "#e19050")
    line([(146,135), (152,127)], ink)
    oval(150,129,2,2,ink)
    box(149,128,2,2,cream)
    box(146,131,4,3,"#ffab56")
    yield "fishing"
    x = 181 + round(2*sin(t*pi/24))
    y = 143 + round(sin(t*pi/8)) + bite
    line([(177,tip),(x,130),(x,y-2)], "#fff5d5ad")
    box(x-1,y-3,3,3,"#fa4a42")
    box(x-1,y,3,2,cream)
    r = (t//2)%8
    box(x-r-2,y+2,3,1,"#d9faff")
    box(x+r,y+2,3,1,"#d9faff")
    yield "fishing"


def ripples(t):
    for i in range(9):
        a = t / FRAMES * tau * 6 + i * 3
        x = (182, 209, 196, 219, 168, 151, 203, 231, 173)[i] + round(3 * sin(a))
        y = (127, 134, 141, 148, 136, 150, 155, 128, 158)[i]
        box(x, y, 5 + round(3 * cos(a)), 1, cream if i % 2 == 0 else leaf)
        if i % 3 == 0:
            box(x - 3, y + 1, 2, 1, cream)
        yield


def mill(t):
    # A windmill on the ridge, turning in the daytime breeze.
    poly([(147, 111), (150, 94), (154, 94), (157, 111)], tree)
    box(151, 102, 2, 3, window)
    for i in range(4):
        angle = (t + 10 if not dark else 8) * tau / 96 + pi * i / 2
        dx, dy = cos(angle), sin(angle)

        def blade(r, w):
            return 152 + round(dx * r - dy * w), 95 + round(dy * r + dx * w)

        line([blade(0, 0), blade(11, 0)], deep)
        poly([blade(4, 0), blade(10, 0), blade(10, 2), blade(4, 1)], leaf if dark else cream)
    oval(152, 95, 1, 1, ink)
    yield


def smoke(t):
    for j in range(4):
        a = (t + 8 * j) % 32
        r = 1 + a // 9
        x = 99 + round(a * 0.35 + 2 * sin(a / 4))
        y = 72 - a
        color = ("#fff1d2", "#fffbee", "#ffd2a7", "#c2afe7")[phase]
        alpha = (5 - a // 7) * 39
        oval(x, y, r, r, color + f"{alpha:02x}")
        oval(x + r, y + 1, r - 1, r - 1, color + f"{alpha:02x}")
        yield


def train(t):
    # The bridge is only visible between two wooded banks.
    a = (t + 38) % FRAMES
    if a > 140:
        return
    x = 251 - a
    for j in range(3):
        left = x + j * 17
        box(left, 100, 16, 5, ink)
        box(left + 1, 101, 14, 3, "#b54445" if phase != NIGHT else "#6860a6")
        box(left + 1, 100, 14, 1, path)
        for k in range(4):
            box(left + 2 + k * 3, 101, 2, 2, window)
        for k in (3, 12):
            box(left + k, 105, 2, 1, ink)
    box(x - 7, 101, 10, 4, ink)
    box(x - 5, 98, 2, 4, ink)
    box(x - 6, 98, 4, 1, ink)
    box(x - 7, 102, 2, 2, cream)
    for i in range(5):
        b = (t + i * 3) % 15
        oval(x - 4 + b, 96 - b // 2, 1 + b // 6, 1 + b // 8, "#ffefd3aa")
    # Clip at the tunnel mouths.
    pen.rectangle((0, 0, 161, H), fill=0)
    pen.rectangle((244, 0, W, H), fill=0)
    yield


def birds(t):
    for i in range(5):
        a = (t + 52 + 7 * i) % FRAMES
        x = round(-9 + a * 1.6)
        y = 45 + round(4 * sin(tau * a / FRAMES)) + abs(i - 2) * 5
        wing = [-3, -1, 0, 2, 1, 0][(t + i * 2) % 6]
        line(
            [
                (x - 4, y + wing),
                (x - 2, y + wing // 2),
                (x, y + 1),
                (x + 2, y + wing // 2),
                (x + 4, y + wing),
            ],
            deep,
        )
        box(x, y, 2, 1, deep)
        yield


def ducks(t):
    # Each duck follows the same oval route around the lake.
    for j in range(4):
        angle = tau * (t + 58 - j * 13) / FRAMES
        x = 199 + round(31 * cos(angle))
        y = 136 - round(10 * sin(angle)) + round(sin(t * pi / 8 + j))

        if j == 0:
            stamp(
                x,
                y - 8,
                """
                ..kkkk......
                .kggggk.....
                .kgkggk.....
                yyygggk.....
                ..kccck....k
                ...kbbkkkkck
                ..kcbbcccck.
                ...kccccck..
            """,
                {"k": ink, "g": "#248078", "c": cream, "b": "#9e4b46", "y": "#ffb540"},
            )
        else:
            stamp(
                x,
                y - 5,
                ".kkk... .kyyk.. ockyk.k .kyyyyk ..kkkk.",
                {"k": ink, "y": "#ffdc72", "o": "#fc853e", "c": ink},
            )
        box(x + 1, y, 9 if j == 0 else 6, 1, cream)
        box(x + 7, y + 1, 2, 1, cream)
        if sin(angle) < 0:
            group = (x, y - 8, x + (12 if j == 0 else 8), y + 2)
            image.paste(image.crop(group).transpose(Image.Transpose.FLIP_LEFT_RIGHT), group)
        yield


def morning(t):
    yield from fair_weather(birds(t))
    yield from fair_weather(ducks(t))
    for i in range(3):
        a = t * tau / FRAMES + i * 2
        x = round(134 + i * 36 + sin(a) * 14)
        y = 103 + 5 * i
        box(x, y, 29, 2, "#ffe7c549")
        box(x + 9, y - 2, 9, 2, "#ffe7c549")
        box(x - 4, y + 3, 14, 1, "#ffe7c562")
        yield


def balloon(t):
    x = 148 + round(11 * sin(tau * t / FRAMES))
    y = 29 + round(3 * cos(3 * tau * t / FRAMES))
    line([(x - 6, y + 7), (x - 2, y + 15), (x + 2, y + 15), (x + 6, y + 7)], deep)
    box(x - 3, y + 14, 7, 5, deep)
    box(x - 2, y + 15, 5, 3, "#d87543")
    for j in range(-10, 12):
        r = (3, 6, 8, 9, 10, 10, 11, 11, 11, 11, 11, 11, 10, 10, 9, 8, 7, 6, 5, 4, 3, 3)[j + 10]
        for width, color in (
            (r, deep),
            (r - 1, "#e64450"),
            (round(r * 0.64), cream),
            (round(r * 0.3), "#ff7251"),
        ):
            box(x - width, y + j, width * 2 + 1, 1, color)
    box(x - 2, y + 11, 5, 2, "#aa3a47")
    box(x - 7, y - 6, 2, 3, cream)
    box(x - 5, y - 7, 2, 1, cream)
    yield


def sailboat(t):
    x = 204 + round(18 * cos(tau * t / FRAMES))
    y = 139 + round(sin(pi * t / 12))
    box(x, y - 21, 1, 21, ink)
    poly([(x + 1, y - 20), (x + 7, y - 19), (x + 1, y - 17)], "#fa5347")
    poly([(x - 1, y - 18), (x - 11, y - 3), (x - 1, y - 3)], cream)
    poly([(x + 2, y - 14), (x + 2, y - 3), (x + 9, y - 3)], "#ff7648")
    box(x - 6, y - 8, 6, 2, "#ff7648")
    poly([(x - 13, y - 1), (x + 12, y - 1), (x + 8, y + 3), (x - 9, y + 3)], ink)
    box(x - 10, y, 20, 2, "#c14d3a")
    box(x - 13, y + 4, 26, 1, cream)
    box(x - 9, y + 6, 10, 1, "#ffffff97")
    yield


def fair_weather(actor):
    for _ in actor:
        yield "fair"


def afternoon(t):
    yield from fair_weather(balloon(t))
    # A rabbit occasionally peeks over the fence.
    lift = (0, 1, 2, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 2, 1)[t // 6 % 16]
    stamp(
        35,
        119 - lift,
        """
        .cc...cc.
        .cpc.cpc.
        .cpc.cpc.
        .cpc.cpc.
        .ccccccc.
        ccccccccc
        ckccccckc
        ccccpcccc
        .ccccccc.
        ..cc.cc..
    """,
        {"c": cream, "p": "#de8069", "k": ink},
    )
    yield
    for _ in sailboat(t):
        yield "boat"
    yield from fishing(t)
    for i in range(4):
        a = tau * t / FRAMES * 4 + i
        x = (39, 92, 245, 65)[i] + round(7 * sin(a))
        y = (114, 141, 131, 145)[i] + round(4 * cos(2 * a))
        r = (1, 2, 3, 2)[(t + i) % 4]
        for side in (-1, 1):
            box(x + side * r - 1, y - 2, 2, 3, cream if i % 2 else "#ffc733")
            box(x + side * (r - 1) - 1, y + 1, 2, 2, "#fd6b44")
        box(x, y, 1, 3, ink)
        yield "fair"


def lights(t):
    for j in range(2):
        x = 28 if j == 0 else 114
        y = 92 if j == 0 else 99
        w = 24 if j == 0 else 51
        if j == 1:
            box(x + w, y, 2, 35, ink)
        for i in range(w + 1):
            b = y + round(6 * sin(pi * i / w))
            box(x + i, b, 1, 1, ink)
            if i % 8 == 4:
                box(x + i, b, 1, 3, ink)
                oval(x + i, b + 4, 3, 3, "#ff9b3744")
                oval(x + i, b + 4, 1, 2, "#ff9944")
                box(x + i, b + 3, 1, 2, cream if (t // 4 + i // 8) % 4 else "#ffde68")
        yield


def evening(t):
    yield from lights(t)
    # A fox rests beside the porch.
    stamp(
        31,
        130,
        """
        ..k....k.............
        ..kr..rk.............
        ..krrrrk.......kk....
        .krrrrrrk.....kcck...
        .krkrrkrkkkk..kccck..
        kcccrrcccrrrkkkrrrk..
        .kcckkccrrrrrrkrrrk..
        ..kkcccrrrrrrrrrrk...
        ...kccrrrrrrrrrrk....
        ..kccckkkkkkkkkk.....
    """,
        {"k": ink, "r": "#ff702d", "c": cream},
    )
    if t % 32 == 14:
        box(34, 134, 4, 1, "#ff702d")
    yield
    for i in range(4):
        a = (t + 48 * i) % FRAMES
        x = (142, 170, 219, 119)[i] + round(sin(a / 18) * 4)
        y = 94 - round(a * 0.54)
        if a < 4:
            continue
        if a < 14:
            oval(x, y, 1 + a // 5, 1 + a // 4, "#ffad46")
            box(x - 1, y - 1, 2, 2, cream)
            yield "fair"
            continue
        oval(x, y, 6, 7, "#ffac4922")
        stamp(
            x - 3,
            y - 4,
            ".ooooo. orrrrro oryyyro oryyyro oryyyro orcccro .oyyyo. ..kkk..",
            {"o": "#ff7843", "r": "#ff9f3c", "y": "#ffe364", "c": cream, "k": ink},
        )
        yield "fair"
    yield from fair_weather(fish(t))


def fish(t):
    a = t % 96
    if a >= 25:
        return
    x = 173 + min(16, a) * 2
    y = 144 - round(13 * sin(pi * min(a, 16) / 16))
    if a < 16:
        stamp(
            x, y, "c...kkk.. cc.kccck. .cccbckck cc.kccck. c...kkk..", {"c": "#ff9964", "k": ink, "b": cream}
        )
    else:
        for i in (-1, 1):
            box(x - 2 + i * (a - 15), 144 - ((a - 16) * (24 - a)) // 3, 2, 2, cream)
        box(202, 145, a - 8, 1, cream)
    yield


def midnight(t):
    yield from lights(t)
    # An owl blinks on a branch over the bank.
    line([(280, 119), (249, 113)], ink)
    box(248, 112, 23, 2, ink)
    stamp(
        250,
        97,
        """
        k...........k
        kkk.......kkk
        kbbkkkkkkkbbk
        kbbbbbbbbbbbk
        kbcccccbbbbbk
        kccyycccyycck
        kccyycccyycck
        kbcccoyocccbk
        kbbbcccccbbbk
        kbbcccccccbbk
        kbbcccbcccbbk
        kbbcbcccbCbbk
        .kbbccccCbbk.
        ..kbbbbbbbk..
        ...kookook...
    """,
        {"k": ink, "b": "#a65c67", "o": "#ff8a43", "y": ink, "c": cream, "C": path},
    )
    if t % 48 in (14, 15, 20):
        for x in (251, 257):
            box(x, 102, 5, 2, cream)
            box(x, 103, 5, 1, ink)
    yield
    for i in range(3):
        a = tau * t / FRAMES * 2 + i * 2
        x = 157 + round(28 * sin(a))
        y = 66 + round(10 * cos(2 * a)) + i * 3
        h = (0, 2, 0, -3)[(t + i) % 4]
        for side in (-1, 1):
            poly(
                [
                    (x, y),
                    (x + side * 3, y + h - 2),
                    (x + side * 6, y + h),
                    (x + side * 4, y + h),
                    (x + side * 3, y + h + 2),
                    (x, y + 2),
                ],
                ink,
            )
        box(x - 1, y - 1, 3, 4, ink)
        yield "fair"
    for x, y in [(117, 21), (149, 31), (227, 18), (75, 51), (184, 11), (242, 62)]:
        spark(x, y, (0, 1, 2, 1, 0, 0, 0, 0)[(t // 3 + x) % 8], cream)
        yield "stars"
    a = (t - 12) % 96
    if a < 20:
        x = 197 - a * 4
        y = 6 + a * 2
        for j in range(min(a, 7, 20 - a)):
            line([(x + j * 4, y - j * 2), (x + j * 4 + 3, y - j * 2 - 1)], mix(cream, "#7374ba", j / 7))
        spark(x, y, 1, cream)
        yield "stars"
    # Little boat with a lantern.
    x = 211 + round(4 * sin(t * tau / FRAMES))
    y = 138 + round(sin(t * pi / 12))
    box(x, y - 12, 1, 13, ink)
    box(x - 6, y - 12, 7, 1, ink)
    box(x - 5, y - 11, 1, 4, ink)
    oval(x - 5, y - 5, 7, 7, "#ffb13435")
    box(x - 7, y - 8, 5, 6, "#ff9944")
    box(x - 6, y - 7, 3, 4, cream)
    poly([(x - 16, y), (x + 8, y), (x + 4, y + 4), (x - 12, y + 4)], ink)
    box(x - 14, y + 1, 20, 1, path)
    for j in range(3):
        box(x - 9 + round(sin(j + t * pi / 8) * 2), y + 6 + j * 2, 7 - j, 1, "#ffcd72")
    yield "fair"


def export(hour, name):
    global image, pen
    for style in ("spring", "autumn", "winter", "snow", "summer"):
        base = background(hour, style)
        suffix = "" if style == "summer" else "_" + style
        base.save(DRAWABLE / f"{name}{suffix}.png")
    directory = MAIN / "assets/lake"
    directory.mkdir(exist_ok=True)
    actors = [smoke, mill, train, ripples]
    if dark:
        actors.append(home)
    if hour != DUSK:
        actors.extend([cat, winter_coat])
    actors.append((morning, afternoon, evening, midnight)[hour])
    sprites = {}
    frames = []
    image = Image.new("RGBA", (W, H))
    pen = ImageDraw.Draw(image)
    for t in range(FRAMES):
        frame = []
        for actor in actors:
            for kind in actor(t):
                bounds = image.getbbox()
                if bounds:
                    sprite = image.crop(bounds)
                    group = kind or {home: "inside", cat: "jetty"}.get(actor, "always")
                    key = (group, sprite.size, sprite.tobytes())
                    index = len(sprites)
                    if key not in sprites:
                        sprites[key] = (index, sprite, group)
                    index = sprites[key][0]
                    frame.extend([index, *bounds[:2]])
                    image.paste(0, bounds)
        frames.append(frame)

    # Pack unique cels into rows of similar height. No padding is needed
    # because the Android renderer samples the atlas with nearest neighbour.
    rects = [None] * len(sprites)
    x = y = height = 0
    for index, sprite, group in sorted(sprites.values(), key=lambda p: -p[1].height):
        if x + sprite.width > 512:
            x, y = 0, height
        rects[index] = [x, y, *sprite.size, group]
        height = max(height, y + sprite.height)
        x += sprite.width
    atlas = Image.new("RGBA", (512, height))
    for index, sprite, _ in sprites.values():
        atlas.paste(sprite, rects[index][:2])
    atlas.save(directory / f"{name}.png")
    (directory / f"{name}.json").write_text(
        json.dumps({"sprites": rects, "frames": frames},
                   separators=(",", ":")) + "\n"
    )


def aurora():
    # Periodic edges keep the folds continuous as they drift across the sky.
    rand = Random(23)
    ribbons = Image.new("RGBA", (W, 128))
    for band, (top, fringe) in enumerate([((91, 87, 222), (201, 111, 255)), ((56, 90, 215), (76, 254, 185))]):
        for x in range(W):
            a = tau*x/W
            fold = sin(3*a + 1.1*sin(2*a) + band)
            edge = round(31 + 8*band + 8*fold + 5*sin(5*a+band) + 2*sin(9*a))
            rays = .78 + .13*cos(27*a) + .09*cos(57*a) + rand.uniform(-.1,.1)
            light = (.65 + .23*sin(2*a+band) + .12*cos(5*a)) * rays
            for y in range(1, edge+5):
                f = min(y/edge, 1)
                rgb = tuple(round(u+(v-u)*f**2) for u,v in zip(top,fringe))
                alpha = 210 * light * f**2.4 * (1 if y<=edge else .35**(y-edge))
                ribbons.putpixel((x,band*64+y), (*rgb, round(alpha)))
    # Two extra pixels let the last three-pixel column wrap seamlessly.
    tiled = Image.new("RGBA", (W+2, 128))
    tiled.paste(ribbons)
    tiled.paste(ribbons.crop((0,0,2,128)), (W,0))
    tiled.save(DRAWABLE / "aurora.png")


def atmosphere():
    """Seamless banks, drawn beyond both edges for horizontal scrolling."""
    global image, pen
    for layer, name in enumerate(("stratus", "mist"), start=1):
        image = Image.new("RGBA", (W, 90))
        pen = ImageDraw.Draw(image)
        rand = Random(87 + layer)
        if name == "mist":
            for j in range(55):
                x = rand.randrange(W)
                y = rand.randrange(8, 24)
                w = rand.randrange(8, 48)
                for dx in (-W, 0, W):
                    oval(x+dx, y, w, 1 + j % 4, (224, 238, 250, 28 + j*2))
            image = image.crop((0,0,W,30))
        else:
            for j, shade in enumerate(("#aebed0", "#8da2b9", "#6e839f", "#55677f")):
                for x in range(0, W, 8):
                    y = round(58 - j * 13 + 7*sin(x*tau/W*3+j) + 5*cos(x*tau/W*5))
                    r = rand.randint(9,24)
                    for dx in (-W,0,W):
                        oval(x+dx, y, r, r//2, shade)
                        box(x+dx-r, 0, 2*r, y, shade)
                        box(x+dx-r, y+r//2+2, r, 1, shade)
        image.save(DRAWABLE / f"{name}.png")
    image = Image.new("RGBA", (40, 35))
    pen = ImageDraw.Draw(image)
    box(10, 11, 2, 24, "#482b47")
    box(10, 14, 1, 19, "#f7b466")
    box(19, 0, 2, 5, "#4a2940")
    for x in range(40):
        y = 3 + round(((x-19.5)/6)**2)
        h = 14 + (1 if x%10 in (0,9) else 0)
        box(x, y-1, 1, h-y+2, "#482b47")
        box(x, y, 1, h-y, "#e65a45" if x//10%2 else "#ffb53b")
        box(x, y, 1, 1, "#ffebaa")
    image.save(DRAWABLE / "umbrella.png")
    for moon in (False, True):
        image = Image.new("RGBA", (70,70))
        pen = ImageDraw.Draw(image)
        for radius in range(34, 18, -1):
            oval(35,35,radius,radius,(255,239,183,(36-radius)*4))
        oval(35,35,19,19,"#fff4d0" if moon else "#fffbc5")
        if moon:
            for x,y,r in [(-10,3,3),(-6,9,2),(-12,-2,1),(9,-8,3),(4,-10,1),(11,4,2)]:
                oval(35+x,35+y,r,r,"#ffdaac")
        image.save(DRAWABLE / ("moon.png" if moon else "sun.png"))


def listener(playing):
    """The cat from the jetty, resting its paws on the player artwork."""
    global image, pen
    image = Image.new("RGBA", (48, 23))
    pen = ImageDraw.Draw(image)
    inks = {"k": "#38203c", "s": "#b9513c", "f": "#ff9649", "c": "#ffe5b4",
            "h": "#fff5d0", "p": "#fa8170", "y": "#ffbf35", "b": "#97504a"}
    stamp(11, 0, """
        .........kkkkkkkk.........
        .......kkyyyyyyyykk.......
        ......kyyhhhhhhhyyyk......
        .....kyykkkkkkkkkkyyk.....
        ....kyyk..........kyyk....
        ...kkfk............kfkk...
        ...kfffk..........kfffk...
        ...kfpcfkkkkkkkkkkfcpfk...
        ...kfppfffsffsffsfffpfk...
        ...kffffffsffsffsfffffk...
        ..kkffffffsffffsffffffkk..
        .kykffffffffffffffffffkyk.
        khykffffffffffffffffffkyyk
        khykffkffkffffffkffkffkyyk
        kyykfffkkffccccffkkfffkyyk
        kyykfppfffcckkccfffppfkyyk
        kbykfffffccccccccfffffkybk
        .kbkccfffccckkcccfffcckbk.
        ..kkkcccccccccccccccckkk..
        ....kkkcccccccccccckkk....
        ......kkkkkkkkkkkkkk......
    """, inks)
    for x in (14, 27):
        stamp(x, 18, "..kkkk.. .khhhhk. khccccck kcccccck .kkkkkk.", inks)
    if playing:
        stamp(1, 7, "...kkkk ...kyyk ...kykk ...kyk .kkkyk kyyyyk kyyykk .kkk..", inks)
        stamp(39, 2, "..kkkkkk ..kyyyyk ..kykkyk ..kyk.kk kkkyk... kyyyk... kyykk... .kk.....", inks)
    else:
        stamp(3, 10, "cccc ...c ..c. .c.. cccc", inks)
        stamp(39, 3, "hhhhhh ....hh ...hh. ..hh.. .hh... hh.... hhhhhh", inks)
    name = "listening" if playing else "napping"
    image.save(DRAWABLE / f"{name}.png")
    bundled = Image.new("RGBA", (48, 30))
    bundled.paste(image, (0, 7))
    image = bundled
    pen = ImageDraw.Draw(image)
    stamp(13, 0, """
        .........kkkk.........
        ........kcccck........
        ........kcccsk........
        ........kssssk........
        ......kkkrrrrkkk......
        ....kkppprrrrrrbkk....
        ...kpprrrrrrrrrrbbk...
        ..kprrccrrccrrccrbbk..
        ..kprcrrccrrccrrcrbk..
        .kprrrrrrrrrrrrrrbbbk.
        .krrrrrrrrrrrrrrbbbbk.
        kccccccccccccccccccssk
        kccsccsccsccsccsccsssk
        .kssssssssssssssssssk.
        ..kkkkkkkkkkkkkkkkkk..
    """, WOOL)
    stamp(21, 26, "krrrrk kccrrk krrrbk .kkkk.", WOOL)
    image.save(DRAWABLE / f"{name}_winter.png")


def star():
    global image, pen
    image = Image.new("RGBA", (23, 22))
    pen = ImageDraw.Draw(image)
    stamp(
        0,
        0,
        """
        ..........kkk..........
        .........kccck.........
        .........kcyyk.........
        ........kcyyyyk........
        ........kcyyyyk........
        .......kcyyyyyyk.......
        ...kkkkcyyyyyyyykkkk...
        .kkccccyyyyyyyyyyoookk.
        kcccyyyyyyyyyyyyyyyyook
        kcyyyyyyyyyyyyyyyyyyoak
        .koyyyykkyyyyykkyyyoak.
        ..koyyykkyyyyykkyyoak..
        ...koyykkyyyyykkyyak...
        ....kyrryyyyyyyrryk....
        ....kcyyyyyyyyyyyok....
        ....kcyyyyyyyyyyyok....
        ...kcyyyyyooooyyyyok...
        ...kcyyyookkkooyyyok...
        ...kyyookk...kkooyok...
        ..kyookk.......kkooak..
        ..koak...........kaak..
        ...kk.............kk...
    """,
        {"k": "#57294d", "c": "#fffac0", "y": "#ffdc58", "o": "#ffa039", "a": "#ec5a35", "r": "#ff8673"},
    )
    image.save(DRAWABLE / "pixel_star.png")


if __name__ == "__main__":
    star()
    atmosphere()
    aurora()
    listener(True)
    listener(False)
    for hour, name in enumerate(NAMES):
        export(hour, name)
