package com.arena.duelist;

import java.util.ArrayList;
import java.util.Random;

/** Lightweight particle system: sparks, blood, dust, shockwaves, floating numbers. */
public final class Particles {

    public static final int SPARK = 0;
    public static final int DUST = 1;
    public static final int BLOOD = 2;
    public static final int RING = 3;
    public static final int TEXT = 4;
    /** v0.4.0: numeric damage label rendered through a reusable TextBuf. */
    public static final int NUMBER = 5;

    private static final class P {
        int kind;
        float x, y, vx, vy, life, max, size, gravity;
        int color;
        String label;
        int number;
    }

    private static final int MAX_PARTICLES = 384;
    private static final int MAX_POOL = 512;

    private final ArrayList<P> list = new ArrayList<P>(MAX_PARTICLES);
    private final ArrayList<P> pool = new ArrayList<P>(MAX_PARTICLES);
    private final Random rnd = new Random();
    /** Shared scratch for damage numbers; never escapes the draw call. */
    private final TextBuf numberLabel = new TextBuf(12);
    /** Round-robin eviction cursor; update() already swap-removes expired entries. */
    private int evictCursor;
    /**
     * Live particle cap. The adaptive render scale lowers this on slower
     * devices: each particle is one AA circle/line at the target resolution,
     * so halving the cap directly halves that part of the raster cost.
     */
    private int budget = MAX_PARTICLES;

    public void setBudget(int n) {
        budget = Math.max(48, Math.min(MAX_PARTICLES, n));
        if (list.size() > budget) {
            for (int i = list.size() - 1; i >= budget; i--) {
                P p = list.remove(i);
                p.label = null;
                if (pool.size() < MAX_POOL) pool.add(p);
            }
        }
        if (evictCursor >= budget) evictCursor = 0;
    }

    public int budget() {
        return budget;
    }

    public void clear() {
        for (int i = list.size() - 1; i >= 0; i--) {
            P p = list.get(i);
            p.label = null;
            if (pool.size() < MAX_POOL) pool.add(p);
        }
        list.clear();
        evictCursor = 0;
    }

    private P make(int kind, float x, float y, int color, float size, float life) {
        if (list.size() >= budget) {
            // ArrayList.remove(0) shifts every live particle. A 120-piece
            // confetti burst at the cap cost ~46k reference copies; remove the
            // tail instead and swap the chosen victim into that slot. Expired
            // particles are already swap-removed, so list order is not FIFO.
            int victim = evictCursor;
            evictCursor = (evictCursor + 1) % budget;
            int last = list.size() - 1;
            P oldest = list.get(victim);
            if (victim != last) {
                list.set(victim, list.get(last));
            }
            list.remove(last);
            oldest.label = null;
            if (pool.size() < MAX_POOL) {
                pool.add(oldest);
            }
        }
        P p = pool.isEmpty() ? new P() : pool.remove(pool.size() - 1);
        p.kind = kind;
        p.x = x;
        p.y = y;
        p.vx = 0f;
        p.vy = 0f;
        p.color = color;
        p.size = size;
        p.life = life;
        p.max = life;
        p.gravity = 900f;
        p.label = null;
        p.number = 0;
        return p;
    }

    public void sparks(float x, float y, int color, int count, float speed) {
        for (int i = 0; i < count; i++) {
            P p = make(SPARK, x, y, color, 2.5f + rnd.nextFloat() * 3.5f, 0.35f + rnd.nextFloat() * 0.35f);
            double a = rnd.nextDouble() * Math.PI * 2;
            float s = speed * (0.35f + rnd.nextFloat());
            p.vx = (float) Math.cos(a) * s;
            p.vy = (float) Math.sin(a) * s;
            p.gravity = 700f;
            list.add(p);
        }
    }

    public void blood(float x, float y, int color, int count, float dirX) {
        for (int i = 0; i < count; i++) {
            P p = make(BLOOD, x, y, color, 2f + rnd.nextFloat() * 4f, 0.5f + rnd.nextFloat() * 0.6f);
            p.vx = dirX * (60 + rnd.nextFloat() * 220) + (rnd.nextFloat() - 0.5f) * 90;
            p.vy = -60 - rnd.nextFloat() * 240;
            p.gravity = 1250f;
            list.add(p);
        }
    }

