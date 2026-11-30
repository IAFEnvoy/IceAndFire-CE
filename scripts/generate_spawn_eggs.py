"""Draw the 26.1.2 spawn eggs as native 16x16 pixel art (requires Pillow).

Vanilla 26.1.2 uses one untinted sprite per species. These original sprites follow
its egg silhouette, stepped shading and small creature-specific appendages.
No vanilla textures or entity UV maps are copied into the generated artwork.
"""
from pathlib import Path
import argparse
import json

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/iceandfire'


def rgb(color):
    return tuple(bytes.fromhex(color.lstrip('#'))) + (255,)


class Egg:
    def __init__(self, colors):
        self.image = Image.new('RGBA', (16, 16))
        self.draw = ImageDraw.Draw(self.image)
        self.colors = [rgb(c) for c in colors.split()]
        # Narrow crown and broad, rounded bottom, like the new vanilla eggs.
        rows = [(7, 8), (6, 9), (5, 10), (4, 11), (4, 11), (3, 12),
                (3, 12), (2, 13), (2, 13), (2, 13), (2, 13), (3, 12),
                (3, 12), (4, 11), (6, 9)]
        for y, (left, right) in enumerate(rows):
            for x in range(left, right + 1):
                if x == right or y == 14:
                    shade = 0
                elif x == left:
                    shade = 2 if y < 10 else 1
                elif y < 3:
                    shade = 3 if x < 8 else 2
                elif y < 7:
                    shade = 5 if x < 8 else (4 if x < 10 else 2)
                elif y < 11:
                    shade = 4 if x < 7 else (3 if x < 10 else 2)
                else:
                    shade = 3 if x < 7 else (2 if x < 10 else 1)
                self.image.putpixel((x, y), self.colors[shade])
        for x, y, shade in [(6, 3, 5), (5, 5, 5), (4, 8, 5), (6, 8, 4), (9, 5, 3),
                            (11, 8, 1), (8, 11, 3), (4, 11, 3), (10, 12, 1)]:
            self.image.putpixel((x, y), self.colors[shade])

    def p(self, color, *points):
        for point in points:
            self.image.putpixel(point, rgb(color))

    def rect(self, color, box):
        self.draw.rectangle(box, fill=rgb(color))

    def poly(self, color, points):
        self.draw.polygon(points, fill=rgb(color))

    def line(self, color, points):
        self.draw.line(points, fill=rgb(color), width=1)

    def horns(self, light='e1d1ab', shadow='877d6c'):
        self.poly(shadow, [(3, 1), (4, 1), (5, 4), (4, 5), (3, 3)])
        self.poly(shadow, [(11, 1), (12, 1), (12, 3), (11, 5), (10, 4)])
        self.line(light, [(3, 1), (3, 2), (4, 3)])
        self.line(light, [(12, 1), (11, 3)])

    def eyes(self, color='ebad43', dark='241e23', y=7):
        self.line(dark, [(4, y - 1), (6, y), (5, y + 1)])
        self.line(dark, [(11, y - 1), (9, y), (10, y + 1)])
        self.p(color, (5, y), (10, y))

    def wings(self, light, mid, dark, y=4):
        self.poly(dark, [(0, y), (3, y + 1), (4, y + 4), (3, y + 6), (1, y + 4)])
        self.poly(dark, [(15, y), (12, y + 1), (11, y + 4), (12, y + 6), (14, y + 4)])
        self.line(mid, [(1, y + 1), (3, y + 2), (3, y + 5)])
        self.line(mid, [(14, y + 1), (12, y + 2), (12, y + 5)])
        self.p(light, (1, y + 1), (2, y + 2), (14, y + 1), (13, y + 2))


