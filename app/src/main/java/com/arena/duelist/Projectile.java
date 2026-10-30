package com.arena.duelist;

import android.graphics.RectF;

/** A flying weapon: kunai, arrow, bolt, bomb, boomerang. */
public final class Projectile {

    public float x, y, vx, vy, r;
    /** Previous sample position, used for continuous collision checks. */
    public float prevX, prevY;
    public float damage, knock;
    public float life;
    public int color, owner, special;
    public float angle, spin;
    public boolean dead;
    public boolean returning;
    public final int weapon;
    public float timer;
    /** Boomerangs survive a hit: cap them to one hit per pass, two per throw. */
    public int hitCount;
    public boolean hitThisPass;
    /** Tracks last fighter pierced by a laser lance so one beam hits each rival at most once. */
    public int lastHitId = -1;
    /** Cooldown after hopping through a stage portal pair so shots never ping-pong infinitely. */
    public float portalCd;
    /** Cooldown after bouncing off an arena shock bumper. */
    public float bumperCd;
    /** Surface ricochet count for Chakram Rings (special == 15, bounces up to 3 times). */
    public int bounceCount;
    /** Elemental bolt variant for Spell Grimoire (0 = Fire, 1 = Frost, 2 = Volt). */
    public int elemKind;
    /** Fire cadence timer for deployed Engi Wrench Auto-Turret drones (special == 13). */
    public float turretFireCd;
    /** True when spawned by a charged Special Skill (unlocks enhanced homing/yank/splash). */
    public boolean skillShot;
    /** True after a melee weapon has deflected/parried this projectile. */
    public boolean deflected;
    /** v0.4.0 F2: a near-miss spark is emitted at most once per projectile. */
    public boolean grazeDone;
    /** A hostile trajectory creates at most one readability warning. */
    public boolean warningDone;
    /** Mutable strength left for hostile projectile clashes (one through four). */
    public int clashPower;
    /** Spawn-time class, including the capped skill-shot bonus. */
    public int clashMaxPower;
    /** Solid, piercing, returning, tethered, volatile, absorbing or phasing. */
    public int clashBehavior;
    /** None, fire, frost or volt; cycling spell shots refine this at spawn time. */
    public int clashElement;
    /** Chemical/material/energy reaction applied after hitting a fighter. */
    public int impactProperty;
    /** Prevents a just-retracted returning/tethered shot re-clashing while overlapping. */
    public float clashCooldown;
    /** Earliest non-projectile contact for this frame; populated by Game's clash pre-pass. */
    float clashWorldT = Float.MAX_VALUE;

    public Projectile(int weapon, int owner, float x, float y, float vx, float vy) {
        Weapons.Def d = Weapons.DEFS[weapon];
        this.weapon = weapon;
        this.owner = owner;
        this.x = x;
        this.y = y;
        this.prevX = x;
        this.prevY = y;
        this.vx = vx;
        this.vy = vy;
        this.damage = d.damage;
        this.knock = d.knock;
        this.color = d.color;
        this.special = d.special;
        this.r = special == 1 ? 16f
                : (special == 11 || special == 14 || special == 19 ? 13.5f
                : (special == 7 || special == 9 || special == 10 || special == 15 || special == 18 || special == 20 ? 12f
                : (special == 4 || special == 16 || special == 17 || special == 21 ? 11.5f
                : (special >= 5 ? 10f : 9f))));
        this.life = special == 4 ? 0.62f
                : (special == 14 ? 0.78f
                : (special == 10 ? 1.45f
                : (special == 11 ? 1.15f
                : (special == 8 || special == 12 ? 1.4f
                : (special == 21 ? 1.8f
                : (special == 19 || special == 20 ? 2.4f
                : (special == 15 || special == 18 ? 2.5f
                : (special == 9 ? 2.7f : 4f)))))))); // seconds, not frames: behaviour must not change with FPS
        this.angle = (float) Math.atan2(vy, vx);
        this.spin = weapon == Weapons.CARDS || special == 10 || special == 15 ? 34f
                : ((special == 3 || special == 7 || special == 18) ? 24f : 0f);
        configureClashTraits();
    }

    /** Re-read spawn metadata after skill/element variants have been assigned. */
    public void configureClashTraits() {
        clashMaxPower = Math.min(4, Weapons.clashPower(weapon) + (skillShot ? 1 : 0));
        clashPower = clashMaxPower;
        clashBehavior = Weapons.clashBehavior(weapon);
        clashElement = Weapons.clashElement(weapon);
        impactProperty = Weapons.impactProperty(weapon, elemKind);
        if (weapon == Weapons.GRIMOIRE) {
            clashElement = elemKind == 0 ? Weapons.ELEMENT_FIRE
                    : (elemKind == 1 ? Weapons.ELEMENT_FROST : Weapons.ELEMENT_VOLT);
        } else if (weapon == Weapons.POTION && elemKind == 1) {
            clashElement = Weapons.ELEMENT_FROST;
        }
    }

