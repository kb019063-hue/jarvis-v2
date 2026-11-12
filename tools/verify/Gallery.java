import android.graphics.Canvas;
import com.arena.duelist.*;
import raster.RasterDump;

/**
 * Renders the whole weapon catalogue so the art can actually be looked at.
 *
 * The arsenal grid and the fighters are the only two places weapons appear, and
 * neither can be judged from a hitbox test. This probe draws, at large scale:
 *
 *   1. every catalogue icon exactly as the arsenal card draws it, and
 *   2. every held weapon as a fighter carries it, in the combat pose.
 *
 * Both go through the real drawing code into a display list, which
 * tools/verify/render_menu.py rasterises with Pillow.
 *
 * Usage: java Gallery <outDir> [cols]
 */
public final class Gallery {

    private static RasterDump dump;

    private static void begin(String dir, String name, int w, int h) {
        try {
            dump = new RasterDump(dir + "/" + name + ".txt", w, h);
            Canvas.SINK = dump;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void end() {
        dump.close();
        Canvas.SINK = null;
    }

    /** Field for `--icons`: the same call the arsenal card makes. */
    public static void icons(String dir) {
        final int COLS = 5, ROWS = 5;         // 24 cards per sheet
        final float CELL = 132f;              // virtual units per cell
        final int PER = COLS * ROWS;
        final int sheets = (Weapons.COUNT + PER - 1) / PER;

        for (int sheet = 0; sheet < sheets; sheet++) {
            int w = (int) (CELL * COLS), h = (int) (CELL * ROWS);
            begin(dir, String.format("icons-%d", sheet), w, h);
            Painter g = new Painter(new Canvas());

            for (int i = 0; i < PER; i++) {
                int idx = sheet * PER + i;
                if (idx >= Weapons.COUNT) {
                    break;
                }
                int cx0 = (int) ((i % COLS) * CELL);
                int cy0 = (int) ((i / COLS) * CELL);

                // card plate, so the icon is judged on the surface it ships on
                g.rrect(cx0 + 5f, cy0 + 5f, CELL - 10f, CELL - 10f, 10f, 0xFF16203A);
                g.rrectStroke(cx0 + 5f, cy0 + 5f, CELL - 10f, CELL - 10f, 10f, 1.4f, 0xFF2A3A5C);

                float cx = cx0 + CELL / 2f;
                float cy = cy0 + CELL * 0.42f;
                // The arsenal passes s = min(1.15, cardW/84); a real card is
                // ~140 units wide, so this is the shipped size, doubled for
                // inspection.
                Weapons.icon(g, idx, cx, cy, 2.1f, Weapons.DEFS[idx].color);

                g.size(11f);
                g.textCenter(Weapons.DEFS[idx].name, cx, cy0 + CELL - 26f, 0xFFE6EDF7);
                g.size(9f);
                g.textCenter("#" + idx, cx, cy0 + CELL - 13f, 0xFF7A8AA6);
            }
            g.reset();
            end();
            System.out.println("wrote icons-" + sheet);
        }
    }

    /** Every weapon as a fighter holds it, hands on a plain backdrop. */
    public static void held(String dir) {
        final int COLS = 5, ROWS = 5;
        final float CELL = 170f;
        final int PER = COLS * ROWS;
        final int sheets = (Weapons.COUNT + PER - 1) / PER;

        for (int sheet = 0; sheet < sheets; sheet++) {
            int w = (int) (CELL * COLS), h = (int) (CELL * ROWS);
            begin(dir, String.format("held-%d", sheet), w, h);
            Painter g = new Painter(new Canvas());

            int slot = 0;
            for (int i = 0; i < PER; i++) {
                int idx = sheet * PER + i;
                if (idx >= Weapons.COUNT) {
                    break;
                }
                if (idx == Weapons.FIST || idx == Weapons.GAUNTLETS
                        || idx == Weapons.HOVER_BOOTS || idx == Weapons.TITAN_GAUNTLET) {
                    // drawn by the arm rig rather than drawWeapon
                    continue;
                }
                int cx0 = (int) ((slot % COLS) * CELL);
                int cy0 = (int) ((slot / COLS) * CELL);
                slot++;
                g.rrect(cx0 + 4f, cy0 + 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);

                Fighter f = new Fighter(0, "P1", 0f, 0f, false);
                f.giveWeapon(idx);
                f.weaponAngle = 0f;          // held out horizontally, as in a swing
                f.anim = 0.4f;

                g.c.save();
                g.c.translate(cx0 + CELL * 0.30f, cy0 + CELL * 0.50f);
                float k = 2.35f;
                g.c.scale(k, k);
                f.drawWeaponProbe(g);
                g.c.restore();
                g.reset();

                g.size(11f);
                g.textCenter(Weapons.DEFS[idx].name, cx0 + CELL / 2f, cy0 + CELL - 8f, 0xFFE6EDF7);
            }
            g.reset();
            end();
            System.out.println("wrote held-" + sheet);
        }
    }

    /**
     * A big single-cell view of the named weapons, for judging fine detail
     * (a barb, a chain link, a gem) that is invisible at card size.
     */
    public static void zoom(String dir, String csv) {
        String[] names = csv.split(",");
        final float CELL = 210f;
        begin(dir, "zoom", (int) CELL, (int) (CELL * names.length));
        Painter g = new Painter(new Canvas());
        for (int i = 0; i < names.length; i++) {
            int idx = -1;
            for (int k = 0; k < Weapons.COUNT; k++) {
                if (Weapons.DEFS[k].name.equalsIgnoreCase(names[i].trim())) {
                    idx = k;
                    break;
                }
            }
            if (idx < 0) {
                System.out.println("unknown weapon " + names[i]);
                continue;
            }
            float cy0 = CELL * i;
            g.rrect(4f, cy0 + 4f, CELL - 8f, CELL - 8f, 10f, 0xFF16203A);
            Weapons.icon(g, idx, CELL / 2f, cy0 + CELL * 0.46f, 4.4f,
                    Weapons.DEFS[idx].color);
            g.size(12f);
            g.textCenter(Weapons.DEFS[idx].name, CELL / 2f, cy0 + CELL - 12f, 0xFFE6EDF7);
        }
        g.reset();
        end();
        System.out.println("wrote zoom");
    }

    /**
     * Renders one bow at a series of draw depths, exactly as
     * Fighter.drawWeapon computes them, to check the draw cycle frame by frame.
     */
    /**
     * One bow across a whole draw cycle, using the same formulas Fighter uses
     * for the pose hand and the artwork, so the sequence can be judged frame by
     * frame instead of guessed at.
     */
    /**
     * One bow across a whole draw cycle, driven through the real per-frame
     * update so the pose hand and the artwork come from the same state.
     *
     * The draw target is a function of the remaining cooldown, so the probe
     * holds the cooldown at the value that asks for the wanted draw and lets
     * the easing settle, exactly as it would mid-match.
     */
    public static void bow(String dir) {
        // smoothstep(0.06, 0.62, k) = 1 - want  ->  pick k in [0.06, 0.62]
        final float[] ks = {0.62f, 0.34f, 0.16f, 0.06f};
        final String[] labels = {"braced", "loading", "near full", "full draw"};
        final float CELL = 320f;
        int w = (int) (CELL * ks.length), h = (int) CELL;
        begin(dir, "bow-draw", w, h);
        Painter g = new Painter(new Canvas());
        Maps.Arena arena = Maps.ALL[0];
        for (int i = 0; i < ks.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);

            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.BOW);
            f.aimX = 1f;
            f.aimY = 0f;
            f.facing = 1;
            f.spawnT = 0f;
            float cdMax = Math.max(0.18f, Weapons.DEFS[Weapons.BOW].cooldown);
            for (int t = 0; t < 90; t++) {
                f.cooldown = cdMax * ks[i];    // hold the ask, let the draw settle
                f.update(1f / 60f, arena, true, true, true);
            }

            g.c.save();
            g.c.translate(cx0 + CELL * 0.36f, CELL * 0.50f);
            g.c.scale(2.6f, 2.6f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(12f);
            g.textCenter(labels[i], cx0 + CELL / 2f, CELL - 24f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("draw %.2f", f.bowDraw),
                    cx0 + CELL / 2f, CELL - 10f, 0xFF7A8AA6);
            System.out.printf("%s: bowDraw=%.2f handGap=%.1f%n", labels[i],
                    f.bowDraw, Math.abs(f.handX() - f.offHandX()));
        }
        g.reset();
        end();
        System.out.println("wrote bow-draw");
        bowRelease(dir);
    }

    /**
     * The mechanisms of the two firearms, frame by frame: the pistol's slide
     * blowing back and returning to battery with the casing flung clear, and the
     * crossbow's string springing forward and being hauled back.
     */
    public static void firearms(String dir) {
        final float[] ts = {99f, 0f, 0.03f, 0.07f, 0.12f, 0.20f};
        final String[] labels = {"ready", "shot", "+3f", "+7f", "+12f", "+20f"};
        final float CELL = 340f;
        begin(dir, "firearm-pistol", (int) (CELL * ts.length), (int) CELL);
        Painter g = new Painter(new Canvas());
        for (int i = 0; i < ts.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.PISTOL);
            f.weaponAngle = 0f;
            f.anim = 0.4f;
            f.shotT = ts[i];
            g.c.save();
            g.c.translate(cx0 + CELL * 0.30f, CELL * 0.48f);
            g.c.scale(7.5f, 7.5f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(labels[i], cx0 + CELL / 2f, CELL - 22f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("kick %.2f", f.weaponKick()),
                    cx0 + CELL / 2f, CELL - 9f, 0xFF7A8AA6);
        }
        g.reset();
        end();
        System.out.println("wrote firearm-pistol");

        // the crossbow also gets its reload, which is most of its life
        final float[] ts2 = {99f, 0f, 0.03f, 0.07f, 0.12f, 0.20f, 99f};
        final String[] labels2 = {"ready", "shot", "+3f", "+7f", "+12f", "+20f", "reloading"};
        // the chain hook: claw open while loaded, clamped as the hook flies
        final float[] ts3 = {99f, 0f, 0.05f, 0.30f, 0.70f, 99f};
        final String[] labels3 = {"ready", "shot", "+3f", "+18f", "+42f", "reloading"};
        begin(dir, "firearm-hook", (int) (CELL * ts3.length), (int) CELL);
        g = new Painter(new Canvas());
        for (int i = 0; i < ts3.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.CHAIN_HOOK);
            f.weaponAngle = 0f;
            f.anim = 0.4f;
            f.shotT = ts3[i];
            if (i == ts3.length - 1) {
                f.ammo = 0;
                f.reloadT = Weapons.reloadTime(Weapons.CHAIN_HOOK) * 0.5f;
            }
            g.c.save();
            g.c.translate(cx0 + CELL * 0.30f, CELL * 0.48f);
            g.c.scale(4.4f, 4.4f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(labels3[i], cx0 + CELL / 2f, CELL - 22f, 0xFFE6EDF7);
        }
        g.reset();
        end();
        System.out.println("wrote firearm-hook");

        // the sniper's bolt get the same treatment
        begin(dir, "firearm-sniper", (int) (CELL * ts.length), (int) CELL);
        g = new Painter(new Canvas());
        for (int i = 0; i < ts.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.SNIPER);
            f.weaponAngle = 0f;
            f.anim = 0.4f;
            f.shotT = ts[i];
            g.c.save();
            g.c.translate(cx0 + CELL * 0.34f, CELL * 0.54f);
            g.c.scale(3.4f, 3.4f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(labels[i], cx0 + CELL / 2f, CELL - 22f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("kick %.2f", f.weaponKick()),
                    cx0 + CELL / 2f, CELL - 9f, 0xFF7A8AA6);
        }
        g.reset();
        end();
        System.out.println("wrote firearm-sniper");

        begin(dir, "firearm-crossbow", (int) (CELL * ts2.length), (int) CELL);
        g = new Painter(new Canvas());
        for (int i = 0; i < ts2.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.CROSSBOW);
            f.weaponAngle = 0f;
            f.anim = 0.4f;
            f.shotT = ts2[i];
            if (i == ts2.length - 1) {
                // half way into the reload: the string is being hauled back
                f.ammo = 0;
                f.reloadT = Weapons.reloadTime(Weapons.CROSSBOW) * 0.55f;
            }
            g.c.save();
            g.c.translate(cx0 + CELL * 0.30f, CELL * 0.50f);
            g.c.scale(5.4f, 5.4f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(labels2[i], cx0 + CELL / 2f, CELL - 22f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("span %.2f", f.crossbowSpan()),
                    cx0 + CELL / 2f, CELL - 9f, 0xFF7A8AA6);
        }
        g.reset();
        end();
        System.out.println("wrote firearm-crossbow");
    }

    /**
     * The flail through one real swing, driven by Fighter.update so the chain
     * lag comes from the actual simulation rather than hand-picked angles.
     */
    public static void flail(String dir) {
        final float CELL = 270f;
        final int FRAMES = 8;
        begin(dir, "flail-swing", (int) (CELL * FRAMES), (int) (CELL * 1.25f));
        Painter g = new Painter(new Canvas());
        Maps.Arena arena = Maps.ALL[0];
        Fighter f = new Fighter(0, "P1", 0f, 0f, false);
        f.giveWeapon(Weapons.FLAIL);
        f.aimX = 1f;
        f.aimY = 0f;
        f.anim = 0.4f;
        f.spawnT = 0f;
        // settle at rest first, so the hang angle is the simulated one
        for (int t = 0; t < 60; t++) {
            f.update(1f / 60f, arena, true, true, true);
        }
        int[] samples = {0, 2, 4, 7, 11, 16, 22, 30};
        int frame = 0;
        int next = 0;
        for (int t = 0; t <= 30 && next < samples.length; t++) {
            if (next == 0) {
                f.cooldown = 0f;
                f.startAttack();      // the swing that the head has to trail
            }
            while (next < samples.length && samples[next] == t) {
                float cx0 = CELL * next;
                g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL * 1.25f - 8f, 10f, 0xFF101A2E);
                g.c.save();
                g.c.translate(cx0 + CELL * 0.40f, CELL * 0.40f);
                g.c.scale(1.9f, 1.9f);
                f.drawWeaponAt(g, 0f, 0f);
                g.c.restore();
                g.reset();
                g.size(11f);
                g.textCenter("frame " + t, cx0 + CELL / 2f, CELL * 1.25f - 24f, 0xFFE6EDF7);
                g.size(10f);
                g.textCenter(String.format("head lag %+.2f rad", f.flailLag),
                        cx0 + CELL / 2f, CELL * 1.25f - 10f, 0xFF7A8AA6);
                next++;
            }
            if (next < samples.length) {
                f.input(0f, 1f, 0f, false, false, false);
                f.update(1f / 60f, arena, true, true, true);
                frame++;
            }
        }
        g.reset();
        end();
        System.out.println("wrote flail-swing (frames " + frame + ")");
    }