def sprites():
    eggs = {}
    # Dragon eggs: scaly shells, horns and element-specific breast markings.
    e = Egg('3a1a23 5d2328 85302c a94232 c85a3a e8804b')
    e.horns()
    e.line('8c3b2d', [(7, 2), (8, 3), (7, 4), (8, 5)])
    e.p('f5b867', (7, 3), (6, 5), (4, 8))
    e.eyes('ffc766')
    e.poly('e49a55', [(6, 9), (9, 9), (10, 11), (9, 13), (6, 13), (5, 11)])
    e.line('f4bd75', [(6, 10), (8, 10)])
    e.line('9b5138', [(6, 11), (9, 11)])
    e.line('b96e43', [(7, 13), (9, 13)])
    e.p('5d2328', (3, 10), (11, 10), (4, 12), (10, 4))
    eggs['fire_dragon'] = e

    e = Egg('345979 4b779a 70a2be 99c9dd bce4ed e8f9f7')
    e.horns('ecffff', '79aaca')
    e.line('6c9fc6', [(8, 1), (7, 3), (8, 5), (7, 7)])
    e.p('ffffff', (7, 1), (6, 3), (7, 5))
    e.eyes('638bd5', '345979')
    e.poly('e8f9f7', [(7, 8), (9, 9), (10, 11), (8, 13), (6, 12), (5, 10)])
    e.line('8ebbcf', [(7, 10), (9, 11), (7, 12)])
    e.p('ffffff', (7, 9), (6, 10), (4, 8), (11, 5))
    eggs['ice_dragon'] = e

    e = Egg('251c3d 3c295a 584074 765693 9c77b2 c2a1d1')
    e.horns('d4c9df', '736486')
    e.eyes('e9dd98', '282039')
    e.poly('b79454', [(8, 3), (6, 7), (8, 7), (6, 10), (8, 10), (7, 13), (10, 8), (8, 8), (10, 4)])
    e.line('f2dfa0', [(8, 4), (7, 6), (9, 6), (7, 9), (9, 9)])
    e.p('b99bc9', (5, 5), (4, 8), (5, 11), (11, 11))
    eggs['lightning_dragon'] = e

    e = Egg('493b2f 67523c 91734d b5986c d4bf91 eae1c7')
    e.poly('e6e4da', [(6, 2), (9, 2), (11, 6), (10, 9), (5, 9), (4, 6)])
    e.line('faf8ed', [(6, 3), (6, 5), (5, 6)])
    e.line('b0b4ad', [(9, 4), (10, 7), (9, 8)])
    e.p('56463a', (5, 6), (10, 6))
    e.poly('b98a3c', [(7, 7), (9, 7), (8, 10), (6, 8)])
    e.p('eed078', (7, 7), (8, 8))
    e.wings('ece9db', 'b9b9a8', '797766', 6)
    e.p('92704a', (5, 11), (9, 12), (6, 13))
    eggs['hippogryph'] = e

    e = Egg('343d26 525d35 75844b 98a564 bac589 dbe1af')
    for x, y in [(4, 2), (7, 0), (10, 1)]:
        e.poly('344c30', [(x, y), (x + 1, y), (x + 2, y + 2), (x + 1, y + 4), (x, y + 3)])
        e.p('88a354', (x, y), (x + 1, y + 2))
        e.p('dac664', (x + 1, y + 1))
    e.poly('c8ce99', [(5, 5), (10, 5), (11, 8), (9, 10), (6, 10), (4, 8)])
    e.eyes('d3c56c', '45543b', 7)
    e.line('5b6c3e', [(5, 11), (7, 12), (10, 11)])
    e.p('829556', (4, 10), (9, 13))
    eggs['gorgon'] = e

    e = Egg('7e415d a35a76 c77b9b e69bb5 f5bfd0 ffe2e9')
    e.wings('fcf4fc', 'd1c8ea', '9c93b5', 3)
    e.rect('f8e6ac', (6, 3, 9, 4))
    e.p('fff4cc', (6, 2), (8, 3), (5, 4))
    e.rect('f5d4b1', (6, 5, 9, 7))
    e.p('797185', (6, 6), (9, 6))
    e.line('e8d6ef', [(6, 9), (9, 9)])
    e.line('cc7196', [(5, 11), (10, 11)])
    e.p('fff2f5', (5, 9), (7, 12))
    eggs['pixie'] = e

    e = Egg('583b33 7c5140 a97358 c89572 dfb08a f5cfa3')
    e.poly('684934', [(5, 2), (9, 2), (11, 4), (10, 5), (7, 4), (5, 5), (4, 4)])
    e.p('9e7350', (6, 3), (8, 3), (10, 4))
    e.rect('825444', (5, 5, 10, 8))
    e.rect('f0e4c3', (6, 6, 9, 7))
    e.rect('5d3828', (7, 6, 8, 7))
    e.p('ecc58b', (7, 6))
    e.line('9b654e', [(7, 9), (8, 9), (9, 10)])
    e.line('69422f', [(5, 12), (10, 12)])
    e.p('ddb28c', (5, 10), (10, 9))
    eggs['cyclops'] = e

    e = Egg('254f52 367875 5caa9e 8acdb5 ade4ca dbf2d5')
    e.poly('333633', [(7, 1), (9, 2), (10, 4), (9, 5), (5, 5), (4, 7), (4, 4), (6, 2)])
    e.p('5c6252', (6, 2), (5, 4), (9, 3))
    e.rect('f2dcb7', (6, 5, 9, 7))
    e.p('39595a', (6, 6), (9, 6))
    e.line('edcea7', [(6, 8), (9, 8)])
    for y in (10, 12):
        e.line('449a94', [(4, y), (6, y + 1), (8, y), (10, y + 1)])
    e.p('c1ead5', (5, 10), (8, 12))
    eggs['siren'] = e

    e = Egg('1c4964 296887 388aa9 5bafc7 8ecfdb c4e8e7')
    e.poly('4c9879', [(8, 0), (10, 3), (9, 5), (7, 4), (8, 2)])
    e.p('87c494', (8, 1), (9, 3))
    e.poly('477d87', [(3, 7), (0, 8), (1, 10), (4, 11)])
    e.poly('70bbab', [(12, 7), (15, 8), (14, 10), (11, 11)])
    e.p('d9efc0', (1, 8), (14, 8))
    e.line('b4dbb2', [(7, 7), (9, 8), (8, 10), (7, 12)])
    e.p('254957', (5, 6), (10, 6))
    e.line('79a698', [(4, 13), (7, 14), (11, 13)])
    eggs['hippocampus'] = e

    e = Egg('605443 81765a a69b73 c9c08d e3dba8 f7f0c9')
    e.poly('716047', [(5, 4), (10, 4), (12, 7), (12, 10), (10, 12), (5, 12), (3, 9), (3, 7)])
    e.poly('a04f4d', [(6, 5), (9, 5), (11, 7), (11, 10), (9, 11), (6, 11), (4, 9), (4, 7)])
    e.rect('4a3434', (6, 6, 9, 10))
    e.p('fff3c9', (5, 6), (7, 5), (9, 6), (10, 8), (9, 10), (7, 11), (5, 10), (4, 8))
    e.p('dbcd9c', (6, 6), (9, 7), (8, 10), (5, 9))
    e.line('a69b73', [(5, 13), (10, 13)])
    eggs['death_worm'] = e

    e = Egg('4f361d 735021 9c702d bd9442 dab35e f0d58d')
    e.poly('78282a', [(6, 3), (6, 0), (8, 1), (9, 3), (8, 5)])
    e.p('c14935', (7, 1), (7, 2))
    e.rect('7e953d', (4, 7, 11, 9))
    e.line('a8b75a', [(4, 7), (7, 7), (9, 8)])
    e.p('36341f', (5, 6), (10, 6))
    e.poly('e3b75e', [(7, 7), (9, 8), (7, 10), (6, 8)])
    e.p('f8dd93', (7, 8))
    e.p('9a3c30', (7, 11), (8, 11), (8, 12))
    e.line('726b2c', [(4, 11), (5, 12), (6, 13)])
    eggs['cockatrice'] = e

    e = Egg('3f322d 624632 875d3e ac7c4f c79a63 e0bf87')
    e.poly('5d5550', [(7, 0), (9, 2), (10, 5), (8, 5), (6, 3)])
    e.line('c4c0a0', [(7, 1), (8, 3), (8, 4)])
    e.wings('d5b87b', '9a7959', '584b42', 5)
    e.eyes('e9bc59', '3f322d', 6)
    e.poly('b6b4a0', [(7, 7), (10, 8), (8, 10), (6, 8)])
    e.p('f1dec0', (7, 7), (8, 8))
    e.line('704e38', [(5, 11), (7, 12), (9, 11), (10, 12)])
    e.p('d4ad78', (5, 10), (9, 12))
    eggs['stymphalian_bird'] = e

    e = Egg('29352d 40513e 5c7052 7f9366 a4b27e c8ce99')
    e.poly('4e4030', [(5, 2), (8, 1), (10, 3), (11, 5), (8, 4), (6, 5), (4, 4)])
    e.p('897149', (6, 3), (8, 2), (9, 4))
    e.poly('5c7052', [(2, 6), (0, 6), (1, 8), (4, 9)])
    e.poly('7f9366', [(13, 6), (15, 6), (14, 8), (11, 9)])
    e.eyes('c9bb67', '29352d')
    e.rect('94a36d', (6, 8, 9, 10))
    e.p('ced5a4', (6, 8), (7, 8))
    e.line('394536', [(5, 11), (10, 11)])
    e.p('e9ddbb', (5, 10), (10, 10))
    eggs['troll'] = e

    e = Egg('183c35 285b40 437b49 679e52 91bb67 c4da91')
    e.poly('33758c', [(7, 0), (8, 0), (9, 3), (8, 4), (6, 3)])
    e.p('73c0cb', (7, 1), (8, 2))
    e.wings('9bdbbd', '3a9e95', '235c60', 3)
    e.eyes('d9bf5b', '24432d', 6)
    e.poly('bfd17f', [(7, 8), (9, 9), (9, 12), (7, 13), (5, 11)])
    e.line('6b9650', [(6, 10), (8, 11), (7, 12)])
    e.p('60b3a3', (5, 3), (10, 4), (4, 11))
    eggs['amphithere'] = e

    e = Egg('123d50 1b5e72 24849b 48a9b7 7cccd0 b8e7df')
    e.poly('8fcac9', [(7, 0), (9, 3), (8, 6), (6, 3)])
    e.line('e0f2df', [(7, 1), (7, 3), (8, 4)])
    e.poly('488795', [(3, 7), (0, 6), (1, 10), (4, 11)])
    e.poly('62abb4', [(12, 7), (15, 6), (14, 10), (11, 11)])
    e.p('c4e7df', (1, 7), (14, 7))
    e.eyes('9bd0ad', '153a49', 7)
    e.poly('bbd9cc', [(6, 9), (9, 9), (10, 11), (8, 13), (5, 11)])
    e.line('73a6a4', [(6, 10), (8, 11), (9, 10)])
    e.line('5b9c9f', [(7, 12), (9, 12)])
    eggs['sea_serpent'] = e

    # Dread eggs share icy eyes, but armor, bone, fur and spider legs differ.
    e = Egg('253442 3d5261 5f7681 82969a aab9b5 d6ddd2')
    e.poly('b8c6bf', [(6, 2), (9, 2), (10, 4), (10, 8), (8, 9), (5, 8), (5, 4)])
    e.rect('304450', (5, 5, 10, 6))
    e.p('3ce9ee', (5, 5), (6, 5), (9, 5), (10, 5))
    e.p('c5ffff', (5, 5), (9, 5))
    e.p('4b6671', (7, 7), (8, 7))
    e.line('d9dfd3', [(5, 10), (10, 10)])
    e.line('5d8791', [(6, 11), (9, 11)])
    e.line('c4d4cc', [(6, 12), (9, 12)])
    eggs['dread_thrall'] = e

    e = Egg('303e46 4c6268 70898b 95abad b9c9c5 dce6dd')
    e.poly('a5b8b2', [(6, 2), (9, 3), (10, 5), (9, 7), (5, 6), (4, 4)])
    e.eyes('69f4ef', '273e44', 5)
    e.poly('293b40', [(5, 8), (10, 8), (11, 11), (9, 13), (6, 12), (4, 10)])
    e.p('e8e8d1', (5, 8), (7, 8), (9, 8), (10, 10), (8, 12), (6, 11))
    e.p('9dafac', (4, 7), (11, 7), (6, 3))
    eggs['dread_ghoul'] = e

    e = Egg('1b222b 2e3843 45505b 606e77 829099 a9b5bb')
    e.poly('37414a', [(3, 1), (6, 3), (4, 5), (2, 3)])
    e.poly('37414a', [(12, 1), (13, 3), (11, 5), (9, 3)])
    e.p('8a9ca5', (3, 2), (12, 2))
    e.eyes('5be8ee', '17232b', 6)
    e.poly('a0adae', [(5, 8), (9, 8), (11, 10), (9, 12), (5, 12), (4, 10)])
    e.rect('23313a', (6, 8, 9, 9))
    e.line('37414a', [(5, 11), (10, 11)])
    e.p('eee8cb', (5, 10), (10, 10))
    eggs['dread_beast'] = e

    e = Egg('222d3e 35465c 50677c 738c9c 96b0bc c3d8dc')
    for y in [6, 9, 12]:
        e.line('293747', [(4, y), (2, y - 2), (0, y - 1)])
        e.line('293747', [(11, y), (13, y - 2), (15, y - 1)])
        e.p('8ea7b4', (1, y - 1), (14, y - 1))
    e.rect('253448', (4, 7, 11, 9))
    e.p('5eeefa', (4, 7), (6, 7), (9, 7), (11, 7), (5, 8), (10, 8))
    e.p('d8ffff', (4, 7), (11, 7))
    e.poly('abbfc5', [(6, 10), (7, 11), (6, 13), (5, 11)])
    e.poly('abbfc5', [(9, 10), (10, 11), (9, 13), (8, 11)])
    eggs['dread_scuttler'] = e

    e = Egg('192d43 29455f 3c6480 6387a1 8caabd bacad4')
    e.poly('48677f', [(3, 4), (4, 1), (6, 3), (7, 0), (9, 3), (11, 1), (12, 4)])
    e.line('a2bdc9', [(4, 2), (5, 4), (7, 2), (8, 4), (11, 2)])
    e.p('64eff3', (7, 1))
    e.poly('c2d4d1', [(6, 5), (9, 5), (10, 7), (9, 9), (6, 9), (5, 7)])
    e.p('314b5a', (6, 6), (9, 6), (7, 8), (8, 8))
    e.p('52e8e8', (6, 7), (9, 7))
    e.line('86b2bc', [(5, 10), (4, 12), (7, 13), (8, 11)])
    e.line('233e55', [(9, 10), (10, 13)])
    eggs['lich'] = e

    e = Egg('233d47 365b65 527e86 79a1a4 a5c5c3 d1e1d7')
    e.horns('c7d8d5', '6b8a91')
    e.poly('869fa5', [(5, 3), (10, 3), (12, 6), (11, 9), (4, 9), (3, 6)])
    e.line('c6dcda', [(5, 4), (7, 4), (7, 8)])
    e.rect('253c49', (4, 6, 11, 7))
    e.line('58e7ed', [(5, 6), (10, 6)])
    e.line('4e717d', [(8, 4), (8, 9)])
    e.line('b6d1d0', [(4, 10), (7, 11), (11, 10)])
    e.p('5c7f89', (6, 12), (9, 12))
    eggs['dread_knight'] = e

    e = Egg('354650 506571 758b93 9eb0b3 c3ceca e7eae0')
    e.rect('566a73', (4, 0, 5, 4))
    e.rect('566a73', (10, 0, 11, 4))
    e.p('cbdcd6', (4, 1), (10, 1))
    e.poly('e0e6d7', [(7, 2), (8, 2), (9, 6), (8, 9), (6, 8)])
    e.p('41ddeb', (5, 6), (10, 6))
    e.rect('bdcbc7', (4, 8, 11, 10))
    e.rect('526c77', (4, 10, 11, 11))
    e.p('2c444e', (5, 9), (10, 9))
    e.line('859b9d', [(5, 12), (9, 13)])
    eggs['dread_horse'] = e

    e = Egg('293722 405532 5b7443 819458 a8b577 ced099')
    # Three small crests and three pairs of eyes identify the many-headed hydra.
    for x, y in [(3, 4), (7, 1), (11, 4)]:
        e.poly('475c32', [(x, y), (x + 1, y - 1), (x + 2, y), (x + 2, y + 2), (x, y + 2)])
        e.p('afb878', (x + 1, y))
        e.line('243d2b', [(x, y + 3), (x + 2, y + 3)])
        e.p('ecb55c', (x, y + 3), (x + 2, y + 3))
    e.line('bcc38c', [(4, 9), (6, 10), (9, 10), (11, 9)])
    e.line('3d542d', [(5, 11), (7, 12), (10, 11)])
    e.p('d2d4a4', (6, 11), (9, 11))
    eggs['hydra'] = e

    e = Egg('386b56 528e6d 75b18b 9ed2a6 c3edc4 e9ffe4')
    e.poly('c6ebca', [(3, 8), (1, 9), (0, 12), (3, 11), (4, 10)])
    e.poly('9acba9', [(12, 8), (14, 9), (15, 12), (12, 11), (11, 10)])
    e.rect('538b75', (5, 5, 6, 7))
    e.rect('538b75', (9, 5, 10, 7))
    e.p('2c6052', (6, 6), (9, 6))
    e.poly('6b9e80', [(7, 8), (8, 8), (9, 10), (7, 11), (6, 10)])
    e.p('b5e4b7', (7, 9))
    e.line('75b18b', [(3, 12), (5, 14), (7, 12), (9, 14), (12, 12)])
    e.p('c3edc4', (5, 14), (9, 14))
    eggs['ghost'] = e
    return eggs


