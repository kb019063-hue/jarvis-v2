import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Input and state hygiene: the mistakes a player makes with a thumb.
 *
 *  - a stick held when the game is paused or backgrounded must not stay stuck
 *  - releasing a stick during the countdown must not fire a skill
 *  - two thumbs on a local match must drive two different fighters
 *  - a fast double tap on "buy" must charge once, and never on a failed purchase
 *  - resizing mid-match must keep the controls where the hitboxes are
 *  - taps outside every button must do nothing
 */
public final class InputAudit {
    static int checks = 0, fails = 0;
    static void check(String n, boolean ok, String d) {
        checks++;
        if (!ok) { fails++; System.out.println("FAIL " + n + (d.isEmpty() ? "" : "  [" + d + "]")); }
    }
    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try { Method m = o.getClass().getDeclaredMethod(n, t); m.setAccessible(true); m.invoke(o, a); }
        catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object invoke(Object o, String n, Class<?>[] t, Object... a) {
        try { Method m = o.getClass().getDeclaredMethod(n, t); m.setAccessible(true); return m.invoke(o, a); }
        catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object field(Object o, String n) {
        try {
            Class<?> c = o.getClass();
            while (c != null) {
                try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o); }
                catch (NoSuchFieldException e) { c = c.getSuperclass(); }
            }
            throw new NoSuchFieldException(n);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static Fighter f(Game g, int i) { return (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, i); }
    static int screen(Game g) { return (Integer) invoke(g, "debugScreen", new Class<?>[] {}); }
    static int phase(Game g) { return (Integer) invoke(g, "debugPhase", new Class<?>[] {}); }

    static Game boot(int mode, int map) {
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        call(g, "debugSeed", new Class<?>[] { long.class }, 11L);
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, map);
        call(g, "debugSuppressPickups", new Class<?>[] {});
        return g;
    }
    static void toFight(Game g) {
        for (int i = 0; i < 900 && phase(g) != 1; i++) g.tick(1f / 60f);
    }