    /**
     * The yoyo through its cycle: sleeping, thrown out on a swing, and running
     * the around-the-world loop its special fires. Driven by the real update.
     */
    public static void yoyo(String dir) {
        final float CELL = 250f;
        final String[] labels = {"sleeping", "thrown", "reeling in",
                "loop 0.1s", "loop 0.3s", "loop 0.5s"};
        begin(dir, "yoyo-cycle", (int) (CELL * labels.length), (int) CELL);
        Painter g = new Painter(new Canvas());
        Maps.Arena arena = Maps.ALL[0];
        Fighter f = new Fighter(0, "P1", 0f, 0f, false);
        f.giveWeapon(Weapons.YOYO);
        f.aimX = 1f;
        f.aimY = 0f;
        f.anim = 0.4f;
        f.spawnT = 0f;
        for (int t = 0; t < 40; t++) {
            f.update(1f / 60f, arena, true, true, true);
        }
        float[] wantOut = {0f, 1f, 0.35f};
        for (int i = 0; i < labels.length; i++) {
            float cx0 = CELL * i;
            if (i < 3) {
                for (int t = 0; t < 45; t++) {
                    f.yoyoOut = f.yoyoOut + (wantOut[i] - f.yoyoOut) * 0.35f;
                    f.update(1f / 60f, arena, true, true, true);
                }
            } else {
                if (i == 3) {
                    f.yoyoOut = 1f;
                    f.skillCastT = 0.24f;      // the real cast signal
                    f.update(1f / 60f, arena, true, true, true);
                } else {
                    // step the loop on to the requested instant
                    for (int t = 0; t < 12; t++) {
                        f.update(1f / 60f, arena, true, true, true);
                    }
                }
            }
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            g.c.save();
            g.c.translate(cx0 + CELL * 0.26f, CELL * 0.50f);
            g.c.scale(3.2f, 3.2f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(labels[i], cx0 + CELL / 2f, CELL - 24f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("out %.2f", f.yoyoOut),
                    cx0 + CELL / 2f, CELL - 10f, 0xFF7A8AA6);
        }
        g.reset();
        end();
        System.out.println("wrote yoyo-cycle");
    }

    /**
     * The three spell implements, at rest and mid-cast. A caster whose crystal
     * does nothing when it casts is the whole point of this check.
     */
    public static void implements_(String dir) {
        final int[] ws = {Weapons.WAND, Weapons.ICE_STAFF, Weapons.SCEPTER};
        final float[] flares = {0f, 0.55f, 1f};
        final float CELL = 250f;
        begin(dir, "implement-cast", (int) (CELL * ws.length), (int) (CELL * flares.length));
        Painter g = new Painter(new Canvas());
        for (int row = 0; row < flares.length; row++) {
            for (int col = 0; col < ws.length; col++) {
                float x0 = CELL * col, y0 = CELL * row;
                g.rrect(x0 + 4f, y0 + 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
                Fighter f = new Fighter(0, "P1", 0f, 0f, false);
                f.giveWeapon(ws[col]);
                f.weaponAngle = 0f;
                f.anim = 0.4f;
                // castFlare() reads skillFlashT, so drive the real timer
                f.skillFlashT = 0.30f * flares[row];
                g.c.save();
                g.c.translate(x0 + CELL * 0.20f, y0 + CELL * 0.52f);
                g.c.scale(3.0f, 3.0f);
                f.drawWeaponAt(g, 0f, 0f);
                g.c.restore();
                g.reset();
                if (row == 0) {
                    g.size(11f);
                    g.textCenter(Weapons.DEFS[ws[col]].name,
                            x0 + CELL / 2f, y0 + CELL - 10f, 0xFFE6EDF7);
                }
            }
        }
        g.reset();
        end();
        System.out.println("wrote implement-cast");
    }

    /** The instants after the string is loosed, to check the release snap. */
    public static void bowRelease(String dir) {
        final float[] ts = {0f, 0.04f, 0.09f, 0.16f, 0.26f};
        final float CELL = 260f;
        begin(dir, "bow-release", (int) (CELL * ts.length), (int) CELL);
        Painter g = new Painter(new Canvas());
        Maps.Arena arena = Maps.ALL[0];
        for (int i = 0; i < ts.length; i++) {
            float cx0 = CELL * i;
            g.rrect(cx0 + 4f, 4f, CELL - 8f, CELL - 8f, 10f, 0xFF101A2E);
            Fighter f = new Fighter(0, "P1", 0f, 0f, false);
            f.giveWeapon(Weapons.BOW);
            f.aimX = 1f; f.aimY = 0f; f.facing = 1; f.spawnT = 0f;
            // mirror the real decay: the tick eases the draw out at ~40/s
            f.bowDraw = (float) Math.exp(-ts[i] * 26f);
            f.bowReleaseT = ts[i];
            float flex = f.bowLimbFlex();
            g.c.save();
            g.c.translate(cx0 + CELL * 0.36f, CELL * 0.52f);
            g.c.scale(2.4f, 2.4f);
            f.drawWeaponAt(g, 0f, 0f);
            g.c.restore();
            g.reset();
            g.size(11f);
            g.textCenter(String.format("t=%.2fs", ts[i]), cx0 + CELL / 2f, CELL - 24f, 0xFFE6EDF7);
            g.size(10f);
            g.textCenter(String.format("flex %.2f", flex), cx0 + CELL / 2f, CELL - 10f, 0xFF7A8AA6);
        }
        g.reset();
        end();
        System.out.println("wrote bow-release");
        firearms(dir);
        flail(dir);
        yoyo(dir);
        implements_(dir);
    }

    public static void main(String[] args) {
        String dir = args.length > 0 ? args[0] : "/tmp/gallery";
        new java.io.File(dir).mkdirs();
        if (args.length > 1 && args[1].equals("bow")) {
            bow(dir);
            return;
        }
        if (args.length > 2 && args[1].equals("zoom")) {
            zoom(dir, args[2]);
            return;
        }
        icons(dir);
        held(dir);
    }

    private Gallery() {
    }
}
