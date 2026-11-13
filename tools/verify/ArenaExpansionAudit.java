import com.arena.duelist.*;
import java.lang.reflect.Field;

/** Verifies expanded curated wings, symmetric stage features and camera culling. */
public final class ArenaExpansionAudit {
    static int checks, fails;
    static void check(String name, boolean ok, String details) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (details.isEmpty() ? "" : "  [" + details + "]"));
    }
    static void call(Object o, String n, Class<?>[] types, Object... args) {
        QualityAudit.call(o, n, types, args);
    }
    static Object invoke(Object o, String n, Class<?>[] types, Object... args) {
        return QualityAudit.invoke(o, n, types, args);
    }
    static Game match(int map) {
        Game g = QualityAudit.boot(1600, 720);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, map);
        call(g, "debugStartFight", new Class<?>[] {});
        return g;
    }
    static Fighter f(Game g) {
        return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 0);
    }
    static boolean near(float a, float b) { return Math.abs(a - b) < 0.01f; }
    static void setFloat(Object o, String name, float n) {
        try { Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); f.setFloat(o, n); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static boolean visible(Game g, float x, float y) {
        return (Boolean) invoke(g, "worldVisible", new Class<?>[] {
                float.class, float.class, float.class, float.class }, x - 1f, y - 1f, x + 1f, y + 1f);
    }

    public static void main(String[] args) {
        float[] oldWidths = { 2200,2100,2400,2200,2300,2000,2400,2400,1900,2400,
                2300,2400,2400,2300,2200,2100,2300,2200,2400,2200,2200,2200,
                2300,2300,2200,2300,2200,2400,2200,2300,2300,2400,2200,2300,2300,2400 };
        int widthFailures = 0, layoutFailures = 0, featureFailures = 0, hazardFailures = 0;
        for (int i = 0; i < Maps.ALL.length; i++) {
            Maps.Arena a = Maps.ALL[i];
            if (!near(a.bounds.width(), oldWidths[i] + 480f)) widthFailures++;
            Maps.Platform floor = a.platforms.get(0);
            Maps.Platform left = a.platforms.get(a.platforms.size() - 2);
            Maps.Platform right = a.platforms.get(a.platforms.size() - 1);
            float floorCenter = floor.r.centerX();
            if (!near(left.r.centerX() + right.r.centerX(), floorCenter * 2f)
                    || !near(left.r.top, right.r.top) || floor.r.top - left.r.top > 140f
                    || floor.r.top - left.r.top < 100f
                    || left.r.left < floor.r.left || right.r.right > floor.r.right
                    || floor.r.left >= a.spawnAx || floor.r.right <= a.spawnBx) layoutFailures++;
            for (Maps.Hazard h : a.hazards) {
                // Hazards must stay out of the spawn lane...
                if (h.r.left < a.spawnBx + 40f && h.r.right > a.spawnAx - 40f) hazardFailures++;
                // ...and hug a physical end of the floor. They used to be
                // asserted strictly OUTSIDE the floor, which is how they ended
                // up as unreachable scenery beside the arena: a pit no walkable
                // ground overlaps can never hurt anybody. They now straddle the
                // edge - part lip you can walk onto, part void - so the real
                // invariant is "anchored to an end, and reachable".
                boolean atLeftEnd = h.r.left <= floor.r.left + 96f;
                boolean atRightEnd = h.r.right >= floor.r.right - 96f;
                if (!atLeftEnd && !atRightEnd) hazardFailures++;
                float reach = Math.min(h.r.right, floor.r.right)
                        - Math.max(h.r.left, floor.r.left);
                if (reach <= 20f) hazardFailures++;
            }
            boolean paired = false;
            switch (i % 6) {
                case 0:
                    if (a.pads.size() >= 2) {
                        Maps.JumpPad l = a.pads.get(a.pads.size() - 2), r = a.pads.get(a.pads.size() - 1);
                        paired = near(l.x + r.x, 2f * floorCenter) && near(l.y, r.y) && near(l.w, r.w);
                    }
                    break;
                case 1:
                    if (a.conveyors.size() >= 2) {
                        Maps.Conveyor l = a.conveyors.get(a.conveyors.size() - 2), r = a.conveyors.get(a.conveyors.size() - 1);
                        paired = near(l.x + l.w * 0.5f + r.x + r.w * 0.5f, 2f * floorCenter)
                                && near(l.y, r.y) && near(l.w, r.w) && near(l.speed, -r.speed) && l.speed > 0f;
                    }
                    break;
                case 2:
                    if (a.pylons.size() >= 2) {
                        Maps.SkillPylon l = a.pylons.get(a.pylons.size() - 2), r = a.pylons.get(a.pylons.size() - 1);
                        paired = near(l.x + r.x, 2f * floorCenter) && near(l.y, r.y);
                    }
                    break;
                case 3:
                    paired = left.isMoving() && right.isMoving() && near(left.ampX, right.ampX)
                            && Math.abs(Math.abs(left.phase - right.phase) - Math.PI) < 0.001;
                    break;
                case 4:
                    if (a.bumpers.size() >= 2) {
                        Maps.Bumper l = a.bumpers.get(a.bumpers.size() - 2), r = a.bumpers.get(a.bumpers.size() - 1);
                        paired = near(l.x + r.x, 2f * floorCenter) && near(l.y, r.y)
                                && near(l.r, r.r) && near(l.bounce, r.bounce);
                    }
                    break;
                case 5:
                    if (a.winds.size() >= 2) {
                        Maps.WindZone l = a.winds.get(a.winds.size() - 2), r = a.winds.get(a.winds.size() - 1);
                        paired = near(l.r.centerX() + r.r.centerX(), 2f * floorCenter)
                                && near(l.r.top, r.r.top) && near(l.vy, r.vy) && near(l.vx, -r.vx);
                    }
                    break;
            }
            if (!paired) featureFailures++;
        }
        check("all 36 curated arenas are 480 world units wider", widthFailures == 0,
                "failures=" + widthFailures);
        check("wing platforms are mirrored, supported, and within one jump", layoutFailures == 0,
                "failures=" + layoutFailures);
        check("hazards stay on the outskirts, not the spawn lane", hazardFailures == 0,
                "failures=" + hazardFailures);
        check("every arena has a paired wing interaction", featureFailures == 0,
                "failures=" + featureFailures);
        {
            Maps.Arena custom = Maps.createCustomArena();
            String original = Maps.serializeCustom(custom);
            Maps.Arena restored = Maps.createCustomArena();
            Maps.deserializeCustom(restored, original);
            check("custom map dimensions and save round-trip stay compatible",
                    near(custom.bounds.width(), 2200f) && original.equals(Maps.serializeCustom(restored)), "");
            check("football keeps its dedicated stadium dimensions", near(Maps.FOOTBALL.bounds.width(), 1400f), "");
        }
        {
            Game g = match(0);
            Maps.JumpPad p = Maps.ALL[0].pads.get(Maps.ALL[0].pads.size() - 2);
            Fighter a = f(g); a.reset(p.x, p.y - Fighter.FEET); a.spawnT = 0f; a.onGround = true; a.aimY = -1f;
            boolean fired = (Boolean) invoke(g, "updateJumpPads", new Class<?>[] { Fighter.class, boolean.class }, a, true);
            check("new wing jump pad actually launches", fired && a.vy < -800f, "vy=" + a.vy);
        }
        {
            Maps.Arena a = Maps.ALL[1];
            Maps.Conveyor b = a.conveyors.get(a.conveyors.size() - 2);
            Fighter p = new Fighter(0, "belt", b.x + b.w * 0.5f, b.y - Fighter.FEET, false);
            p.reset(b.x + b.w * 0.5f, b.y - Fighter.FEET); p.spawnT = 0f; p.onGround = true;
            float before = p.x;
            p.update(1f / 60f, a, true, true);
            check("new wing conveyor carries the fighter inward", p.x > before + 0.5f, "dx=" + (p.x - before));
        }
        {
            Game g = match(2);
            String tag = (String) invoke(g, "arenaHazardTag", new Class<?>[] { Maps.Arena.class }, Maps.ALL[2]);
            check("Lava Core's picker warns about both lava and pylons",
                    tag.contains("LAVA") && tag.contains("PYLONS"), "tag=" + tag);
            Maps.SkillPylon p = Maps.ALL[2].pylons.get(Maps.ALL[2].pylons.size() - 2);
            Fighter a = f(g); a.reset(p.x, p.y - Fighter.FEET); a.spawnT = 0f; a.abilityT = 4f; p.cooldown = 0f;
            call(g, "updateSkillPylons", new Class<?>[] { Fighter.class, float.class }, a, 1f / 60f);
            check("new wing pylon refreshes the skill for either player", a.abilityT == 0f && p.cooldown > 0f, "");
        }
        {
            Maps.Arena a = Maps.ALL[3];
            Maps.Platform p = a.platforms.get(a.platforms.size() - 2);
            a.resetMotion(); float x = p.r.left;
            a.stepMotion(1f);
            check("new wing platform visibly moves", Math.abs(p.r.left - x) > 5f, "dx=" + (p.r.left - x));
            a.resetMotion();
        }
        {
            Game g = match(4);
            Maps.Bumper b = Maps.ALL[4].bumpers.get(Maps.ALL[4].bumpers.size() - 2);
            Fighter p = f(g); p.reset(b.x + 5f, b.y + 4f); p.spawnT = 0f; p.bumperCd = 0f;
            call(g, "updateStageBumpers", new Class<?>[] { Fighter.class }, p);
            check("new wing bumper imparts an impulse", p.bumperCd > 0f && p.vy < -250f, "vy=" + p.vy);
        }
        {
            Maps.Arena a = Maps.ALL[5];
            Maps.WindZone w = a.winds.get(a.winds.size() - 2);
            Fighter p = new Fighter(0, "wind", w.r.centerX(), w.r.centerY(), false);
            Fighter control = new Fighter(1, "still", w.r.right + 40f, w.r.centerY(), false);
            p.reset(w.r.centerX(), w.r.centerY()); p.spawnT = 0f; p.onGround = false; p.vy = 0f;
            control.reset(w.r.right + 40f, w.r.centerY());
            control.spawnT = 0f; control.onGround = false; control.vy = 0f;
            p.update(1f / 60f, a, true, true);
            control.update(1f / 60f, a, true, true);
            check("new wing updraft changes an airborne fighter's motion", p.vy < control.vy - 3f,
                    "wind=" + p.vy + " still=" + control.vy);
        }
        {
            Game g = match(0);
            boolean ok = true;
            for (float z : new float[] { 0.20f, 0.40f, 0.8f, 1.45f }) {
                setFloat(g, "camX", 300f); setFloat(g, "camY", 300f); setFloat(g, "zoom", z);
                float right = 300f + 1200f / z, bottom = 300f + 540f / z;
                ok &= visible(g, 300f, 300f) && visible(g, right, bottom);
                ok &= !visible(g, right + 3000f, bottom + 3000f);
            }
            check("draw culling retains viewport edges and skips distant world", ok, "");
        }
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails != 0) System.exit(1);
    }
}
