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
        // ---- every mode goes through the picker and lists the whole arsenal
        String[] modes = { "A_QUICK", "A_LOCAL", "A_SURVIVAL", "A_BOSS" };
        for (int m = 0; m < modes.length; m++) {
            Game g = boot();
            check("title offers " + modes[m], tap(g, action(modes[m])), "");
            check(modes[m] + " opens the weapon picker", screen(g) == 8, "screen=" + screen(g));
            int cards = 0;
            for (int i = 0; i < Weapons.COUNT; i++) {
                if (invoke(g, "debugBtnCenter", new Class<?>[] { int.class },
                        action("A_WEAPON_BASE") + i) != null) {
                    cards++;
                }
            }
            check(modes[m] + " lists every weapon", cards == Weapons.COUNT,
                    cards + " of " + Weapons.COUNT);
            check("picker offers CHOOSE ARENA", tap(g, action("A_LOADOUT_NEXT")), "");
            check(modes[m] + " reaches the arena grid", screen(g) == 1, "screen=" + screen(g));
            check("a card selects an arena", tap(g, action("A_MAP_BASE") + 2), "");
            check("selecting an arena does not start yet", screen(g) == 1, "screen=" + screen(g));
            check("START begins the match", tap(g, action("A_START_MATCH")), "");
            check(modes[m] + " starts from the grid", screen(g) == 5, "screen=" + screen(g));
        }

        // ---- football bypasses the picker (its fighters always carry fists)
        Game f = boot();
        tap(f, action("A_FOOTBALL_CPU"));
        check("football starts immediately", screen(f) == 5, "screen=" + screen(f));
        Game f2 = boot();
        tap(f2, action("A_FOOTBALL_LOCAL"));
        check("2P football starts immediately", screen(f2) == 5, "screen=" + screen(f2));

        // ---- buying rules
        Game g = boot();
        tap(g, action("A_QUICK"));
        int coins = g.profile.coins;
        int sword = Weapons.SWORD;
        check("sword starts locked", !g.profile.unlocked(sword), "");
        check("sword card exists", tap(g, action("A_WEAPON_BASE") + sword), "");
        check("selecting a card sets the cursor", cursor(g) == sword, "cursor=" + cursor(g));
        check("selecting costs nothing", g.profile.coins == coins, "coins=" + g.profile.coins);
        check("BUY button is offered", tap(g, action("A_WEAPON_BUY")), "");
        check("BUY charges the price", g.profile.coins == coins - 120, "coins=" + g.profile.coins);
        check("BUY unlocks and equips it", g.profile.unlocked(sword) && g.profile.starter == sword,
                "starter=" + g.profile.starter);
        // the card now shows EQUIP, not BUY: a second tap must not charge
        int after = g.profile.coins;
        tap(g, action("A_WEAPON_BASE") + sword);
        tap(g, action("A_WEAPON_BUY"));
        check("an owned weapon is never charged twice", g.profile.coins == after,
                "coins=" + g.profile.coins);

        // unaffordable: hammer is 700, we have 130
        invoke(g, "debugSelectWeapon", new Class<?>[] { int.class }, Weapons.HAMMER);
        int poor = g.profile.coins;
        tap(g, action("A_WEAPON_BUY"));
        check("an unaffordable weapon charges nothing", g.profile.coins == poor,
                "coins=" + g.profile.coins);
        check("and stays locked", !g.profile.unlocked(Weapons.HAMMER), "");

        // ---- BACK from the arena grid returns to the picker, not the title
        Game b = boot();
        tap(b, action("A_QUICK"));
        tap(b, action("A_LOADOUT_NEXT"));
        tap(b, action("A_BACK"));
        check("BACK from the arena grid returns to the picker", screen(b) == 8, "screen=" + screen(b));
        tap(b, action("A_BACK"));
        check("BACK from the picker returns to the title", screen(b) == 0, "screen=" + screen(b));

        // ---- the shop reached from the title is the same grid
        Game s = boot();
        tap(s, action("A_ARSENAL"));
        check("ARSENAL opens the same grid", screen(s) == 2, "screen=" + screen(s));
        int shopCards = 0;
        for (int i = 0; i < Weapons.COUNT; i++) {
            if (invoke(s, "debugBtnCenter", new Class<?>[] { int.class },
                    action("A_WEAPON_BASE") + i) != null) {
                shopCards++;
            }
        }
        check("the shop lists every weapon too", shopCards == Weapons.COUNT,
                shopCards + " of " + Weapons.COUNT);

        System.out.println("checks=" + checks + " failures=" + fails);
    }
}