    public void update(float dt) {
        timer += dt;
        if (clashCooldown > 0f) {
            clashCooldown = Math.max(0f, clashCooldown - dt);
        }
        if (portalCd > 0f) {
            portalCd = Math.max(0f, portalCd - dt);
        }
        if (bumperCd > 0f) {
            bumperCd = Math.max(0f, bumperCd - dt);
        }
        prevX = x;
        prevY = y;
        if (special == 13) {
            // Hovering Auto-Turret Drone gently bobs in place
            y += (float) Math.sin(timer * 6.5f) * 14f * dt;
            life -= dt;
            if (life <= 0f) {
                dead = true;
            }
            return;
        }
        if (special == 1) {
            vy += 900f * dt;
        } else if (special == 18) {
            vy += 460f * dt;
        } else if (special == 19) {
            float spd = (float) Math.hypot(vx, vy);
            if (spd > 1f && spd < 1380f) {
                float mult = Math.min(1380f / spd, 1f + 0.58f * dt);
                vx *= mult;
                vy *= mult;
            }
        } else if (special == 20) {
            vy += 65f * dt;
        } else if (special == 14) {
            vy -= 42f * dt;
            vx *= (float) Math.exp(-0.55f * dt);
        } else if (weapon == Weapons.BOW) {
            vy += 210f * dt;
        } else if (weapon == Weapons.KUNAI) {
            vy += 180f * dt;
        } else if (weapon == Weapons.SHURIKEN) {
            vy += 85f * dt;
        } else if (weapon == Weapons.CROSSBOW) {
            vy += 70f * dt;
        } else if (weapon == Weapons.CHAIN_HOOK) {
            vy += 95f * dt;
        } else if (weapon == Weapons.CARDS || special == 11 || special == 16) {
            vy += 35f * dt;
        }
        x += vx * dt;
        y += vy * dt;
        if (spin != 0f) {
            angle += spin * dt;
        } else if (weapon == Weapons.BOW || weapon == Weapons.KUNAI || weapon == Weapons.CROSSBOW
                || weapon == Weapons.CHAIN_HOOK || weapon == Weapons.ICE_STAFF
                || weapon == Weapons.LASER_GUN || weapon == Weapons.SNIPER
                || special == 11 || special == 16 || special == 17
                || special == 19 || special == 20 || special == 21) {
            angle = (float) Math.atan2(vy, vx);
        }
        life -= dt;
        if (life <= 0f) {
            dead = true;
        }
    }

    /** First segment parameter in [0, 1] that enters a circle, or -1 on a miss. */
    static float segmentCircleEntry(float x0, float y0, float x1, float y1,
                                    float cx, float cy, float radius) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float fx = x0 - cx;
        float fy = y0 - cy;
        float c = fx * fx + fy * fy - radius * radius;
        if (c <= 0f) {
            return 0f;
        }
        float a = dx * dx + dy * dy;
        if (a < 0.00001f) {
            return -1f;
        }
        float b = 2f * (fx * dx + fy * dy);
        float discriminant = b * b - 4f * a * c;
        if (discriminant < 0f) {
            return -1f;
        }
        float entry = (-b - (float) Math.sqrt(discriminant)) / (2f * a);
        return entry >= 0f && entry <= 1f ? entry : -1f;
    }

    /** First segment parameter that touches a rectangle expanded by padding. */
    static float segmentRectEntry(RectF rect, float x0, float y0, float x1, float y1,
                                  float padding) {
        float left = rect.left - padding;
        float right = rect.right + padding;
        float top = rect.top - padding;
        float bottom = rect.bottom + padding;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float enter = 0f;
        float exit = 1f;

        if (Math.abs(dx) < 0.00001f) {
            if (x0 < left || x0 > right) {
                return -1f;
            }
        } else {
            float a = (left - x0) / dx;
            float b = (right - x0) / dx;
            if (a > b) {
                float swap = a;
                a = b;
                b = swap;
            }
            enter = Math.max(enter, a);
            exit = Math.min(exit, b);
            if (enter > exit) {
                return -1f;
            }
        }

        if (Math.abs(dy) < 0.00001f) {
            if (y0 < top || y0 > bottom) {
                return -1f;
            }
        } else {
            float a = (top - y0) / dy;
            float b = (bottom - y0) / dy;
            if (a > b) {
                float swap = a;
                a = b;
                b = swap;
            }
            enter = Math.max(enter, a);
            exit = Math.min(exit, b);
            if (enter > exit) {
                return -1f;
            }
        }
        return enter <= 1f && exit >= 0f ? Math.max(0f, enter) : -1f;
    }
}
