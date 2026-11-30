package com.arena.duelist;

/** Offline football simulation. Independent from combat damage and round state. */
public final class Football {
    static final float WIDTH = 1400f;
    static final float FLOOR = 640f;
    static final float CEILING = 180f;
    static final float GOAL_TOP = 470f;
    static final float RADIUS = 22f;
    float x, y, vx, vy, angle;
    private final float[] kickTimers = new float[4];
    private boolean scored;

    void reset() {
        x = WIDTH / 2f;
        y = FLOOR - RADIUS - 85f;
        vx = vy = angle = 0f;
        for (int i = 0; i < kickTimers.length; i++) kickTimers[i] = 0f;
        scored = false;
    }

    /** Returns the scoring player index, or -1. A goal can only be emitted once. */
    int update(float dt, Fighter[] players) {
        if (scored || dt <= 0f) return -1;
        int steps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
        float h = dt / steps;
        for (int step = 0; step < steps; step++) {
            for (int i = 0; i < kickTimers.length; i++) kickTimers[i] = Math.max(0f, kickTimers[i] - h);
            float prevY = y;
            vy += 1150f * h;
            vx *= (float) Math.exp(-0.20f * h);
            x += vx * h;
            y += vy * h;
            angle += vx * h / RADIUS;
            if (y + RADIUS > FLOOR) {
                y = FLOOR - RADIUS;
                vy = -Math.abs(vy) * 0.70f;
                if (Math.abs(vy) < 35f) vy = 0f;
                vx *= (float) Math.exp(-1.3f * h);
            }
            if (y - RADIUS < CEILING) {
                y = CEILING + RADIUS;
                vy = Math.abs(vy) * 0.8f;
            }
            // If the ball is already inside a goal mouth below the bar and rises
            // into the underside of the crossbar, bounce it downward off the bar
            // instead of teleporting it horizontally out to x = RADIUS.
            if (prevY - RADIUS >= GOAL_TOP && y - RADIUS < GOAL_TOP
                    && (x < RADIUS || x > WIDTH - RADIUS)) {
                y = GOAL_TOP + RADIUS;
                vy = Math.abs(vy) * 0.75f;
            } else if (y - RADIUS < GOAL_TOP && y + RADIUS > GOAL_TOP) {
                // Circular goalpost-corner deflection at (0, GOAL_TOP) and (WIDTH, GOAL_TOP).
                float postX = x < WIDTH * 0.5f ? 0f : WIDTH;
                float cdx = x - postX;
                float cdy = y - GOAL_TOP;
                float cdistSq = cdx * cdx + cdy * cdy;
                if (cdistSq < RADIUS * RADIUS && cdistSq > 0.0001f) {
                    float cdist = (float) Math.sqrt(cdistSq);
                    float cnx = cdx / cdist;
                    float cny = cdy / cdist;
                    x = postX + cnx * RADIUS;
                    y = GOAL_TOP + cny * RADIUS;
                    float vn = vx * cnx + vy * cny;
                    if (vn < 0f) {
                        vx -= 1.75f * vn * cnx;
                        vy -= 1.75f * vn * cny;
                    }
                }
            }
            // Entire ball must enter below the crossbar. Side walls above it bounce.
            if (y - RADIUS >= GOAL_TOP) {
                if (x + RADIUS < 0f) { scored = true; return 1; }
                if (x - RADIUS > WIDTH) { scored = true; return 0; }
            } else if (x < RADIUS) {
                x = RADIUS;
                vx = Math.abs(vx) * 0.8f;
            } else if (x > WIDTH - RADIUS) {
                x = WIDTH - RADIUS;
                vx = -Math.abs(vx) * 0.8f;
            }
            // Resolve the ball against every player without letting the array
            // order decide the outcome. Writing the separation and the kick
            // inside the loop made index 1 the last writer: whenever both
            // fighters touched the ball in the same substep the ball left along
            // P2's aim, whichever side P2 was standing on (measured). The
            // separation, the rebound and the kick are gathered first and
            // applied once, so only the geometry decides.
            //
            // One player on the ball kicks it exactly like before. Two players
            // on the ball are contesting it: it is carried by how deep it sits
            // inside each of them, so the player winning the shove moves it and
            // a dead heat holds it still instead of handing it to one side. A
            // kick timer never decides a contest.
            float vx0 = vx, vy0 = vy;
            float pushX = 0f, pushY = 0f, impulseX = 0f, impulseY = 0f;
            float wantVx = 0f, wantWeight = 0f;
            float singleVx = 0f, singleVy = 0f;
            boolean singleKicks = false;
            int touchers = 0, touchMask = 0;
            for (int i = 0; i < Math.min(kickTimers.length, players.length); i++) {
                Fighter f = players[i];
                if (f == null || f.dead) continue;
                float cx = f.x;
                float cy = Math.max(f.y - 40f, Math.min(f.y + Fighter.FEET - 12f, y));
                float dx = x - cx, dy = y - cy;
                float distance = (float) Math.sqrt(dx * dx + dy * dy);
                float minDistance = RADIUS + 20f;
                if (distance >= minDistance) continue;
                float nx = distance > 0.001f ? dx / distance : (i == 0 ? 1f : -1f);
                float ny = distance > 0.001f ? dy / distance : 0f;
                float penetration = Math.max(0.0001f, minDistance - distance);
                touchers++;
                touchMask |= 1 << i;
                pushX += nx * penetration;
                pushY += ny * penetration;
                float normalSpeed = (vx0 - f.vx) * nx + (vy0 - f.vy) * ny;
                if (normalSpeed < 0f) {
                    impulseX -= 1.6f * normalSpeed * nx;
                    impulseY -= 1.6f * normalSpeed * ny;
                }
                float dir = Math.abs(f.aimX) > 0.2f ? Math.signum(f.aimX) : f.facing;
                float kickVx = dir * (480f + Math.min(200f, Math.abs(f.vx) * 0.5f));
                float kickVy = -260f + Math.min(0f, f.aimY) * 250f;
                wantVx += kickVx * penetration;
                wantWeight += penetration;
                if (touchers == 1 && kickTimers[i] <= 0f) {
                    singleKicks = true;
                    singleVx = kickVx;
                    singleVy = kickVy;
                    kickTimers[i] = 0.24f;
                }
            }
            if (touchers > 0) {
                x += pushX / touchers;
                y += pushY / touchers;
                impulseX /= touchers;
                impulseY /= touchers;
            }
            vx = vx0 + impulseX;
            vy = vy0 + impulseY;
            if (touchers == 1 && singleKicks) {
                vx = singleVx;
                vy = singleVy;
            } else if (touchers >= 2) {
                // Contested: the horizontal shove is what the two players are
                // fighting over. The vertical hop of a clean kick is not
                // re-applied here, or a scrum would keep the ball airborne.
                vx = wantVx / wantWeight;
                for (int i = 0; i < Math.min(kickTimers.length, players.length); i++) {
                    if ((touchMask & (1 << i)) != 0) kickTimers[i] = 0.24f;
                }
            }
            vx = Math.max(-1400f, Math.min(1400f, vx));
            vy = Math.max(-1400f, Math.min(1400f, vy));
        }
        return -1;
    }

