import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Configuration B is intentionally 1P-combat-only. This probe proves that the
 * setting is honoured in every single-player mode and silently falls back to
 * Config A joystick controls in football and same-device multiplayer.
 */
public final class ControlConfigAudit {
    static int checks, fails;

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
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

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        invoke(o, n, t, a);
    }

    static boolean b(Game g, String n) {
        return (Boolean) invoke(g, n, new Class<?>[] {});
    }

    static Game boot() {
        Game.Host host = new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.controlConfig = Profile.CTRL_CONFIG_B;
        return g;
    }

    static void start(Game g, int mode) {
        call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, mode, 0);
    }

    static boolean buttonsEnabled(Game g, int idx) {
        return (Boolean) invoke(g, "debugActionBtnsEnabled", new Class<?>[] { int.class }, idx);
    }

    static void expect1P(String label, int mode, int partyHumans, int objectiveHumans) {
        Game g = boot();
        if (mode == 6) {
            call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, partyHumans);
        }
        if (objectiveHumans > 0) {
            call(g, "debugConfigureObjectiveHumans",
                    new Class<?>[] { int.class, int.class }, mode, objectiveHumans);
        }
        start(g, mode);
        check(label + " keeps Config B", b(g, "debugConfigBActive"),
                "mode=" + mode + " humans=" + partyHumans + " obj=" + objectiveHumans);
        check(label + " shows P1 action buttons", buttonsEnabled(g, 0), "mode=" + mode);
        check(label + " hides P2 action buttons", !buttonsEnabled(g, 1), "mode=" + mode);
        check(label + " does not mutate the saved setting",
                g.profile.controlConfig == Profile.CTRL_CONFIG_B,
                "stored=" + g.profile.controlConfig);
    }

    static void expectJoystick(String label, int mode, int partyHumans, int objectiveHumans) {
        Game g = boot();
        if (mode == 6) {
            call(g, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, partyHumans);
        }
        if (objectiveHumans > 0) {
            call(g, "debugConfigureObjectiveHumans",
                    new Class<?>[] { int.class, int.class }, mode, objectiveHumans);
        }
        start(g, mode);
        check(label + " disables Config B", !b(g, "debugConfigBActive"),
                "mode=" + mode + " humans=" + partyHumans + " obj=" + objectiveHumans);
        check(label + " hides P1 action buttons", !buttonsEnabled(g, 0), "mode=" + mode);
        check(label + " hides P2 action buttons", !buttonsEnabled(g, 1), "mode=" + mode);
        check(label + " does not mutate the saved setting",
                g.profile.controlConfig == Profile.CTRL_CONFIG_B,
                "stored=" + g.profile.controlConfig);
    }

    public static void main(String[] args) {
        expect1P("quick fight", 0, 1, 0);
        expect1P("survival", 2, 1, 0);
        expect1P("boss tour", 3, 1, 0);
        expect1P("party 1P+CPU", 6, 1, 0);
        expect1P("koout 1P", 7, 1, 1);
        expect1P("crown 1P", 8, 1, 1);
        expect1P("bomb tag 1P", 9, 1, 1);
        expect1P("arms race 1P", 10, 1, 1);

        expectJoystick("local duel", 1, 1, 0);
        expectJoystick("football CPU", 4, 1, 0);
        expectJoystick("football local", 5, 1, 0);
        expectJoystick("party 2P", 6, 2, 0);
        expectJoystick("party 3P", 6, 3, 0);
        expectJoystick("party 4P", 6, 4, 0);
        expectJoystick("koout 2P", 7, 1, 2);
        expectJoystick("crown 2P", 8, 1, 2);
        expectJoystick("bomb tag 2P", 9, 1, 2);
        expectJoystick("arms race 2P", 10, 1, 2);

        Game a = boot();
        a.profile.controlConfig = Profile.CTRL_CONFIG_A;
        start(a, 0);
        check("Config A hides action buttons in 1P",
                !b(a, "debugConfigBActive") && !buttonsEnabled(a, 0) && !buttonsEnabled(a, 1),
                "cfgA active=" + b(a, "debugConfigBActive"));

        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