def write_assets(eggs):
    expected = {p.stem.removeprefix('spawn_egg_') for p in (ASSETS / 'items').glob('spawn_egg_*.json')}
    assert set(eggs) == expected, (set(eggs) - expected, expected - set(eggs))
    for name, egg in eggs.items():
        identifier = 'spawn_egg_' + name
        egg.image.save(ASSETS / 'textures/item' / (identifier + '.png'), optimize=True)
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'iceandfire:item/' + identifier}}
        item = {'model': {'type': 'minecraft:model', 'model': 'iceandfire:item/' + identifier}}
        for kind, value in [('models/item', model), ('items', item)]:
            (ASSETS / kind / (identifier + '.json')).write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


def preview(eggs, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    width, height, columns = 184, 166, 6
    image = Image.new('RGB', (columns * width, 82 + 4 * height), '#202630')
    draw = ImageDraw.Draw(image)
    font_path = Path('C:/Windows/Fonts/consola.ttf')
    font = ImageFont.truetype(str(font_path), 13) if font_path.exists() else ImageFont.load_default()
    title = ImageFont.truetype(str(font_path), 22) if font_path.exists() else font
    draw.text((20, 16), 'ICE AND FIRE  /  SPAWN EGGS', font=title, fill='#e1ece7')
    draw.text((20, 48), 'Minecraft 26.1.2   |   16 x 16 sprites shown at 6x and native size', font=font, fill='#98acae')
    for i, (name, egg) in enumerate(eggs.items()):
        x, y = (i % columns) * width, 82 + (i // columns) * height
        draw.rectangle((x + 6, y, x + width - 6, y + height - 8), fill='#2b333e')
        large = egg.image.resize((96, 96), Image.Resampling.NEAREST)
        image.paste(large, (x + 44, y + 6), large)
        image.paste(egg.image, (x + 156, y + 83), egg.image)
        label = name.replace('_', ' ').title()
        bbox = draw.textbbox((0, 0), label, font=font)
        draw.text((x + (width - bbox[2]) // 2, y + 117), label, fill='#d6dfdd', font=font)
    image.save(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--preview', type=Path)
    args = parser.parse_args()
    eggs = sprites()
    write_assets(eggs)
    if args.preview:
        preview(eggs, args.preview)
    print('Generated', len(eggs), 'unique untinted 16x16 spawn egg sprites and model definitions')


if __name__ == '__main__':
    main()
