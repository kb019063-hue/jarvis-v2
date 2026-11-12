#!/usr/bin/env python3
"""Rasterises the display lists written by tools/verify/Shots.java.

The game draws in virtual units (540 tall) on a canvas scaled by ph/540, so a
dump is replayed at 4x and downsampled, which gives the anti-aliasing the phone
gets from the platform renderer.

Usage: render_menu.py <dir-with-txt> [outDir] [scale]
"""
import math
import os
import sys
from PIL import Image, ImageDraw, ImageFont

SS = 4                      # supersampling factor
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONT_REG = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
_fonts = {}


def font(size, bold):
    key = (round(size * SS), bold)
    if key not in _fonts:
        _fonts[key] = ImageFont.truetype(FONT_BOLD if bold else FONT_REG, max(1, key[0]))
    return _fonts[key]


def argb(v):
    return ((v >> 24) & 0xFF, (v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF)


def rgba(v):
    a, r, g, b = argb(v)
    return (r, g, b, a)


class Ctx:
    """One replay pass: an RGBA layer plus the current transform."""

    def __init__(self, w, h):
        self.W, self.H = w, h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img, "RGBA")
        self.stack = []
        self.m = [1.0, 0.0, 0.0, 1.0, 0.0, 0.0]   # a b c d e f (2x3)

    # ---- transform ----
    def save(self):
        self.stack.append(list(self.m))

    def restore(self):
        if self.stack:
            self.m = self.stack.pop()

    def translate(self, dx, dy):
        self.m[4] += self.m[0] * dx + self.m[2] * dy
        self.m[5] += self.m[1] * dx + self.m[3] * dy

    def scale(self, sx, sy):
        self.m[0] *= sx
        self.m[1] *= sx
        self.m[2] *= sy
        self.m[3] *= sy

    def rotate(self, deg):
        a = math.radians(deg)
        c, s = math.cos(a), math.sin(a)
        m = self.m
        self.m = [m[0] * c + m[2] * s, m[1] * c + m[3] * s,
                  -m[0] * s + m[2] * c, -m[1] * s + m[3] * c, m[4], m[5]]

    def pt(self, x, y):
        m = self.m
        return ((m[0] * x + m[2] * y + m[4]) * SS, (m[1] * x + m[3] * y + m[5]) * SS)

    def sc(self):
        return max(0.05, abs(self.m[0])) * SS

    def uniform_rot(self):
        return abs(self.m[1]) > 1e-6 or abs(self.m[2]) > 1e-6

    # ---- primitives ------------------------------------------------------
    def _blend(self, draw_op, color, bbox=None, full=False):
        """Draws one shape on its own layer and composites it with its alpha.

        ImageDraw does not reliably blend translucent fills across PIL versions
        (a 10% white overlay came out opaque black), so every translucent op
        gets a layer of its own and an explicit putalpha.
        """
        a = (color >> 24) & 0xFF
        if a == 0:
            return
        if full or bbox is None:
            box = (0, 0, self.W, self.H)
        else:
            x0, y0, x1, y1 = bbox
            pad = 3
            box = (max(0, int(math.floor(x0)) - pad), max(0, int(math.floor(y0)) - pad),
                   min(self.W, int(math.ceil(x1)) + pad), min(self.H, int(math.ceil(y1)) + pad))
        w, h = box[2] - box[0], box[3] - box[1]
        if w <= 0 or h <= 0:
            return
        layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        draw_op(ld, (-box[0], -box[1]))
        if a < 255:
            alpha = layer.getchannel("A").point(lambda v: v * a // 255)
            layer.putalpha(alpha)
        self.img.alpha_composite(layer, (box[0], box[1]))

    def _bbox(self, pts, stroke=0.0):
        xs = [p[0] for p in pts]
        ys = [p[1] for p in pts]
        m = stroke * self.sc() / 2.0 + 2
        return (min(xs) - m, min(ys) - m, max(xs) + m, max(ys) + m)

    def poly(self, pts, color, is_stroke, width):
        p = [self.pt(x, y) for x, y in pts]
        box = self._bbox(p, width if is_stroke else 0.0)
        w = max(1, int(round(width * self.sc())))

        def op(ld, off):
            q = [(x + off[0], y + off[1]) for x, y in p]
            if is_stroke:
                ld.line(q + [q[0]], fill=rgba(color), width=w, joint="curve")
            else:
                ld.polygon(q, fill=rgba(color))
        self._blend(op, color, box)

    def rect(self, l, t, r, b, color, stroke, is_stroke):
        if self.uniform_rot():
            self.poly([(l, t), (r, t), (r, b), (l, b)], color, is_stroke, stroke)
            return
        (x0, y0), (x1, y1) = self.pt(l, t), self.pt(r, b)
        box = (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
        w = max(1, int(round(stroke * self.sc())))

        def op(ld, off):
            bb = [box[0] + off[0], box[1] + off[1], box[2] + off[0], box[3] + off[1]]
            if is_stroke:
                ld.rectangle(bb, outline=rgba(color), width=w)
            else:
                ld.rectangle(bb, fill=rgba(color))
        self._blend(op, color, self._bbox([(box[0], box[1]), (box[2], box[3])], stroke if is_stroke else 0))

    def rrect(self, l, t, r, b, rad, color, stroke, is_stroke):
        if self.uniform_rot():
            pts = []
            for cx, cy, a0 in ((r - rad, t + rad, -90), (r - rad, b - rad, 0),
                               (l + rad, b - rad, 90), (l + rad, t + rad, 180)):
                for i in range(7):
                    a = math.radians(a0 + 15 * i)
                    pts.append((cx + math.cos(a) * rad, cy + math.sin(a) * rad))
            self.poly(pts, color, is_stroke, stroke)
            return
        (x0, y0), (x1, y1) = self.pt(l, t), self.pt(r, b)
        box = (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
        w = max(1, int(round(stroke * self.sc())))
        rr = max(0.0, rad * self.sc())

        def op(ld, off):
            bb = [box[0] + off[0], box[1] + off[1], box[2] + off[0], box[3] + off[1]]
            if is_stroke:
                ld.rounded_rectangle(bb, radius=rr, outline=rgba(color), width=w)
            else:
                ld.rounded_rectangle(bb, radius=rr, fill=rgba(color))
        self._blend(op, color, self._bbox([(box[0], box[1]), (box[2], box[3])], stroke if is_stroke else 0))

    def oval(self, l, t, r, b, color, stroke, is_stroke):
        if self.uniform_rot():
            # A rotated canvas turns a circle into a rotated ellipse. Mapping
            # only the bounding corners would inflate it into an axis-aligned
            # oval (every circle inside a rotated weapon came out wide), so
            # sample the outline and draw it as a polygon instead.
            cx, cy = (l + r) / 2.0, (t + b) / 2.0
            rx, ry = (r - l) / 2.0, (b - t) / 2.0
            pts = []
            for i in range(24):
                a = math.radians(15 * i)
                pts.append((cx + math.cos(a) * rx, cy + math.sin(a) * ry))
            self.poly(pts, color, is_stroke, stroke)
            return
        (x0, y0), (x1, y1) = self.pt(l, t), self.pt(r, b)
        box = (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
        w = max(1, int(round(stroke * self.sc())))

        def op(ld, off):
            bb = [box[0] + off[0], box[1] + off[1], box[2] + off[0], box[3] + off[1]]
            if is_stroke:
                ld.ellipse(bb, outline=rgba(color), width=w)
            else:
                ld.ellipse(bb, fill=rgba(color))
        self._blend(op, color, self._bbox([(box[0], box[1]), (box[2], box[3])], stroke if is_stroke else 0))

    def line(self, x1, y1, x2, y2, color, width, round_cap):
        p0, p1 = self.pt(x1, y1), self.pt(x2, y2)
        w = max(1, int(round(width * self.sc())))
        box = self._bbox([p0, p1], width)

        def op(ld, off):
            a = (p0[0] + off[0], p0[1] + off[1])
            b = (p1[0] + off[0], p1[1] + off[1])
            ld.line([a, b], fill=rgba(color), width=w)
            if round_cap:
                r = w / 2.0
                for (x, y) in (a, b):
                    ld.ellipse([x - r, y - r, x + r, y + r], fill=rgba(color))
        self._blend(op, color, box)

    def grad(self, l, t, r, b, top, bottom):
        (x0, y0), (x1, y1) = self.pt(l, t), self.pt(r, b)
        box = (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
        w, h = int(box[2] - box[0]), int(box[3] - box[1])
        if w <= 0 or h <= 0:
            return
        band = Image.new("RGBA", (w, h))
        bd = ImageDraw.Draw(band)
        ca, cb = rgba(top), rgba(bottom)
        for i in range(h):
            f = i / max(1, h - 1)
            bd.line([(0, i), (w, i)], fill=tuple(int(ca[k] + (cb[k] - ca[k]) * f) for k in range(4)))
        self.img.alpha_composite(band, (int(box[0]), int(box[1])))

    def path(self, xs, ys, moves, count, color, stroke, is_stroke):
        pts = [(xs[i], ys[i]) for i in range(count)]
        self.poly(pts, color, is_stroke, stroke)

    def arc(self, l, t, r, b, start, sweep, pie, color, stroke, is_stroke):
        (x0, y0), (x1, y1) = self.pt(l, t), self.pt(r, b)
        box = (min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
        w = max(1, int(round(stroke * self.sc())))

        def op(ld, off):
            bb = [box[0] + off[0], box[1] + off[1], box[2] + off[0], box[3] + off[1]]
            if pie:
                if is_stroke:
                    ld.pieslice(bb, start, start + sweep, outline=rgba(color), width=w)
                else:
                    ld.pieslice(bb, start, start + sweep, fill=rgba(color))
            else:
                ld.arc(bb, start, start + sweep, fill=rgba(color), width=w)
        self._blend(op, color, self._bbox([(box[0], box[1]), (box[2], box[3])], stroke))

    def text(self, s, x, y, color, size, bold, align):
        f = font(size, bold)
        px, py = self.pt(x, y)
        w = self.d.textlength(s, font=f)
        if align == 1:
            px -= w / 2
        elif align == 2:
            px -= w
        pad = size * self.sc()
        box = (px - pad, py - pad * 1.4, px + w + pad, py + pad * 0.6)

        def op(ld, off):
            ld.text((px + off[0], py + off[1]), s, font=f, fill=rgba(color), anchor="ls")
        self._blend(op, color, box)


def render(txt, out_png):
    lines = [l.rstrip("\n") for l in open(txt, encoding="utf-8")]
    maxx = maxy = 0
    # frame size: the canvas the game drew on (resolution-independent virtual
    # units, 540 tall, whatever width the caller used)
    width = float(lines[0].split()[1]) if lines[0].startswith("SIZE") else 0
    height = float(lines[0].split()[2]) if lines[0].startswith("SIZE") else 0
    for l in lines:
        pass
    # the dump does not carry the size; Shots writes it as SIZE w h
    if width <= 0 or height <= 0:
        raise SystemExit("dump has no SIZE line; re-run Shots")
    img = Image.new("RGBA", (int(width * SS), int(height * SS)), (10, 14, 24, 255))
    ctx = Ctx(int(width * SS), int(height * SS))
    for line in lines[1:]:
        if not line.strip():
            continue
        f = line.split(" ")
        op = f[0]
        hexc = lambda i: int(f[i], 16)
        if op == "SAVE":
            ctx.save()
        elif op == "RESTORE":
            ctx.restore()
        elif op == "TRANSLATE":
            ctx.translate(float(f[1]), float(f[2]))
        elif op == "SCALE":
            ctx.scale(float(f[1]), float(f[2]))
        elif op == "ROTATE":
            ctx.rotate(float(f[1]))
        elif op in ("RECT", "SRECT"):
            ctx.rect(float(f[1]), float(f[2]), float(f[3]), float(f[4]), hexc(6), float(f[5]),
                     op == "SRECT")
        elif op in ("RRECT", "SRRECT"):
            ctx.rrect(float(f[1]), float(f[2]), float(f[3]), float(f[4]), float(f[5]),
                      hexc(7), float(f[6]), op == "SRRECT")
        elif op in ("OVAL", "SOVAL"):
            ctx.oval(float(f[1]), float(f[2]), float(f[3]), float(f[4]), hexc(6), float(f[5]),
                     op == "SOVAL")
        elif op == "LINE":
            ctx.line(float(f[1]), float(f[2]), float(f[3]), float(f[4]), hexc(7),
                     float(f[5]), f[6] == "1")
        elif op == "GRAD":
            ctx.grad(float(f[1]), float(f[2]), float(f[3]), float(f[4]), hexc(5), hexc(6))
        elif op in ("PATH", "SPATH"):
            n = int(f[1])
            stroke = float(f[2])
            color = hexc(3)
            xs, ys, mv = [], [], []
            k = 4
            for _ in range(n):
                xs.append(float(f[k]))
                ys.append(float(f[k + 1]))
                mv.append(f[k + 2] == "1")
                k += 3
            ctx.path(xs, ys, mv, n, color, stroke, op == "SPATH")
        elif op in ("ARC", "SARC"):
            ctx.arc(float(f[1]), float(f[2]), float(f[3]), float(f[4]), float(f[5]),
                    float(f[6]), f[7] == "1", hexc(9), float(f[8]), op == "SARC")
        elif op == "TEXT":
            size = float(f[1])
            bold = f[2] == "1"
            align = int(f[3])
            color = hexc(4)
            x, y = float(f[5]), float(f[6])
            s = " ".join(f[7:])
            ctx.text(s, x, y, color, size, bold, align)
        else:
            print("unknown op:", op)

    flat = Image.new("RGBA", ctx.img.size, (10, 14, 24, 255))
    flat.alpha_composite(ctx.img)
    out = flat.convert("RGB").resize((int(width), int(height)), Image.LANCZOS)
    out.save(out_png)
    return out_png


if __name__ == "__main__":
    src = sys.argv[1]
    dst = sys.argv[2] if len(sys.argv) > 2 else src
    files = sorted(f for f in os.listdir(src) if f.endswith(".txt"))
    for f in files:
        p = render(os.path.join(src, f), os.path.join(dst, f[:-4] + ".png"))
        print("rendered", p)