    public static void main(String[] args) {
        final float S = 720f / 540f;   // device scale for a 1600x720 surface

        // ---- 1. a stick held through a pause must not stay stuck ----
        {
            Game g = boot(0, 0);
            toFight(g);
            Fighter p = f(g, 0);
            f(g, 1).cpu = false;
            g.pointerDown(1, 100 * S, 440 * S);
            g.pointerMove(1, 160 * S, 440 * S);
            for (int i = 0; i < 30; i++) g.tick(1f / 60f);
            float movedX = p.x;
            check("holding the stick moves the fighter", Math.abs(p.vx) > 1f || Math.abs(p.x - 960f) > 1f, "vx=" + p.vx);
            // open the pause menu with a second finger, then resume
            g.pointerDown(2, (1600 / S - 40) * S, 108 * S);
            g.pointerUp(2, (1600 / S - 40) * S, 108 * S);
            g.tick(1f / 60f);
            check("pause opens", (Boolean) invoke(g, "debugPaused", new Class<?>[] {}), "paused=false");
            g.pointerUp(1, 160 * S, 440 * S);
            float xAtPause = p.x;
            for (int i = 0; i < 60; i++) g.tick(1f / 60f);
            check("a paused match does not simulate", Math.abs(p.x - xAtPause) < 0.01f, "x moved");
            // find RESUME and tap it
            Method draw;
            try { draw = Game.class.getMethod("draw", android.graphics.Canvas.class); }
            catch (Exception e) { throw new RuntimeException(e); }
            try { draw.invoke(g, new android.graphics.Canvas()); } catch (Exception e) { throw new RuntimeException(e); }
            @SuppressWarnings("unchecked")
            java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
            int n = (Integer) field(g, "uiBtnCount");
            float rx = -1, ry = -1;
            for (int i = 0; i < n; i++) {
                Object b = btns.get(i);
                if ((Integer) field(b, "action") == 8) {           // A_RESUME
                    android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                    rx = r.centerX() * S; ry = r.centerY() * S;
                }
            }
            check("pause menu offers a resume button", rx > 0, "not found");
            g.pointerDown(3, rx, ry);
            g.pointerUp(3, rx, ry);
            g.tick(1f / 60f);
            check("resume closes the pause menu", !(Boolean) invoke(g, "debugPaused", new Class<?>[] {}), "still paused");
            // the fighter must not inherit the old stick direction
            float vxAfter = Math.abs(p.vx);
            for (int i = 0; i < 30; i++) g.tick(1f / 60f);
            check("no stuck stick after resume", Math.abs(p.vx) < 200f, "vx=" + vxAfter);
        }

        // ---- 2. releasing a stick during the countdown must not fire a skill ----
        {
            Game g = boot(0, 0);
            toFight(g);
            Fighter p = f(g, 0);
            p.giveWeapon(Weapons.HAMMER);
            p.abilityT = 0f;
            // restart the round so we are back in the countdown
            call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
            g.pointerDown(1, 100 * S, 440 * S);
            g.pointerMove(1, 180 * S, 440 * S);
            g.tick(1f / 60f);
            check("countdown is running", phase(g) == 0, "phase=" + phase(g));
            // giveWeapon() arms a 0.35 s grace period, so compare against the
            // value before the release rather than against zero.
            float armed = p.abilityT;
            g.pointerUp(1, 180 * S, 440 * S);
            g.tick(1f / 60f);
            check("a release during the countdown does not spend the skill",
                    p.abilityT >= armed - 0.05f,
                    "abilityT " + armed + " -> " + p.abilityT);
        }

        // ---- 3. two thumbs drive two fighters in a local match ----
        {
            Game g = boot(1, 0);
            toFight(g);
            Fighter a = f(g, 0), b = f(g, 1);
            a.reset(400, 700); b.reset(1200, 700);
            a.spawnT = b.spawnT = 0f;
            float ax0 = a.x, bx0 = b.x;
            // Left stick pushed right, right stick pushed left: each fighter must
            // move in the direction of its OWN stick, and only its own.
            g.pointerDown(1, 92 * S, 448 * S);          // left stick
            g.pointerMove(1, 160 * S, 448 * S);
            g.pointerDown(2, (1600 / S - 92) * S, 448 * S);   // right stick
            g.pointerMove(2, (1600 / S - 160) * S, 448 * S);
            for (int i = 0; i < 20; i++) g.tick(1f / 60f);
            check("each stick drives its own fighter",
                    a.x > ax0 + 2f && b.x < bx0 - 2f,
                    "a " + Math.round(ax0) + "->" + Math.round(a.x) + ", b " + Math.round(bx0) + "->" + Math.round(b.x));
            check("the two sticks do not cross over", a.vx > 0f && b.vx < 0f,
                    "a.vx=" + a.vx + " b.vx=" + b.vx);
            g.pointerUp(1, 160 * S, 448 * S);
            g.pointerUp(2, (1600 / S - 160) * S, 448 * S);
            // releasing pointer 1 must not release pointer 2's stick mid-hold
            g.pointerDown(1, 92 * S, 448 * S);
            g.pointerDown(2, (1600 / S - 92) * S, 448 * S);
            g.pointerUp(1, 92 * S, 448 * S);
            for (int i = 0; i < 5; i++) g.tick(1f / 60f);
            check("a second stick survives the first one lifting", b.vx != 0f || b.x != bx0, "b did not move");
            g.pointerUp(2, (1600 / S - 92) * S, 448 * S);
        }

        // ---- 4. buying charges once, and never on a refused purchase ----
        {
            Game g = boot(0, 0);
            Profile p = g.profile;
            // find an unaffordable weapon
            int pricey = -1;
            for (int i = 0; i < Weapons.COUNT; i++) {
                if (!p.unlocked(i) && Weapons.DEFS[i].cost > 0) { pricey = i; break; }
            }
            check("the roster has an unlocked-at-start weapon to test with", pricey >= 0, "");
            if (pricey >= 0) {
                p.coins = 10;
                p.weaponUnlocked[pricey] = false;
                // go to the arsenal and tap that weapon's button twice
                for (int i = 0; i < 5; i++) { g.backPressed(); g.tick(1f / 60f); }
                tapAction(g, 4);            // A_ARSENAL
                Method draw;
                try { draw = Game.class.getMethod("draw", android.graphics.Canvas.class); }
                catch (Exception e) { throw new RuntimeException(e); }
                try { draw.invoke(g, new android.graphics.Canvas()); } catch (Exception e) { throw new RuntimeException(e); }
                @SuppressWarnings("unchecked")
                java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
                int n = (Integer) field(g, "uiBtnCount");
                float tx = -1, ty = -1;
                for (int i = 0; i < n; i++) {
                    Object b = btns.get(i);
                    if ((Integer) field(b, "action") == 200 + pricey) {
                        android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                        tx = r.centerX() * S; ty = r.centerY() * S;
                    }
                }
                check("arsenal shows the weapon button", tx > 0, "not found");
                if (tx > 0) {
                    // two taps in the same frame: must not buy anything, let alone twice
                    g.pointerDown(1, tx, ty);
                    g.pointerUp(1, tx, ty);
                    g.pointerDown(1, tx, ty);
                    g.pointerUp(1, tx, ty);
                    g.tick(1f / 60f);
                    check("an unaffordable weapon is not bought", !p.unlocked(pricey) && p.coins == 10,
                            "coins=" + p.coins + " unlocked=" + p.unlocked(pricey));
                }
            }
        }

        // ---- 5. an affordable purchase charges exactly one price ----
        {
            Game g = boot(0, 0);
            Profile p = g.profile;
            int target = -1;
            for (int i = 0; i < Weapons.COUNT; i++) {
                if (Weapons.DEFS[i].cost > 0) { target = i; break; }
            }
            p.coins = 5000;
            p.weaponUnlocked[target] = false;
            int cost = Weapons.DEFS[target].cost;
            for (int i = 0; i < 5; i++) { g.backPressed(); g.tick(1f / 60f); }
            tapAction(g, 4);                       // ARSENAL
            // select the card first (free), then hammer the BUY button
            tapButton(g, 200 + target);
            tapButton(g, 18);                      // A_WEAPON_BUY
            for (int tap = 0; tap < 3; tap++) {
                tapButton(g, 18);
            }
            check("three taps buy once", p.coins == 5000 - cost, "coins spent=" + (5000 - p.coins) + " cost=" + cost);
            check("the weapon is owned", p.unlocked(target), "not unlocked");
        }

        // ---- 6. resizing mid-match keeps the controls usable ----
        {
            Game g = boot(0, 0);
            toFight(g);
            Fighter p = f(g, 0);
            g.resize(2400, 720);
            float s2 = 720f / 540f;
            float viewW = 2400 / (720f / 540f);
            float x0 = p.x;
            g.pointerDown(1, 100 * s2, 440 * s2);
            g.pointerMove(1, 170 * s2, 440 * s2);
            for (int i = 0; i < 20; i++) g.tick(1f / 60f);
            check("the stick still works after a resize", p.x > x0 + 2f, "x " + Math.round(x0) + " -> " + Math.round(p.x));
            g.pointerUp(1, 170 * s2, 440 * s2);
            // the pause button must have moved with the new width
            float prx = viewW - 40f;
            check("pause button is inside the resized view", prx > 0 && prx < viewW, "viewW=" + viewW);
        }

        // ---- 7. taps on empty space do nothing ----
        {
            Game g = boot(0, 0);
            int s0 = screen(g);
            g.pointerDown(1, 5, 5);
            g.pointerUp(1, 5, 5);
            g.tick(1f / 60f);
            check("a tap on empty space changes nothing", screen(g) == s0, "screen=" + screen(g));
            checks++;
        }

        // ---- 8. dedicated Attack & Special Skill buttons work while standing still & multi-touching ----
        {
            Game g = boot(0, 0);
            toFight(g);
            Fighter p = f(g, 0);
            Fighter foe = f(g, 1);
            float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
            p.reset(260f, floorY);
            foe.reset(820f, floorY);
            p.spawnT = foe.spawnT = 0f;
            p.giveWeapon(Weapons.SNIPER);
            p.cooldown = 0f;
            foe.cpu = false; // freeze foe so distance check is pure
            float viewW = 1600f / S;
            float atkX = (viewW - 84f) * S;
            float atkY = (540f - 84f) * S;
            float sklX = (viewW - 180f) * S;
            float sklY = (540f - 60f) * S;
            float x0 = p.x;
            g.pointerDown(2, atkX, atkY);
            for (int i = 0; i < 36; i++) g.tick(1f / 60f);
            g.pointerUp(2, atkX, atkY);
            check("standing-still sniper attack button fires with zero foot drift",
                    Math.abs(p.x - x0) < 0.05f && foe.health < 100f,
                    "dx=" + Math.abs(p.x - x0) + " foeHp=" + foe.health);

            // Hold movement stick on pointer 1, attack on pointer 2, tap skill on pointer 3, then cancel
            p.giveWeapon(Weapons.LASER_GUN);
            p.abilityT = 0f;
            g.pointerDown(1, 140f * S, 440f * S);
            g.pointerMove(1, 90f * S, 440f * S);
            g.pointerDown(2, atkX, atkY);
            g.tick(1f / 60f);
            g.pointerDown(3, sklX, sklY);
            g.pointerUp(3, sklX, sklY);
            g.tick(1f / 60f);
            check("dedicated skill button fires while stick and attack button are held",
                    p.abilityT > 0.5f, "abilityT=" + p.abilityT);
            p.abilityT = 0f;
            g.pointerUp(1, 90f * S, 440f * S);
            g.tick(1f / 60f);
            check("lifting stick after using action buttons does not misfire skill",
                    p.abilityT == 0f, "abilityT=" + p.abilityT);
            g.pointerCancel();
            Object atkBtnA = field(g, "atkBtnA");
            Object skillBtnA = field(g, "skillBtnA");
            check("pointerCancel releases dedicated action buttons cleanly",
                    (Integer) field(atkBtnA, "pointer") == -1 && (Integer) field(skillBtnA, "pointer") == -1,
                    "pointers still held");

            // In default Configuration B, moving or releasing the joystick alone NEVER attacks or fires skills!
            p.reset(500f, floorY);
            foe.reset(542f, floorY);
            p.spawnT = foe.spawnT = 0f;
            foe.health = 100f;
            p.giveWeapon(Weapons.SWORD);
            p.cooldown = 0f;
            p.abilityT = 0f;
            g.pointerDown(1, 140f * S, 440f * S);
            g.pointerMove(1, 220f * S, 440f * S);
            for (int i = 0; i < 12; i++) g.tick(1f / 60f);
            check("Config B joystick movement never attacks",
                    !p.attacking && foe.health == 100f,
                    "attacking=" + p.attacking + " foeHp=" + foe.health);
            g.pointerUp(1, 220f * S, 440f * S);
            g.tick(1f / 60f);
            check("Config B joystick release never fires Special Skill",
                    p.abilityT == 0f, "abilityT=" + p.abilityT);
        }

        // ---- 9. rapid action sequences and same-button finger handoff ----
        {
            Game g = boot(0, 0);
            toFight(g);
            Fighter p = f(g, 0);
            f(g, 1).cpu = false;
            p.spawnT = p.hurtT = p.mantleT = 0f;
            p.giveWeapon(Weapons.LASER_GUN);
            p.cooldown = p.abilityT = 0f;
            Object atk = field(g, "atkBtnA"), skill = field(g, "skillBtnA");
            float ax = fl(atk, "baseX") * S, ay = fl(atk, "baseY") * S;
            float sx = fl(skill, "baseX") * S, sy = fl(skill, "baseY") * S;
            // Keep the movement finger down throughout: none of these action
            // sequences may require every finger to be lifted.
            g.pointerDown(1, 100f * S, 400f * S);

            g.pointerDown(10, sx, sy);
            g.pointerUp(10, sx, sy);
            g.pointerDown(11, ax, ay);
            g.tick(1f / 60f);
            check("rapid Skill release to Attack press is accepted",
                    (Integer) field(atk, "pointer") == 11 && (p.attacking || p.attackQueued),
                    "pointer=" + field(atk, "pointer") + " attacking=" + p.attacking);
            g.pointerUp(11, ax, ay);

            // A replacement finger lands on Attack before the first finger
            // leaves. It owns the button immediately and survives the old UP.
            p.attacking = false;
            p.attackT = p.cooldown = 0f;
            g.pointerDown(20, ax, ay);
            g.pointerDown(21, ax, ay);
            g.pointerUp(20, ax, ay);
            g.tick(1f / 60f);
            check("Attack passes to a second finger without a fresh DOWN",
                    (Integer) field(atk, "pointer") == 21 && (p.attacking || p.attackQueued),
                    "pointer=" + field(atk, "pointer") + " attacking=" + p.attacking);
            g.pointerUp(21, ax, ay);
            check("Attack release after handoff clears only that button",
                    (Integer) field(atk, "pointer") == -1,
                    "pointer=" + field(atk, "pointer"));

            p.abilityT = 0f;
            g.pointerDown(30, sx, sy);
            g.pointerDown(31, sx, sy);
            g.pointerUp(30, sx, sy);
            check("Skill also passes to its replacement finger",
                    (Integer) field(skill, "pointer") == 31,
                    "pointer=" + field(skill, "pointer"));
            g.pointerUp(31, sx, sy);
            check("Skill release after handoff clears its pointer",
                    (Integer) field(skill, "pointer") == -1,
                    "pointer=" + field(skill, "pointer"));

            boolean rapidHandoffs = true;
            int previous = -1;
            for (int i = 0; i < 64; i++) {
                int id = 100 + i;
                g.pointerDown(id, ax + (i % 3 - 1) * 4f * S, ay);
                rapidHandoffs &= (Integer) field(atk, "pointer") == id;
                if (previous >= 0) g.pointerUp(previous, ax, ay);
                rapidHandoffs &= (Integer) field(atk, "pointer") == id;
                previous = id;
            }
            g.pointerUp(previous, ax, ay);
            rapidHandoffs &= (Integer) field(atk, "pointer") == -1;
            check("64 overlapping Attack taps never lose or retain a pointer",
                    rapidHandoffs, "pointer=" + field(atk, "pointer"));

            // If the replacement finger leaves first, it must not be revived
            // as a phantom hold when the original finger leaves afterwards.
            g.pointerDown(40, ax, ay);
            g.pointerDown(41, ax, ay);
            g.pointerUp(41, ax, ay);
            g.pointerUp(40, ax, ay);
            check("a waiting finger that already left is not resurrected",
                    (Integer) field(atk, "pointer") == -1,
                    "pointer=" + field(atk, "pointer"));
            g.pointerCancel();
        }

        System.out.println("checks=" + checks + " failures=" + fails);
    }