    /** Release skill is a directional power kick, only when the ball is in reach. */
    boolean powerKick(Fighter f, float dx, float dy) {
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float bx = x - f.x, by = y - (f.y + 15f);
        if (scored || len < 0.35f || bx * bx + by * by > 150f * 150f) return false;
        vx = dx / len * 1200f;
        vy = dy / len * 850f - 160f;
        if (f.id >= 0 && f.id < kickTimers.length) {
            kickTimers[f.id] = 0.3f;
        }
        return true;
    }

    void draw(Painter g) {
        g.stroke(WIDTH / 2f, CEILING, WIDTH / 2f, FLOOR, 3f, 0x55FFFFFF);
        g.line.setColor(0x55FFFFFF);
        g.line.setStrokeWidth(3f);
        g.c.drawCircle(WIDTH / 2f, FLOOR, 115f, g.line);
        for (int side = 0; side < 2; side++) {
            float gx = side == 0 ? -65f : WIDTH;
            int color = side == 0 ? 0xFF4D9BFF : 0xFFFF6B8A;
            g.rect(gx, GOAL_TOP, 65f, FLOOR - GOAL_TOP, 0x22FFFFFF);
            for (float yy = GOAL_TOP; yy <= FLOOR; yy += 20f)
                g.stroke(gx, yy, gx + 65f, yy, 1f, 0x66FFFFFF);
            for (float xx = gx; xx <= gx + 65f; xx += 16f)
                g.stroke(xx, GOAL_TOP, xx, FLOOR, 1f, 0x66FFFFFF);
            g.stroke(gx, GOAL_TOP, gx + 65f, GOAL_TOP, 7f, color);
            g.stroke(side == 0 ? gx : gx + 65f, GOAL_TOP,
                    side == 0 ? gx : gx + 65f, FLOOR, 5f, color);
        }
        g.circle(x, FLOOR - 2f, 20f, 0x33000000);
        g.c.save();
        g.c.translate(x, y);
        g.c.rotate((float) Math.toDegrees(angle));
        g.circle(0, 0, RADIUS + 2f, 0xFF182332);
        g.circle(0, 0, RADIUS, 0xFFF8FBFF);
        g.circle(0, 0, 8f, 0xFF182332);
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            float px = (float) Math.cos(a) * 18f, py = (float) Math.sin(a) * 18f;
            g.stroke(0, 0, px, py, 2f, 0xFF182332);
            g.circle(px, py, 5f, 0xFF182332);
        }
        g.c.restore();
        g.reset();
    }
}
