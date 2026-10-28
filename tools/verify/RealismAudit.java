import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * v0.4.0 realism invariants.
 *
 * Proves the weapon-family matrix covers all 50 weapons exactly once, that the
 * spring rig converges to the AUTHORITATIVE combat angle inside every hit
 * window (so contact maths never changes), that realism OFF is a perfect
 * no-op, and that no state can drift to NaN/Infinity under long play.
 */
public final class RealismAudit {

    static int checks, fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }

    static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    public static void main(String[] args) {
        // 1. All 50 weapons resolve to exactly one valid family.
        boolean[] seen = new boolean[CombatFeel.FAMILIES];
        int[] per = new int[CombatFeel.FAMILIES];
        boolean allValid = true;
        for (int w = 0; w < Weapons.COUNT; w++) {
            int f = CombatFeel.familyOf(w);
            if (f < 0 || f >= CombatFeel.FAMILIES) {
                allValid = false;
                System.out.println("  weapon " + w + " -> invalid family " + f);
            } else {
                seen[f] = true;
                per[f]++;
            }
            if (Weapons.DEFS[w].type != Weapons.MELEE && f != CombatFeel.FAM_RANGED) {
                allValid = false;
            }
            if (Weapons.DEFS[w].type != Weapons.MELEE) continue;
        }
        check("all " + Weapons.COUNT + " weapons map to one valid family",
                allValid && Weapons.COUNT == 50, "count=" + Weapons.COUNT);
        boolean allFamilies = true;
        for (int f = 0; f < CombatFeel.FAMILIES; f++) {
            if (!seen[f] || per[f] == 0) allFamilies = false;
        }
        StringBuilder dist = new StringBuilder();
        for (int f = 0; f < CombatFeel.FAMILIES; f++) {
            if (f > 0) dist.append(' ');
            dist.append(CombatFeel.FAMILY_NAMES[f]).append('=').append(per[f]);
        }
        check("all 8 families are reachable", allFamilies, dist.toString());
        check("familyOf is total for out-of-range ids",
                CombatFeel.familyOf(-1) == CombatFeel.FAM_CUT
                        && CombatFeel.familyOf(9999) == CombatFeel.FAM_CUT, "");

        // 2. Mass is physical, finite and monotonic-ish for all weapons.
        boolean massOk = true;
        float minM = Float.MAX_VALUE, maxM = Float.MIN_VALUE;
        for (int w = 0; w < Weapons.COUNT; w++) {
            float m = CombatFeel.massOf(w);
            if (!finite(m) || m <= 0f || m > 6f) massOk = false;
            minM = Math.min(minM, m);
            maxM = Math.max(maxM, m);
        }
        check("derived mass is finite and bounded for all 50 weapons", massOk,
                String.format("%.2f..%.2f", minM, maxM));
        check("massOf tolerates invalid ids", finite(CombatFeel.massOf(-5))
                && finite(CombatFeel.massOf(Weapons.COUNT + 7)), "");

        // 3. The hard rule: inside the hit window visualAngle == combatAngle.
        // Drive every weapon through a full swing with a realistic dt and a
        // rotating authoritative angle; assert exact equality when active.
        boolean exactActive = true;
        boolean boundedOutside = true;
        boolean noNaN = true;
        float worstOutside = 0f;
        int activeSamples = 0;
        for (int w = 0; w < Weapons.COUNT; w++) {
            CombatFeel.Rig r = new CombatFeel.Rig();
            r.reset();
            float angle = 0f;
            for (int step = 0; step < 90; step++) {
                float progress = step / 89f;
                boolean attacking = step >= 5 && step < 80;
                boolean active = attacking && progress > 0.30f && progress < 0.70f;
                angle += 0.085f * (attacking ? 1f : -0.35f);
                r.update(1f / 60f, w, angle, attacking, progress, active,
                        true, false, 120f, false, true);
                if (!finite(r.visualAngle) || !finite(r.springOffset)
                        || !finite(r.arcOffset) || !finite(r.flex)
                        || !finite(r.hip) || !finite(r.wrist) || !finite(r.tipSpeed)) {
                    noNaN = false;
                }
                if (active) {
                    activeSamples++;
                    if (r.visualAngle != angle) exactActive = false;
                } else {
                    float dev = Math.abs(r.visualAngle - angle);
                    worstOutside = Math.max(worstOutside, dev);
                    if (dev > 0.3501f) boundedOutside = false;
                }
            }
        }
        check("visual blade angle is EXACT inside every melee hit window",
                exactActive, "samples=" + activeSamples);
        check("visual deviation outside the hit window stays bounded",
                boundedOutside, String.format("max=%.3f rad", worstOutside));
        check("rig never produces NaN/Infinity across 50 x 90 frames", noNaN, "");

        // 4. Realism OFF is a perfect no-op at every phase of the swing.
        boolean offExact = true;
        CombatFeel.Rig off = new CombatFeel.Rig();
        off.reset();
        for (int step = 0; step < 240; step++) {
            float a = (float) (step * 0.11);
            boolean attacking = (step % 40) < 26;
            float progress = (step % 40) / 39f;
            off.update(1f / 60f, Weapons.KATANA, a, attacking, progress,
                    false, true, (step % 80) < 40, -90f, false, false);
            if (off.visualAngle != a) offExact = false;
        }
        check("REALISM: OFF is an exact visual no-op", offExact, "");

        // 5. Anticipation/follow-through differs by family, i.e. the sword
        // really does move differently from the hammer or the spear.
        float[] peak = new float[CombatFeel.FAMILIES];
        int[] famWeapon = { Weapons.SWORD, Weapons.KATANA, Weapons.BLINK_DAGGER,
                Weapons.SPEAR, Weapons.HAMMER, Weapons.FLAIL,
                Weapons.DUAL_SABERS, Weapons.BOW };
        for (int f = 0; f < CombatFeel.FAMILIES; f++) {
            CombatFeel.Rig r = new CombatFeel.Rig();
            r.reset();
            for (int step = 0; step < 60; step++) {
                float progress = step / 59f;
                float a = progress * 1.4f;
                r.update(1f / 60f, famWeapon[f], a, true, progress,
                        false, true, false, 0f, false, true);
                peak[f] = Math.max(peak[f], Math.abs(r.arcOffset));
            }
        }
        boolean distinct = true;
        for (int a = 0; a < CombatFeel.FAMILIES; a++) {
            for (int b = a + 1; b < CombatFeel.FAMILIES; b++) {
                if (Math.abs(peak[a] - peak[b]) < 0.0005f) distinct = false;
            }
        }
        check("all 8 families produce distinct anticipation arcs", distinct,
                "overhead=" + String.format("%.3f", peak[CombatFeel.FAM_OVERHEAD])
                        + " thrust=" + String.format("%.3f", peak[CombatFeel.FAM_THRUST]));

        // 6. Impact bite decelerates the blade; whiff overshoots it (G5).
        CombatFeel.Rig bite = new CombatFeel.Rig();
        bite.reset();
        bite.update(1f / 60f, Weapons.SWORD, 0f, true, 0.1f, false, true, false, 0f, false, true);
        bite.update(1f / 60f, Weapons.SWORD, 0.6f, true, 0.4f, false, true, false, 0f, false, true);
        float velBefore = bite.angVel;
        bite.onHit(2f, 1f);
        boolean biteWorks = bite.bite > 0f && Math.abs(velBefore) > 0.01f && Math.abs(bite.angVel) < Math.abs(velBefore);
        check("landed hit bites and decelerates the blade", biteWorks,
                "angVel " + String.format("%.3f", velBefore) + " -> "
                        + String.format("%.3f", bite.angVel));
        CombatFeel.Rig whiff = new CombatFeel.Rig();
        whiff.reset();
        whiff.update(1f / 60f, Weapons.HAMMER, 0f, true, 0.1f, false, true, false, 0f, false, true);
        whiff.update(1f / 60f, Weapons.HAMMER, 0.6f, true, 0.4f, false, true, false, 0f, false, true);
        float whiffBefore = whiff.angVel;
        whiff.onWhiff();
        check("whiff carries the swing through instead of arresting it",
                whiff.whiff > 0f && Math.abs(whiffBefore) > 0.01f
                        && Math.abs(whiff.angVel) > Math.abs(whiffBefore), "");

        // 7. Never-repeat variants (B5): no two consecutive reactions equal.
        CombatFeel cf = new CombatFeel();
        cf.resetMatch();
        boolean noRepeat = true;
        int prev = -1;
        for (int i = 0; i < 200; i++) {
            cf.onHit(0, 1, 5f, 1f, 0f, Weapons.SWORD, false, false, 0f, 0f);
            if (cf.reactionVariant == prev) noRepeat = false;
            prev = cf.reactionVariant;
        }
        check("consecutive hit reactions never repeat", noRepeat, "200 hits");
        CombatFeel.Rig vr = new CombatFeel.Rig();
        vr.reset();
        boolean noVariantRepeat = true;
        int pv = -1;
        for (int i = 0; i < 40; i++) {
            vr.onSwingStart(Weapons.KATANA);
            int v = vr.variant;
            if (v == pv) noVariantRepeat = false;
            pv = v;
        }
        check("consecutive swing variants never repeat", noVariantRepeat, "40 swings");
        boolean perVictim = true;
        int previous = -1;
        CombatFeel multi = new CombatFeel();
        for (int i = 0; i < 100; i++) {
            multi.onHit(0, 1, 7f, 1f, 0f, Weapons.SWORD, false, false, 0f, 0f);
            int v = multi.rigs[1].reactionVariant;
            if (v == previous) perVictim = false;
            previous = v;
            multi.rigs[1].onSwingStart(Weapons.KATANA);
            multi.onHit(0, 2, 7f, 1f, 0f, Weapons.SWORD, false, false, 0f, 0f);
        }
        check("per-fighter hit variants never repeat, even when other fighters hit", perVictim, "100 hits");
        CombatFeel clash = new CombatFeel();
        clash.onClash(0, 1, 1f, 2f, 5f, 10f, 1f);
        check("clashing blades recoil in opposing mass-weighted directions",
                clash.rigs[0].flexVel < 0f && clash.rigs[1].flexVel > 0f
                        && Math.abs(clash.rigs[0].flexVel) > Math.abs(clash.rigs[1].flexVel), "");

        // 8. Determinism: two engines fed identical events end identical.
        CombatFeel a = new CombatFeel();
        CombatFeel b = new CombatFeel();
        a.resetMatch();
        b.resetMatch();
        for (int i = 0; i < 100; i++) {
            a.onHit(i % 2, (i + 1) % 2, 4f + i % 9, i % 2 == 0 ? 1f : -1f,
                    0f, i % Weapons.COUNT, i % 7 == 0, false, i * 3f, i * 2f);
            b.onHit(i % 2, (i + 1) % 2, 4f + i % 9, i % 2 == 0 ? 1f : -1f,
                    0f, i % Weapons.COUNT, i % 7 == 0, false, i * 3f, i * 2f);
            a.update(1f / 60f);
            b.update(1f / 60f);
        }
        boolean deterministic = a.heat == b.heat && a.hitTier == b.hitTier
                && a.markT[0] == b.markT[0] && a.seed() == b.seed();
        check("feel engine is deterministic and self-contained", deterministic, "");

        // 9. Real Fighter integration: angle AND the drawn origin must be the
        // actual authoritative hit segment, not just matching angles at two
        // different hands. Copying visual joints must not mutate body joints.
        try {
            Fighter fighter = new Fighter(0, "P1", 600f, 350f, false);
            CombatFeel engine = new CombatFeel();
            fighter.feel = engine;
            fighter.feelRig = engine.rigs[0];
            fighter.reset(600f, 350f);
            fighter.giveWeapon(Weapons.SWORD);
            fighter.spawnT = 0f;
            fighter.startAttack();
            Method vx = Fighter.class.getDeclaredMethod("visualJointsX", float[].class);
            Method vy = Fighter.class.getDeclaredMethod("visualJointsY", float[].class);
            vx.setAccessible(true); vy.setAccessible(true);
            boolean handAligned = true, tipAligned = true, bodyUntouched = true;
            int samples = 0;
            for (int i = 0; i < 45; i++) {
                fighter.update(1f / 60f, Maps.ALL[0], true, false);
                if (fighter.body == null) continue;
                float[] beforeX = fighter.body.x.clone();
                float[] beforeY = fighter.body.y.clone();
                float[] jx = (float[]) vx.invoke(fighter, (Object) fighter.body.x);
                float[] jy = (float[]) vy.invoke(fighter, (Object) fighter.body.y);
                handAligned &= jx[Ragdoll.HAND_R] == fighter.handX()
                        && jy[Ragdoll.HAND_R] == fighter.handY()
                        && jx[Ragdoll.HAND_L] == fighter.offHandX()
                        && jy[Ragdoll.HAND_L] == fighter.offHandY();
                for (int j = 0; j < Ragdoll.N; j++) {
                    bodyUntouched &= beforeX[j] == fighter.body.x[j] && beforeY[j] == fighter.body.y[j];
                }
                if (fighter.meleeActive() || fighter.activeBladeParry()) {
                    samples++;
                    tipAligned &= fighter.visualAngle() == fighter.currentWeaponAngle()
                            && Math.abs(fighter.visualTipX() - fighter.tipX()) < 0.001f
                            && Math.abs(fighter.visualTipY() - fighter.tipY()) < 0.001f;
                }
            }
            check("rendered hands stay on the authoritative weapon origins", handAligned, "");
            check("rendered blade endpoints match real contact during attack/parry",
                    samples > 0 && tipAligned, "contact samples=" + samples);
            check("visual joint copies never mutate the simulation skeleton", bodyUntouched, "");
            float[] beforeX = fighter.body.x.clone();
            float[] beforeY = fighter.body.y.clone();
            fighter.onGround = true;
            fighter.attacking = true;
            fighter.attackT = fighter.attackDur; // anticipation, not an active hit
            fighter.feelRig.hasSupport = true;
            fighter.feelRig.supportLeft = fighter.x - 5f;
            fighter.feelRig.supportRight = fighter.x + 5f;
            fighter.feelRig.supportTop = fighter.y + Fighter.FEET;
            fighter.feelRig.plant = 1f;
            float[] plantedX = (float[]) vx.invoke(fighter, (Object) fighter.body.x);
            float[] plantedY = (float[]) vy.invoke(fighter, (Object) fighter.body.y);
            boolean plant = plantedX[Ragdoll.FOOT_L] >= fighter.feelRig.supportLeft
                    && plantedX[Ragdoll.FOOT_L] <= fighter.feelRig.supportRight
                    && plantedX[Ragdoll.FOOT_R] >= fighter.feelRig.supportLeft
                    && plantedX[Ragdoll.FOOT_R] <= fighter.feelRig.supportRight
                    && Math.abs(plantedY[Ragdoll.FOOT_L] - (fighter.feelRig.supportTop - 1f)) < 0.001f;
            for (int j = 0; j < Ragdoll.N; j++) {
                plant &= beforeX[j] == fighter.body.x[j] && beforeY[j] == fighter.body.y[j];
            }
            check("visual foot plant respects a flat ledge without moving hitboxes", plant, "");
        } catch (Exception e) {
            check("Fighter visual-contact integration", false, e.toString());
        }

        // 10. Thousands of variable-dt seeded frames for all weapons, with
        // active-window equality, finite values and <20-degree deviations.
        java.util.Random seeded = new java.util.Random(873L);
        boolean longFinite = true, longBounded = true, longActive = true;
        for (int w = 0; w < Weapons.COUNT; w++) {
            CombatFeel.Rig r = new CombatFeel.Rig();
            for (int i = 0; i < 10000; i++) {
                float dt = i % 3 == 0 ? 1f / 30f : i % 3 == 1 ? 1f / 60f : 1f / 120f;
                float angle = (float) Math.sin(i * 0.031f + w) * 2.8f;
                float progress = (i % 90) / 89f;
                boolean attacking = i % 110 < 90;
                boolean active = attacking && progress > 0.30f && progress < 0.70f;
                if (i % 83 == 0) r.onHit(1f + seeded.nextFloat(), i % 2 == 0 ? -1f : 1f);
                if (i % 149 == 0) r.onWhiff();
                r.update(dt, w, angle, attacking, progress, active, i % 5 != 0,
                        i % 101 < 15, 120f, false, true);
                longFinite &= finite(r.visualAngle) && finite(r.flex) && finite(r.wrist)
                        && finite(r.hip) && finite(r.tipSpeed);
                longBounded &= Math.abs(r.visualAngle - angle) <= 0.3501f
                        && Math.abs(r.flex) <= 0.3001f;
                if (active) longActive &= r.visualAngle == angle;
            }
        }
        check("50 weapons survive 10,000 seeded frames each without NaN", longFinite, "500,000 updates");
        check("spring and blade flex remain bounded under variable dt", longBounded, "deviation <20 degrees");
        check("seeded active frames remain exactly aligned", longActive, "");

        // 11. Heavy and light weapons in the same family, driven identically:
        // more mass must produce more lag, not a faster spring response.
        CombatFeel.Rig heavy = new CombatFeel.Rig(), light = new CombatFeel.Rig();
        float heavyMass = CombatFeel.massOf(Weapons.HAMMER), lightMass = CombatFeel.massOf(Weapons.WRENCH);
        for (int i = 0; i < 8; i++) {
            float a0 = i * 0.015f;
            heavy.update(1f / 60f, Weapons.HAMMER, a0, false, 0f, false, true, false, 0f, false, true);
            light.update(1f / 60f, Weapons.WRENCH, a0, false, 0f, false, true, false, 0f, false, true);
        }
        check("heavier same-family weapon has greater inertial lag",
                heavyMass > lightMass && Math.abs(heavy.springOffset) > Math.abs(light.springOffset),
                String.format("mass %.2f/%.2f, lag %.3f/%.3f", heavyMass, lightMass,
                        Math.abs(heavy.springOffset), Math.abs(light.springOffset)));

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