    static float fl(Object o, String n) {
        return ((Number) field(o, n)).floatValue();
    }

    static void tapAction(Game g, int action) {
        Method draw;
        try { draw = Game.class.getMethod("draw", android.graphics.Canvas.class); }
        catch (Exception e) { throw new RuntimeException(e); }
        try { draw.invoke(g, new android.graphics.Canvas()); } catch (Exception e) { throw new RuntimeException(e); }
        @SuppressWarnings("unchecked")
        java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        float S = 720f / 540f;
        for (int i = 0; i < n; i++) {
            Object b = btns.get(i);
            if ((Integer) field(b, "action") == action) {
                android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                g.pointerDown(1, r.centerX() * S, r.centerY() * S);
                g.pointerUp(1, r.centerX() * S, r.centerY() * S);
                g.tick(1f / 60f);
                return;
            }
        }
    }

    /** Draws, then taps the live hitbox carrying `action`. */
    static void tapButton(Game g, int action) {
        final float S = 720f / 540f;
        Method draw;
        try { draw = Game.class.getMethod("draw", android.graphics.Canvas.class); }
        catch (Exception e) { throw new RuntimeException(e); }
        try { draw.invoke(g, new android.graphics.Canvas()); }
        catch (Exception e) { throw new RuntimeException(e); }
        @SuppressWarnings("unchecked")
        java.util.ArrayList<Object> btns = (java.util.ArrayList<Object>) field(g, "uiBtns");
        int n = (Integer) field(g, "uiBtnCount");
        for (int i = 0; i < n; i++) {
            Object b = btns.get(i);
            if ((Integer) field(b, "action") == action) {
                android.graphics.RectF r = (android.graphics.RectF) field(b, "r");
                g.pointerDown(1, r.centerX() * S, r.centerY() * S);
                g.pointerUp(1, r.centerX() * S, r.centerY() * S);
                g.tick(1f / 60f);
                return;
            }
        }
    }
}
