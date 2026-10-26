import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

/** Deterministic sweep for CPU opening self-deaths on hazard arenas. */
public final class CpuHazardAudit {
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

    static Game newGame() {
        Game.Host host = new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        return g;
    }

    public static void main(String[] args) {
        int maxSeeds = args.length > 0 ? Integer.parseInt(args[0]) : 200;
        int deaths = 0;
        for (long seed = 1; seed <= maxSeeds && deaths < 5; seed++) {
            Game g = newGame();
            g.profile.instantKO = true;
            for (int m = 0; m < Maps.ALL.length; m++) {
                if (Maps.ALL[m].hazards.isEmpty()) continue;
                call(g, "debugSeed", new Class<?>[] { long.class }, seed * 7919L + m);
                call(g, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, m);
                call(g, "debugSuppressPickups", new Class<?>[] {});
                Fighter cpu = (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 1);
                Fighter player = (Fighter) invoke(g, "debugFighter", new Class<?>[] { int.class }, 0);
                cpu.giveWeapon(Weapons.FIST);
                player.giveWeapon(Weapons.FIST);
                player.maxHealth = 10000f;
                player.health = 10000f;
                for (int i = 0; i < 300 && (Integer) invoke(g, "debugPhase", new Class<?>[] {}) != 1; i++) {
                    g.tick(1f / 60f);
                }
                for (int i = 0; i < 480 && !cpu.dead; i++) g.tick(1f / 60f);
                if (cpu.dead) {
                    deaths++;
                    System.out.printf("DEATH seed=%d map=%d %s frame<=480 pos=(%.1f,%.1f) vx=%.1f vy=%.1f evadeT=%.2f dashT=%.2f abT=%.2f%n",
                            seed, m, Maps.ALL[m].name, cpu.x, cpu.y, cpu.vx, cpu.vy,
                            cpu.evadeT, cpu.skillDashT, cpu.abilityT);
                    break;
                }
            }
        }
        check("no CPU opening self-deaths over " + maxSeeds + " deterministic seeds",
                deaths == 0, "deaths=" + deaths);
        System.out.println("checks=" + checks + " failures=" + fails);
        if (fails > 0) System.exit(1);
    }
}
