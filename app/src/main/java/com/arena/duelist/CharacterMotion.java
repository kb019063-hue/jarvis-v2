package com.arena.duelist;

/**
 * Character-specific presentation, layered on COPIES of the existing body.
 * No state here drives movement, hitboxes, weapon origins, AI, or match rules.
 * The old fighter is kept as Classic; selecting an archetype does not change
 * the player's separately chosen colors, headgear, back gear or weapons.
 */
public final class CharacterMotion {
    private CharacterMotion() { }

    public static final int CLASSIC = 0;
    public static final int EVERYDAY = 1;
    public static final int TRAINED = 2;
    public static final int NINJA = 3;
    public static final int COUNT = 4;
    public static final String[] NAMES = { "CLASSIC", "EVERYDAY", "TRAINED", "NINJA" };

    public static int valid(int value) {
        return value >= 0 && value < COUNT ? value : CLASSIC;
    }

    private static float clamp(float x, float lo, float hi) {
        return Math.max(lo, Math.min(hi, x));
    }

    private static float approach(float value, float target, float rate, float dt) {
        float step = Math.max(0f, dt) * rate;
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    /** One preallocated, cosmetic-only rig per fighter. */
    public static final class Rig {
        private float run;
        private float air;
        private float rise;
        private float travel;
        private float ease = 1f;

        public void reset() {
            run = air = rise = travel = 0f;
            ease = 1f;
        }

        /** Smooth the presentation only; the fighter's velocity is never changed. */
        public void update(Fighter f, float dt) {
            float step = clamp(dt, 0f, 0.1f);
            float speed = clamp(Math.abs(f.vx) / 260f, 0f, 1f);
            run = approach(run, speed, 5.5f, step);
            air = approach(air, f.onGround ? 0f : 1f, 7f, step);
            float riseTarget = clamp((-f.vy + 120f) / 600f, 0f, 1f);
            rise = approach(rise, riseTarget, 4f, step);
            float travelTarget = clamp(f.vx / 260f, -1f, 1f);
            travel = approach(travel, travelTarget, 6f, step);
            boolean busy = f.attacking || f.shieldOn || f.skillCastT > 0f;
            ease = approach(ease, busy ? 0.45f : 1f, 5f, step);
        }

        /**
         * Refine only the supplied drawing copies. Hand and weapon contact
         * origins are never moved. New foot offsets are capped to two units;
         * combined offsets are capped at 2.5 per axis and disabled for Hover
         * Boots or active contact. Mantle, dodge and ragdoll take priority.
         */
        public void apply(Fighter f, float[] physicalX, float[] physicalY,
                          float[] x, float[] y, boolean contact) {
            if (f.dead || f.down) return;
            int style = valid(f.character);
            float live = clamp(1f - f.limp * 2.5f, 0f, 1f);
            if (f.mantleT > 0f || f.evadeT > 0f) live = 0f;
            if (live <= 0f) {
                constrain(f, physicalX, physicalY, x, y, contact);
                return;
            }
            float sign = f.facing >= 0 ? 1f : -1f;
            float grounded = 1f - air;
            float quiet = 1f - run * grounded;
            float phase = f.walkPhase;
            float cycle = (float) Math.sin(phase);
            float swing = (float) Math.cos(phase);
            float slow = (float) Math.sin(f.anim * 1.8f + f.id * 0.77f);

            // All four get smooth start/stop and landing accents. Their actual
            // movement starts and stops immediately, before these visual blends.
            float lean = travel * (0.8f + run * 0.7f);
            float lower = 0f;
            float armBias = 0f;
            float kneeBias = 0f;
            float airTuck = 0.8f;
            float footScale = 0.65f;
            switch (style) {
                case EVERYDAY:
                    // Upright, relaxed and less guarded, with a loose arm sway.
                    lean += -sign * quiet * 0.9f - travel * run * 0.5f;
                    lower = -0.4f;
                    armBias = -1.1f;
                    kneeBias = -0.6f;
                    airTuck = 0.45f;
                    footScale = 0.75f;
                    break;
                case TRAINED:
                    // Centered guard, economical steps and controlled landings.
                    lean += sign * quiet * 0.8f + travel * run * 1.2f;
                    lower = 1.2f;
                    armBias = 1.6f;
                    kneeBias = 1.2f;
                    airTuck = 1.8f;
                    footScale = 1.0f;
                    break;
                case NINJA:
                    // Low, forward-directed silhouette, quick compact knees and
                    // a stronger aerial tuck. This is not a speed bonus.
                    lean += sign * quiet * 2.0f + travel * run * 3.5f;
                    lower = 2.4f;
                    armBias = 2.8f;
                    kneeBias = 2.4f;
                    airTuck = 3.4f;
                    footScale = 1.5f;
                    break;
                default:
                    break;
            }
            float amount = live * ease;
            float dip = f.onGround ? clamp(f.landSquashT / 0.20f, 0f, 1f) : 0f;
            float landing = (float) Math.sin(dip * Math.PI) * (0.7f + lower * 0.28f);
            float bob = slow * quiet * 0.35f;
            x[Ragdoll.HEAD] += lean * amount;
            x[Ragdoll.CHEST] += lean * 0.62f * amount;
            x[Ragdoll.HIPS] -= lean * 0.12f * amount;
            y[Ragdoll.HEAD] += (lower * (grounded * 0.7f + run * 0.3f) + landing + bob) * amount;
            y[Ragdoll.CHEST] += (lower * 0.55f * grounded + landing * 0.6f + bob * 0.4f) * amount;
            y[Ragdoll.HIPS] += (lower * 0.20f * grounded + landing * 0.2f) * amount;

            // Arms retain their exact grips/weapon contact points: elbow and
            // shoulder shape makes each stance distinct even with two hands on
            // a sword, a ranged aim, or two separate weapons.
            float arm = (armBias * quiet + cycle * run * (0.5f + Math.abs(armBias) * 0.35f)) * amount;
            x[Ragdoll.ELBOW_L] -= sign * arm;
            x[Ragdoll.ELBOW_R] += sign * arm * 0.45f;
            y[Ragdoll.ELBOW_L] += (armBias * 0.5f + swing * run * 0.45f) * amount;
            y[Ragdoll.ELBOW_R] -= armBias * 0.25f * amount;

            // Each style changes the shape of the step, not the physical speed.
            // The ninja's quicker-looking knee recovery never moves a hitbox.
            float quickStep = style == NINJA ? (float) Math.sin(phase * 2f) * run * 1.1f : 0f;
            float leg = (kneeBias * (0.5f + run * 0.5f) + cycle * run * 0.8f) * grounded;
            float tuck = air * rise * airTuck;
            float recovery = style == NINJA ? 3.3f : (style == TRAINED ? 2f
                    : (style == EVERYDAY ? 0.45f : 1f));
            x[Ragdoll.KNEE_L] += sign * (leg + quickStep * grounded + tuck * 0.45f) * amount;
            x[Ragdoll.KNEE_R] += sign * (leg - quickStep * grounded - tuck * 0.25f) * amount;
            y[Ragdoll.KNEE_L] += (landing - tuck
                    - Math.max(0f, swing) * run * grounded * recovery) * amount;
            y[Ragdoll.KNEE_R] += (landing - tuck * 0.55f
                    - Math.max(0f, -swing) * run * grounded * recovery) * amount;

            if (!contact && f.weapon != Weapons.HOVER_BOOTS) {
                // Only alter a swinging foot when grounded, so the supporting
                // foot stays at the existing body's surface position. At most
                // two units of visual-only separation from each physical foot.
                float groundY = f.y + Fighter.FEET;
                float gait = run * grounded * footScale;
                float aerial = air * rise * footScale;
                float leftLift = clamp((groundY - y[Ragdoll.FOOT_L]) / 4f, 0f, 1f);
                float rightLift = clamp((groundY - y[Ragdoll.FOOT_R]) / 4f, 0f, 1f);
                float lf = clamp(sign * (cycle * gait * leftLift + aerial * 0.65f), -2f, 2f) * amount;
                float rf = clamp(sign * (-cycle * gait * rightLift - aerial * 0.45f), -2f, 2f) * amount;
                x[Ragdoll.FOOT_L] += lf;
                x[Ragdoll.FOOT_R] += rf;
                y[Ragdoll.FOOT_L] -= clamp(Math.max(0f, swing) * gait * leftLift + aerial, 0f, 2f) * amount;
                y[Ragdoll.FOOT_R] -= clamp(Math.max(0f, -swing) * gait * rightLift + aerial * 0.5f, 0f, 2f) * amount;
            }
            constrain(f, physicalX, physicalY, x, y, contact);
        }

        /** Bound the COMPLETE active cosmetic layer, including the older rig. */
        private void constrain(Fighter f, float[] physicalX, float[] physicalY,
                               float[] x, float[] y, boolean contact) {
            limit(x, y, physicalX, physicalY, Ragdoll.HEAD, 5f);
            limit(x, y, physicalX, physicalY, Ragdoll.CHEST, 4f);
            limit(x, y, physicalX, physicalY, Ragdoll.HIPS, 3f);
            limit(x, y, physicalX, physicalY, Ragdoll.ELBOW_L, 4f);
            limit(x, y, physicalX, physicalY, Ragdoll.ELBOW_R, 4f);
            limit(x, y, physicalX, physicalY, Ragdoll.KNEE_L, 4f);
            limit(x, y, physicalX, physicalY, Ragdoll.KNEE_R, 4f);
            if (contact || f.weapon == Weapons.HOVER_BOOTS) {
                x[Ragdoll.FOOT_L] = physicalX[Ragdoll.FOOT_L];
                y[Ragdoll.FOOT_L] = physicalY[Ragdoll.FOOT_L];
                x[Ragdoll.FOOT_R] = physicalX[Ragdoll.FOOT_R];
                y[Ragdoll.FOOT_R] = physicalY[Ragdoll.FOOT_R];
            } else {
                limit(x, y, physicalX, physicalY, Ragdoll.FOOT_L, 2.5f);
                limit(x, y, physicalX, physicalY, Ragdoll.FOOT_R, 2.5f);
            }
            // These are always the authoritative grips/projectile origins.
            x[Ragdoll.HAND_L] = physicalX[Ragdoll.HAND_L];
            y[Ragdoll.HAND_L] = physicalY[Ragdoll.HAND_L];
            x[Ragdoll.HAND_R] = physicalX[Ragdoll.HAND_R];
            y[Ragdoll.HAND_R] = physicalY[Ragdoll.HAND_R];
        }

        private void limit(float[] x, float[] y, float[] px, float[] py, int joint, float cap) {
            x[joint] = px[joint] + clamp(x[joint] - px[joint], -cap, cap);
            y[joint] = py[joint] + clamp(y[joint] - py[joint], -cap, cap);
        }
    }
}
