import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Headless mirror of the menu-flow tests: mode -> weapon picker -> arena ->
 * match, and the purchase rules in the picker.
 *
 * The Robolectric suite asserts the same things on a real Canvas; this proves
 * the logic without a device, and it is fast enough to run in the battery.
 */
public final class PickerFlow {
    static int checks, fails;

    static void check(String what, boolean ok, String detail) {
        checks++;
        if (!ok) {
            fails++;
            System.out.println("FAIL " + what + (detail.isEmpty() ? "" : "  [" + detail + "]"));
        }
    }

    static Object invoke(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            return m.invoke(o, a);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static int action(String name) {
        try {
            Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static final float K = 720f / 540f;

    static Game boot() {
        new Context().getSharedPreferences("duelist", 0).edit().clear().apply();
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(1600, 720);
        return g;
    }

    static int screen(Game g) { return (Integer) invoke(g, "debugScreen", new Class<?>[] {}); }
    static int cursor(Game g) { return (Integer) invoke(g, "debugWeaponCursor", new Class<?>[] {}); }
    static int arenaIdx(Game g) { return (Integer) invoke(g, "debugArenaIndex", new Class<?>[] {}); }
    static boolean p1Open(Game g) { return (Boolean) invoke(g, "debugP1WeaponsOpen", new Class<?>[] {}); }
    static float drawerW(Game g) { return (Float) invoke(g, "debugP1DrawerWidth", new Class<?>[] {}); }
    static float p1Scroll(Game g) { return (Float) invoke(g, "debugP1WeaponScroll", new Class<?>[] {}); }

    /** Taps the live hitbox of an action; returns false when it is not there. */
    static boolean tap(Game g, int action) {
        g.draw(new android.graphics.Canvas());
        float[] p = (float[]) invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action);
        if (p == null) {
            return false;
        }
        g.pointerDown(9, p[0] * K, p[1] * K);
        g.pointerUp(9, p[0] * K, p[1] * K);
        g.tick(1f / 60f);
        g.draw(new android.graphics.Canvas());
        return true;
    }

    public static void main(String[] args) {
        // ---- every combat mode opens the Supreme Duelist lobby (S_LOADOUT)
        String[] modes = { "A_QUICK", "A_LOCAL", "A_SURVIVAL", "A_BOSS" };
        for (int m = 0; m < modes.length; m++) {
            Game g = boot();
            check("title offers " + modes[m], tap(g, action(modes[m])), "");
            check(modes[m] + " opens the matchup lobby", screen(g) == 8, "screen=" + screen(g));
            check(modes[m] + " offers left/right map arrows",
                    invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_MAP_PREV")) != null
                    && invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_MAP_NEXT")) != null, "");
            check(modes[m] + " offers direct FIGHT button",
                    invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_START_MATCH")) != null, "");
            check(modes[m] + " offers both side weapon boxes",
                    invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_TOGGLE_P1_WEAPONS")) != null
                    && invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_TOGGLE_P2_WEAPONS")) != null, "");

            // Expand P1 side weapon drawer: non-fullscreen + scrollable through all 12 weapons
            check(modes[m] + " expands P1 weapon drawer", tap(g, action("A_TOGGLE_P1_WEAPONS")) && p1Open(g), "");
            check(modes[m] + " drawer does not cover whole screen", drawerW(g) < 300f, "w=" + drawerW(g));
            boolean[] seen = new boolean[Weapons.COUNT];
            for (int step = 0; step < 5; step++) {
                for (int i = 0; i < Weapons.COUNT; i++) {
                    if (invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action("A_WEAPON_BASE") + i) != null) {
                        seen[i] = true;
                    }
                }
                tap(g, action("A_P1_SCROLL_DOWN"));
            }
            int totalSeen = 0;
            for (boolean b : seen) if (b) totalSeen++;
            check(modes[m] + " scrollable drawer exposes all " + Weapons.COUNT + " weapons",
                    totalSeen == Weapons.COUNT, totalSeen + " of " + Weapons.COUNT);
            check(modes[m] + " Energy Blade (most expensive) sits at the bottom",
                    invoke(g, "debugBtnCenter", new Class<?>[] { int.class },
                            action("A_WEAPON_BASE") + Weapons.ENERGY_BLADE) != null, "");

            // Close drawer, cycle map arrows, and verify ALL MAPS grid + direct start
            tap(g, action("A_TOGGLE_P1_WEAPONS"));
            int a0 = arenaIdx(g);
            check(modes[m] + " right arrow advances arena", tap(g, action("A_MAP_NEXT")) && arenaIdx(g) == (a0 + 1) % Maps.ALL.length, "");
            check(modes[m] + " left arrow wraps back", tap(g, action("A_MAP_PREV")) && arenaIdx(g) == a0, "");
            check(modes[m] + " offers ALL MAPS grid", tap(g, action("A_LOADOUT_NEXT")), "");
            check(modes[m] + " reaches the arena grid", screen(g) == 1, "screen=" + screen(g));
            check("a card selects an arena", tap(g, action("A_MAP_BASE") + 2), "");
            check("selecting an arena does not start yet", screen(g) == 1, "screen=" + screen(g));
            check("START begins the match", tap(g, action("A_START_MATCH")), "");
            check(modes[m] + " starts from the grid", screen(g) == 5, "screen=" + screen(g));
        }

        // ---- touch-drag scrolling inside the expanded weapon drawer
        Game drag = boot();
        tap(drag, action("A_QUICK"));
        tap(drag, action("A_TOGGLE_P1_WEAPONS"));
        float s0 = p1Scroll(drag);
        drag.pointerDown(4, 120f * K, 320f * K);
        drag.pointerMove(4, 120f * K, 160f * K);
        drag.pointerUp(4, 120f * K, 160f * K);
        drag.draw(new android.graphics.Canvas());
        check("touch drag scrolls the weapon drawer without spending coins",
                p1Scroll(drag) > s0 + 80f && drag.profile.coins == 250, "scroll=" + p1Scroll(drag));

        // ---- football bypasses the picker (its fighters always carry fists)
        Game f = boot();
        tap(f, action("A_FOOTBALL_CPU"));
        check("football starts immediately", screen(f) == 5, "screen=" + screen(f));
        Game f2 = boot();
        tap(f2, action("A_FOOTBALL_LOCAL"));
        check("2P football starts immediately", screen(f2) == 5, "screen=" + screen(f2));

        // ---- buying & equipping rules in the lobby drawer AND in the Arsenal shop
        Game g = boot();
        tap(g, action("A_QUICK"));
        tap(g, action("A_TOGGLE_P1_WEAPONS"));
        int coins = g.profile.coins;
        int sword = Weapons.SWORD;
        check("sword starts locked", !g.profile.unlocked(sword), "");
        check("sword row exists in top of drawer", tap(g, action("A_WEAPON_BASE") + sword), "");
        check("selecting a locked row sets the cursor", cursor(g) == sword, "cursor=" + cursor(g));
        check("selecting a locked row costs nothing", g.profile.coins == coins, "coins=" + g.profile.coins);
        check("BUY button is offered in drawer footer", tap(g, action("A_WEAPON_BUY")), "");
        check("BUY charges the price once", g.profile.coins == coins - 120, "coins=" + g.profile.coins);
        check("BUY unlocks and equips it", g.profile.unlocked(sword) && g.profile.starter == sword,
                "starter=" + g.profile.starter);
        int after = g.profile.coins;
        tap(g, action("A_WEAPON_BASE") + sword);
        tap(g, action("A_WEAPON_BUY"));
        check("an owned weapon is never charged twice", g.profile.coins == after,
                "coins=" + g.profile.coins);
        check("tapping owned Fists in drawer equips immediately for free",
                tap(g, action("A_WEAPON_BASE") + Weapons.FIST)
                && g.profile.starter == Weapons.FIST && g.profile.coins == after,
                "starter=" + g.profile.starter);

        // unaffordable: hammer is 700, we have 130
        invoke(g, "debugSelectWeapon", new Class<?>[] { int.class }, Weapons.HAMMER);
        int poor = g.profile.coins;
        tap(g, action("A_WEAPON_BUY"));
        check("an unaffordable weapon charges nothing", g.profile.coins == poor,
                "coins=" + g.profile.coins);
        check("and stays locked", !g.profile.unlocked(Weapons.HAMMER), "");

        // ---- BACK from the arena grid returns to the lobby, not the title
        Game b = boot();
        tap(b, action("A_QUICK"));
        tap(b, action("A_LOADOUT_NEXT"));
        tap(b, action("A_BACK"));
        check("BACK from the arena grid returns to the lobby", screen(b) == 8, "screen=" + screen(b));
        tap(b, action("A_BACK"));
        check("BACK from the lobby returns to the title", screen(b) == 0, "screen=" + screen(b));

        // ---- ARSENAL shop from Title lists all 12 weapons and supports EQUIP / BUY
        Game s = boot();
        s.profile.weaponUnlocked[Weapons.SWORD] = true;
        s.profile.save();
        tap(s, action("A_ARSENAL"));
        check("ARSENAL opens the shop grid", screen(s) == 2, "screen=" + screen(s));
        int shopCards = 0;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (invoke(s, "debugBtnCenter", new Class<?>[] { int.class },
                    action("A_WEAPON_BASE") + i) != null) {
                shopCards++;
            }
        }
        check("the shop lists every weapon too", shopCards == Weapons.COUNT,
                shopCards + " of " + Weapons.COUNT);
        tap(s, action("A_WEAPON_BASE") + Weapons.SWORD);
        check("ARSENAL offers EQUIP for owned unequipped weapon",
                tap(s, action("A_WEAPON_EQUIP")) && s.profile.starter == Weapons.SWORD,
                "starter=" + s.profile.starter);
        Profile reloaded = new Profile(new Context());
        check("EQUIP persists starter to Profile", reloaded.starter == Weapons.SWORD,
                "reloaded=" + reloaded.starter);

        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
