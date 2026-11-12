import android.content.Context;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.lang.reflect.*;
import raster.RasterDump;

/**
 * Renders menu screens to a PNG so the layout can actually be looked at.
 *
 * The probes prove hitboxes are on screen; they cannot tell you a button looks
 * wrong. This drives the real Game.draw through a display-list sink and lets
 * tools/verify/render_menu.py rasterise it with Pillow.
 *
 * Usage: java Shots <outDir> [width height]
 */
public final class Shots {
    static Method draw;

    static void call(Object o, String n, Class<?>[] t, Object... a) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, t);
            m.setAccessible(true);
            m.invoke(o, a);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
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

    static Game game(int pw, int ph) {
        Canvas.WIDTH = pw;
        Canvas.HEIGHT = ph;
        Game g = new Game(new Context(), new Game.Host() {
            public void announce(String t) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(pw, ph);
        return g;
    }

    /** Draws the current screen into `file` + ".txt" for the renderer. */
    static void shot(Game g, String dir, String name) {
        String path = dir + "/" + name + ".txt";
        try {
            RasterDump dump = new RasterDump(path, Canvas.WIDTH, Canvas.HEIGHT);
            Canvas.SINK = dump;
            Method d = Game.class.getMethod("draw", Canvas.class);
            d.invoke(g, new Canvas());
            dump.close();
            Canvas.SINK = null;
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        System.out.println("wrote " + path);
    }

    static void tap(Game g, int action) {
        // hitboxes are built by the draw pass, so draw once before reading them
        g.draw(new Canvas());
        float[] p = (float[]) invoke(g, "debugBtnCenter", new Class<?>[] { int.class }, action);
        if (p == null) {
            System.out.println("  no button for action " + action);
            return;
        }
        float k = Canvas.HEIGHT / 540f;
        g.pointerDown(9, p[0] * k, p[1] * k);
        g.pointerUp(9, p[0] * k, p[1] * k);
        g.tick(1f / 60f);
        g.draw(new Canvas());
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

    public static void main(String[] args) {
        String dir = args.length > 0 ? args[0] : "/tmp/shots";
        int pw = args.length > 2 ? Integer.parseInt(args[1]) : 1600;
        int ph = args.length > 2 ? Integer.parseInt(args[2]) : 720;
        new java.io.File(dir).mkdirs();

        Game g = game(pw, ph);
        shot(g, dir, "title");

        // Supreme Duelist-style matchup lobby, reached when pressing 1 PLAYER
        tap(g, action("A_QUICK"));
        shot(g, dir, "loadout");

        // Cycle center map preview right to Lava Pit
        tap(g, action("A_MAP_NEXT"));
        tap(g, action("A_MAP_NEXT"));
        shot(g, dir, "loadout-map-cycled");

        // Expand left 1P weapon drawer beside 1P
        tap(g, action("A_TOGGLE_P1_WEAPONS"));
        shot(g, dir, "loadout-drawer-open");

        // Select a locked weapon (Sword, 120 coins): BUY button appears in drawer footer
        int locked = Weapons.SWORD;
        tap(g, action("A_WEAPON_BASE") + locked);
        shot(g, dir, "loadout-locked");

        // Buy it: unlocks & equips immediately on 1P
        tap(g, action("A_WEAPON_BUY"));
        shot(g, dir, "loadout-bought");

        // Scroll down to bottom of drawer: Energy Blade (1500, most expensive) is last
        tap(g, action("A_P1_SCROLL_DOWN"));
        tap(g, action("A_P1_SCROLL_DOWN"));
        tap(g, action("A_P1_SCROLL_DOWN"));
        tap(g, action("A_P1_SCROLL_DOWN"));
        tap(g, action("A_WEAPON_BASE") + Weapons.ENERGY_BLADE);
        shot(g, dir, "loadout-scrolled-end");

        // Close drawer and open the 10-map overview grid
        tap(g, action("A_TOGGLE_P1_WEAPONS"));
        tap(g, action("A_LOADOUT_NEXT"));
        shot(g, dir, "maps");

        // 2P lobby with both side drawers expanded simultaneously
        Game twoP = game(pw, ph);
        tap(twoP, action("A_LOCAL"));
        tap(twoP, action("A_TOGGLE_P1_WEAPONS"));
        tap(twoP, action("A_TOGGLE_P2_WEAPONS"));
        shot(twoP, dir, "loadout-2p-both-drawers");

        // a wide window shows the loadout side panel; START begins the match
        Game w = game(pw, ph);
        tap(w, action("A_QUICK"));
        tap(w, action("A_LOADOUT_NEXT"));
        tap(w, action("A_MAP_BASE") + 3);
        shot(w, dir, "maps-selected");

        // a live match, to prove the renderer handles the world too
        Game live = game(pw, ph);
        call(live, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 3);
        call(live, "debugStartFight", new Class<?>[] {});
        for (int i = 0; i < 90; i++) live.tick(1f / 60f);
        shot(live, dir, "match");

        Game h = game(pw, ph);
        tap(h, action("A_SETTINGS"));
        shot(h, dir, "settings");
        tap(h, action("A_FEEL_OPEN"));
        shot(h, dir, "settings-feel");
        Game i = game(pw, ph);
        tap(i, action("A_STYLE"));
        tap(i, action("A_BACK_GEAR_BASE") + 2);
        shot(i, dir, "style");
        Game j = game(pw, ph);
        tap(j, action("A_ARSENAL"));
        shot(j, dir, "shop");
        Game k = game(pw, ph);
        tap(k, action("A_HOW"));
        shot(k, dir, "how");
        Game bl = game(pw, ph);
        tap(bl, action("A_BOSS"));
        shot(bl, dir, "boss-loadout");
        Game cd = game(pw, ph);
        cd.profile.starter = Weapons.SWORD;
        call(cd, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 0);
        for (int t = 0; t < 20; t++) cd.tick(1f / 60f);
        shot(cd, dir, "duel-countdown");
        Game fb = game(pw, ph);
        fb.profile.skinColor = 0xFFFFE52E;
        call(fb, "debugStartMatch", new Class<?>[] { int.class, int.class }, 5, 0);
        for (int t = 0; t < 20; t++) fb.tick(1f / 60f);
        shot(fb, dir, "football-yellow-skin");

        // Realism showcase 1: Active high-visibility shield absorbing a Pistol volley on bright Sky Temple
        Game sh = game(pw, ph);
        call(sh, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 3);
        call(sh, "debugStartFight", new Class<?>[] {});
        Fighter shP1 = (Fighter) invoke(sh, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter shCpu = (Fighter) invoke(sh, "debugFighter", new Class<?>[] { int.class }, 1);
        shCpu.cpu = false;
        float skyFloor = Maps.ALL[3].platforms.get(0).r.top - Fighter.FEET;
        shP1.reset(950f, skyFloor);
        shCpu.reset(1230f, skyFloor);
        shP1.spawnT = shCpu.spawnT = 0f;
        shCpu.giveWeapon(Weapons.PISTOL);
        shCpu.facing = -1;
        float ks = ph / 540f;
        sh.pointerDown(1, 160f * ks, 360f * ks);
        sh.pointerMove(1, 160f * ks, 460f * ks);
        for (int t = 0; t < 4; t++) sh.tick(1f / 60f);
        Projectile shHit = new Projectile(Weapons.PISTOL, 1, shP1.x + 62f, shP1.y - 6f, -960f, 0f);
        shHit.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        call(sh, "debugAddShot", new Class<?>[] { Projectile.class }, shHit);
        sh.tick(1f / 60f);
        Projectile shFly = new Projectile(Weapons.PISTOL, 1, shCpu.x - 60f, shCpu.y - 6f, -960f, 0f);
        shFly.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        call(sh, "debugAddShot", new Class<?>[] { Projectile.class }, shFly);
        sh.tick(1f / 60f);
        shot(sh, dir, "shield-block");

        // Realism showcase 2: Sword slashing & deflecting a Pistol bullet on Neon Alley
        Game df = game(pw, ph);
        call(df, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 1);
        call(df, "debugStartFight", new Class<?>[] {});
        Fighter dfP1 = (Fighter) invoke(df, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter dfP2 = (Fighter) invoke(df, "debugFighter", new Class<?>[] { int.class }, 1);
        float neonFloor = Maps.ALL[1].platforms.get(0).r.top - Fighter.FEET;
        dfP1.reset(900f, neonFloor);
        dfP2.reset(1160f, neonFloor);
        dfP1.spawnT = dfP2.spawnT = 0f;
        dfP1.giveWeapon(Weapons.SWORD);
        dfP2.giveWeapon(Weapons.PISTOL);
        dfP1.cooldown = 0f;
        dfP1.facing = 1;
        dfP2.facing = -1;
        for (int t = 0; t < 2; t++) df.tick(1f / 60f);
        df.pointerDown(1, 140f * ks, 420f * ks);
        df.pointerMove(1, 215f * ks, 420f * ks);
        for (int t = 0; t < 4; t++) df.tick(1f / 60f);
        Projectile dfBullet = new Projectile(Weapons.PISTOL, 1, dfP1.x + 42f, dfP1.y - 6f, -920f, 0f);
        dfBullet.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        call(df, "debugAddShot", new Class<?>[] { Projectile.class }, dfBullet);
        df.tick(1f / 60f);
        df.tick(1f / 60f);
        shot(df, dir, "sword-deflect");

        // Bow draw cycle in a live match: braced, half drawn, at full draw.
        // These are real renders of the real fighter, not posed artwork.
        {
            String[] tags = {"bow-brace", "bow-loading", "bow-full-draw"};
            float[] draws = {0f, 0.55f, 1f};
            for (int bi = 0; bi < tags.length; bi++) {
                Game bw = game(pw, ph);
                call(bw, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 1);
                call(bw, "debugStartFight", new Class<?>[] {});
                Fighter a = (Fighter) invoke(bw, "debugFighter", new Class<?>[] { int.class }, 0);
                Fighter b2 = (Fighter) invoke(bw, "debugFighter", new Class<?>[] { int.class }, 1);
                float neonFloor2 = Maps.ALL[1].platforms.get(0).r.top - Fighter.FEET;
                a.reset(960f, neonFloor2);
                b2.reset(1240f, neonFloor2);
                a.spawnT = b2.spawnT = 0f;
                a.giveWeapon(Weapons.BOW);
                b2.giveWeapon(Weapons.SWORD);
                b2.cpu = false;
                a.cooldown = 0f;
                a.aimX = 1f; a.aimY = 0f;
                for (int t = 0; t < 6; t++) bw.tick(1f / 60f);
                // Held at the requested draw while the match keeps rendering.
                for (int t = 0; t < 3; t++) {
                    a.bowDraw = draws[bi];
                    a.bowReleaseT = 99f;
                    a.cooldown = 0f;
                    bw.tick(1f / 60f);
                }
                a.bowDraw = draws[bi];
                a.bowReleaseT = 99f;
                shot(bw, dir, tags[bi]);
            }
        }

        // Firearm mechanisms in a live match: pistol slide back with the casing
        // out, and the crossbow with its string forward just after the shot.
        {
            String[] ftags = {"pistol-slide-back", "crossbow-released",
                    "sniper-bolt-back", "chain-hook-claw-shut", "flail-mid-swing",
                    "yoyo-thrown"};
            int[] fweapons = {Weapons.PISTOL, Weapons.CROSSBOW,
                    Weapons.SNIPER, Weapons.CHAIN_HOOK, Weapons.FLAIL, Weapons.YOYO};
            for (int fi = 0; fi < ftags.length; fi++) {
                Game fw = game(pw, ph);
                call(fw, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 1);
                call(fw, "debugStartFight", new Class<?>[] {});
                Fighter a = (Fighter) invoke(fw, "debugFighter", new Class<?>[] { int.class }, 0);
                Fighter b2 = (Fighter) invoke(fw, "debugFighter", new Class<?>[] { int.class }, 1);
                float neonFloor3 = Maps.ALL[1].platforms.get(0).r.top - Fighter.FEET;
                a.reset(960f, neonFloor3);
                b2.reset(1240f, neonFloor3);
                a.spawnT = b2.spawnT = 0f;
                a.giveWeapon(fweapons[fi]);
                b2.giveWeapon(Weapons.SWORD);
                b2.cpu = false;
                a.aimX = 1f; a.aimY = 0f;
                for (int t = 0; t < 6; t++) fw.tick(1f / 60f);
                a.shotT = 0.035f;          // 2 frames after the trigger
                if (fweapons[fi] == Weapons.FLAIL) {
                    // Catch it at the moment the haft has stopped dead and the
                    // head is still travelling: that is the frame the chain lag
                    // is actually visible.
                    a.cooldown = 0f;
                    a.startAttack();
                    for (int t = 0; t < 14; t++) fw.tick(1f / 60f);
                } else if (fweapons[fi] == Weapons.YOYO) {
                    // mid-swing, so the disc is out at full string
                    a.cooldown = 0f;
                    a.startAttack();
                    for (int t = 0; t < 10; t++) fw.tick(1f / 60f);
                } else if (fweapons[fi] == Weapons.CHAIN_HOOK) {
                    a.shotT = 0f;          // claw fully clamped
                    fw.tick(1f / 60f);
                }
                shot(fw, dir, ftags[fi]);
            }
        }

        // Realism showcase 3: Hand-planted ledge grab & vault over Lava Core's molten pit
        Game lc = game(pw, ph);
        call(lc, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 2);
        call(lc, "debugStartFight", new Class<?>[] {});
        Fighter lcP1 = (Fighter) invoke(lc, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter lcCpu = (Fighter) invoke(lc, "debugFighter", new Class<?>[] { int.class }, 1);
        lcCpu.cpu = false;
        float lavaLip = Maps.ALL[2].platforms.get(0).r.left;
        float lavaTop = Maps.ALL[2].platforms.get(0).r.top;
        lcP1.reset(lavaLip - 8f, lavaTop - 8f);
        lcCpu.reset(lavaLip + 260f, lavaTop - Fighter.FEET);
        lcP1.spawnT = lcCpu.spawnT = 0f;
        lcP1.onGround = false;
        lcP1.vx = 40f;
        lcP1.vy = 160f;
        lc.pointerDown(1, 140f * ks, 430f * ks);
        lc.pointerMove(1, 210f * ks, 420f * ks);
        for (int t = 0; t < 4; t++) lc.tick(1f / 60f);
        shot(lc, dir, "ledge-climb");

        // Realism showcase 4: Downward torso chop deflecting a torso bullet + upright two-handed Pistol
        Game td = game(pw, ph);
        call(td, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 8);
        call(td, "debugStartFight", new Class<?>[] {});
        Fighter tdP1 = (Fighter) invoke(td, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter tdP2 = (Fighter) invoke(td, "debugFighter", new Class<?>[] { int.class }, 1);
        float dojoFloor = Maps.ALL[8].platforms.get(0).r.top - Fighter.FEET;
        tdP1.reset(820f, dojoFloor);
        tdP2.reset(1080f, dojoFloor);
        tdP1.spawnT = tdP2.spawnT = 0f;
        tdP1.giveWeapon(Weapons.ENERGY_BLADE);
        tdP2.giveWeapon(Weapons.PISTOL);
        tdP1.cooldown = 0.60f;
        tdP1.facing = 1;
        tdP2.facing = -1;
        for (int t = 0; t < 2; t++) td.tick(1f / 60f);
        td.pointerDown(1, 160f * ks, 380f * ks);
        td.pointerMove(1, 172f * ks, 462f * ks);
        td.tick(1f / 60f);
        td.tick(1f / 60f);
        Projectile torsoShot = new Projectile(Weapons.PISTOL, 1, tdP1.x + 34f, tdP1.y - 3f, -920f, 0f);
        torsoShot.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        call(td, "debugAddShot", new Class<?>[] { Projectile.class }, torsoShot);
        td.tick(1f / 60f);
        td.tick(1f / 60f);
        shot(td, dir, "torso-down-deflect");

        // Realism showcase 5: Two-handed Spear grip vs Two-handed drawn Bow & nocked arrow
        Game gp = game(pw, ph);
        call(gp, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 3);
        call(gp, "debugStartFight", new Class<?>[] {});
        Fighter gpP1 = (Fighter) invoke(gp, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter gpP2 = (Fighter) invoke(gp, "debugFighter", new Class<?>[] { int.class }, 1);
        gpP1.reset(940f, skyFloor);
        gpP2.reset(1180f, skyFloor);
        gpP1.spawnT = gpP2.spawnT = 0f;
        gpP1.giveWeapon(Weapons.SPEAR);
        gpP2.giveWeapon(Weapons.BOW);
        gpP1.facing = 1;
        gpP2.facing = -1;
        gpP2.aimX = -1f;
        gpP2.aimY = -0.08f;
        gp.pointerDown(1, 160f * ks, 410f * ks);
        for (int t = 0; t < 5; t++) {
            float a = -0.9f + t * 0.25f;
            gp.pointerMove(1, (160f + (float) Math.cos(a) * 68f) * ks,
                    (410f + (float) Math.sin(a) * 68f) * ks);
            gp.tick(1f / 60f);
        }
        shot(gp, dir, "grip-spear-vs-bow");

        // Phase 5 showcase 1: Customize screen showing all 8 headgear archetypes & zoomedRonin preview
        Game cs = game(pw, ph);
        cs.profile.starter = Weapons.SWORD;
        tap(cs, action("A_STYLE"));
        tap(cs, action("A_HAIR_BASE") + 4); // RONIN Kasa
        for (int t = 0; t < 18; t++) cs.tick(1f / 60f);
        shot(cs, dir, "customize-archetypes");

        // Phase 5 showcase 2: Dynamic sprinting & airborne martial-arts clash (Ninja vs Overlord Crown)
        Game cm = game(pw, ph);
        call(cm, "debugStartMatch", new Class<?>[] { int.class, int.class }, 3, 8); // M_BOSS on Dojo
        call(cm, "debugStartFight", new Class<?>[] {});
        call(cm, "spawnBoss", new Class<?>[] { int.class }, 4); // THE OVERLORD (Crown + Energy Blade)
        Fighter cmP1 = (Fighter) invoke(cm, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter cmBoss = (Fighter) invoke(cm, "debugFighter", new Class<?>[] { int.class }, 1);
        cmP1.reset(800f, dojoFloor);
        cmBoss.reset(1020f, dojoFloor);
        cmP1.spawnT = cmBoss.spawnT = 0f;
        cmP1.hair = 2; // NINJA BAND
        cmP1.giveWeapon(Weapons.DUAL_SABERS);
        cmBoss.hair = 7; // ROYAL CROWN
        cmBoss.accent = 0xFFFFCF48;
        cmBoss.giveWeapon(Weapons.ENERGY_BLADE);
        cm.pointerDown(1, 160f * ks, 410f * ks);
        cm.pointerMove(1, 228f * ks, 396f * ks);
        for (int t = 0; t < 16; t++) {
            cm.tick(1f / 60f);
        }
        shot(cm, dir, "combat-archetypes-motion");

        // Phase 7/8 showcase: Pre-match lobby with IMPOSSIBLE CPU, Cyber Foundry & GIANT GEAR
        Game gg = game(pw, ph);
        gg.profile.coins = 5000;
        gg.profile.buy(Weapons.KATANA);
        gg.profile.starter = Weapons.KATANA;
        gg.profile.hairStyle = 4; // RONIN KASA
        gg.profile.difficulty = 4; // IMPOSSIBLE
        tap(gg, action("A_QUICK"));
        tap(gg, action("A_MAP_PREV")); // wrap to Cyber Foundry (12/12)
        tap(gg, action("A_TOGGLE_P2_WEAPONS"));
        tap(gg, action("A_P2_SCROLL_DOWN"));
        tap(gg, action("A_P2_SCROLL_DOWN"));
        tap(gg, action("A_P2_SCROLL_DOWN"));
        tap(gg, action("A_P2_SCROLL_DOWN"));
        tap(gg, action("A_P2_WEAPON_BASE") + Weapons.SCYTHE);
        tap(gg, action("A_TOGGLE_P2_WEAPONS"));
        tap(gg, action("A_MODIFIER_NEXT")); // GIANT GEAR
        for (int t = 0; t < 12; t++) gg.tick(1f / 60f);
        shot(gg, dir, "lobby-giant-gear");

        // Phase 7 showcase 2: Chain Hook live tether yank vs Reaper Scythe + Ice Staff frost under VAMPIRE mod
        Game na = game(pw, ph);
        call(na, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 8); // Local on Dojo
        call(na, "debugStartFight", new Class<?>[] {});
        call(na, "debugSetBattleModifier", new Class<?>[] { int.class }, 5); // MOD_VAMPIRE
        Fighter naP1 = (Fighter) invoke(na, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter naP2 = (Fighter) invoke(na, "debugFighter", new Class<?>[] { int.class }, 1);
        naP1.reset(760f, dojoFloor);
        naP2.reset(1030f, dojoFloor);
        naP1.spawnT = naP2.spawnT = 0f;
        naP1.hair = 2;
        naP2.hair = 5;
        naP1.giveWeapon(Weapons.CHAIN_HOOK);
        naP2.giveWeapon(Weapons.SCYTHE);
        naP1.cooldown = 0f;
        naP2.cooldown = 0f;
        naP2.chillT = 1.8f;
        naP1.facing = 1;
        naP2.facing = -1;
        for (int t = 0; t < 6; t++) {
            naP1.input(0f, 1f, -0.05f, false, t == 0, false);
            naP2.input(0f, -1f, 0f, false, t == 2, false);
            na.tick(1f / 60f);
        }
        shot(na, dir, "combat-new-arsenal");

        // Phase 8 showcase: Cyber Foundry interactive stage (Jump Pad, Explosive Barrel & Power Orbs)
        Game cf = game(pw, ph);
        cf.profile.difficulty = 4; // IMPOSSIBLE
        call(cf, "debugStartMatch", new Class<?>[] { int.class, int.class }, 0, 11); // Cyber Foundry
        call(cf, "debugStartFight", new Class<?>[] {});
        Fighter cfP1 = (Fighter) invoke(cf, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter cfP2 = (Fighter) invoke(cf, "debugFighter", new Class<?>[] { int.class }, 1);
        float foundryFloor = Maps.ALL[11].platforms.get(0).r.top - Fighter.FEET;
        cfP1.reset(790f, foundryFloor);
        cfP2.reset(1000f, foundryFloor);
        cfP1.spawnT = cfP2.spawnT = 0f;
        cfP1.giveWeapon(Weapons.KATANA);
        cfP2.giveWeapon(Weapons.ENERGY_BLADE);
        call(cf, "debugSpawnPowerOrb", new Class<?>[] { int.class, float.class, float.class },
                1, 1080f, 704f);
        cf.pointerDown(1, 140f * ks, 448f * ks);
        cf.pointerMove(1, 152f * ks, 380f * ks); // launch smoothly off Jump Pad!
        for (int t = 0; t < 10; t++) {
            cf.tick(1f / 60f);
        }
        shot(cf, dir, "interactive-foundry-combat");

        // Phase 9 showcase 1: In-Game Custom Map Editor (CYBER theme, ledges, blocks, pads, barrels, lava)
        Game me = game(pw, ph);
        tap(me, action("A_QUICK"));
        tap(me, action("A_LOADOUT_NEXT")); // S_MAPS
        tap(me, action("A_MAP_EDITOR_TOGGLE"));
        tap(me, action("A_ED_CLEAR"));
        tap(me, action("A_ED_THEME")); // INFERNO
        tap(me, action("A_ED_THEME")); // GLACIER
        tap(me, action("A_ED_THEME")); // CYBER
        // Place symmetric high ledges + center pillar + jump pads + explosive barrels + lava edge
        tap(me, action("A_ED_TOOL_BASE") + 0); // LEDGE
        me.pointerDown(1, 390f * ks, 270f * ks);
        me.pointerUp(1, 390f * ks, 270f * ks);
        me.pointerDown(1, 810f * ks, 270f * ks);
        me.pointerUp(1, 810f * ks, 270f * ks);
        tap(me, action("A_ED_TOOL_BASE") + 1); // BLOCK
        me.pointerDown(1, 600f * ks, 345f * ks);
        me.pointerUp(1, 600f * ks, 345f * ks);
        tap(me, action("A_ED_TOOL_BASE") + 2); // PAD
        me.pointerDown(1, 320f * ks, 392f * ks);
        me.pointerUp(1, 320f * ks, 392f * ks);
        me.pointerDown(1, 880f * ks, 392f * ks);
        me.pointerUp(1, 880f * ks, 392f * ks);
        tap(me, action("A_ED_TOOL_BASE") + 3); // BARREL
        me.pointerDown(1, 515f * ks, 392f * ks);
        me.pointerUp(1, 515f * ks, 392f * ks);
        tap(me, action("A_ED_TOOL_BASE") + 4); // LAVA
        me.pointerDown(1, 600f * ks, 442f * ks);
        me.pointerUp(1, 600f * ks, 442f * ks);
        tap(me, action("A_ED_TOOL_BASE") + 11); // SAW
        me.pointerDown(1, 600f * ks, 215f * ks);
        me.pointerUp(1, 600f * ks, 215f * ks);
        shot(me, dir, "map-editor");

        // Phase 9 showcase 2: Live duel inside that player-built Custom Stage!
        tap(me, action("A_PLAY_CUSTOM"));
        call(me, "debugStartFight", new Class<?>[] {});
        Fighter meP1 = (Fighter) invoke(me, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter meP2 = (Fighter) invoke(me, "debugFighter", new Class<?>[] { int.class }, 1);
        meP1.spawnT = meP2.spawnT = 0f;
        meP1.giveWeapon(Weapons.DUAL_SABERS);
        meP2.giveWeapon(Weapons.KATANA);
        for (int t = 0; t < 18; t++) {
            me.tick(1f / 60f);
        }
        shot(me, dir, "custom-stage-combat");

        // Phase 9 showcase 3: Trophies & Daily Login Rewards modal on Title Screen
        Game tr = game(pw, ph);
        tr.profile.wins = 10;
        tr.profile.bestStreak = 5;
        tr.profile.bestWave = 6;
        tr.profile.customMapsSaved = 1;
        tr.profile.addXp(560); // Lv.5 CHAMPION
        tr.profile.claimAchievement(0); // FIRST BLOOD already claimed
        tr.profile.save();
        tap(tr, action("A_TROPHIES_TOGGLE"));
        shot(tr, dir, "trophies-daily");

        // Phase 10 showcase 1: 4-Stickman Party Arena Lobby (2V2 TEAM · 4P LOCAL)
        Game pl = game(pw, ph);
        tap(pl, action("A_PARTY"));
        call(pl, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 1, 4);
        for (int t = 0; t < 12; t++) pl.tick(1f / 60f);
        shot(pl, dir, "party-lobby");

        // Phase 10 showcase 2: Live 4-Fighter Party Brawl (4 corner joysticks + new 24-weapon gear!)
        Game pb = game(pw, ph);
        call(pb, "debugConfigureParty", new Class<?>[] { int.class, int.class }, 0, 4); // 4P FFA, 4 sticks
        call(pb, "debugSetBattleModifier", new Class<?>[] { int.class }, 6); // RADIOACTIVE
        call(pb, "debugStartMatch", new Class<?>[] { int.class, int.class }, action("M_PARTY"), 11); // Cyber Foundry
        call(pb, "debugStartFight", new Class<?>[] {});
        Fighter[] pfs = (Fighter[]) invoke(pb, "debugFighters", new Class<?>[] {});
        float pfFloor = Maps.ALL[11].platforms.get(0).r.top - Fighter.FEET;
        pfs[0].reset(720f, pfFloor);
        pfs[1].reset(1080f, pfFloor);
        pfs[2].reset(860f, pfFloor - 85f);
        pfs[3].reset(1220f, pfFloor);
        for (int pi = 0; pi < 4; pi++) pfs[pi].spawnT = 0f;
        pfs[0].giveWeapon(Weapons.HOVER_BOOTS);
        pfs[1].giveWeapon(Weapons.BATTLE_GUITAR);
        pfs[2].giveWeapon(Weapons.SHURIKEN);
        pfs[3].giveWeapon(Weapons.PORTAL_GUN);
        pfs[0].facing = 1;
        pfs[2].facing = 1;
        pfs[1].facing = -1;
        pfs[3].facing = -1;
        for (int t = 0; t < 8; t++) {
            pfs[2].input(0.3f, 1f, 0.08f, false, t == 0, false);
            pfs[3].input(-0.3f, -1f, 0.02f, false, t == 1, false);
            pfs[1].input(0f, -1f, 0f, false, t == 2, false);
            pb.tick(1f / 60f);
        }
        shot(pb, dir, "party-4p-brawl");

        // Phase 11 showcase 1: Live SUMO KOOUT on Sumo Shrine (Knockback % HUD, conveyors, Flail vs Battle Parasol)
        Game ko = game(pw, ph);
        call(ko, "debugConfigureKoout", new Class<?>[] { int.class }, 2);
        call(ko, "debugStartMatch", new Class<?>[] { int.class, int.class }, action("M_KOOUT"), 15); // Sumo Shrine
        call(ko, "debugStartFight", new Class<?>[] {});
        Fighter koA = (Fighter) invoke(ko, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter koB = (Fighter) invoke(ko, "debugFighter", new Class<?>[] { int.class }, 1);
        float sumoFloor = Maps.ALL[15].platforms.get(0).r.top - Fighter.FEET;
        koA.reset(910f, sumoFloor);
        koB.reset(1160f, sumoFloor - 95f);
        koA.kooutMode = koB.kooutMode = true;
        koA.kooutDamage = 64f;
        koB.kooutDamage = 188f;
        koA.spawnT = koB.spawnT = 0f;
        koA.giveWeapon(Weapons.FLAIL);
        koB.giveWeapon(Weapons.UMBRELLA);
        koA.facing = 1;
        koB.facing = -1;
        koB.onGround = false;
        koB.vy = 190f;
        for (int t = 0; t < 6; t++) {
            koA.input(0.4f, 1f, -0.1f, false, t == 0, false);
            ko.tick(1f / 60f);
        }
        shot(ko, dir, "koout-sumo");

        // Phase 11 showcase 2: Kinetic Arena (Factory Belt conveyors + moving bridge + Laser Gun vs Void Scepter)
        Game kb = game(pw, ph);
        call(kb, "debugSetBattleModifier", new Class<?>[] { int.class }, 8); // MOD_MIRROR
        call(kb, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 12); // Factory Belt
        call(kb, "debugStartFight", new Class<?>[] {});
        Fighter kbA = (Fighter) invoke(kb, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter kbB = (Fighter) invoke(kb, "debugFighter", new Class<?>[] { int.class }, 1);
        kbA.reset(560f, 725f - Fighter.FEET);
        kbB.reset(1220f, 725f - Fighter.FEET);
        kbA.spawnT = kbB.spawnT = 0f;
        kbA.giveWeapon(Weapons.LASER_GUN);
        kbB.giveWeapon(Weapons.SCEPTER);
        kbA.facing = 1;
        kbB.facing = -1;
        kbA.abilityT = kbB.abilityT = 0f;
        call(kb, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, 0f);
        call(kb, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 1, -1f, 0f);
        for (int t = 0; t < 5; t++) {
            kb.tick(1f / 60f);
        }
        shot(kb, dir, "kinetic-factory-belt");

        // Phase 12 showcase 1: Live CROWN RUSH on Quantum Lab (Golden Crown carrier, Angel Wings + Titan Gauntlet vs Demon Wings + Chainsaw, Warp Portals & Conveyors)
        Game cr = game(pw, ph);
        cr.profile.backGear = 2;   // Angel Wings
        cr.profile.p2BackGear = 3; // Demon Wings
        call(cr, "debugStartMatch", new Class<?>[] { int.class, int.class }, action("M_CROWN"), 18); // Quantum Lab
        call(cr, "debugStartFight", new Class<?>[] {});
        Fighter crA = (Fighter) invoke(cr, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter crB = (Fighter) invoke(cr, "debugFighter", new Class<?>[] { int.class }, 1);
        crB.cpu = false;
        crA.reset(1080f, 725f - Fighter.FEET);
        crB.reset(1280f, 725f - Fighter.FEET);
        crA.spawnT = crB.spawnT = 0f;
        crA.backGear = 2;
        crB.backGear = 3;
        crA.giveWeapon(Weapons.TITAN_GAUNTLET);
        crB.giveWeapon(Weapons.CHAINSAW);
        crA.facing = 1;
        crB.facing = -1;
        call(cr, "debugPlaceCrown", new Class<?>[] { float.class, float.class }, crA.x, crA.y - 6f);
        for (int t = 0; t < 180; t++) {
            cr.tick(1f / 60f);
        }
        crA.abilityT = 0f;
        call(cr, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, 0f);
        for (int t = 0; t < 3; t++) {
            cr.tick(1f / 60f);
        }
        shot(cr, dir, "crown-rush-warp");

        // Phase 12 showcase 2: Cyclone Spire Wind Tunnels (Cyber Jetpack + Sniper Rail vs Raijin Ring + Tethered Yo-Yo)
        Game wg = game(pw, ph);
        call(wg, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 17); // Cyclone Spire
        call(wg, "debugStartFight", new Class<?>[] {});
        Fighter wgA = (Fighter) invoke(wg, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter wgB = (Fighter) invoke(wg, "debugFighter", new Class<?>[] { int.class }, 1);
        wgA.reset(690f, 675f);
        wgB.reset(1120f, 705f - Fighter.FEET);
        wgA.spawnT = wgB.spawnT = 0f;
        wgA.onGround = false;
        wgA.vy = -180f;
        wgA.backGear = 4; // Cyber Jetpack
        wgB.backGear = 6; // Raijin Ring
        wgA.giveWeapon(Weapons.SNIPER);
        wgB.giveWeapon(Weapons.YOYO);
        wgA.facing = 1;
        wgB.facing = -1;
        wgA.abilityT = wgB.abilityT = 0f;
        call(wg, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, 0.05f);
        call(wg, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 1, -1f, -0.05f);
        for (int t = 0; t < 5; t++) {
            wg.tick(1f / 60f);
        }
        shot(wg, dir, "cyclone-spire-gale");

        // Phase 13 showcase 1: Live BOMB TAG on Bumper Dome (Overhead sizzling fuse, Shock Bumpers, Plasma Glaive vs Spell Grimoire Tri-Cast)
        Game bt = game(pw, ph);
        call(bt, "debugConfigureBombTag", new Class<?>[] { int.class }, 2);
        call(bt, "debugStartMatch", new Class<?>[] { int.class, int.class }, action("M_BOMBTAG"), 21); // Bumper Dome
        call(bt, "debugStartFight", new Class<?>[] {});
        Fighter btA = (Fighter) invoke(bt, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter btB = (Fighter) invoke(bt, "debugFighter", new Class<?>[] { int.class }, 1);
        btA.reset(980f, 705f - Fighter.FEET);
        btB.reset(1220f, 705f - Fighter.FEET);
        btA.spawnT = btB.spawnT = 0f;
        btA.backGear = 3; // Demon Wings
        btB.backGear = 2; // Angel Wings
        btA.giveWeapon(Weapons.TWINBLADE);
        btB.giveWeapon(Weapons.GRIMOIRE);
        btA.facing = 1;
        btB.facing = -1;
        call(bt, "debugSetBombTagState", new Class<?>[] { int.class, float.class }, 0, 2.7f);
        btA.abilityT = btB.abilityT = 0f;
        call(bt, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, -0.05f);
        call(bt, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 1, -1f, 0.02f);
        for (int t = 0; t < 4; t++) {
            bt.tick(1f / 60f);
        }
        shot(bt, dir, "bomb-tag-bumpers");

        // Phase 13 showcase 2: Astral Nexus (Engi Wrench Auto-Turret Drone + Pyro Torch Dragon Breath & Thermal Burn)
        Game an = game(pw, ph);
        call(an, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 23); // Astral Nexus
        call(an, "debugStartFight", new Class<?>[] {});
        Fighter anA = (Fighter) invoke(an, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter anB = (Fighter) invoke(an, "debugFighter", new Class<?>[] { int.class }, 1);
        anA.reset(990f, 705f - Fighter.FEET);
        anB.reset(1280f, 705f - Fighter.FEET);
        anA.spawnT = anB.spawnT = 0f;
        anA.backGear = 4; // Cyber Jetpack
        anB.backGear = 5; // Crossed Katana
        anA.giveWeapon(Weapons.WRENCH);
        anB.giveWeapon(Weapons.FLAMETHROWER);
        anB.burnT = 2.0f;
        anA.facing = 1;
        anB.facing = -1;
        anA.abilityT = anB.abilityT = 0f;
        call(an, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, 0f);
        call(an, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 1, -1f, -0.05f);
        for (int t = 0; t < 24; t++) {
            an.tick(1f / 60f);
        }
        shot(an, dir, "astral-nexus-turret");

        // Phase 14 showcase: Hyperion Spire (Armed Gold Skill Joystick + Skill Pylons + Meteor Staff Astral Rain + Rocket Salvo)
        Game hs = game(pw, ph);
        call(hs, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 24); // Hyperion Spire
        call(hs, "debugStartFight", new Class<?>[] {});
        Fighter hsA = (Fighter) invoke(hs, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter hsB = (Fighter) invoke(hs, "debugFighter", new Class<?>[] { int.class }, 1);
        hsA.reset(640f, 845f - Fighter.FEET);
        hsB.reset(1280f, 705f - Fighter.FEET);
        hsA.spawnT = hsB.spawnT = 0f;
        hsA.backGear = 2; // Archangel Wings
        hsB.backGear = 6; // Demon Wings
        hsA.giveWeapon(Weapons.METEOR_STAFF);
        hsB.giveWeapon(Weapons.ROCKET);
        hsA.facing = 1;
        hsB.facing = -1;
        hsA.abilityT = hsB.abilityT = 0f;
        call(hs, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 0, 1f, -0.08f);
        call(hs, "debugUseAbility", new Class<?>[] { int.class, float.class, float.class }, 1, -1f, 0.08f);
        for (int t = 0; t < 8; t++) {
            hs.tick(1f / 60f);
        }
        // Re-arm P1's skill and hold stick deflected right-up so the Armed Gold Aim Vector renders live!
        hsA.abilityT = 0f;
        hs.pointerDown(1, 140f * ks, 420f * ks);
        hs.pointerMove(1, 215f * ks, 392f * ks);
        hs.tick(1f / 60f);
        shot(hs, dir, "hyperion-skill-overhaul");

        // Phase 16 showcase: Sawblade Sanctum (Phantom Roll Afterimages + Perfect Dodge + Patrolling Plasma Saws)
        Game ev = game(pw, ph);
        call(ev, "debugStartMatch", new Class<?>[] { int.class, int.class }, 1, 33); // Sawblade Sanctum
        call(ev, "debugStartFight", new Class<?>[] {});
        Fighter evA = (Fighter) invoke(ev, "debugFighter", new Class<?>[] { int.class }, 0);
        Fighter evB = (Fighter) invoke(ev, "debugFighter", new Class<?>[] { int.class }, 1);
        float evFloor = Maps.ALL[33].platforms.get(0).r.top - Fighter.FEET;
        evA.reset(760f, evFloor);
        evB.reset(1080f, evFloor);
        evA.spawnT = evB.spawnT = 0f;
        evA.backGear = 2; // Archangel Wings
        evB.backGear = 4; // Cyber Jetpack
        evA.giveWeapon(Weapons.KATANA);
        evB.giveWeapon(Weapons.TESLA_COIL);
        evA.facing = 1;
        evB.facing = -1;
        evB.startAttack();
        call(ev, "debugAddShot", new Class<?>[] { Projectile.class },
                new Projectile(Weapons.TESLA_COIL, 1, 820f, evFloor - 8f, -860f, 0f));
        call(ev, "triggerFighterEvade", new Class<?>[] { Fighter.class, int.class }, evA, 1);
        for (int t = 0; t < 4; t++) {
            ev.tick(1f / 60f);
        }
        shot(ev, dir, "phantom-evasion-saws");

        System.out.println("done");
    }
}
