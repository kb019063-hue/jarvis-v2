import android.content.Context;
import android.graphics.Canvas;
import android.media.SoundPool;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;

/** v0.4.0 integration: cosmetic settings, event wiring, UI and gameplay invariance. */
public final class CombatFeelAudit {
    static int checks, failures;
    static final Class<?>[] NONE = new Class<?>[0];

    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + name
                + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }
    static Object call(Object obj, String name, Class<?>[] types, Object... args) {
        try {
            Method m = obj.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object field(Object obj, String name) {
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(obj);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static boolean near(float a, float b) { return Math.abs(a - b) < 0.0001f; }
    static final class Host implements Game.Host {
        int pitched, buzzes, voice;
        float lastRate, lastPitch;
        public void announce(String text) { voice++; }
        public void announce(String text, float pitch) { voice++; lastPitch = pitch; }
        public void setBright(boolean on) { }
        public void vibrate(int ms) { buzzes++; }
        public void sfx(int id) { }
        public void sfx(int id, float volume, float rate) { pitched++; lastRate = rate; }
    }
    static Game boot(Host host) {
        Game g = new Game(new Context(), host);
        g.resize(1600, 720);
        g.profile.voice = false;
        g.profile.sound = false;
        g.profile.controlConfig = Profile.CTRL_CONFIG_B;
        call(g, "debugSeed", new Class<?>[]{long.class}, 873L);
        call(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, 0, 0);
        call(g, "debugStartFight", NONE);
        call(g, "debugSuppressPickups", NONE);
        return g;
    }
    static Fighter fighter(Game g, int i) {
        return (Fighter) call(g, "debugFighter", new Class<?>[]{int.class}, i);
    }

    static float[] find(ArrayList<float[]> buttons, int action) {
        for (float[] b : buttons) if ((int) b[0] == action) return b;
        return null;
    }

    /** A complete deterministic fight, including real touch and CPU decisions. */
    static final class Trace {
        long hash = 0xcbf29ce484222325L;
        float damage;
        int attacks;
        void add(int n) { hash ^= n; hash *= 0x100000001b3L; }
        void add(float n) { add(Float.floatToIntBits(n)); }
    }
    static Trace simulate(boolean realism, boolean read, boolean reduce) {
        return simulate(realism, read, reduce, Profile.QUALITY_AUTO, false);
    }
    static Trace simulate(boolean realism, boolean read, boolean reduce, int quality, boolean surface) {
        Host host = new Host();
        Game g = boot(host);
        g.profile.quality = quality;
        call(g, "syncParticleBudget", NONE);
        g.feel.realism = realism;
        g.feel.readAttacks = read;
        g.feel.reduceEffects = reduce;
        Fighter a = fighter(g, 0), b = fighter(g, 1);
        float floor = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        a.reset(650f, floor); b.reset(770f, floor);
        a.giveWeapon(Weapons.SWORD); b.giveWeapon(Weapons.BOW);
        a.health = a.maxHealth = 10000f; b.health = b.maxHealth = 10000f;
        a.spawnT = b.spawnT = 0f;
        a.faceDirection(1); b.faceDirection(-1);
        // A real Config B attack hold. The player and CPU can still use their
        // existing attack timings, collisions, shield logic and AI normally.
        g.pointerDown(41, 1488f, 608f);
        float rs = ((Number) call(g, "surfaceRenderScale", NONE)).floatValue();
        Canvas canvas = surface ? new Canvas(android.graphics.Bitmap.createBitmap(
                Math.round(1600 * rs), Math.round(720 * rs), android.graphics.Bitmap.Config.ARGB_8888))
                : new Canvas();
        Trace t = new Trace();
        boolean wasAttacking = false;
        for (int frame = 0; frame < 900; frame++) {
            if (frame == 240) g.pointerDown(42, 250f, 580f);
            if (frame == 241) g.pointerMove(42, 320f, 580f);
            if (frame == 360) g.pointerUp(42, 320f, 580f);
            g.tick(1f / 60f);
            if (frame % 2 == 0) {
                if (surface) call(g, "drawToSurface", new Class<?>[]{Canvas.class}, canvas);
                else g.draw(canvas);
            }
            if (a.attacking && !wasAttacking) t.attacks++;
            wasAttacking = a.attacking;
            for (Fighter f : new Fighter[]{a,b}) {
                t.add(f.x); t.add(f.y); t.add(f.vx); t.add(f.vy);
                t.add(f.health); t.add(f.shield); t.add(f.cooldown); t.add(f.attackT);
                t.add(f.abilityT); t.add(f.weaponAngle); t.add(f.poise);
                t.add(f.weapon); t.add(f.dead ? 1 : 0); t.add(f.down ? 1 : 0);
                t.add(f.attacking ? 1 : 0); t.add(f.hitThisSwing ? 1 : 0);
                if (f.body != null && !f.dead) {
                    for (int j = 0; j < Ragdoll.N; j++) {
                        t.add(f.body.x[j]); t.add(f.body.y[j]);
                    }
                }
            }
            t.add(((Number) field(g, "hitStop")).floatValue());
            t.add(((Number) field(g, "roundClock")).floatValue());
            int n = (Integer) call(g, "debugShotCount", NONE);
            t.add(n);
            for (int i = 0; i < n; i++) {
                Projectile p = (Projectile) call(g, "debugShot", new Class<?>[]{int.class}, i);
                t.add(p.x); t.add(p.y); t.add(p.vx); t.add(p.vy); t.add(p.damage); t.add(p.owner);
            }
        }
        g.pointerUp(41, 1488f, 608f);
        t.damage = 20000f - a.health - b.health;
        return t;
    }

    public static void main(String[] args) {
        // 1. Graded impacts affect visual feedback only.
        float[] damage = {4f, 9f, 16f, 25f};
        boolean graded = true;
        for (int i = 0; i < damage.length; i++) {
            CombatFeel f = new CombatFeel();
            f.onHit(0, 1, damage[i], 1f, 0f, Weapons.SWORD, false, false, 10f, 20f);
            graded &= f.hitTier == i && near(f.impactHold, CombatFeel.HIT_STOP[i]);
        }
        check("four graded visual impact holds", graded, "25/55/90/120 ms; no simulation pause added");
        CombatFeel guard = new CombatFeel();
        guard.onHit(0, 1, 9f, 1f, 0f, Weapons.SWORD, true, false, false, 0f, 0f);
        boolean lightGuard = guard.hitTier == 1;
        guard.onHit(0, 1, 9f, 1f, 0f, Weapons.SWORD, true, true, false, 0f, 0f);
        check("only a shield BREAK receives the maximum guard impact tier",
                lightGuard && guard.hitTier == 3 && near(guard.impactHold, 0.12f), "");
        CombatFeel normal = new CombatFeel(), reduced = new CombatFeel();
        reduced.reduceEffects = true;
        normal.onHit(0, 1, 25f, 1f, 0f, Weapons.HAMMER, false, false, 0f, 0f);
        reduced.onHit(0, 1, 25f, 1f, 0f, Weapons.HAMMER, false, false, 0f, 0f);
        check("reduce effects lowers hold, shake, flash and disables extra haptics",
                reduced.impactHold < normal.impactHold && reduced.flash < normal.flash
                        && reduced.shakeX < normal.shakeX && !reduced.pollHaptic(), "");
        check("heavy impact haptic is graded and rate-limited",
                normal.hapticMs == 28 && normal.pollHaptic() && !normal.pollHaptic(), "28 ms");
        CombatFeel blade = new CombatFeel(), blunt = new CombatFeel();
        blade.onHit(0, 1, 12f, 1f, 0f, Weapons.SWORD, false, false, 0f, 0f);
        blunt.onHit(0, 1, 12f, 1f, 0f, Weapons.HAMMER, false, false, 0f, 0f);
        check("blade and hammer use different material pitches", blade.hitRate > blunt.hitRate, "");
        check("fists and gauntlets are not classified as ringing blades",
                !CombatFeel.isBlade(Weapons.FIST) && !CombatFeel.isBlade(Weapons.GAUNTLETS), "");

        // 2. Heat is bounded and responds to actual events.
        CombatFeel heat = new CombatFeel();
        heat.onHit(0, 1, 9f, 1f, 0f, Weapons.SWORD, false, false, 0f, 0f);
        float landed = heat.heat;
        heat.onDodge(0, 0f, 0f); float dodged = heat.heat;
        heat.onParry(0); float parried = heat.heat;
        heat.onShieldBreak(0); float broken = heat.heat;
        heat.onHit(1, 0, 9f, -1f, 0f, Weapons.HAMMER, false, false, 0f, 0f);
        float hit = heat.heat;
        heat.update(0.05f);
        check("heat rises on hits, dodge, parry and shield break",
                landed > 0f && dodged > landed && parried > dodged && broken > parried, "");
        check("heat falls on damage and naturally decays", hit < broken && heat.heat < hit, "");
        for (int i = 0; i < 100; i++) heat.onDodge(0, 0f, 0f);
        check("heat never exceeds 100", heat.heat <= 100f, "");
        heat.setHealthPct(0.1f);
        check("last stand activates only below quarter health", heat.lastStand > 0f, "");
        heat.setHealthPct(0.5f);
        check("last stand clears above quarter health", heat.lastStand == 0f, "");
        heat.onComboBreak(5);
        check("broken combo retains its displayed streak", heat.comboPeak == 5 && heat.comboBreak > 0f, "");
        CombatFeel land = new CombatFeel(), softLand = new CombatFeel();
        softLand.reduceEffects = true;
        land.onLanding(900f); softLand.onLanding(900f);
        check("hard landing camera dip respects reduce effects",
                land.shakeY > 0f && softLand.shakeY < land.shakeY, "");

        // 3. Incoming warning and graze must not turn distant or outgoing shots into threats.
        CombatFeel warnings = new CombatFeel();
        boolean inbound = warnings.onShot(true, 0f, 0f, 1000f, 0f, 300f, 0f);
        boolean farMiss = warnings.onShot(true, 0f, 0f, 1000f, 0f, 300f, 500f);
        boolean friendly = warnings.onShot(false, 0f, 0f, 1000f, 0f, 300f, 0f);
        boolean away = warnings.onShot(true, 0f, 0f, -1000f, 0f, 300f, 0f);
        check("incoming warning only for a near, hostile, approaching shot",
                inbound && !farMiss && !friendly && !away, "");
        warnings.readAttacks = false;
        check("READ ENEMY ATTACKS OFF suppresses warnings",
                !warnings.onShot(true, 0f, 0f, 1000f, 0f, 300f, 0f), "");
        warnings.readAttacks = true;
        for (int i = 0; i < 12; i++) warnings.onShot(true, i, 0f, 1000f, 0f, 300f, 0f);
        boolean allLive = true;
        for (float t : warnings.warnT) allLive &= t > 0f;
        check("warning ring rotates without growing beyond its six slots",
                warnings.warnCount == warnings.warnT.length && allLive, "");
        for (int i = 0; i < 30; i++) warnings.update(0.05f);
        boolean allExpired = true;
        for (float t : warnings.warnT) allExpired &= t == 0f;
        check("warnings expire", allExpired, "");
        warnings.onSwingStart(1, Weapons.HAMMER, 100f, 200f, true);
        check("CPU swing generates a family-specific wind-up tell",
                warnings.tellA[1] > 0f && warnings.tellFamily[1] == CombatFeel.FAM_OVERHEAD, "");
        warnings.tellA[1] = 0f;
        warnings.onSkillCast(1, Weapons.BOW, 100f, 200f, true);
        check("CPU skill casts generate an immediate tell without delaying the cast",
                warnings.tellA[1] > 0f && warnings.tellFamily[1] == CombatFeel.FAM_RANGED, "");
        warnings.readAttacks = false; warnings.tellA[1] = 0f;
        warnings.onSwingStart(1, Weapons.HAMMER, 100f, 200f, true);
        check("readability toggle also suppresses CPU tells", warnings.tellA[1] == 0f, "");

        // 4. K.O. effects are contextual and do not fabricate rewards.
        CombatFeel ko = new CombatFeel();
        ko.onKO(1, 0, 50f, 70f, 1f, 0f, Weapons.HAMMER, 2, false, 0.8f);
        check("ordinary K.O. is not a rare finish", !ko.rareFinish && ko.koRingT > 0f, "");
        check("K.O. alone does not claim coins / XP", ko.rewardT == 0f, "");
        ko.onReward(50f, 70f);
        check("actual reward starts the flight", ko.rewardT > 0f, "");
        ko.onKO(1, 0, 50f, 70f, 1f, 0f, Weapons.SWORD, 5, false, 0.8f);
        check("five-hit finish is rare and contextual", ko.rareFinish && ko.callout.toString().contains("5-HIT"), "");
        ko.onKO(0, -1, 50f, 70f, 1f, 0f, Weapons.SWORD, 0, false, 0.8f);
        check("environmental K.O. says ring out, not a weapon or rare finish",
                !ko.rareFinish && ko.callout.toString().equals("RING OUT"), "");
        ko.onKO(1, 0, 50f, 70f, 1f, 0f, Weapons.SWORD, 0, false, true, 0.8f);
        check("shield-break callout is based on the actual final hit",
                ko.callout.toString().contains("SHIELD BREAK"), "");

        // 5. Settings and per-weapon/difficulty match records persist separately.
        Context ctx = new Context();
        Profile profile = new Profile(ctx);
        profile.resetRivalry(); profile.save();
        profile.feelRealism = false; profile.feelReadAttacks = false; profile.feelReduceEffects = true;
        profile.recordRivalResult(Weapons.BOW, 1, false);
        profile.recordRivalResult(Weapons.BOW, 1, false);
        profile.recordRivalResult(Weapons.BOW, 2, true);
        profile.recordRivalResult(Weapons.SWORD, 1, true);
        profile.save();
        Profile reloaded = new Profile(ctx);
        check("all three feel preferences persist", !reloaded.feelRealism
                && !reloaded.feelReadAttacks && reloaded.feelReduceEffects, "");
        check("rival records are isolated by weapon AND difficulty",
                reloaded.rivalLosses(Weapons.BOW, 1) == 2 && reloaded.rivalWins(Weapons.BOW, 1) == 0
                        && reloaded.rivalWins(Weapons.BOW, 2) == 1
                        && reloaded.rivalWins(Weapons.SWORD, 1) == 1, "");
        reloaded.resetRivalry(); reloaded.save();
        check("reset progress clears every rivalry record", new Profile(ctx).rivalLosses(Weapons.BOW, 1) == 0, "");
        // Put global stub prefs back to normal for the UI and trace tests.
        reloaded.feelRealism = true; reloaded.feelReadAttacks = true; reloaded.feelReduceEffects = false;
        reloaded.save();

        // 6. Each aspect ratio must offer an accessible settings entry and a
        // non-overlapping modal, not merely avoid overlap by hiding the button.
        int[][] sizes = {{800,480},{1024,600},{1280,720},{1600,720},{1920,1200},
                {2400,1080},{2560,1600},{3840,2160},{1024,1024},{720,720}};
        boolean allReachable = true, allGraphics = true, allModal = true, compactClear = true;
        String bad = "";
        for (int[] size : sizes) {
            Game ui = LayoutAudit.newGame(size[0], size[1]);
            float scale = size[1] / 540f, viewW = size[0] / scale;
            LayoutAudit.goTo(ui, 3, scale);
            ArrayList<float[]> bs = LayoutAudit.buttons(ui);
            float[] open = find(bs, LayoutAudit.action("A_FEEL_OPEN"));
            float[] qualityButton = find(bs, LayoutAudit.action("A_QUALITY"));
            allGraphics &= qualityButton != null;
            if (viewW < 800f && qualityButton != null && open != null) {
                // The CPU label baseline is 418, and the scope note is at 532.
                // Hitbox-only checks missed buttons drawn over both labels.
                compactClear &= qualityButton[2] > 420f && open[4] < 524f;
            }
            if (open == null) { allReachable = false; bad += " " + size[0] + "x" + size[1]; continue; }
            LayoutAudit.tap(ui, open, scale);
            ArrayList<float[]> modal = LayoutAudit.buttons(ui);
            boolean ok = find(modal, LayoutAudit.action("A_FEEL_REALISM")) != null
                    && find(modal, LayoutAudit.action("A_FEEL_READ")) != null
                    && find(modal, LayoutAudit.action("A_FEEL_REDUCE")) != null
                    && find(modal, LayoutAudit.action("A_FEEL_CLOSE")) != null;
            for (int i = 0; i < modal.size(); i++) {
                float[] a = modal.get(i);
                ok &= a[1] >= 0f && a[2] >= 0f && a[3] <= viewW && a[4] <= 540f;
                for (int j = i + 1; j < modal.size(); j++) {
                    float[] b = modal.get(j);
                    ok &= !(a[1] < b[3] - 1f && b[1] < a[3] - 1f
                            && a[2] < b[4] - 1f && b[2] < a[4] - 1f);
                }
            }
            allModal &= ok;
            ui.backPressed();
            allModal &= !(Boolean) field(ui, "feelOpen");
        }
        check("combat-feel settings reachable at every tested size", allReachable, bad);
        check("adding combat feel does not hide graphics setting", allGraphics, "");
        check("square settings controls avoid the CPU label and footer scope note", compactClear, "");
        check("modal buttons fit, do not overlap, and Back closes modal", allModal, "");
        Game toggle = LayoutAudit.newGame(1600, 720);
        LayoutAudit.goTo(toggle, 3, 720f / 540f);
        LayoutAudit.tap(toggle, find(LayoutAudit.buttons(toggle), LayoutAudit.action("A_FEEL_OPEN")), 720f / 540f);
        LayoutAudit.tap(toggle, find(LayoutAudit.buttons(toggle), LayoutAudit.action("A_FEEL_REDUCE")), 720f / 540f);
        Particles poolFx = (Particles) field(toggle, "fx");
        check("comfort toggle persists immediately and lowers particle budget",
                toggle.profile.feelReduceEffects && new Profile(ctx).feelReduceEffects && poolFx.budget() <= 96,
                "budget=" + poolFx.budget());
        LayoutAudit.tap(toggle, find(LayoutAudit.buttons(toggle), LayoutAudit.action("A_FEEL_REDUCE")), 720f / 540f);

        // Exercise warning, graze and surface marks through real Game hooks.
        Host projectileHost = new Host();
        Game shots = boot(projectileHost);
        Fighter player = fighter(shots, 0), enemy = fighter(shots, 1);
        player.reset(500f, 300f); enemy.reset(800f, 300f);
        player.spawnT = enemy.spawnT = 0f;
        Projectile inboundShot = new Projectile(Weapons.PISTOL, enemy.id, 200f, 294f, 1000f, 0f);
        call(shots, "debugAddShot", new Class<?>[]{Projectile.class}, inboundShot);
        call(shots, "debugUpdateShots", new Class<?>[]{float.class}, 1f / 60f);
        check("in-flight hostile projectile triggers its warning once",
                inboundShot.warningDone && shots.feel.warnCount == 1, "");
        Projectile miss = new Projectile(Weapons.PISTOL, enemy.id, 550f, 337f, 1000f, 0f);
        miss.prevX = 450f; miss.prevY = 337f;
        call(shots, "maybeGrazePlayer", new Class<?>[]{Projectile.class, Fighter.class}, miss, enemy);
        check("swept projectile just outside the body produces one graze", miss.grazeDone && shots.feel.grazeT > 0f, "");
        shots.feel.grazeT = 0f;
        Projectile direct = new Projectile(Weapons.PISTOL, enemy.id, 550f, 294f, 1000f, 0f);
        direct.prevX = 450f; direct.prevY = 294f;
        call(shots, "maybeGrazePlayer", new Class<?>[]{Projectile.class, Fighter.class}, direct, enemy);
        check("a direct hit is never advertised as a graze", !direct.grazeDone && shots.feel.grazeT == 0f, "");
        Maps.Platform surface = Maps.ALL[0].platforms.get(0);
        call(shots, "addSurfaceImpactMark", new Class<?>[]{float.class,float.class,int.class},
                500f, surface.r.top - 10f, 0xFFFFFFFF);
        boolean hasMark = false;
        for (float t0 : shots.feel.markT) hasMark |= t0 > 0f;
        check("heavy surface hit creates a fading platform mark", hasMark, "");
        Game rivalry = boot(new Host());
        rivalry.profile.resetRivalry(); rivalry.profile.save();
        rivalry.profile.difficulty = 1;
        fighter(rivalry, 1).giveWeapon(Weapons.BOW);
        rivalry.profile.recordRivalResult(Weapons.BOW, 1, false);
        rivalry.profile.recordRivalResult(Weapons.BOW, 1, false);
        rivalry.profile.save();
        call(rivalry, "endMatch", new Class<?>[]{boolean.class}, true);
        Profile result = new Profile(ctx);
        check("Quick Fight records a real match win after a losing rivalry",
                result.rivalWins(Weapons.BOW, 1) == 1 && result.rivalLosses(Weapons.BOW, 1) == 2
                        && rivalry.feel.callout.toString().contains("RIVAL DEFEATED"), "");
        result.resetRivalry(); result.save();

        // 7. Actual engine integration: killing projectile retains its weapon
        // and direction even if the attacker equips something else meanwhile.
        Host h = new Host();
        Game game = boot(h);
        Fighter a = fighter(game, 0), b = fighter(game, 1);
        a.reset(500f, 300f); b.reset(650f, 300f);
        a.health = 50f; a.maxHealth = 100f;
        a.spawnT = b.spawnT = 0f;
        a.giveWeapon(Weapons.HAMMER);
        Projectile arrow = new Projectile(Weapons.BOW, a.id, 640f, 295f, 900f, 100f);
        b.health = 5f;
        float dealt = b.damage(12f, 250f, -110f, false);
        call(game, "recordProjectileHit", new Class<?>[]{Fighter.class, Fighter.class, float.class,
                boolean.class, Projectile.class, boolean.class}, a, b, dealt, false, arrow, false);
        call(game, "spawnRagdolls", NONE);
        check("K.O. uses the actual projectile weapon, not current held weapon",
                game.feel.callout.toString().contains(Weapons.name(Weapons.BOW)), game.feel.callout.toString());
        check("K.O. directional effect follows projectile travel", game.feel.koDirX > 0.9f
                && game.feel.koDirY > 0f, "");
        int count = game.feel.koCount;
        call(game, "spawnRagdolls", NONE);
        check("K.O. event is delivered only once", game.feel.koCount == count, "");
        check("ordinary damaged-player K.O. does not trigger special finish", !game.feel.rareFinish, "");
        game.feel.calloutT = 1f;
        game.pointerDown(71, 1488f, 608f);
        Object attackButton = field(game, "atkBtnA");
        check("tap dismisses K.O. callout without swallowing attack input",
                game.feel.callout.length() == 0 && ((Integer) field(attackButton, "pointer")) == 71, "");
        game.pointerUp(71, 1488f, 608f);

        // 8. Pitched audio stays in the valid Android SoundPool range.
        SoundFx.setEnabled(true); SoundFx.init(ctx);
        SoundPool pool = SoundPool.lastCreated();
        pool.simulateLoadComplete(1, 0);
        SoundFx.play(SoundFx.HIT, 2f, 10f);
        check("audio rate and volume are safely clamped", pool.lastRate == 2f && pool.lastLeft == 1f, "");
        SoundFx.play(SoundFx.HIT, Float.NaN, Float.NaN);
        check("audio handles NaN parameters safely", pool.lastRate == 1f && pool.lastLeft == 0f, "");
        SoundFx.release();

        // 9. Compare the complete authoritative trace on/off under live CPU,
        // actual touch, weapon attacks, physics and projectiles.
        Trace on = simulate(true, true, false);
        Trace off = simulate(false, false, true);
        check("live combat trace is bit-identical with all feel settings changed",
                on.hash == off.hash, Long.toHexString(on.hash) + " / " + Long.toHexString(off.hash));
        check("invariance trace actually includes attacks and damage",
                on.attacks > 2 && on.damage > 0f, "attacks=" + on.attacks + " damage=" + on.damage);
        Trace highSurface = simulate(true, true, false, Profile.QUALITY_HIGH, true);
        Trace leanSurface = simulate(true, true, false, Profile.QUALITY_PERFORMANCE, true);
        check("HIGH and PERFORMANCE Surface paths preserve the same live fight trace",
                highSurface.hash == leanSurface.hash && highSurface.damage > 0f,
                Long.toHexString(highSurface.hash) + " / " + Long.toHexString(leanSurface.hash));

        System.out.println("checks=" + checks + " failures=" + failures);
        if (failures > 0) System.exit(1);
    }
}