    public void dust(float x, float y, int color, int count, float spread) {
        for (int i = 0; i < count; i++) {
            P p = make(DUST, x + (rnd.nextFloat() - 0.5f) * spread, y, color,
                    3f + rnd.nextFloat() * 6f, 0.35f + rnd.nextFloat() * 0.4f);
            p.vx = (rnd.nextFloat() - 0.5f) * spread * 2.2f;
            p.vy = -20 - rnd.nextFloat() * 60;
            p.gravity = -30f;
            list.add(p);
        }
    }

    public void ring(float x, float y, int color, float size, float life) {
        P p = make(RING, x, y, color, size, life);
        p.gravity = 0;
        list.add(p);
    }

    public void floatText(float x, float y, String label, int color) {
        P p = make(TEXT, x, y, color, 20, 0.75f);
        p.label = label;
        p.vy = -80;
        p.gravity = -5;
        list.add(p);
    }

    /**
     * B3: sparks biased along the real impact vector, so a jab and a launcher
     * never throw the same spray. Uses the existing particle pool.
     */
    public void sparksDirected(float x, float y, int color, int count, float speed,
                               float dirX, float dirY) {
        float base = (float) Math.atan2(dirY, dirX);
        for (int i = 0; i < count; i++) {
            P p = make(SPARK, x, y, color, 2f + rnd.nextFloat() * 4f,
                    0.28f + rnd.nextFloat() * 0.32f);
            float a = base + (rnd.nextFloat() - 0.5f) * 1.9f;
            float s = speed * (0.35f + rnd.nextFloat());
            p.vx = (float) Math.cos(a) * s;
            p.vy = (float) Math.sin(a) * s;
            p.gravity = 780f;
            list.add(p);
        }
    }

    /** B3: an arcing damage number. The label is built at draw time. */
    public void floatNumber(float x, float y, int value, int color, float dirX) {
        P p = make(NUMBER, x, y, color, 16f + Math.min(9f, value * 0.18f), 0.72f);
        p.number = value;
        p.vx = dirX * (55f + rnd.nextFloat() * 45f);
        p.vy = -145f - rnd.nextFloat() * 45f;
        p.gravity = 340f;
        list.add(p);
    }

    public void confetti(float w, float h) {
        confetti(0f, 0f, w, h);
    }

    /** Spawns victory confetti across the visible world camera span, scaled to budget. */
    public void confetti(float left, float top, float w, float h) {
        int count = Math.min(84, Math.max(24, budget / 2));
        for (int i = 0; i < count; i++) {
            P p = make(SPARK, left + rnd.nextFloat() * w,
                    top - 12f - rnd.nextFloat() * h * 0.25f,
                    Painter.hsv(rnd.nextFloat() * 360f, 0.85f, 1f),
                    4 + rnd.nextFloat() * 5, 2.0f + rnd.nextFloat() * 1.2f);
            p.vx = (rnd.nextFloat() - 0.5f) * 140f;
            p.vy = 110f + rnd.nextFloat() * 160f;
            p.gravity = 160f;
            list.add(p);
        }
    }

    public void update(float dt) {
        float dustDrag = (float) Math.pow(0.96f, dt * 60f);
        for (int i = list.size() - 1; i >= 0; i--) {
            P p = list.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                int last = list.size() - 1;
                if (i != last) list.set(i, list.get(last));
                list.remove(last);
                p.label = null;
                if (pool.size() < MAX_POOL) {
                    pool.add(p);
                }
                continue;
            }
            p.vy += p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.kind == DUST) {
                p.vx *= dustDrag;
            }
        }
    }

    public void draw(Painter g) {
        for (int i = 0; i < list.size(); i++) {
            P p = list.get(i);
            float t = p.life / p.max;
            int a = (int) (255 * Math.min(1f, t * 1.6f));
            if (p.kind == RING) {
                g.line.setColor(Painter.withAlpha(p.color, a));
                g.line.setStrokeWidth(3f + 5f * (1 - t));
                g.c.drawCircle(p.x, p.y, p.size * (1.15f - t), g.line);
            } else if (p.kind == TEXT) {
                g.size(p.size);
                g.textCenter(p.label, p.x, p.y, Painter.withAlpha(p.color, a));
            } else if (p.kind == NUMBER) {
                numberLabel.clear().append('-').append(p.number);
                g.size(p.size);
                g.textCenter(numberLabel, p.x, p.y, Painter.withAlpha(p.color, a));
            } else if (p.kind == BLOOD) {
                g.circle(p.x, p.y, p.size * 0.7f, Painter.withAlpha(p.color, a));
            } else {
                g.circle(p.x, p.y, p.size * (p.kind == DUST ? (2f - t) : 1f),
                        Painter.withAlpha(p.color, a));
            }
        }
        g.reset();
    }
}
