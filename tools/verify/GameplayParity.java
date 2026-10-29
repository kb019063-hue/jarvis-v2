import android.content.Context;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.lang.reflect.*;

/**
 * Deterministic authoritative combat trace. The --neutral option supplies the
 * same wide, flat custom arena on both source trees so intentional changes to
 * curated maps do not masquerade as combat-balance changes.
 * Cosmetics and dead-body art are excluded; HP, timers, AI-driven movement,
 * body hitboxes and shots are included every frame.
 */
public final class GameplayParity {
    static final Class<?>[] NONE = new Class<?>[0];
    static Object call(Object obj, String name, Class<?>[] types, Object... args) {
        try {
            Method m = obj.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static float fieldFloat(Object obj, String name) {
        try { Field f = obj.getClass().getDeclaredField(name); f.setAccessible(true); return f.getFloat(obj); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static final class Hash {
        long n = 0xcbf29ce484222325L;
        void add(int v) { n ^= v; n *= 0x100000001b3L; }
        void add(float v) { add(Float.floatToIntBits(v)); }
    }
    static void run(int pWeapon, int cpuWeapon, long seed, boolean neutral) {
        Game.Host host = new Game.Host() {
            public void announce(String s) { }
            public void setBright(boolean b) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        };
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.voice = false;
        g.profile.sound = false;
        g.profile.controlConfig = Profile.CTRL_CONFIG_B;
        call(g, "debugSeed", new Class<?>[]{long.class}, seed);
        call(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        call(g, "debugStartFight", NONE);
        call(g, "debugSuppressPickups", NONE);
        Fighter a = (Fighter) call(g, "debugFighter", new Class<?>[]{int.class}, 0);
        Fighter b = (Fighter) call(g, "debugFighter", new Class<?>[]{int.class}, 1);
        Maps.Arena stage = Maps.ALL[0];
        if (neutral) {
            stage = Maps.createCustomArena();
            Maps.resetCustomArena(stage, true);
            // Keep the whole trace on level ground; this is a combat comparison,
            // not a test of the deliberately changed arena boundaries.
            stage.bounds.left = -10000f; stage.bounds.right = 12200f;
            Maps.Platform neutralFloor = stage.platforms.get(0);
            stage.platforms.set(0, new Maps.Platform(-10000f, neutralFloor.r.top, 22200f,
                    neutralFloor.r.height(), neutralFloor.style));
            try {
                Field arena = Game.class.getDeclaredField("arena");
                arena.setAccessible(true);
                arena.set(g, stage);
            } catch (Exception e) { throw new RuntimeException(e); }
        }
        float floor = stage.platforms.get(0).r.top - Fighter.FEET;
        a.reset(650f, floor); b.reset(770f, floor);
        a.giveWeapon(pWeapon); b.giveWeapon(cpuWeapon);
        a.health = a.maxHealth = 10000f; b.health = b.maxHealth = 10000f;
        a.spawnT = b.spawnT = 0f;
        a.faceDirection(1); b.faceDirection(-1);
        g.pointerDown(41, 1488f, 608f);
        Canvas c = new Canvas();
        Hash h = new Hash();
        int attacks = 0, shotFrames = 0;
        boolean was = false;
        for (int frame = 0; frame < 900; frame++) {
            if (frame == 240) g.pointerDown(42, 250f, 580f);
            if (frame == 241) g.pointerMove(42, 320f, 580f);
            if (frame == 360) g.pointerUp(42, 320f, 580f);
            g.tick(1f / 60f);
            if (frame % 2 == 0) g.draw(c);
            if (a.attacking && !was) attacks++;
            was = a.attacking;
            for (Fighter f : new Fighter[]{a,b}) {
                h.add(f.x); h.add(f.y); h.add(f.vx); h.add(f.vy); h.add(f.health);
                h.add(f.shield); h.add(f.cooldown); h.add(f.attackT); h.add(f.abilityT);
                h.add(f.weaponAngle); h.add(f.poise); h.add(f.weapon);
                h.add(f.dead ? 1 : 0); h.add(f.down ? 1 : 0); h.add(f.attacking ? 1 : 0);
                h.add(f.hitThisSwing ? 1 : 0);
                if (f.body != null && !f.dead) {
                    for (int j = 0; j < Ragdoll.N; j++) { h.add(f.body.x[j]); h.add(f.body.y[j]); }
                }
            }
            h.add(fieldFloat(g, "hitStop")); h.add(fieldFloat(g, "roundClock"));
            int n = (Integer) call(g, "debugShotCount", NONE);
            if (n > 0) shotFrames++;
            h.add(n);
            for (int i = 0; i < n; i++) {
                Projectile p = (Projectile) call(g, "debugShot", new Class<?>[]{int.class}, i);
                h.add(p.x); h.add(p.y); h.add(p.vx); h.add(p.vy); h.add(p.damage); h.add(p.owner);
            }
        }
        float damage = 20000f - a.health - b.health;
        boolean hasRanged = Weapons.DEFS[pWeapon].type != Weapons.MELEE
                || Weapons.DEFS[cpuWeapon].type != Weapons.MELEE;
        if (attacks < 3 || (hasRanged && shotFrames < 1) || damage <= 0f)
            throw new IllegalStateException("vacuous scenario: attacks=" + attacks + " shotFrames=" + shotFrames + " damage=" + damage);
        System.out.println(Weapons.name(pWeapon) + " vs " + Weapons.name(cpuWeapon)
                + " trace=" + Long.toHexString(h.n) + " attacks=" + attacks
                + " shotFrames=" + shotFrames + " damage=" + damage);
    }
    public static void main(String[] args) {
        boolean neutral = args.length > 0 && "--neutral".equals(args[0]);
        run(Weapons.SWORD, Weapons.BOW, 873L, neutral);
        run(Weapons.PISTOL, Weapons.HAMMER, 384L, neutral);
        run(Weapons.SPEAR, Weapons.KATANA, 123L, neutral);
    }
}
