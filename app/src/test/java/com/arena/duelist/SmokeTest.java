package com.arena.duelist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Smoke tests: drive real matches through the engine while rendering every
 * frame to a Bitmap. Catches crashes in combat, round flow, menus and drawing,
 * and exports PNG screenshots for the repo.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// xhdpi is part of the contract, not decoration: the touch-control layout sizes
// itself in dp (STICK_RADIUS_DP and friends resolved against displayDensity /
// scale) so that a real phone keeps the historic 74-unit joystick. Robolectric
// otherwise defaults to mdpi, which shrinks every control by 25%, and the
// literal pixel gestures below then land outside the hit areas -- the stick
// never reads as deflected, so whip and double-nudge evades silently die.
@Config(sdk = 33, manifest = Config.NONE, qualifiers = "xhdpi")
public class SmokeTest {

    private static final int SCREEN_W = 1600;
    private static final int SCREEN_H = 720;
    private static final int RESULT_SCREEN = 6;

    private Bitmap bmp;
    private Canvas canvas;
    private Game game;
    private FakeHost host;

    private static final class FakeHost implements Game.Host {
        int announcements;

        @Override
        public void announce(String text) {
            announcements++;
        }

        @Override
        public void setBright(boolean on) {
        }

        @Override
        public void vibrate(int ms) {
        }

        @Override
        public void sfx(int id) {
        }
    }

    /**
     * Robolectric keeps one Application (and therefore one SharedPreferences
     * file) for the whole test class, so settings written by an earlier test
     * leak into later ones. The control-layout editor tests persist a fixed
     * stick anchor, which silently re-maps every pointer coordinate used by
     * the evasion tests and made them fail on a clean checkout. Clear the
     * persisted profile before each test so every one starts from defaults.
     */
    @Before
    public void clearPersistedProfile() {
        RuntimeEnvironment.getApplication()
                .getSharedPreferences("duelist", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
    }

    private void boot() {
        Context ctx = RuntimeEnvironment.getApplication();
        host = new FakeHost();
        game = new Game(ctx, host);
        game.resize(SCREEN_W, SCREEN_H);
        bmp = Bitmap.createBitmap(SCREEN_W, SCREEN_H, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(bmp);
        game.draw(canvas);
    }

    private void step(int frames) {
        for (int i = 0; i < frames; i++) {
            game.tick(1f / 60f);
            game.draw(canvas);
        }
    }

    @Test
    public void closeCombatCameraProducesReadableFrame() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter a = game.debugFighter(0), b = game.debugFighter(1);
        float floor = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        a.reset(1060f, floor); b.reset(1140f, floor);
        a.spawnT = b.spawnT = 0f;
        b.cpu = false;
        for (int i = 0; i < 150; i++) game.tick(1f / 60f);
        assertTrue("close fighters should get the tighter camera", game.debugCamera()[2] > 1.8f);
        shot("26-close-combat-camera");
    }

    private int shotsWritten;

    private void shot(String name) {
        game.draw(canvas);
        File dir = new File(System.getProperty("screenshot.dir", "build/screenshots"));
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                throw new java.io.IOException("cannot create " + dir.getAbsolutePath());
            }
            File target = new File(dir, name + ".png");
            FileOutputStream out = new FileOutputStream(target);
            boolean ok = bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            if (!ok || target.length() == 0L) {
                throw new java.io.IOException("compress produced no data: " + target);
            }
            shotsWritten++;
        } catch (Exception e) {
            throw new RuntimeException("screenshot '" + name + "' failed in "
                    + dir.getAbsolutePath(), e);
        }
    }

    @Test
    public void menuAndQuickMatch() {
        boot();
        shot("01-title");

        game.debugStartMatch(0, 3);
        // This is a match-flow test, not a balance test: do not let random CPU
        // combat end a round before the two scripted round-winning K.O.s.
        game.debugFighter(0).maxHealth = 10000f;
        game.debugFighter(0).health = 10000f;
        // 1P layout at 1600x720: one floating movement/weapon stick on the left
        game.pointerDown(1, 140, 600);
        game.pointerMove(1, 280, 600);
        game.pointerDown(2, 1290, 621);

        step(120);
        assertEquals("match should be running", 5, game.debugScreen());
        shot("02-quick-fight");

        for (int frame = 0; frame < 3600; frame++) {
            game.tick(1f / 60f);
            if (frame % 3 == 0) {
                game.draw(canvas);
            }
            if (frame == 200 || (frame > 200 && game.debugPhase() == 1
                    && game.debugRoundWinsA() == 1 && !game.debugFighter(1).dead)) {
                game.debugFighter(1).kill(0);
            }
            if (frame == 260) {
                shot("03-hit-and-hud");
            }
            if (game.debugScreen() == RESULT_SCREEN) {
                break;
            }
        }
        assertEquals("quick match should reach the result screen", RESULT_SCREEN, game.debugScreen());
        shot("04-result");
        assertTrue("screenshots should be written", shotsWritten >= 4);
    }

    @Test
    public void arcadeUiAlsoRendersAtSquareAspectRatio() {
        boot();
        game.resize(720, 720);
        bmp = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(bmp);
        shot("32-arcade-title-square");
        assertTrue(tapAction("A_HOW"));
        shot("33-arcade-guide-square");
        game.backPressed();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugFighter(0).giveWeapon(Weapons.SWORD);
        game.debugFighter(1).giveWeapon(Weapons.BOW);
        for (int i = 0; i < 30; i++) game.tick(1f / 60f);
        shot("34-arcade-hud-square");
        assertEquals(3, shotsWritten);
    }

    @Test
    public void characterShowcaseAndMatchUseTheSelectedMotion() {
        boot();
        assertTrue(tapAction("A_STYLE"));
        assertTrue(tapAction(Game.A_CHARACTER_BASE + CharacterMotion.NINJA));
        step(130); // showcase is in its running loop
        shot("27-character-ninja");
        assertEquals(CharacterMotion.NINJA, game.profile.character);
        assertTrue(tapAction(Game.A_CHARACTER_BASE + CharacterMotion.TRAINED));
        step(3);
        shot("28-character-trained");
        assertTrue(tapAction(Game.A_CHARACTER_BASE + CharacterMotion.EVERYDAY));
        step(3);
        shot("29-character-everyday");
        assertEquals(CharacterMotion.EVERYDAY, game.profile.character);
        game.debugStartMatch(0, 0);
        assertEquals(CharacterMotion.EVERYDAY, game.debugFighter(0).character);
        assertTrue("the CPU also has a character identity", game.debugFighter(1).character > 0);
    }

    @Test
    public void characterAndPaceControlsAreVisibleInLobbyAndPause() {
        boot();
        assertTrue(tapAction("A_QUICK"));
        assertTrue(tapAction(Game.A_P1_CHARACTER_NEXT));
        shot("30-character-pace-lobby");
        assertEquals(CharacterMotion.EVERYDAY, game.profile.character);
        assertTrue(tapAction("A_START_MATCH"));
        game.suspend();
        shot("31-match-pace-pause");
        assertTrue(tapAction(Game.A_MATCH_PACE));
        assertEquals(Profile.PACE_SLOWER, game.profile.matchPace);
        assertTrue(game.debugPaused());
    }

    @Test
    public void localDuelAndSurvival() {
        boot();
        game.debugStartMatch(1, 5);
        game.pointerDown(1, 140, 600);
        game.pointerDown(2, 1460, 600);
        step(150);
        shot("05-local-duel");

        game.debugStartMatch(2, 6);
        step(160);
        shot("06-survival");

        for (int i = 0; i < 2400; i++) {
            game.tick(1f / 60f);
            if (i % 4 == 0) {
                game.draw(canvas);
            }
            if (i % 700 == 350) {
                game.debugFighter(1).kill(0);
            }
        }
        shot("07-survival-wave");
        assertTrue("screenshots should be written", shotsWritten >= 3);
    }

    /** Action constants are private to Game; read them the way a test can. */
    private static int action(String name) {
        try {
            java.lang.reflect.Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Taps the live hitbox of an action instead of a hard-coded pixel.
     *
     * The menus are laid out from the window size, so pixel taps broke every
     * time a button moved. This still drives the production path: the button
     * centre comes from the hitbox the draw pass just built.
     */
    private boolean tapAction(String name) {
        return tapAction(action(name));
    }

    /** Taps a weapon card in the picker: card 0 is Fists, card 1 the Sword. */
    private boolean tapWeaponCard(int weapon) {
        return tapAction(action("A_WEAPON_BASE") + weapon);
    }

    private boolean tapAction(int actionId) {
        game.draw(canvas);
        float[] p = game.debugBtnCenter(actionId);
        if (p == null) {
            return false;
        }
        // The surface can be resized under the menus, so the scale comes from
        // the bitmap being drawn rather than from the default window size.
        float k = bmp.getHeight() / 540f;
        game.pointerDown(9, p[0] * k, p[1] * k);
        game.pointerUp(9, p[0] * k, p[1] * k);
        game.tick(1f / 60f);
        game.draw(canvas);
        return true;
    }

    private void tap(float vx, float vy) {
        float k = bmp.getHeight() / 540f;
        game.pointerDown(9, vx * k, vy * k);
        game.pointerUp(9, vx * k, vy * k);
        game.tick(1f / 60f);
        game.draw(canvas);
    }

    @Test
    public void menusAreReachable() {
        boot();
        // title -> weapon picker -> arena grid
        assertTrue("the title offers 1 PLAYER", tapAction("A_QUICK"));
        shot("10-weapon-picker");
        assertEquals("1 PLAYER opens the weapon picker", 8, game.debugScreen());
        assertTrue("the picker offers CHOOSE ARENA", tapAction("A_LOADOUT_NEXT"));
        shot("10b-arena-picker");
        assertEquals("CHOOSE ARENA opens the arena grid", 1, game.debugScreen());
        // pick an arena, then start: the grid shows the loadout before the fight
        assertTrue(tapAction("A_MAP_BASE"));
        assertEquals("picking an arena stays on the grid", 1, game.debugScreen());
        assertTrue(tapAction("A_START_MATCH"));
        assertEquals("START begins the match", 5, game.debugScreen());

        // the shop is the same grid, reached from the title
        boot();
        assertTrue(tapAction("A_ARSENAL"));
        shot("11-arsenal");
        // Sword costs 120; the player starts with 250 coins. Selecting a card
        // must not spend anything: only BUY does.
        int coinsBefore = game.profile.coins;
        assertTrue(tapWeaponCard(Weapons.SWORD));
        shot("12-arsenal-after-tap");
        assertEquals("selecting a card must not spend coins", coinsBefore, game.profile.coins);
        assertFalse("selecting a card must not unlock", game.profile.unlocked(Weapons.SWORD));
        assertTrue("the starter is always owned", game.profile.unlocked(Weapons.FIST));
        assertTrue("the BUY button appears for a locked card", tapAction("A_WEAPON_BUY"));
        assertEquals("BUY spends the price", coinsBefore - 120, game.profile.coins);
        assertTrue("BUY unlocks the sword", game.profile.unlocked(Weapons.SWORD));
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertEquals("newly bought starter must survive an app restart", 1, reloaded.starter);
        shot("20-arsenal-bought");

        boot();
        tapAction("A_SETTINGS");
        shot("13-settings");
        tap(200, 147);        // flip gravity
        tap(200, 190);        // flip instant KO (row moved with the compact layout)
        tap(320, 399);        // CPU difficulty cycles

        boot();
        tapAction("A_STYLE");
        tap(282, 150);        // pick a body colour
        tap(362, 284);        // pick hair
        tap(186, 284);        // spiky hair
        shot("14-customize");

        boot();
        tapAction("A_HOW");
        shot("15-how-to-play");

        boot();
        assertTrue("the title offers BOSS", tapAction("A_BOSS"));
        assertEquals("boss mode opens the weapon picker first", 8, game.debugScreen());
        tapAction("A_LOADOUT_NEXT");
        assertEquals("boss mode then opens the arena picker", 1, game.debugScreen());
        shot("21-boss-arena-picker");
        tapAction("A_MAP_BASE");
        assertTrue(tapAction("A_START_MATCH"));
        assertEquals("START begins the boss tournament", 5, game.debugScreen());
        assertEquals("the tournament starts with Ironclad", "IRONCLAD", game.debugFighter(1).name);
    }

    /** The weapon picker every mode passes through, and the buying done there. */
    @Test
    public void everyModeGoesThroughTheWeaponPicker() {
        String[] modes = { "A_QUICK", "A_LOCAL", "A_SURVIVAL", "A_BOSS" };
        for (String mode : modes) {
            boot();
            assertTrue("the title offers " + mode, tapAction(mode));
            assertEquals(mode + " must open the matchup lobby", 8, game.debugScreen());
            game.draw(canvas);
            assertNotNull("left/right map arrows are shown", game.debugBtnCenter(action("A_MAP_NEXT")));
            assertNotNull("direct FIGHT button is shown", game.debugBtnCenter(action("A_START_MATCH")));
            assertTrue(mode + " expands P1 side weapon drawer", tapAction("A_TOGGLE_P1_WEAPONS"));
            assertTrue("drawer never covers the whole screen", game.debugP1DrawerWidth() < 300f);

            boolean[] seen = new boolean[Weapons.COUNT];
            for (int s = 0; s < 5; s++) {
                game.draw(canvas);
                for (int i = 0; i < Weapons.COUNT; i++) {
                    if (game.debugBtnCenter(200 + i) != null) {
                        seen[i] = true;
                    }
                }
                tapAction("A_P1_SCROLL_DOWN");
            }
            int cards = 0;
            for (boolean b : seen) if (b) cards++;
            assertEquals(mode + " scrollable drawer must expose the whole arsenal", Weapons.COUNT, cards);
            assertNotNull("Energy Blade (1500) sits at the bottom of the drawer",
                    game.debugBtnCenter(200 + Weapons.ENERGY_BLADE));

            assertTrue("collapse P1 weapon drawer", tapAction("A_TOGGLE_P1_WEAPONS"));
            assertTrue(tapAction("A_LOADOUT_NEXT"));
            assertEquals(mode + " can also open the arena grid", 1, game.debugScreen());
        }
        // football skips the picker: its fighters always use fists
        boot();
        tapAction("A_FOOTBALL_CPU");
        assertEquals("football starts straight away", 5, game.debugScreen());
    }

    @Test
    public void weaponPickerBuysTheCarriedWeapon() {
        boot();
        tapAction("A_QUICK");
        assertTrue(tapAction("A_TOGGLE_P1_WEAPONS"));
        int coins = game.profile.coins;

        // the sword is locked and costs 120: select it, then buy from the drawer footer
        assertTrue(tapWeaponCard(Weapons.SWORD));
        assertEquals("selecting a locked row is free", coins, game.profile.coins);
        assertTrue(tapAction("A_WEAPON_BUY"));
        assertEquals("the price is charged once", coins - 120, game.profile.coins);
        assertEquals("the bought weapon is equipped", 1, game.profile.starter);

        // an owned weapon never charges twice, and tapping owned Fists equips immediately for free
        tapWeaponCard(Weapons.SWORD);
        assertFalse("owned rows have no BUY", tapAction("A_WEAPON_BUY"));
        assertEquals("an owned weapon cannot be bought twice", coins - 120, game.profile.coins);

        assertTrue("Fists row equips immediately for free in the lobby drawer", tapWeaponCard(Weapons.FIST));
        assertEquals("Fists is now equipped", Weapons.FIST, game.profile.starter);
        assertEquals("switching owned weapons never spends coins", coins - 120, game.profile.coins);

        // the hammer costs 700 and cannot be afforded with what is left
        game.debugSelectWeapon(Weapons.HAMMER);
        int before = game.profile.coins;
        tapAction("A_WEAPON_BUY");
        assertEquals("an unaffordable weapon charges nothing", before, game.profile.coins);
        assertFalse("and stays locked", game.profile.unlocked(Weapons.HAMMER));

        // ARSENAL shop from Title also offers explicit EQUIP for owned unequipped weapons
        game.backPressed();
        assertTrue(tapAction("A_ARSENAL"));
        assertTrue(tapWeaponCard(Weapons.SWORD));
        assertTrue("ARSENAL offers EQUIP for owned unequipped Sword", tapAction("A_WEAPON_EQUIP"));
        assertEquals("EQUIP switches starter back to Sword", Weapons.SWORD, game.profile.starter);
    }

    @Test
    public void everyWindowShapeCanStartFromTheArenaGrid() {
        // The arena grid used to draw START MATCH only inside the wide window's
        // sidebar, so a narrow window could choose a weapon and an arena and
        // then had no way to begin. The activity is locked to landscape, so
        // these are the shapes it can really be handed: 20:9, 5:3, 4:3 and the
        // square split-screen window, which is the narrowest design width.
        int[][] sizes = { { 1600, 720 }, { 800, 480 }, { 960, 720 }, { 720, 720 } };
        boot();
        for (int[] size : sizes) {
            game.resize(size[0], size[1]);
            bmp = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            canvas = new Canvas(bmp);
            game.draw(canvas);
            assertTrue("title is live at " + size[0] + "x" + size[1], tapAction("A_QUICK"));
            if (size[0] == 720) {
                shot("25-narrow-weapon-picker");
            }
            assertTrue("the picker leads on at " + size[0] + "x" + size[1],
                    tapAction("A_LOADOUT_NEXT"));
            assertEquals("arena grid at " + size[0] + "x" + size[1], 1, game.debugScreen());
            game.draw(canvas);
            assertNotNull("a way back to the picker at " + size[0] + "x" + size[1],
                    game.debugBtnCenter(action("A_TO_LOADOUT")));
            assertNotNull("a way to start at " + size[0] + "x" + size[1],
                    game.debugBtnCenter(action("A_START_MATCH")));
            if (size[0] == 720) {
                // the narrow path is the one the fixed bug lived in
                shot("25-narrow-arena-picker");
            }
            assertTrue("START works at " + size[0] + "x" + size[1], tapAction("A_START_MATCH"));
            assertEquals("a match begins at " + size[0] + "x" + size[1], 5, game.debugScreen());
            game.backPressed();
            game.backPressed();
        }
        game.resize(SCREEN_W, SCREEN_H);
        bmp = Bitmap.createBitmap(SCREEN_W, SCREEN_H, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(bmp);
    }

    @Test
    public void repeatedDrawsKeepTheMenuHitboxesWorking() {
        // Draw used to allocate a Painter, its three Paints, a Path per hair and
        // blade, and a Btn + RectF for every menu button, every frame. Those are
        // pooled now; this checks the pool did not break hit-testing.
        boot();
        for (int i = 0; i < 40; i++) {
            game.draw(canvas);
        }
        assertTrue("a button must still be live after repeated draws", tapAction("A_QUICK"));
        assertEquals("QUICK opens the weapon picker", 8, game.debugScreen());
        assertTrue("and the picker is still live too", tapAction("A_LOADOUT_NEXT"));
        tapAction("A_MAP_BASE");
        assertTrue("the grid is live too", tapAction("A_START_MATCH"));
        assertEquals("and must still start the match", 5, game.debugScreen());
    }

    @Test
    public void androidBackClearsStaleMenuHitboxes() {
        boot();
        tapAction("A_ARSENAL");
        int coins = game.profile.coins;
        // Before the next draw, tapping where a card was used to hit an
        // invisible hitbox and arm a purchase on the title screen. The grid
        // moves with the window, so the card's live centre is captured while
        // the arsenal is still up instead of being guessed at.
        float[] swordCard = game.debugBtnCenter(action("A_WEAPON_BASE") + Weapons.SWORD);
        assertNotNull("the sword card has a hitbox", swordCard);
        assertTrue("Back should leave the arsenal", game.backPressed());
        assertEquals("Back should return to the title", 0, game.debugScreen());
        float k2 = SCREEN_H / 540f;
        game.pointerDown(9, swordCard[0] * k2, swordCard[1] * k2);
        game.pointerUp(9, swordCard[0] * k2, swordCard[1] * k2);
        game.tick(1f / 60f);
        assertEquals("stale arsenal hitboxes must not spend coins", coins, game.profile.coins);
        assertFalse("stale arsenal hitboxes must not unlock weapons",
                game.profile.unlocked(Weapons.SWORD));
        assertEquals("the stale tap must not navigate away from title", 0, game.debugScreen());
    }

    @Test
    public void koSpawnsARagdoll() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        // modest knockback so the body stays in frame; keep a weapon in hand
        // to cover the attachment renderer in a real K.O. pose.
        game.debugFighter(1).giveWeapon(Weapons.HAMMER);
        game.debugFighter(1).kill(120);

        step(14);
        assertEquals("a KO should hand the body over to the ragdoll", 1,
                game.debugRagdollCount());
        shot("16-ragdoll-ko");

        step(66);
        shot("17-ragdoll-settled");
        assertEquals("the corpse should still be on stage mid round-end", 1,
                game.debugRagdollCount());
    }

    @Test
    public void ragdollPhysicsSettlesAndStaysFinite() {
        Maps.Arena arena = Maps.ALL[0];
        Ragdoll body = new Ragdoll(300, 560, 1, 300f, -200f, 0xFFF2F2F2, 0);
        for (int i = 0; i < 300; i++) {
            body.update(1f / 60f, arena);
        }
        assertTrue("ragdoll should come to rest on the floor", body.quiet);
        for (int i = 0; i < Ragdoll.N; i++) {
            assertTrue("joint " + i + " went non-finite",
                    !Float.isNaN(body.x[i]) && !Float.isInfinite(body.x[i])
                            && !Float.isNaN(body.y[i]) && !Float.isInfinite(body.y[i]));
        }
        assertTrue("body should rest on a platform, not fall out of the arena",
                body.y[Ragdoll.FOOT_L] < arena.bounds.bottom
                        && body.y[Ragdoll.HEAD] < arena.bounds.bottom);
    }

    @Test
    public void gravityOffUsesGentleFallInsteadOfFullGravity() {
        // True zero gravity was unplayable with a one-stick scheme: nothing
        // pulled a jumping fighter back down, so one jump carried it out of the
        // arena and the match could never finish. Gravity OFF is now a floaty
        // low-G drift - clearly weaker than the 1900 px/s^2 default.
        Fighter f = new Fighter(0, "TEST", 300f, 220f, false);
        f.spawnT = 0f;
        f.onGround = false;
        f.update(1f / 60f, Maps.ALL[0], false, false);
        assertTrue("gravity OFF must still exert a gentle downward pull", f.vy > 0f);
        assertTrue("gravity OFF must be far weaker than normal gravity", f.vy < 12f);
    }

    @Test
    public void gravityOffStopsRagdollAcceleration() {
        Maps.Arena arena = Maps.ALL[0];
        Ragdoll body = new Ragdoll(300f, 220f, 1, 0f, 0f, 0xFFF2F2F2, 0);
        float startY = body.y[Ragdoll.HIPS];
        for (int i = 0; i < 60; i++) {
            body.update(1f / 60f, arena, null, null, 0f, 0f);
        }
        assertEquals("a corpse must obey the zero-G setting", startY,
                body.y[Ragdoll.HIPS], 0.001f);
    }

    @Test
    public void matchGravitySettingAppliesToDeadBodies() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.profile.gravity = false;
        Fighter corpse = game.debugFighter(1);
        // Keep the body clear of the spawn platform's underside: collision
        // separation is independent of gravity and should not affect this check.
        corpse.x = 700f;
        corpse.y = 200f;
        corpse.vx = 0f;
        corpse.vy = 0f;
        corpse.dead = true;
        corpse.justDied = false;
        corpse.body = new Ragdoll(corpse);
        float startY = corpse.body.y[Ragdoll.HIPS];

        for (int i = 0; i < 30; i++) {
            game.tick(1f / 60f);
        }
        assertEquals("the match gravity toggle must reach dead fighters", startY,
                corpse.body.y[Ragdoll.HIPS], 0.001f);
    }

    @Test
    public void synthesizedAudioUsesSignedPcmAmplitude() {
        for (int id = 0; id < SoundFx.COUNT; id++) {
            short[] samples = SoundFx.build(id);
            short min = Short.MAX_VALUE;
            short max = Short.MIN_VALUE;
            for (short sample : samples) {
                min = (short) Math.min(min, sample);
                max = (short) Math.max(max, sample);
            }
            assertTrue("sound " + id + " should retain negative PCM amplitude", min < -5000);
            assertTrue("sound " + id + " should retain positive PCM amplitude", max > 5000);
            assertTrue("sound " + id + " should avoid hard digital clipping",
                    min > -32700 && max < 32700);
            assertEquals("sound " + id + " should start click-free at zero", 0, samples[0]);
            assertEquals("sound " + id + " should end click-free at zero",
                    0, samples[samples.length - 1]);
        }
    }

    @Test
    public void hybridWeaponSoundRoutingCoversPhysicalAndSciFiFamilies() {
        assertEquals(SoundFx.SLASH, SoundFx.impactSoundFor(Weapons.KATANA, false, false, false));
        assertEquals(SoundFx.BLUNT, SoundFx.impactSoundFor(Weapons.HAMMER, false, false, false));
        assertEquals(SoundFx.PARRY, SoundFx.impactSoundFor(Weapons.SWORD, true, false, true));
        assertEquals(SoundFx.SHATTER, SoundFx.impactSoundFor(Weapons.HAMMER, true, true, false));
        assertEquals(SoundFx.SHIELD, SoundFx.impactSoundFor(Weapons.SWORD, true, false, false));
        assertEquals(SoundFx.GUNSHOT, SoundFx.fireSoundFor(Weapons.PISTOL));
        assertEquals(SoundFx.GUNSHOT, SoundFx.fireSoundFor(Weapons.SNIPER));
        assertEquals(SoundFx.LASER, SoundFx.fireSoundFor(Weapons.LASER_GUN));
        assertEquals(SoundFx.LASER, SoundFx.fireSoundFor(Weapons.PORTAL_GUN));
        assertEquals(SoundFx.ZAP, SoundFx.fireSoundFor(Weapons.TESLA_COIL));
        assertEquals(SoundFx.BOW, SoundFx.fireSoundFor(Weapons.BOW));
        assertEquals(SoundFx.BOW, SoundFx.fireSoundFor(Weapons.CROSSBOW));
        assertEquals(SoundFx.FLAME, SoundFx.fireSoundFor(Weapons.FLAMETHROWER));
        assertEquals(SoundFx.PLASMA_WHOOSH, SoundFx.whooshSoundFor(Weapons.ENERGY_BLADE));
        assertEquals(SoundFx.THROW, SoundFx.whooshSoundFor(Weapons.KATANA));
        assertTrue(SoundFx.isSciFiWeapon(Weapons.ENERGY_BLADE));
        assertTrue(SoundFx.isSciFiWeapon(Weapons.LASER_GUN));
        assertTrue(!SoundFx.isSciFiWeapon(Weapons.KATANA));
    }

    @Test
    public void projectileSweepDetectsThinPlatforms() {
        android.graphics.RectF ledge = new android.graphics.RectF(100f, 100f, 104f, 120f);
        Projectile fast = new Projectile(6, 0, 50f, 110f, 6000f, 0f);
        fast.update(1f / 60f); // crosses the whole 4px ledge in a single frame
        float entry = Projectile.segmentRectEntry(ledge,
                fast.prevX, fast.prevY, fast.x, fast.y, fast.r);
        assertTrue("continuous collision should catch a tunneled arrow", entry >= 0f && entry <= 1f);
        assertTrue("a distant segment should miss", Projectile.segmentRectEntry(
                ledge, 40f, 60f, 50f, 60f, fast.r) < 0f);
        assertEquals("fighter collision should report the circle entry point", 0.4f,
                Projectile.segmentCircleEntry(50f, 50f, 150f, 50f, 100f, 50f, 10f),
                0.001f);
        assertEquals("a projectile should miss a fighter outside its body radius", -1f,
                Projectile.segmentCircleEntry(50f, 61f, 150f, 61f, 100f, 50f, 10f),
                0.001f);
    }

    @Test
    public void walkingAttackHasWindupStrikeAndRecovery() {
        Maps.Arena arena = Maps.ALL[3];
        Fighter f = new Fighter(0, "TEST", 500f, 590f, false);
        f.reset(500f, 590f);
        f.spawnT = 0f;
        f.giveWeapon(Weapons.SWORD);
        f.aimX = 1f;
        f.aimY = 0f;
        f.facing = 1;
        f.attackDur = 0.6f;
        f.attacking = true;

        f.attackT = 0.56f;
        f.update(1f / 60f, arena, true, true);
        float windupAngle = f.weaponAngle;
        f.attackT = 0.30f;
        f.update(1f / 60f, arena, true, true);
        float strikeAngle = f.weaponAngle;
        f.attackT = 0.05f;
        f.update(1f / 60f, arena, true, true);
        float recoveryAngle = f.weaponAngle;

        assertTrue("sword should pull back before the slash", windupAngle < -0.3f);
        assertTrue("strike should swing through the aim line", strikeAngle > 0.7f);
        assertTrue("recovery should bring the blade back toward aim",
                Math.abs(recoveryAngle) < 0.25f);
    }

    @Test
    public void crouchKeepsFeetOnThePlatform() {
        Maps.Arena arena = Maps.ALL[3];
        // Stand on the arena's own floor: the old hard-coded 590 was written
        // for the 640-top maps and left the fighter falling once the arenas
        // were rebuilt in 0.3.9.
        float floorY = arena.platforms.get(0).r.top - Fighter.FEET;
        Fighter f = new Fighter(0, "TEST", 500f, floorY, false);
        f.reset(500f, floorY);
        f.spawnT = 0f;
        f.shieldHeld = true;
        f.update(1f / 60f, arena, true, false);

        assertTrue("down direction should crouch when energy shield is disabled", f.crouch);
        assertTrue("squashing the pose must not lift the feet off the floor",
                f.body.y[Ragdoll.FOOT_L] >= f.y + Fighter.FEET - 2f);
        assertTrue("crouch should visibly lower the head profile",
                f.y - (f.body.y[Ragdoll.HEAD] - Fighter.HEAD_RADIUS) < Fighter.HEAD);
    }

    @Test
    public void standingBodyHoldsThePose() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        step(40); // settle
        Fighter cpu = game.debugFighter(1);
        assertTrue("the live fighter should be drawn from a simulated body",
                cpu.body != null);
        assertTrue("at rest the body must track the animated pose, was "
                + game.debugPoseError(1), game.debugPoseError(1) < 6f);
        shot("21-standing-body");
    }

    @Test
    public void everyHitFloppsThenRecovers() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false; // isolate muscle recovery from platform-navigation input
        step(40);

        // a light jab must visibly disturb the body...
        cpu.damage(8f, 250f, -90f, false);
        float peak = 0f;
        for (int i = 0; i < 8; i++) {
            game.tick(1f / 60f);
            peak = Math.max(peak, game.debugPoseError(1));
        }
        assertTrue("a jab should make the body flop, peak was " + peak, peak > 12f);
        shot("22-hit-flop");

        // ...and the muscle must pull it back onto the pose
        step(40);
        assertTrue("the body should recover to its pose, was " + game.debugPoseError(1),
                game.debugPoseError(1) < 6f);
        assertTrue("limp must decay to zero", game.debugLimp(1) < 0.01f);
    }

    @Test
    public void everyRangedMagazineReloadsInsteadOfBecomingFists() {
        // 0.3.3 and earlier stripped the weapon when the last round fired, so a
        // 960-coin boomerang was one throw and then bare fists for the round.
        for (int w = 0; w < Weapons.COUNT; w++) {
            if (Weapons.DEFS[w].type == Weapons.MELEE) continue;
            boot();
            game.debugStartMatch(1, 0);
            game.debugStartFight();
            Fighter p = game.debugFighter(0);
            p.reset(400, 610);
            p.spawnT = 0f;
            p.giveWeapon(w);
            int guard = 0;
            while (p.ammo > 0 && guard++ < 1200) {
                p.input(0f, 1f, 0f, false, true, false);
                game.tick(1f / 60f);
            }
            assertEquals(Weapons.name(w) + " must still be equipped when dry",
                    w, p.weapon);
            assertEquals(Weapons.name(w) + " should be empty", 0, p.ammo);
            float reload = Weapons.reloadTime(w);
            assertTrue(Weapons.name(w) + " needs a reload time", reload > 0f);
            int frames = 0;
            while (p.ammo == 0 && frames++ < 600) {
                game.tick(1f / 60f);
            }
            assertEquals(Weapons.name(w) + " should reload a full magazine",
                    Weapons.DEFS[w].ammo, p.ammo);
            assertTrue(Weapons.name(w) + " reloaded in " + frames + " frames, expected about "
                            + (int) (reload * 60), Math.abs(frames - reload * 60) < 24);
        }
    }

    @Test
    public void emptyMagazineCannotStartASwing() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.reset(400, 610);
        p.spawnT = 0f;
        p.giveWeapon(Weapons.BOOMERANG);
        p.ammo = 0;
        p.reloadT = Weapons.reloadTime(Weapons.BOOMERANG);
        for (int i = 0; i < 10; i++) {
            p.input(0f, 1f, 0f, false, true, false);
            game.tick(1f / 60f);
        }
        assertFalse("an empty weapon must not swing", p.attacking);
        assertEquals("an empty weapon must not spawn shots", 0, game.debugShotCount());
    }

    @Test
    public void weaponDropNeedsADeliberateDownPress() {
        // Walking over a drop used to replace your weapon with no input at all,
        // so a bought weapon could silently become a worse one.
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false; // keep the AI from claiming the drop first
        // Stand on the arena's own floor: 590 was written for the 640-top maps
        // and leaves both fighters in the air on the rebuilt 800-top arenas.
        float floor = Maps.ALL[0].platforms.get(0).r.top;
        cpu.reset(120, floor - Fighter.FEET);
        p.reset(620, floor - Fighter.FEET);
        p.spawnT = cpu.spawnT = 0f;
        p.giveWeapon(Weapons.SWORD);
        game.debugAddPickup(Weapons.PISTOL, 620f, floor - 12f);
        assertEquals("the drop should exist", 1, game.debugPickupCount());

        step(10);
        assertEquals("walking over a drop must not swap the weapon",
                Weapons.SWORD, p.weapon);
        assertEquals("the drop must still be there", 1, game.debugPickupCount());

        // press DOWN: the swap becomes deliberate
        game.pointerDown(1, 200f, 300f);
        game.pointerMove(1, 200f, 420f);
        step(2);
        assertEquals("pressing DOWN on a drop should swap", Weapons.PISTOL, p.weapon);
        assertEquals("the old weapon is left on the floor", 1, game.debugPickupCount());
        assertEquals("the drop on the floor is the old weapon",
                Weapons.SWORD, game.debugPickupWeapon(0));

        // holding DOWN must not immediately swap back
        step(60);
        assertEquals("holding DOWN must not ping-pong the swap", Weapons.PISTOL, p.weapon);
    }

    @Test
    public void cpuStartsArmedInMostMatches() {
        // An unarmed CPU re-arms from drops only about half the time, so a 45%
        // unarmed start rate meant many fights with an opponent that owns no
        // weapon at all. Measured over 200 seeds, the floor is 10%.
        int unarmed = 0;
        for (int i = 1; i <= 200; i++) {
            boot();
            game.debugSeed(i * 7919L);
            game.debugStartMatch(0, 0);
            if (game.debugFighter(1).weapon == Weapons.FIST) {
                unarmed++;
            }
        }
        assertTrue("the CPU starts unarmed in " + unarmed + "/200 matches; most fights "
                + "should feature a weapon", unarmed <= 40);
        assertTrue("the CPU should still be unarmed sometimes", unarmed >= 1);
    }

    @Test
    public void noMeleeWeaponOutclassesTheRoster() {
        // Fastest neutral kill was the Energy Blade at 40 dps, far ahead of the
        // next melee weapon. No melee weapon may exceed 1.1x the best of the
        // others, so one purchase never wins the game on its own.
        for (int w = 0; w < Weapons.COUNT; w++) {
            Weapons.Def d = Weapons.DEFS[w];
            if (d.type != Weapons.MELEE) continue;
            float dps = d.damage / d.cooldown;
            assertTrue(Weapons.name(w) + " deals " + dps + " dps, above the 31 dps ceiling",
                    dps <= 31f);
        }
        float blade = Weapons.DEFS[Weapons.ENERGY_BLADE].damage / Weapons.DEFS[Weapons.ENERGY_BLADE].cooldown;
        float sword = Weapons.DEFS[Weapons.SWORD].damage / Weapons.DEFS[Weapons.SWORD].cooldown;
        assertTrue("the flagship weapon should be strong but not dominant ("
                        + blade + " vs " + sword + " dps)",
                blade < sword * 1.10f);
    }

    @Test
    public void winStreakPaysBonusCoins() {
        // The streak counter was incremented, saved and displayed on the menu
        // but never paid anything.
        boot();
        game.profile.streak = 3;         // this win becomes the fourth in a row
        int before = game.profile.coins;
        game.debugStartMatch(0, 0);
        game.debugSetRoundWins(1, 0);    // one round already won: this K.O. ends the match
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);
        cpu.kill(0);
        for (int i = 0; i < 240; i++) {
            game.tick(1f / 60f);
        }
        assertEquals("a win should be recorded", 4, game.profile.streak);
        assertEquals("coins = base 70 + streak bonus 30", before + 70 + 30, game.profile.coins);
    }

    @Test
    public void winStreakBonusIsCapped() {
        boot();
        game.profile.streak = 20;
        int before = game.profile.coins;
        game.debugStartMatch(0, 0);
        game.debugSetRoundWins(1, 0);
        game.debugStartFight();
        game.debugFighter(1).kill(0);
        for (int i = 0; i < 240; i++) {
            game.tick(1f / 60f);
        }
        assertEquals("the streak bonus caps at 50", before + 70 + 50, game.profile.coins);
    }

    @Test
    public void attackTempoStaysHuman() {
        // Holding the one stick auto-attacks, so the weapon cooldown is the
        // game's real tempo. 0.3.1 fired the light weapons 3.5-4.6 times a
        // second and the whole game read as "too fast".
        Maps.Arena arena = Maps.ALL[0];
        for (int w = 0; w < Weapons.COUNT; w++) {
            Fighter f = new Fighter(0, "P1", 300f, 610f, false);
            f.spawnT = 0f;
            f.giveWeapon(w);
            int swings = 0;
            boolean was = false;
            for (int i = 0; i < 600; i++) {
                f.input(0f, 1f, 0f, false, true, false);
                f.update(1f / 60f, arena, true, false);
                if (f.attacking && !was) swings++;
                was = f.attacking;
            }
            assertTrue(Weapons.name(w) + " attacks more than three times per second ("
                    + swings + " swings in ten seconds)", swings <= 30);
            assertTrue(Weapons.name(w) + " barely attacks at all (" + swings + " swings)",
                    swings >= 6);
        }
    }

    @Test
    public void everyMeleeSwingHasReadableWindUp() {
        Maps.Arena arena = Maps.ALL[0];
        for (int w = 0; w < Weapons.COUNT; w++) {
            if (Weapons.DEFS[w].type != Weapons.MELEE) continue;
            Fighter f = new Fighter(0, "P1", 300f, 610f, false);
            f.spawnT = 0f;
            f.giveWeapon(w);
            f.cooldown = 0f; // a swap starts ready; hold the stick like a player
            int start = -1;
            int hit = -1;
            for (int i = 0; i < 240 && hit < 0; i++) {
                f.input(0f, 1f, 0f, false, true, false);
                f.update(1f / 60f, arena, true, false);
                if (start < 0 && f.attacking) start = i;
                if (start >= 0 && f.meleeActive()) hit = i;
            }
            assertTrue(Weapons.name(w) + " never opens a hit window", hit >= 0);
            int windup = hit - start;
            assertTrue("a " + Weapons.name(w) + " hit lands only " + windup
                    + " frame(s) after the input; every swing needs a readable wind-up",
                    windup >= 4);
        }
    }

    @Test
    public void heavyHitRagdollsThenAutoRecovers() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);

        // a hammer-class blow: 40 damage, 600 knockback
        cpu.damage(40f, 600f, -120f, false);
        assertTrue("a heavy hit should knock the fighter down", cpu.down);

        step(12);
        assertEquals("the live body should be driven by a ragdoll", 1,
                game.debugRagdollCount());
        shot("18-knockdown");

        int framesToRecover = 0;
        float maxDownT = 0f;
        while (cpu.down && framesToRecover < 300) {
            game.tick(1f / 60f);
            game.draw(canvas);
            framesToRecover++;
            maxDownT = Math.max(maxDownT, cpu.downT);
        }
        assertTrue("the fighter should have got back up (downT " + cpu.downT
                        + ", max " + maxDownT + ", body " + (cpu.body != null)
                        + ", dead " + cpu.dead + ", hp " + cpu.health + ")",
                !cpu.down);
        assertTrue("recovery should take under two seconds", framesToRecover < 120);
        assertEquals("the ragdoll is released on recovery", 0, game.debugRagdollCount());
        assertTrue("recovery must not kill the fighter", !cpu.dead && cpu.health > 0f);
        assertTrue("poise resets after getting up", cpu.poise == 0f);
        assertTrue("recovered fighters get brief invulnerability", cpu.iframes > 0f);

        // and that grace period must actually absorb a follow-up hit
        float healthAfter = cpu.health;
        cpu.damage(20f, 300f, -90f, false);
        assertEquals("i-frames should eat the follow-up hit", healthAfter, cpu.health, 0.001f);

        step(40);
        shot("19-recovered");
    }

    @Test
    public void poiseBreaksAfterFourJabs() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);
        // This is a pure poise-unit test. Leave the target under neutral human
        // control: an unseeded CPU can win its random burst-escape roll after a
        // jab, which subtracts 10 poise and made this test flaky (1/30 runs).
        game.debugSeed(1234L);
        cpu.cpu = false;
        float perHit = 8f * (1f + 250f / 500f); // fists: 8 damage, 250 knockback
        for (int i = 1; i <= 3; i++) {
            cpu.damage(8f, 250f, -90f, false);
            game.tick(1f / 60f);
            assertTrue("jab " + i + " should not knock down yet", !cpu.down);
            assertTrue("poise should build", Math.abs(cpu.poise - i * perHit) < 0.01f);
        }
        cpu.damage(8f, 250f, -90f, false);
        assertTrue("the fourth jab breaks poise", cpu.down);
    }

    @Test
    public void downedFighterTakesHalfDamage() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);
        cpu.maxHealth = cpu.health = 100f;
        // 40 damage with 600 knockback breaks poise outright.
        cpu.damage(40f, 600f, -120f, false);
        assertTrue("a heavy hit should knock the fighter down", cpu.down);
        float before = cpu.health;
        cpu.hurtT = 0f;
        cpu.iframes = 0f;
        cpu.damage(20f, 0f, 0f, true);
        assertEquals("a downed fighter takes half damage while helpless",
                10f, before - cpu.health, 0.01f);
    }

    @Test
    public void downedFighterIgnoresInput() {
        // A ragdoll is deterministic, so the same knockdown must land in exactly
        // the same place whether or not the player mashes the controls.
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter cpu = game.debugFighter(1);
        cpu.damage(40f, 600f, -120f, false);
        step(30);
        float controlX = cpu.x;
        assertTrue("control run should still be prone or just recovered", !cpu.dead);

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        cpu = game.debugFighter(1);
        cpu.damage(40f, 600f, -120f, false);
        for (int i = 0; i < 30; i++) {
            cpu.input(1f, 1f, -1f, true, true, true); // hold everything
            game.tick(1f / 60f);
            game.draw(canvas);
            assertTrue("a prone fighter must never attack", !cpu.attacking);
            assertTrue("a prone fighter must never shield", !cpu.shieldOn);
        }
        assertEquals("input must not move a downed fighter", controlX, cpu.x, 0.001f);
    }

    @Test
    public void ragdollIsFiniteInEveryArena() {
        boot();
        for (int m = 0; m < Maps.ALL.length; m++) {
            game.debugStartMatch(0, m);
            game.debugStartFight();
            game.debugFighter(1).kill(520);
            for (int i = 0; i < 150; i++) {
                game.tick(1f / 60f);
                game.draw(canvas);
            }
            Ragdoll body = game.debugFighter(1).body;
            if (body == null) {
                continue; // settled, faded out or dropped into a pit: all fine
            }
            for (int j = 0; j < Ragdoll.N; j++) {
                assertTrue("arena " + m + " joint " + j + " is non-finite",
                        !Float.isNaN(body.x[j]) && !Float.isInfinite(body.x[j])
                                && !Float.isNaN(body.y[j]) && !Float.isInfinite(body.y[j]));
            }
            assertTrue("arena " + m + " corpse escaped the arena",
                    body.y[Ragdoll.HIPS] < Maps.ALL[m].bounds.bottom + 400f);
        }
    }

    @Test
    public void ragdollTimingMatchesAcrossFrameRates() {
        Maps.Arena arena = Maps.ALL[0];
        Ragdoll at60 = new Ragdoll(300, 400, 1, 300f, -200f, 0xFFF2F2F2, 0);
        Ragdoll at30 = new Ragdoll(300, 400, 1, 300f, -200f, 0xFFF2F2F2, 0);
        for (int i = 0; i < 30; i++) {
            at60.update(1f / 60f, arena);
        }
        for (int i = 0; i < 15; i++) {
            at30.update(1f / 30f, arena);
        }
        for (int i = 0; i < Ragdoll.N; i++) {
            assertEquals("joint " + i + " x drifted with render rate",
                    at60.x[i], at30.x[i], 0.02f);
            assertEquals("joint " + i + " y drifted with render rate",
                    at60.y[i], at30.y[i], 0.02f);
        }
    }

    @Test
    public void cpuRetreatsFromLavaEvenBetweenDecisions() {
        Cpu cpu = new Cpu();
        Maps.Arena arena = new Maps.Arena("Test Pit", 0, 0, 0, 0, 0,
                1000, 800, 200, 900, 610)
                .add(0, 640, 400, 180, 0)
                .add(800, 640, 200, 180, 0)
                .haz(400, 760, 400, 120, Maps.HAZ_LAVA);
        Fighter me = new Fighter(1, "CPU", 380f, 610f, true);
        Fighter foe = new Fighter(0, "P1", 900f, 610f, false);
        me.onGround = true;
        foe.onGround = true;
        // Prime a positive decision timer on a hazard-free map. Hazard avoidance
        // must still run immediately on the next call, not wait for AI thinking.
        cpu.think(me, foe, Maps.ALL[3], 1f / 60f, 3);
        cpu.think(me, foe, arena, 0.0001f, 3);
        assertTrue("with no usable route the CPU must retreat from lava", cpu.move() < 0f);
        assertFalse("retreating must not retrigger the old panic-jump loop", cpu.jump());
    }

    @Test
    public void fighterCanJumpThroughAndLandOnThinPlatform() {
        // Pick the thin top ledge and the ledge beneath it straight off the
        // map instead of hard-coding coordinates. The layout is allowed to
        // change (that is the whole point of the shape pass), so a test that
        // pinned absolute numbers turned every layout tweak into a red build.
        Maps.Arena arena = Maps.ALL[0];
        Maps.Platform top = null, below = null;
        for (Maps.Platform p : arena.platforms) {
            if (p.r.width() < 40f || p.r.height() > 32f) continue;   // thin, one-way
            for (Maps.Platform q : arena.platforms) {
                if (q == p || q.r.height() > 32f) continue;
                float overlap = Math.min(p.r.right, q.r.right) - Math.max(p.r.left, q.r.left);
                float rise = q.r.top - p.r.top;
                if (overlap > 40f && rise > 60f && rise < 170f) {
                    top = p;
                    below = q;
                }
            }
            if (top != null) break;
        }
        assertNotNull("Rooftop Dusk must have a thin ledge above a reachable one", top);

        // Start on the lower ledge, under the thin one, and jump straight up.
        float startX = Math.max(top.r.left + 30f,
                Math.min(top.r.right - 30f, top.r.centerX()));
        Fighter f = new Fighter(1, "CPU", startX, below.r.top - Fighter.FEET, true);
        f.spawnT = 0f;
        f.onGround = true;
        f.jump();
        for (int i = 0; i < 120; i++) {
            f.update(1f / 60f, arena, true, true);
        }
        assertTrue("fighter should land on the thin ledge above the lower one", f.onGround);
        // f.y is the foot position, so standing on the ledge means y = top - FEET.
        assertEquals("Rooftop Dusk top ledge must be physically reachable",
                top.r.top - Fighter.FEET, f.y, 2f);
    }

    @Test
    public void firstMapCpuOpeningDoesNotSuicideOrJumpLoop() {
        boot();
        game.profile.instantKO = true;
        game.debugStartMatch(0, 0);
        game.debugSuppressPickups();
        Fighter cpu = game.debugFighter(1);
        Fighter player = game.debugFighter(0);
        cpu.giveWeapon(Weapons.FIST);
        player.giveWeapon(Weapons.FIST);
        // Run the real countdown rather than teleporting directly to a combat
        // state: the reported failure happened as the opening fight started.
        for (int i = 0; i < 300 && game.debugPhase() != 1; i++) {
            game.tick(1f / 60f);
        }
        assertEquals("opening countdown should enter combat", 1, game.debugPhase());

        int jumps = 0;
        boolean wasGround = cpu.onGround;
        StringBuilder trace = new StringBuilder();
        for (int i = 0; i <= 720; i++) {
            if (i % 60 == 0) {
                trace.append("\nt=").append(i / 60)
                        .append("s cpu=(").append((int) cpu.x).append(',').append((int) cpu.y)
                        .append(") v=(").append((int) cpu.vx).append(',').append((int) cpu.vy)
                        .append(") ground=").append(cpu.onGround)
                        .append(" hp=").append((int) cpu.health)
                        .append(" jumps=").append(jumps)
                        .append(" phase=").append(game.debugPhase());
            }
            if (cpu.dead || player.dead) {
                break;
            }
            game.tick(1f / 60f);
            if (wasGround && !cpu.onGround && cpu.vy < -500f) {
                jumps++;
            }
            wasGround = cpu.onGround;
        }
        assertFalse("CPU killed itself in the first-map opening:" + trace, cpu.dead);
        assertTrue("CPU is stuck in a jump loop:" + trace, jumps <= 4);
        assertTrue("CPU survived but never crossed the arena to engage:" + trace,
                player.health < player.maxHealth || Math.abs(player.x - cpu.x) < 120f);
    }

    @Test
    public void cpuDoesNotSuicideInAnyHazardArenaOpening() {
        boot();
        game.profile.instantKO = true;
        for (int m = 0; m < Maps.ALL.length; m++) {
            if (Maps.ALL[m].hazards.isEmpty()) {
                continue;
            }
            // This is an AI safety assertion, not a random-gravity lottery:
            // seed each arena so a rare CPU burst/skill roll cannot make CI
            // red once every few dozen runs. CpuHazardAudit covers 500 seeds.
            game.debugSeed(7919L + m);
            game.debugStartMatch(0, m);
            game.debugSuppressPickups();
            Fighter cpu = game.debugFighter(1);
            Fighter player = game.debugFighter(0);
            cpu.giveWeapon(Weapons.FIST);
            player.giveWeapon(Weapons.FIST);
            player.maxHealth = 10000f;
            player.health = 10000f;
            for (int i = 0; i < 300 && game.debugPhase() != 1; i++) {
                game.tick(1f / 60f);
            }
            for (int i = 0; i < 480 && !cpu.dead; i++) {
                game.tick(1f / 60f);
            }
            assertFalse("CPU killed itself during the opening of " + Maps.ALL[m].name
                    + " at (" + cpu.x + ',' + cpu.y + ')', cpu.dead);
        }
    }

    @Test
    public void projectileLifetimeUsesSecondsNotFrames() {
        Projectile at60 = new Projectile(Weapons.FIST + 4, 0, 0, 0, 0, 0);
        Projectile at30 = new Projectile(Weapons.FIST + 4, 0, 0, 0, 0, 0);
        for (int i = 0; i < 120; i++) {
            at60.update(1f / 60f);
        }
        for (int i = 0; i < 60; i++) {
            at30.update(1f / 30f);
        }
        assertEquals("same two seconds must consume the same lifetime",
                at60.life, at30.life, 0.001f);
        assertFalse(at60.dead);
        assertFalse(at30.dead);
        for (int i = 0; i < 150; i++) {
            at60.update(1f / 60f);
        }
        for (int i = 0; i < 75; i++) {
            at30.update(1f / 30f);
        }
        assertTrue("4.5 seconds at 60 FPS should expire", at60.dead);
        assertTrue("4.5 seconds at 30 FPS should expire", at30.dead);
    }

    @Test
    public void doubleKoReplaysInsteadOfTiedDefeat() {
        boot();
        game.debugStartMatch(0, 3);
        game.debugStartFight();
        game.debugSetRoundWins(1, 1);
        game.debugFighter(0).kill(0);
        game.debugFighter(1).kill(0);
        game.tick(1f / 60f);
        assertEquals("double K.O. enters round end", 2, game.debugPhase());
        assertEquals(1, game.debugRoundWinsA());
        assertEquals(1, game.debugRoundWinsB());
        step(150);
        assertEquals("a drawn round must replay, not end 2-2", 0, game.debugPhase());
        assertEquals("match is still running", 5, game.debugScreen());
        assertEquals(1, game.debugRoundWinsA());
        assertEquals(1, game.debugRoundWinsB());
    }

    @Test
    public void survivalMutualKoDoesNotAwardPhantomWave() {
        boot();
        game.debugStartMatch(2, 3);
        game.debugStartFight();
        int coins = game.profile.coins;
        game.debugFighter(0).kill(0);
        game.debugFighter(1).kill(0);
        game.tick(1f / 60f);
        assertEquals("mutual K.O. ends survival immediately", 3, game.debugPhase());
        assertEquals("wave must not advance after the player died", 1, game.debugWave());
        assertEquals("only the defeat reward is granted", coins + 15, game.profile.coins);
    }

    @Test
    public void bossTournamentProgressesThroughAllFiveBosses() {
        boot();
        int coinsBefore = game.profile.coins;
        game.debugStartMatch(3, 0);
        assertEquals("first tournament boss loads", "IRONCLAD", game.debugFighter(1).name);
        assertTrue("bosses have a larger health pool than a normal CPU",
                game.debugFighter(1).maxHealth > 100f);
        game.debugFighter(0).maxHealth = 10000f;
        game.debugFighter(0).health = 10000f;
        game.debugStartFight();

        for (int boss = 0; boss < 5; boss++) {
            assertEquals("boss order is sequential", boss, game.debugBossIndex());
            game.debugFighter(1).kill(0f);
            game.tick(1f / 60f);
            assertEquals("each clean K.O. advances tournament progress", boss + 1,
                    game.debugBossesDefeated());
            if (boss < 4) {
                assertEquals("next boss has a distinct break phase", 5, game.debugPhase());
                step(126);
                assertEquals("the next boss returns the match to combat", 1, game.debugPhase());
            }
        }
        step(100);
        assertEquals("defeating the final boss reaches results", RESULT_SCREEN, game.debugScreen());
        assertEquals("five boss rewards plus tournament victory bonus", coinsBefore + 225,
                game.profile.coins);
    }

    @Test
    public void bossMutualKoIsDefeatWithoutBossReward() {
        boot();
        int coinsBefore = game.profile.coins;
        game.debugStartMatch(3, 0);
        game.debugStartFight();
        game.debugFighter(0).kill(0f);
        game.debugFighter(1).kill(0f);
        game.tick(1f / 60f);

        assertEquals("a mutual K.O. ends the tournament", 3, game.debugPhase());
        assertEquals("a mutual K.O. awards no boss progress", 0, game.debugBossesDefeated());
        assertEquals("only the ordinary defeat reward is granted", coinsBefore + 15,
                game.profile.coins);
    }

    @Test
    public void countdownLocksInputAndClearsStaleMotion() {
        boot();
        game.debugStartMatch(1, 3);
        Fighter p = game.debugFighter(0);
        p.moveX = 1f;
        p.attackQueued = true;
        p.jumpQueued = true;
        step(70); // spawn protection is over, but the countdown is not
        float x = p.x;
        assertEquals("stale movement is cleared", 0f, p.moveX, 0.001f);
        game.pointerDown(1, 140, 600);
        game.pointerMove(1, 280, 600);
        game.pointerDown(2, 1290, 621); // old ATK location must do nothing too
        step(10);
        assertEquals("countdown cannot move a fighter", x, p.x, 0.001f);
        assertFalse("countdown cannot start an attack", p.attacking);
        assertFalse("countdown cannot queue a jump", p.jumpQueued);
        assertEquals("countdown cannot pre-fire a shot", 0, game.debugShotCount());
    }

    @Test
    public void voiceOffSilencesReadyAndUiAnnouncements() {
        boot();
        game.profile.voice = false;
        host.announcements = 0;
        tapAction("A_ARSENAL");
        // selecting a card announces its name unless voice is off
        assertTrue(tapAction("A_WEAPON_BASE"));
        assertEquals("voice-off must suppress UI announcements", 0, host.announcements);
        game.debugStartMatch(0, 0);
        assertEquals("voice-off must suppress Ready", 0, host.announcements);
    }

    @Test
    public void touchReleaseTriggersWeaponSkill() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.spawnT = 0f;
        p.giveWeapon(1);
        p.abilityT = 0f;
        game.pointerDown(1, 140, 600);
        game.pointerMove(1, 280, 600);
        game.pointerUp(1, 280, 600);
        assertTrue("release should start the sword dash", p.attacking);
        assertTrue("release should start the skill cooldown", p.abilityT > 0f);
    }

    @Test
    public void cancelledTouchDoesNotTriggerSkill() {
        boot();
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.spawnT = 0f;
        p.giveWeapon(1);
        p.abilityT = 0f;

        game.pointerDown(4, 140, 600);
        game.pointerMove(4, 280, 600);
        game.pointerCancel();
        game.tick(1f / 60f);

        assertFalse("cancel should not start a release skill", p.attacking);
        assertEquals("cancel should not consume the skill cooldown", 0f, p.abilityT, 0.001f);
    }

    @Test
    public void releaseUsesFinalTouchPositionForSkillDirection() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.spawnT = 0f;
        p.giveWeapon(1);
        p.abilityT = 0f;

        game.pointerDown(5, 140, 600);
        game.pointerMove(5, 280, 600); // stale direction would be right
        game.pointerUp(5, 140, 550);   // actual release is mostly upward

        assertTrue("release should start the sword dash", p.attacking);
        assertTrue("the release point should set an upward dash", p.vy < -600f);
        assertTrue("vertical direction should win over the stale rightward move",
                Math.abs(p.vy) > Math.abs(p.vx));
    }

    @Test
    public void everyWeaponHasARealReleaseSkill() {
        int[] expectedShots = {
                0, 0, 0, 0, 3, 0, 3, 5, 3, 2, 3, 1,
                0, 0, 0, 1, 3, 0,
                0, 2, 2, 0, 3, 1,
                3, 0, 5, 0, 0, 1,
                0, 2, 1, 0, 1, 0,
                1, 4, 3, 3, 3, 0,
                0, 3, 0, 2, 0, 3,
                3, 1
        };
        boot();
        for (int w = 0; w < Weapons.COUNT; w++) {
            game.debugStartMatch(1, 3);
            game.debugStartFight();
            Fighter p = game.debugFighter(0);
            Fighter foe = game.debugFighter(1);
            p.spawnT = 0f;
            p.giveWeapon(w);
            p.abilityT = 0f;
            p.x = 500f;
            p.y = 590f;
            foe.x = 560f;
            foe.y = 590f;
            float foeHealth = foe.health;
            assertTrue("skill should fire for " + Weapons.name(w),
                    game.debugUseAbility(0, 1f, 0f));
            assertTrue("skill should start cooldown for " + Weapons.name(w), p.abilityT > 0f);
            assertEquals("projectile skill count for " + Weapons.name(w),
                    expectedShots[w], game.debugShotCount());
            if (w == 3 || w == 5 || w == Weapons.GAUNTLETS
                    || w == Weapons.DUAL_SABERS
                    || w == Weapons.ICE_STAFF || w == Weapons.SCYTHE
                    || w == Weapons.HOVER_BOOTS || w == Weapons.BATTLE_GUITAR
                    || w == Weapons.FLAIL || w == Weapons.PICKAXE
                    || w == Weapons.UMBRELLA || w == Weapons.NUNCHUCKS
                    || w == Weapons.CHAINSAW || w == Weapons.TITAN_GAUNTLET
                    || w == Weapons.TWINBLADE || w == Weapons.TONFA
                    || w == Weapons.BELL || w == Weapons.WHIP
                    || w == Weapons.TESLA_COIL || w == Weapons.VORTEX_BLADE) {
                assertTrue("shockwave should damage for " + Weapons.name(w), foe.health < foeHealth);
            }
            if (w == 0 || w == 1 || w == 2 || w == 11
                    || w == Weapons.KATANA || w == Weapons.GAUNTLETS
                    || w == Weapons.DUAL_SABERS
                    || w == Weapons.BLINK_DAGGER || w == Weapons.SCYTHE
                    || w == Weapons.HOVER_BOOTS || w == Weapons.TRIDENT
                    || w == Weapons.FLAIL || w == Weapons.PICKAXE
                    || w == Weapons.UMBRELLA || w == Weapons.NUNCHUCKS
                    || w == Weapons.PAINT_BRUSH || w == Weapons.CHAINSAW
                    || w == Weapons.TITAN_GAUNTLET || w == Weapons.WRENCH
                    || w == Weapons.TWINBLADE || w == Weapons.TONFA
                    || w == Weapons.BELL || w == Weapons.WHIP
                    || w == Weapons.VORTEX_BLADE) {
                assertTrue("dash skill should swing for " + Weapons.name(w), p.attacking);
            }
        }
    }

    @Test
    public void fastSwordSlashHitsAcrossItsSweptPath() {
        boot();
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        Fighter foe = game.debugFighter(1);
        p.spawnT = 0f;
        foe.spawnT = 0f;
        p.giveWeapon(Weapons.SWORD);
        p.x = 450f;
        p.y = 590f;
        foe.x = 560f;
        foe.y = 590f;
        game.tick(1f / 60f); // initialize the active bodies at the start pose

        // Move the attacking stickman 200 px in one frame. The foe sits between
        // the old and new sword segments, not under either endpoint segment.
        p.vx = 12000f;
        p.facing = 1;
        p.aimX = 1f;
        p.aimY = 0f;
        p.attacking = true;
        p.attackDur = 0.4f;
        p.attackT = 0.20f;
        p.hitThisSwing = false;
        float health = foe.health;
        game.tick(1f / 60f);

        assertTrue("the sword sweep should hit a foe crossed between frames", foe.health < health);
    }

    @Test
    public void meleeContactFollowsWeaponDirection() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        step(40);
        Fighter p = game.debugFighter(0);
        Fighter foe = game.debugFighter(1);
        p.spawnT = 0f;
        foe.spawnT = 0f;
        p.giveWeapon(1);
        game.pointerDown(1, 123, 600);
        game.pointerMove(1, 123, 550); // straight up, but below the jump threshold

        p.x = 500f;
        p.y = 590f;
        p.vx = 0f;
        p.vy = 0f;
        p.onGround = true;
        p.body = null;
        foe.x = 500f;
        foe.y = 500f;
        foe.vx = 0f;
        foe.vy = 0f;
        foe.onGround = false;
        foe.body = null;
        float health = foe.health;
        for (int i = 0; i < 30 && foe.health == health; i++) {
            game.tick(1f / 60f);
        }
        assertTrue("an upward sword should contact a fighter above", foe.health < health);
    }

    @Test
    public void everyArenaAndWeaponRenders() {
        boot();
        for (int m = 0; m < Maps.ALL.length; m++) {
            game.debugStartMatch(0, m);
            for (int w = 0; w < Weapons.COUNT; w++) {
                game.debugFighter(0).giveWeapon(w);
                game.debugFighter(1).giveWeapon((w + 3) % Weapons.COUNT);
                for (int i = 0; i < 24; i++) {
                    game.tick(1f / 60f);
                    game.draw(canvas);
                }
                if (m == 2 && w == 5) {
                    shot("08-lava-core");
                }
                if (m == 6 && w == 7) {
                    shot("09-orbital-deck");
                }
            }
        }
        // menus too
        game.pointerDown(1, 140, 600);
        game.pointerUp(1, 140, 600);
        game.tick(1f / 60f);
        game.draw(canvas);
        assertTrue("arena screenshots should be written", shotsWritten >= 2);
    }
    @Test
    public void footballMenusAndLocalMultitouchRender() {
        boot();
        float scale = SCREEN_H / 540f;
        assertTrue("the title offers football vs CPU", tapAction("A_FOOTBALL_CPU"));
        assertEquals(5, game.debugScreen());
        assertTrue(game.debugFighter(1).cpu);
        step(190);
        shot("23-football-cpu");
        game.backPressed();
        game.backPressed();
        assertTrue("the title offers local football", tapAction("A_FOOTBALL_LOCAL"));
        assertEquals(5, game.debugScreen());
        assertFalse(game.debugFighter(1).cpu);
        game.debugStartFight();
        step(45);
        game.pointerDown(11, 92f * scale, 448f * scale);
        game.pointerDown(12, (1200f - 92f) * scale, 448f * scale);
        game.pointerMove(11, 150f * scale, 448f * scale);
        game.pointerMove(12, (1200f - 150f) * scale, 448f * scale);
        step(20);
        assertTrue(game.debugFighter(0).moveX > 0f);
        assertTrue(game.debugFighter(1).moveX < 0f);
        shot("24-football-local");
        game.pointerCancel();
    }

    @Test
    public void jumpingThroughOneWayLedgeKeepsRagdollAligned() {
        Maps.Arena sky = Maps.ALL[3];
        Fighter f = new Fighter(0, "P1", 1100f, 610f, false);
        f.reset(1100f, 610f);
        f.spawnT = 0f;
        for (int i = 0; i < 8; i++) {
            f.input(0f, 1f, 0f, false, false, false);
            f.update(1f / 60f, sky, true, true);
        }
        f.input(0f, 1f, -1f, true, false, false);
        f.update(1f / 60f, sky, true, true);
        for (int i = 0; i < 60; i++) {
            f.input(0f, 1f, 0f, false, false, false);
            f.update(1f / 60f, sky, true, true);
            for (int j = 0; j < Ragdoll.N; j++) {
                assertTrue("ragdoll joint drifted sideways on one-way ledge",
                        Math.abs(f.body.x[j] - f.x) < 42f);
            }
        }
    }

    @Test
    public void survivalAndBossTournamentDoNotExpireOnDuelRoundClock() {
        boot();
        game.debugStartMatch(3, 0);
        game.debugStartFight();
        Fighter bp = game.debugFighter(0);
        Fighter bb = game.debugFighter(1);
        bb.cpu = false;
        for (int i = 0; i < 60 * 100; i++) {
            bp.health = bp.maxHealth;
            bb.health = bb.maxHealth;
            game.tick(1f / 60f);
        }
        assertEquals("boss fight must remain active past 90s", 1, game.debugPhase());
        assertEquals("IRONCLAD", bb.name);

        boot();
        game.debugStartMatch(2, 0);
        game.debugStartFight();
        Fighter sp = game.debugFighter(0);
        Fighter se = game.debugFighter(1);
        se.cpu = false;
        for (int i = 0; i < 60 * 100; i++) {
            sp.health = sp.maxHealth;
            se.health = se.maxHealth;
            game.tick(1f / 60f);
        }
        assertEquals("survival must remain active past 90s", 1, game.debugPhase());
    }

    @Test
    public void twoPlayerLocalSupportsPerPlayerWeaponAndSkinCustomization() {
        boot();
        game.profile.weaponUnlocked[Weapons.SWORD] = true;
        game.profile.weaponUnlocked[Weapons.SPEAR] = true;
        game.profile.starter = Weapons.SWORD;
        game.profile.save();

        // Customize P2 skin & hair via CUSTOMIZE [2P] tab
        assertTrue(tapAction("A_STYLE"));
        assertTrue(tapAction("A_STYLE_P2"));
        assertTrue(tapAction(action("A_COLOR_BASE") + 5)); // Blue
        assertTrue(tapAction(action("A_HAIR_BASE") + 2));  // Band
        game.backPressed();

        // Open 2P lobby, expand right P2 weapon drawer, and equip Spear on P2
        assertTrue(tapAction("A_LOCAL"));
        assertTrue(tapAction("A_TOGGLE_P2_WEAPONS"));
        assertTrue(tapAction(action("A_P2_WEAPON_BASE") + Weapons.SPEAR));
        assertEquals(Weapons.SPEAR, game.debugP2WeaponChoice());
        assertTrue(tapAction("A_TOGGLE_P2_WEAPONS"));
        assertTrue(tapAction("A_START_MATCH"));

        assertEquals(Weapons.SWORD, game.debugFighter(0).weapon);
        assertEquals(Weapons.SPEAR, game.debugFighter(1).weapon);
        assertEquals(0xFF4D9BFF, game.debugFighter(1).color);
        assertEquals(2, game.debugFighter(1).hair);
    }

    @Test
    public void survivalAndBossPersistPersonalBestRecords() {
        boot();
        game.debugStartMatch(2, 0); // Survival
        game.debugStartFight();
        game.debugFighter(1).kill(0);
        game.tick(1f / 60f);
        assertTrue("defeating wave 1 records bestWave >= 2", game.profile.bestWave >= 2);

        game.debugStartMatch(3, 0); // Boss Tournament
        for (int b = 0; b < 5; b++) {
            game.debugStartFight();
            game.debugFighter(1).kill(0);
            for (int f = 0; f < 140; f++) {
                game.tick(1f / 60f);
            }
        }
        assertEquals("clearing all 5 bosses increments bossClears", 1, game.profile.bossClears);
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertTrue(reloaded.bestWave >= 2);
        assertEquals(1, reloaded.bossClears);
    }

    @Test
    public void fixedStickToggleLocksOnePlayerJoystickAnchor() {
        boot();
        game.debugStartMatch(0, 0);
        float homeX = game.debugStickABaseX();
        float homeY = game.debugStickABaseY();
        float k = SCREEN_H / 540f;

        // Default floating stick moves baseX/baseY to wherever the thumb lands on the left half
        game.pointerDown(1, 210f * k, 320f * k);
        assertEquals(210f, game.debugStickABaseX(), 0.5f);
        game.pointerUp(1, 210f * k, 320f * k);

        // Turn Fixed 1P joystick ON in Settings
        game.backPressed();
        game.backPressed();
        assertTrue(tapAction("A_SETTINGS"));
        assertTrue(tapAction("A_FIXED_STICK"));
        assertTrue(game.profile.fixedStick);

        game.debugStartMatch(0, 0);
        game.pointerDown(2, (homeX + 48f) * k, (homeY - 24f) * k);
        assertEquals("fixed stick keeps anchor X", homeX, game.debugStickABaseX(), 0.5f);
        assertEquals("fixed stick keeps anchor Y", homeY, game.debugStickABaseY(), 0.5f);
        game.pointerUp(2, (homeX + 48f) * k, (homeY - 24f) * k);
    }

    /**
     * v0.4.1: the standing joystick is no longer pinned to one corner. MOVE
     * STICK opens a placement editor, the drag is stored as an offset, SAVE
     * keeps it (BACK cancels) and every later layout re-derives the home from
     * that offset inside a clamped placement box.
     */
    @Test
    public void joystickPlacementMovesTheStandingAnchorAndSurvivesPersist() {
        boot();
        game.debugStartMatch(0, 0);
        float homeX = game.debugStickABaseX();
        float homeY = game.debugStickABaseY();
        assertEquals("an untouched profile starts at the layout default",
                game.debugStickDefaultHomeX(), game.debugStickABaseX(), 0.5f);

        game.backPressed();
        game.backPressed();
        assertTrue(tapAction("A_SETTINGS"));
        game.profile.fixedStick = true;
        assertTrue("Settings offers MOVE STICK", tapAction("A_STICK_PLACE"));
        assertTrue("MOVE STICK opens the placement editor", game.debugStickPlaceOpen());

        float k = bmp.getHeight() / 540f;
        game.pointerDown(3, homeX * k, homeY * k);
        game.pointerMove(3, (homeX + 70f) * k, (homeY - 40f) * k);
        game.pointerUp(3, (homeX + 70f) * k, (homeY - 40f) * k);
        game.draw(canvas);
        assertEquals("dragging moves the ring under the finger",
                homeX + 70f, game.debugStickABaseX(), 0.6f);
        assertEquals(homeY - 40f, game.debugStickABaseY(), 0.6f);

        assertTrue("SAVE keeps the new position", tapAction("A_STICK_SAVE"));
        assertFalse(game.debugStickPlaceOpen());
        assertEquals(70f, game.profile.stickOffsetX, 0.6f);
        assertEquals(-40f, game.profile.stickOffsetY, 0.6f);

        game.debugStartMatch(0, 0);
        assertEquals("the next match uses the saved position",
                homeX + 70f, game.debugStickABaseX(), 0.6f);
        assertEquals(homeY - 40f, game.debugStickABaseY(), 0.6f);

        // A fixed stick holds that anchor while the thumb works from it.
        game.pointerDown(4, (homeX + 110f) * k, (homeY - 40f) * k);
        assertEquals("the placed anchor does not float with the thumb",
                homeX + 70f, game.debugStickABaseX(), 0.6f);
        game.pointerUp(4, (homeX + 110f) * k, (homeY - 40f) * k);

        // Corrupt/absurd offsets can never strand the ring off screen: the
        // layout clamps and writes the clamped value back.
        game.profile.stickOffsetX = 5000f;
        game.debugStartMatch(0, 0);
        assertTrue("the clamp writes a reachable offset back",
                game.profile.stickOffsetX < 5000f
                        && Math.abs((game.debugStickDefaultHomeX() + game.profile.stickOffsetX)
                        - game.debugStickABaseX()) < 0.6f);
    }

    @Test
    public void combatTelemetryTracksDamageHitsAndComboStreak() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.profile.starter = Weapons.SWORD;
        game.profile.weaponUnlocked[Weapons.SWORD] = true;
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false;
        cpu.shieldOn = false;
        p1.x = 500f;
        cpu.x = 536f;
        cpu.y = p1.y;

        float k = SCREEN_H / 540f;
        game.pointerDown(1, 120f * k, 440f * k);
        game.pointerMove(1, 210f * k, 440f * k);
        for (int f = 0; f < 150; f++) {
            cpu.iframes = 0f;
            cpu.health = 100f;
            cpu.poise = 100f;
            cpu.x = p1.x + 36f;
            cpu.y = p1.y;
            game.tick(1f / 60f);
        }
        game.pointerUp(1, 210f * k, 440f * k);
        assertTrue("damage dealt tracked", game.debugMatchDamageDealt() > 20f);
        assertTrue("hits landed >= 2", game.debugMatchHitsLanded() >= 2);
        assertTrue("combo streak >= 2", game.debugMatchMaxCombo() >= 2);
    }

    @Test
    public void ledgeClimbSavesFighterFromFallingIntoHazard() {
        boot();
        // Lava Core: put the fighter just outside its current ground-island lip.
        game.debugStartMatch(0, 2);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false;
        float floorLeft = Maps.ALL[2].platforms.get(0).r.left;
        float floorTop = Maps.ALL[2].platforms.get(0).r.top;
        p1.reset(floorLeft - 9f, floorTop - 8f);
        p1.spawnT = 0f;
        p1.onGround = false;
        p1.vx = 40f;
        p1.vy = 180f;

        float k = SCREEN_H / 540f;
        // Push stick right toward the stage lip to grab and climb out of the pit.
        game.pointerDown(1, 140f * k, 430f * k);
        game.pointerMove(1, 210f * k, 420f * k);
        boolean grabbed = false;
        for (int f = 0; f < 30; f++) {
            game.tick(1f / 60f);
            if (p1.mantleT > 0f) {
                grabbed = true;
            }
        }

        // The pit sits inside the arena now rather than swallowing the lip, so
        // the rescue still gets a clean grab and a clean landing: the fighter
        // mantles up or lands on the island edge, unharmed, exactly as before.
        assertTrue("fighter should grab the platform lip", grabbed);
        assertFalse("fighter saved from lava death", p1.dead);
        assertEquals("the rescue must not drag the fighter through the pit",
                100f, p1.health, 0.01f);
        assertTrue("fighter climbed onto ground island (x=" + p1.x + " y=" + p1.y + " g=" + p1.onGround + ")",
                p1.onGround && p1.x >= floorLeft + 15f && p1.y <= floorTop - Fighter.FEET + 1f);
        game.pointerUp(1, 210f * k, 420f * k);
    }

    @Test
    public void ledgeClimbPullsUpOntoElevatedPlatformWhenTouchingEdge() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false;

        // Derive the ledge to grab from the map: the leftmost thin one-way deck
        // that sits above the floor. Hard-coding x=250..550/y=660 tied this
        // mantle test to one exact layout and broke on any shape change.
        Maps.Arena arena = Maps.ALL[0];
        float floorTop = arena.platforms.get(0).r.top;
        Maps.Platform ledge = null;
        for (Maps.Platform p : arena.platforms) {
            if (p.r.height() > 32f || p.r.top >= floorTop - 60f) continue;
            if (ledge == null || p.r.left < ledge.r.left) ledge = p;
        }
        assertNotNull("Rooftop Dusk must have a reachable raised ledge", ledge);
        float ledgeLeft = ledge.r.left;

        // Drop the fighter just outside the ledge's left lip, descending, so the
        // mantle catch is what has to save it.
        p1.reset(ledgeLeft - 8f, ledge.r.top - Fighter.FEET + 24f);
        p1.spawnT = 0f;
        p1.onGround = false;
        p1.vx = 35f;
        p1.vy = 80f;

        float k = SCREEN_H / 540f;
        game.pointerDown(1, 140f * k, 430f * k);
        game.pointerMove(1, 205f * k, 420f * k);
        for (int f = 0; f < 25; f++) {
            game.tick(1f / 60f);
        }

        assertTrue("climbed onto elevated platform (x=" + p1.x + " y=" + p1.y + " g=" + p1.onGround + ")",
                p1.onGround && Math.abs(p1.y - (ledge.r.top - Fighter.FEET)) < 2f
                        && p1.x >= ledgeLeft);
        game.pointerUp(1, 205f * k, 420f * k);
    }

    @Test
    public void holdingShieldContinuouslyBlocksRapidPistolVolley() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter cpu = game.debugFighter(1);
        cpu.cpu = false;
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(600f, floorY);
        cpu.reset(920f, floorY);
        p1.spawnT = cpu.spawnT = 0f;

        float k = SCREEN_H / 540f;
        // Hold DOWN on stickA to raise the energy shield continuously.
        game.pointerDown(1, 160f * k, 360f * k);
        game.pointerMove(1, 160f * k, 460f * k);
        step(2);
        assertTrue("shield raised", p1.shieldOn);

        // Fire 5 rapid Pistol rounds directly at P1 across consecutive bursts.
        for (int shot = 0; shot < 5; shot++) {
            Projectile bullet = new Projectile(Weapons.PISTOL, 1, p1.x + 80f, p1.y - 6f, -980f, 0f);
            bullet.damage = Weapons.DEFS[Weapons.PISTOL].damage;
            game.debugAddShot(bullet);
            for (int f = 0; f < 8; f++) {
                game.tick(1f / 60f);
                assertTrue("shield must stay active across rapid shots (shot " + shot + ")", p1.shieldOn);
                assertEquals("blocked shots must not trigger hurtT lockout", 0f, p1.hurtT, 0.001f);
            }
        }
        game.pointerUp(1, 160f * k, 460f * k);

        assertTrue("shield flare triggered and shield absorbed volley", p1.shield < 100f && p1.shield > 40f);
        assertTrue("94% damage absorption keeps HP > 96 after 5 bullets (got " + p1.health + ")",
                p1.health > 96f);
    }

    @Test
    public void swordSwingDeflectsIncomingBulletBackAtShooter() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0); // 2P local so we control both fighters directly via sticks
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(600f, floorY);
        p2.reset(780f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p1.cooldown = 0f;
        p1.facing = 1;
        step(2);

        // Start a forward sword slash on P1.
        float k = SCREEN_H / 540f;
        game.pointerDown(1, 140f * k, 420f * k);
        game.pointerMove(1, 215f * k, 420f * k);
        step(4); // advance into active slash window
        assertTrue("sword swing active", p1.attacking);

        Projectile bullet = new Projectile(Weapons.PISTOL, 1, p1.x + 42f, p1.y - 6f, -900f, 0f);
        bullet.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        game.debugAddShot(bullet);
        game.tick(1f / 60f);

        assertTrue("bullet marked deflected", bullet.deflected);
        assertEquals("bullet ownership transferred to sword wielder", 0, bullet.owner);
        assertTrue("bullet reflected back to the right", bullet.vx > 400f);
        assertEquals("sword wielder took zero damage", 100f, p1.health, 0.001f);

        // Let the deflected bullet travel into P2.
        for (int f = 0; f < 20; f++) {
            game.tick(1f / 60f);
        }
        game.pointerUp(1, 215f * k, 420f * k);
        assertTrue("deflected bullet damaged the original shooter", p2.health < 100f);
    }

    @Test
    public void heldSwordBladeRicochetsPlasmaShotWithoutBodyProperty() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(600f, floorY);
        p2.reset(900f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p1.facing = 1;
        step(2);

        float bladeMidY = (p1.handY() + p1.tipY()) * 0.5f;
        float bladeTipX = Math.max(p1.handX(), p1.tipX());
        Projectile bullet = new Projectile(Weapons.LASER_GUN, 1,
                bladeTipX + 12f, bladeMidY, -900f, 0f);
        bullet.damage = Weapons.DEFS[Weapons.LASER_GUN].damage;
        game.debugAddShot(bullet);
        game.tick(1f / 60f);

        assertTrue("held sword ricocheted direct plasma shot",
                bullet.deflected && bullet.damage == 0f);
        assertEquals("sword holder took zero HP damage", 100f, p1.health, 0.001f);
        assertEquals("plasma flashes on steel without reaching the body", 0f, p1.plasmaFxT, 0f);
        assertTrue("passive blade cooldown engaged", p1.passiveBlockCd > 0f);
    }

    @Test
    public void activeBladeParryKeepsFlaskPropertiesOffTheDefender() {
        boot();
        game.debugConfigureParty(0, 4);
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        Fighter defender = game.debugFighter(0);
        Fighter shooter = game.debugFighter(1);
        Fighter bystander = game.debugFighter(2);
        Fighter distant = game.debugFighter(3);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        defender.reset(600f, floorY);
        shooter.reset(900f, floorY);
        bystander.reset(570f, floorY);
        distant.reset(1300f, floorY);
        for (int i = 0; i < 4; i++) {
            Fighter f = game.debugFighter(i);
            f.spawnT = f.iframes = 0f;
            f.cpu = false;
            f.ensureBody();
        }
        defender.giveWeapon(Weapons.SWORD);
        defender.facing = 1;
        defender.aimX = 1f;
        defender.aimY = 0f;
        defender.cooldown = 0f;
        defender.startAttack();
        defender.attackT = defender.attackDur * 0.58f;
        assertTrue(defender.activeBladeParry());

        float shotX = Math.max(defender.handX(), defender.tipX()) + 10f;
        float shotY = (defender.handY() + defender.tipY()) * 0.5f;
        Projectile acid = new Projectile(Weapons.POTION, shooter.id,
                shotX, shotY, -900f, 0f);
        acid.elemKind = 0;
        acid.configureClashTraits();
        game.debugAddShot(acid);
        game.debugUpdateShots(1f / 60f);
        assertTrue("acid flask shatters on the active blade", acid.dead);
        assertEquals("successful blade parry prevents acid body attachment",
                0f, defender.acidT, 0f);
        assertEquals("parry prevents direct health damage", 100f, defender.health, 0f);
        assertTrue("the same shatter still affects an exposed nearby fighter",
                bystander.acidT > 0f);

        defender.applyAcid(0.65f, shooter.id, defender.x, defender.y - 8f);
        float previousAcidT = defender.acidT;
        float previousStrength = defender.acidStrength;
        Projectile repeatAcid = new Projectile(Weapons.POTION, shooter.id,
                shotX, shotY, -900f, 0f);
        repeatAcid.elemKind = 0;
        repeatAcid.configureClashTraits();
        game.debugAddShot(repeatAcid);
        game.debugUpdateShots(1f / 60f);
        assertEquals("parry does not cleanse an existing property",
                previousAcidT, defender.acidT, 0f);
        assertEquals("parry also cannot refresh or intensify existing acid",
                previousStrength, defender.acidStrength, 0f);
        defender.clearWeaponProperties();

        Projectile cryo = new Projectile(Weapons.POTION, shooter.id,
                shotX, shotY, -900f, 0f);
        cryo.elemKind = 1;
        cryo.configureClashTraits();
        game.debugAddShot(cryo);
        game.debugUpdateShots(1f / 60f);
        assertTrue("cryo flask also shatters on the active blade", cryo.dead);
        assertEquals("successful blade parry prevents frost coating",
                0f, defender.chillT, 0f);
        assertTrue("exposed bystander still receives the cryogenic splash",
                bystander.chillT > 0f);

        Projectile paint = new Projectile(Weapons.PAINT_BRUSH, shooter.id,
                shotX, shotY, -900f, 0f);
        game.debugAddShot(paint);
        game.debugUpdateShots(1f / 60f);
        assertTrue("ordinary property shot reflects from the blade",
                paint.deflected && paint.owner == defender.id);
        assertEquals("Paint remains on the weapon contact, not the parrier",
                0f, defender.paintT, 0f);
        for (int i = 0; i < 30 && !paint.dead; i++) {
            game.debugUpdateShots(1f / 60f);
        }
        assertTrue("reflected property applies on a later genuine body hit",
                shooter.paintT > 0f);
    }

    @Test
    public void activeBladeParryExcludesDefenderFromVoidCollapse() {
        boot();
        game.debugConfigureParty(0, 4);
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        Fighter defender = game.debugFighter(0);
        Fighter shooter = game.debugFighter(1);
        Fighter bystander = game.debugFighter(2);
        Fighter distant = game.debugFighter(3);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        defender.reset(600f, floorY);
        shooter.reset(900f, floorY);
        bystander.reset(560f, floorY);
        distant.reset(1300f, floorY);
        for (int i = 0; i < 4; i++) {
            Fighter f = game.debugFighter(i);
            f.spawnT = f.iframes = 0f;
            f.cpu = false;
            f.ensureBody();
        }
        defender.giveWeapon(Weapons.SWORD);
        defender.facing = 1;
        defender.aimX = 1f;
        defender.aimY = 0f;
        defender.cooldown = 0f;
        defender.startAttack();
        defender.attackT = defender.attackDur * 0.58f;
        float defenderX = defender.x;
        float shotX = Math.max(defender.handX(), defender.tipX()) + 10f;
        float shotY = (defender.handY() + defender.tipY()) * 0.5f;
        Projectile orb = new Projectile(Weapons.SCEPTER, shooter.id,
                shotX, shotY, -780f, 0f);
        game.debugAddShot(orb);
        game.debugUpdateShots(1f / 60f);

        assertTrue("Void orb collapses at the parrying blade", orb.dead);
        assertEquals("parrier takes no collapse damage", 100f, defender.health, 0f);
        assertEquals("parrier receives no Void body residue", 0f, defender.voidFxT, 0f);
        assertEquals("parrier is excluded from the collapse pull", defenderX, defender.x, 0f);
        assertTrue("nearby exposed fighter still receives Void collapse",
                bystander.health < 100f && bystander.voidFxT > 0f);
    }

    @Test
    public void battedExplosiveProtectsAtContactButCanStillBlastDeflectorLater() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter defender = game.debugFighter(0);
        Fighter shooter = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        defender.reset(600f, floorY);
        shooter.reset(900f, floorY);
        defender.spawnT = shooter.spawnT = 0f;
        defender.iframes = shooter.iframes = 0f;
        defender.giveWeapon(Weapons.SWORD);
        defender.facing = 1;
        defender.aimX = 1f;
        defender.aimY = 0f;
        defender.startAttack();
        defender.attackT = defender.attackDur * 0.58f;
        defender.ensureBody();
        shooter.ensureBody();

        float shotX = Math.max(defender.handX(), defender.tipX()) + 10f;
        float shotY = (defender.handY() + defender.tipY()) * 0.5f;
        Projectile bomb = new Projectile(Weapons.BOMB, shooter.id,
                shotX, shotY, -820f, 0f);
        game.debugAddShot(bomb);
        game.debugUpdateShots(1f / 60f);
        assertTrue("blade bats the live explosive instead of detonating it",
                bomb.deflected && !bomb.dead && bomb.owner == defender.id);
        assertEquals("weapon contact itself leaves no soot on the body",
                0f, defender.sootT, 0f);
        assertEquals("weapon contact itself deals no health damage",
                100f, defender.health, 0f);

        // This is a later, separate event: force the live bomb into the floor
        // beside its deflector and prove the parry did not grant blast immunity.
        bomb.x = defender.x;
        bomb.y = floorY + Fighter.FEET - bomb.r - 1f;
        bomb.prevX = bomb.x;
        bomb.prevY = bomb.y;
        bomb.vx = 0f;
        bomb.vy = 900f;
        game.debugUpdateShots(1f / 60f);
        assertTrue("batted explosive later detonates on terrain", bomb.dead);
        assertTrue("later nearby blast can damage its deflector", defender.health < 100f);
        assertTrue("later nearby blast can attach soot", defender.sootT > 0f);
    }

    @Test
    public void propertyBearingBladeSwingsClashWithoutReachingEitherBody() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(640f, floorY);
        p2.reset(708f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.KATANA);       // Volt property
        p2.giveWeapon(Weapons.ENERGY_BLADE); // Plasma property
        p1.cooldown = p2.cooldown = 0f;
        p1.facing = 1;
        p2.facing = -1;
        step(2);

        float k = SCREEN_H / 540f;
        // Both players slash toward each other on the exact same frame.
        game.pointerDown(1, 140f * k, 420f * k);
        game.pointerMove(1, 210f * k, 420f * k);
        game.pointerDown(2, (SCREEN_W / k - 140f) * k, 420f * k);
        game.pointerMove(2, (SCREEN_W / k - 210f) * k, 420f * k);
        boolean clashed = false;
        float clashDist = 0f;
        for (int f = 0; f < 22; f++) {
            game.tick(1f / 60f);
            if (!clashed && p1.hitThisSwing && p2.hitThisSwing) {
                clashed = true;
                clashDist = p2.x - p1.x;
                assertTrue("clash knocks P1 left and P2 right", p1.vx < -100f && p2.vx > 100f);
                game.pointerUp(1, 210f * k, 420f * k);
                game.pointerUp(2, (SCREEN_W / k - 210f) * k, 420f * k);
            }
        }
        assertTrue("blades clashed", clashed);
        assertEquals("P1 unhurt on blade clash", 100f, p1.health, 0.001f);
        assertEquals("P2 unhurt on blade clash", 100f, p2.health, 0.001f);
        assertEquals("plasma stays on the crossed blades, not P1", 0f, p1.plasmaFxT, 0f);
        assertEquals("Volt stays on the crossed blades, not P2", 0f, p2.voltFxT, 0f);
        assertTrue("mutual clash recoil separated fighters (from " + clashDist + " to " + (p2.x - p1.x) + ")",
                (p2.x - p1.x) > clashDist + 10f);
    }

    @Test
    public void downwardStickFlickSwingsBladeAcrossTorsoAndDeflectsBulletWhileOnCooldown() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        // Far apart (320 px) AND P1 is on attack cooldown (not attacking!).
        p1.reset(600f, floorY);
        p2.reset(920f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p1.cooldown = 0.50f;
        p1.facing = 1;
        p2.facing = -1;
        step(2);

        float k = SCREEN_H / 540f;
        // Player sees a bullet coming at their torso and flicks the stick DOWN!
        game.pointerDown(1, 160f * k, 380f * k);
        game.pointerMove(1, 168f * k, 462f * k);
        game.tick(1f / 60f);
        game.tick(1f / 60f);

        assertFalse("cooldown prevents canned attack, this is a pure stick-whip!", p1.attacking);
        assertFalse("downward flick slashes first instead of hiding behind bubble shield", p1.shieldOn);
        assertTrue("blade is actively whip-swinging across the torso", p1.whipSwinging() && p1.activeBladeParry());

        // Incoming Pistol bullet aimed straight at P1's torso/stomach!
        Projectile torsoBullet = new Projectile(Weapons.PISTOL, 1, p1.x + 34f, p1.y - 3f, -920f, 0f);
        torsoBullet.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        game.debugAddShot(torsoBullet);
        game.tick(1f / 60f);

        assertTrue("downward torso slash deflected the bullet", torsoBullet.deflected);
        assertEquals("deflected bullet now belongs to P1", 0, torsoBullet.owner);
        assertTrue("deflected bullet flies forward toward shooter (vx=" + torsoBullet.vx + ")",
                torsoBullet.vx > 400f);
        assertEquals("P1 took zero torso damage", 100f, p1.health, 0.001f);

        // Let the reflected bullet cross the 320 px gap and strike P2.
        for (int f = 0; f < 30; f++) {
            game.tick(1f / 60f);
        }
        game.pointerUp(1, 168f * k, 462f * k);
        assertTrue("reflected bullet hit P2 across the stage", p2.health < 100f);
    }

    @Test
    public void spinningStickFarFromEnemySwingsSpearWithTwoHandedGripAndMomentum() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(450f, floorY);
        p2.reset(1250f, floorY); // 800 px away: nowhere near the enemy
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SPEAR);
        p1.cooldown = 0.80f; // prevent auto-attack so only free stick-swing runs
        p1.facing = 1;
        step(3);

        // Verify two-handed spear grip: forward off-hand (HAND_L) grips ahead of rear hand (HAND_R)
        assertTrue("left hand grips forward along spear shaft ahead of right hand",
                p1.offHandX() > p1.handX() + 4f);

        float k = SCREEN_H / 540f;
        float cx = 160f * k;
        float cy = 410f * k;
        game.pointerDown(1, cx, cy);
        boolean sawWhip = false;
        float peakAngVel = 0f;
        for (int f = 0; f < 16; f++) {
            float ang = -1.2f + f * 0.24f; // sweep stick from up-right through right to down-right
            game.pointerMove(1, cx + (float) Math.cos(ang) * 72f * k,
                    cy + (float) Math.sin(ang) * 72f * k);
            game.tick(1f / 60f);
            game.draw(canvas);
            sawWhip |= p1.whipSwinging();
            peakAngVel = Math.max(peakAngVel, Math.abs(p1.bladeAngVel));
        }
        game.pointerUp(1, cx, cy);

        assertTrue("free stick rotation swings spear with live whip state", sawWhip);
        assertTrue("spear builds real rotational velocity (" + peakAngVel + " rad/s)", peakAngVel > 5f);
    }

    @Test
    public void dualSabersWieldSeparateBladesInBothHandsAndParryWithOffHand() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(600f, floorY);
        p2.reset(940f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.DUAL_SABERS);
        p1.cooldown = 0.60f;
        p1.facing = 1;
        step(3);

        // Both hands carry distinct saber tips!
        float tipDist = (float) Math.hypot(p1.tipX() - p1.offTipX(), p1.tipY() - p1.offTipY());
        assertTrue("dual sabers hold two distinct angled blades (tip separation=" + tipDist + ")",
                tipDist > 12f);

        // Trigger downward twin-saber whip and fire a shot at the off-hand saber tip!
        p1.triggerDownwardSlash();
        game.tick(1f / 60f);
        Projectile shot = new Projectile(Weapons.PISTOL, 1,
                p1.offTipX() + 10f, p1.offTipY(), -900f, 0f);
        shot.damage = Weapons.DEFS[Weapons.PISTOL].damage;
        game.debugAddShot(shot);
        game.tick(1f / 60f);
        assertTrue("off-hand saber deflects incoming bullet", shot.deflected && p1.health == 100f);
    }

    @Test
    public void manualStickWhipCanStrikeCloseFoeBetweenAutoSwings() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(640f, floorY);
        p2.reset(692f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.ENERGY_BLADE);
        p1.cooldown = 0.70f; // auto-attack on cooldown!
        p1.facing = 1;
        step(2);

        float k = SCREEN_H / 540f;
        float cx = 160f * k;
        float cy = 410f * k;
        game.pointerDown(1, cx, cy);
        // Rapidly whip the stick downward across P2's body while cooldown > 0!
        float[] angles = {-1.1f, -0.5f, 0.1f, 0.7f, 1.1f};
        for (int i = 0; i < angles.length; i++) {
            float a = angles[i];
            game.pointerMove(1, cx + (float) Math.cos(a) * 76f * k,
                    cy + (float) Math.sin(a) * 76f * k);
            game.tick(1f / 60f);
        }
        game.pointerUp(1, cx, cy);

        assertFalse("auto-attack never started during cooldown", p1.attacking);
        assertTrue("manual stick-whip kinetic slash damaged close foe (hp=" + p2.health + ")",
                p2.health < 100f);
    }

    @Test
    public void runningStrideLiftsFeetAndFlexesKneesForward() {
        Maps.Arena arena = Maps.ALL[8];
        float floorY = arena.platforms.get(0).r.top - Fighter.FEET;
        Fighter f = new Fighter(0, "RUNNER", 700f, floorY, false);
        f.reset(700f, floorY);
        f.spawnT = 0f;
        f.facing = 1;
        f.moveX = 1f;
        f.aimX = 1f;

        float maxLift = 0f;
        boolean forwardKneeSeen = false;
        for (int t = 0; t < 28; t++) {
            f.moveX = 1f;
            f.update(1f / 60f, arena, true, true);
            float liftL = (f.y + Fighter.FEET) - f.body.y[Ragdoll.FOOT_L];
            float liftR = (f.y + Fighter.FEET) - f.body.y[Ragdoll.FOOT_R];
            maxLift = Math.max(maxLift, Math.max(liftL, liftR));
            float midLx = 0.5f * (f.body.x[Ragdoll.HIPS] + f.body.x[Ragdoll.FOOT_L]);
            if (f.body.x[Ragdoll.KNEE_L] > midLx + 1.0f) {
                forwardKneeSeen = true;
            }
        }
        assertTrue("running stride should lift feet clear of the floor, maxLift=" + maxLift,
                maxLift > 2.5f);
        assertTrue("2-bone leg IK should flex knee forward in sprint direction",
                forwardKneeSeen);
    }

    @Test
    public void jumpTuckAndLandingKneeCompression() {
        Maps.Arena arena = Maps.ALL[8];
        float floorY = arena.platforms.get(0).r.top - Fighter.FEET;
        Fighter f = new Fighter(0, "JUMPER", 700f, floorY, false);
        f.reset(700f, floorY);
        f.spawnT = 0f;
        f.facing = 1;
        f.update(1f / 60f, arena, true, true);
        f.jumpQueued = true;
        for (int t = 0; t < 5; t++) {
            f.update(1f / 60f, arena, true, true);
        }
        assertFalse("fighter should be airborne after jump", f.onGround);
        float frontFootY = f.body.y[Ragdoll.FOOT_L];
        float rearFootY = f.body.y[Ragdoll.FOOT_R];
        assertTrue("rising jump should tuck lead foot higher than trailing leg",
                frontFootY < rearFootY - 2f);

        for (int t = 0; t < 90 && !f.onGround; t++) {
            f.update(1f / 60f, arena, true, true);
        }
        assertTrue("fighter should land back on platform", f.onGround);
        assertTrue("touchdown should trigger cushioned landing knee-compression spring",
                f.landSquashT > 0.04f);
    }

    @Test
    public void jumpSupportsShortHopsLandingBufferAndEdgeGrace() {
        Maps.Arena arena = Maps.ALL[0];
        float dt = 1f / 60f;
        float floorY = arena.platforms.get(0).r.top - Fighter.FEET;

        Fighter tap = new Fighter(0, "TAP", 600f, floorY, false);
        tap.reset(600f, floorY);
        tap.spawnT = 0f;
        float tapStart = tap.y;
        tap.setJumpInputHeld(true);
        tap.input(0f, 0f, -1f, true, false, false);
        tap.update(dt, arena, true, true);
        tap.setJumpInputHeld(false);
        float tapHeight = tapStart - tap.y;
        for (int i = 0; i < 70 && !tap.onGround; i++) {
            tap.input(0f, 1f, 0f, false, false, false);
            tap.update(dt, arena, true, true);
            tapHeight = Math.max(tapHeight, tapStart - tap.y);
        }
        assertTrue("quickly releasing up should make a controlled short hop: " + tapHeight,
                tapHeight >= 35f && tapHeight < 90f);

        Fighter held = new Fighter(0, "HELD", 600f, floorY, false);
        held.reset(600f, floorY);
        held.spawnT = 0f;
        float heldStart = held.y;
        for (int i = 0; i < 16; i++) {
            held.setJumpInputHeld(true);
            held.input(0f, 0f, -1f, i == 0, false, false);
            held.update(dt, arena, true, true);
        }
        held.setJumpInputHeld(false);
        float heldHeight = heldStart - held.y;
        for (int i = 0; i < 70 && !held.onGround; i++) {
            held.input(0f, 1f, 0f, false, false, false);
            held.update(dt, arena, true, true);
            heldHeight = Math.max(heldHeight, heldStart - held.y);
        }
        assertTrue("holding up should retain enough height for arena tiers: " + heldHeight,
                heldHeight >= 155f);
        assertTrue("tap and hold should have visibly different jump heights",
                heldHeight - tapHeight >= 75f);

        Fighter buffered = new Fighter(0, "BUFFER", 600f, floorY - 5f, false);
        buffered.reset(600f, floorY - 5f);
        buffered.spawnT = 0f;
        buffered.onGround = false;
        buffered.vy = 200f;
        buffered.setJumpInputHeld(true);
        buffered.input(0f, 0f, -1f, true, false, false);
        buffered.update(dt, arena, true, true);
        buffered.setJumpInputHeld(false);
        boolean bufferedLaunch = false;
        for (int i = 0; i < 5 && !bufferedLaunch; i++) {
            buffered.input(0f, 1f, 0f, false, false, false);
            buffered.update(dt, arena, true, true);
            bufferedLaunch = buffered.jumpedThisFrame;
        }
        assertTrue("a jump pressed just before landing should launch on touchdown", bufferedLaunch);
        assertTrue("the buffered tap should still be cut to a short hop", buffered.vy < -300f);

        Maps.Platform upper = arena.platforms.get(1);
        Fighter coyote = new Fighter(0, "COYOTE", upper.r.centerX(), upper.r.top - Fighter.FEET, false);
        coyote.reset(upper.r.centerX(), upper.r.top - Fighter.FEET);
        coyote.spawnT = 0f;
        coyote.update(dt, arena, true, true); // seed the grounded grace timer
        coyote.x = upper.r.right + Fighter.HALF_W + 4f;
        coyote.onGround = false;
        coyote.update(dt, arena, true, true); // leave the ledge, still inside grace
        coyote.input(0f, 1f, 0f, true, false, false);
        coyote.update(dt, arena, true, true);
        assertTrue("a jump just after stepping off a ledge should use coyote time",
                !coyote.onGround && coyote.vy < -500f);
    }

    @Test
    public void bossesAndCpuOpponentsUseDistinctArchetypes() throws Exception {
        boot();
        game.debugStartMatch(3, 8); // M_BOSS
        game.debugStartFight();
        java.lang.reflect.Method sb = Game.class.getDeclaredMethod("spawnBoss", int.class);
        sb.setAccessible(true);
        int[] expectedBossHairs = {5, 4, 2, 6, 7};
        for (int i = 0; i < expectedBossHairs.length; i++) {
            sb.invoke(game, i);
            Fighter boss = game.debugFighter(1);
            assertEquals("Boss " + i + " should wear signature headgear",
                    expectedBossHairs[i], boss.hair);
        }

        // 1P vs CPU should assign weapon-matched rival headgear instead of bald 0
        game.debugStartMatch(0, 0);
        Fighter cpu = game.debugFighter(1);
        assertTrue("1P CPU rival should wear an iconic headgear style",
                cpu.hair >= 1 && cpu.hair < Fighter.HAIR_COUNT);
    }

    @Test
    public void customizeAndLobbyCycleAllEightCharacterStyles() throws Exception {
        assertEquals(8, Fighter.HAIR_COUNT);
        boot();

        // Lobby quick-style pill cycles 1P through all 8 styles cleanly
        tapAction("A_QUICK");
        int startHair = game.profile.hairStyle;
        tapAction("A_P1_HAIR_NEXT");
        assertEquals((startHair + 1) % 8, game.profile.hairStyle);
        tapAction("A_BACK");

        // Customize screen exposes all 8 styles (including Ronin=4 .. Crown=7)
        tapAction("A_STYLE");
        java.lang.reflect.Field hb = Game.class.getDeclaredField("A_HAIR_BASE");
        hb.setAccessible(true);
        int hairBase = hb.getInt(null);
        for (int h = 4; h < 8; h++) {
            game.draw(canvas);
            float[] c = game.debugBtnCenter(hairBase + h);
            assertNotNull("Customize button missing for hair style " + h, c);
            float k = SCREEN_H / 540f;
            game.pointerDown(1, c[0] * k, c[1] * k);
            game.pointerUp(1, c[0] * k, c[1] * k);
            game.tick(1f / 60f);
            assertEquals(h, game.profile.hairStyle);
        }
    }

    @Test
    public void newSignatureWeaponsWorkEndToEnd() {
        assertEquals(50, Weapons.COUNT);
        assertEquals(Weapons.COUNT, Game.WEAPON_PRICE_ORDER.length);
        for (int i = 1; i < Game.WEAPON_PRICE_ORDER.length; i++) {
            int prev = Weapons.DEFS[Game.WEAPON_PRICE_ORDER[i - 1]].cost;
            int cur = Weapons.DEFS[Game.WEAPON_PRICE_ORDER[i]].cost;
            assertTrue("WEAPON_PRICE_ORDER must ascend in coin cost", cur >= prev);
        }
        assertEquals("Energy Blade must remain the ultimate top-cost weapon",
                Weapons.ENERGY_BLADE, Game.WEAPON_PRICE_ORDER[Game.WEAPON_PRICE_ORDER.length - 1]);

        boot();

        // 1. Chain Hook yanks an unshielded target toward the shooter instead of knocking away.
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p1.spawnT = 0f;
        p2.spawnT = 0f;
        p1.giveWeapon(Weapons.CHAIN_HOOK);
        p2.giveWeapon(Weapons.FIST);
        p1.cooldown = 0f;
        p1.x = 460f;
        p2.x = 640f;
        p2.y = p1.y;
        for (int i = 0; i < 25 && p2.health == p2.maxHealth; i++) {
            p1.input(0f, 1f, 0f, false, true, false);
            p2.input(0f, -1f, 0f, false, false, false);
            game.tick(1f / 60f);
        }
        assertTrue("Chain Hook should damage target", p2.health < p2.maxHealth);
        assertTrue("Chain Hook must yank target leftward toward shooter (vx=" + p2.vx + ")",
                p2.vx < -200f);

        // 2. Ice Staff inflicts chillT and slows horizontal run speed.
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.spawnT = 0f;
        p2.spawnT = 0f;
        p1.giveWeapon(Weapons.ICE_STAFF);
        p2.giveWeapon(Weapons.FIST);
        p1.cooldown = 0f;
        p1.x = 460f;
        p2.x = 620f;
        p2.y = p1.y;
        for (int i = 0; i < 25 && p2.chillT <= 0f; i++) {
            p1.input(0f, 1f, 0f, false, true, false);
            p2.input(0f, -1f, 0f, false, false, false);
            game.tick(1f / 60f);
        }
        assertTrue("Ice Staff hit should apply chillT", p2.chillT > 1.5f);
        Fighter normal = new Fighter(1, "NORM", 500f, p2.y, false);
        Fighter chilled = new Fighter(1, "CHILL", 500f, p2.y, false);
        normal.spawnT = 0f;
        chilled.spawnT = 0f;
        chilled.chillT = 2.0f;
        for (int i = 0; i < 20; i++) {
            normal.input(1f, 1f, 0f, false, false, false);
            chilled.input(1f, 1f, 0f, false, false, false);
            normal.update(1f / 60f, Maps.ALL[3], true, true);
            chilled.update(1f / 60f, Maps.ALL[3], true, true);
        }
        assertTrue("Chilled fighter must move slower than unchilled fighter",
                chilled.x - 500f < (normal.x - 500f) * 0.78f);

        // 3. Reaper Scythe heals wounded attacker on melee hit.
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.spawnT = 0f;
        p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SCYTHE);
        p2.giveWeapon(Weapons.FIST);
        p1.health = 60f;
        p1.x = 500f;
        p2.x = 562f;
        p2.y = p1.y;
        for (int i = 0; i < 40 && p2.health == p2.maxHealth; i++) {
            p1.input(0f, 1f, 0f, false, true, false);
            p2.input(0f, -1f, 0f, false, false, false);
            game.tick(1f / 60f);
        }
        assertTrue("Scythe swing should hit foe", p2.health < p2.maxHealth);
        assertTrue("Scythe hit should heal wounded wielder above 60 HP (hp=" + p1.health + ")",
                p1.health > 60.5f);

        // 4. Blink Dagger release skill phase-steps forward along aim.
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        p1 = game.debugFighter(0);
        p1.spawnT = 0f;
        p1.giveWeapon(Weapons.BLINK_DAGGER);
        p1.abilityT = 0f;
        p1.x = 420f;
        assertTrue("Blink Dagger ability should activate", game.debugUseAbility(0, 1f, 0f));
        assertTrue("Blink Dagger should phase-step forward > 100px", p1.x > 540f);
        assertTrue("Blink Dagger should start empowered follow-up slash", p1.attacking);
    }

    @Test
    public void fourTierTacticalCpuShieldsAndParriesProjectiles() {
        Maps.Arena arena = Maps.ALL[0];
        Fighter p1 = new Fighter(0, "P1", 360f, arena.spawnAy, false);
        Fighter bot = new Fighter(1, "CPU", 700f, arena.spawnAy, true);
        p1.spawnT = 0f;
        bot.spawnT = 0f;
        bot.onGround = true;

        java.util.ArrayList<Projectile> incoming = new java.util.ArrayList<Projectile>();
        incoming.add(new Projectile(Weapons.PISTOL, 0, 540f, arena.spawnAy - 8f, 1200f, 0f));

        // EASY (0) does NOT raise Energy Shield reflexively against fast bullets
        Cpu easyAi = new Cpu();
        bot.giveWeapon(Weapons.FIST);
        easyAi.think(bot, p1, arena, 1f / 60f, 0, incoming);
        assertFalse("EASY CPU should not reflex-shield bullets", easyAi.shield());

        // HARD (2) raises Energy Shield against imminent hostile projectiles
        Cpu hardAi = new Cpu();
        bot.giveWeapon(Weapons.FIST);
        hardAi.think(bot, p1, arena, 1f / 60f, 2, incoming);
        assertTrue("HARD CPU must raise Energy Shield against imminent bullet", hardAi.shield());

        // INSANE (3) wielding Katana executes downward-torso blade parry against close bullet
        Cpu insaneAi = new Cpu();
        bot.giveWeapon(Weapons.KATANA);
        incoming.clear();
        incoming.add(new Projectile(Weapons.PISTOL, 0, 560f, arena.spawnAy - 8f, 1100f, 0f));
        insaneAi.think(bot, p1, arena, 1f / 60f, 3, incoming);
        assertTrue("INSANE CPU with Katana should trigger downward blade parry",
                bot.whipSwinging() && bot.activeBladeParry());
    }

    @Test
    public void battleModifiersCycleInLobbyAndTransformCombat() throws Exception {
        boot();
        tapAction("A_QUICK");
        assertEquals(Game.MOD_STANDARD, game.debugBattleModifier());
        for (int expected = 1; expected <= Game.MODIFIER_COUNT; expected++) {
            tapAction("A_MODIFIER_NEXT");
            assertEquals(expected % Game.MODIFIER_COUNT, game.debugBattleModifier());
        }

        // Giant Gear expands weaponReach by 1.55x
        game.debugStartMatch(1, 0);
        float normalReach = game.debugFighter(0).weaponReach();
        game.debugSetBattleModifier(Game.MOD_GIANT_GEAR);
        assertTrue("Giant Gear must scale weaponReach by 1.55x",
                game.debugFighter(0).weaponReach() > normalReach * 1.45f);

        // Super Jump boosts launch speed well above the -728 px/s base jump
        game.debugSetBattleModifier(Game.MOD_SUPER_JUMP);
        Fighter jumper = game.debugFighter(0);
        jumper.onGround = true;
        jumper.jump();
        assertTrue("Super Jump must boost vertical impulse beyond -880", jumper.vy < -880f);

        // Vampire restores attacker HP on unshielded combat hits
        game.debugStartMatch(1, 3);
        game.debugStartFight();
        game.debugSetBattleModifier(Game.MOD_VAMPIRE);
        Fighter a = game.debugFighter(0);
        Fighter b = game.debugFighter(1);
        a.spawnT = 0f;
        b.spawnT = 0f;
        a.giveWeapon(Weapons.SWORD);
        b.giveWeapon(Weapons.FIST);
        a.health = 50f;
        a.x = 500f;
        b.x = 548f;
        b.y = a.y;
        for (int i = 0; i < 35 && b.health == b.maxHealth; i++) {
            a.input(0f, 1f, 0f, false, true, false);
            b.input(0f, -1f, 0f, false, false, false);
            game.tick(1f / 60f);
        }
        assertTrue("Vampire modifier must heal wounded attacker on hit", a.health > 51f);
        game.debugSetBattleModifier(Game.MOD_STANDARD);
    }

    @Test
    public void jumpThroughOverheadPlatformIsSmoothWithZeroTeleport() {
        Maps.Arena dusk = Maps.ALL[0];
        // Find a thin one-way ledge to jump up through, and stand on the floor
        // directly beneath it. Deriving the spot keeps this a test of the jump
        // mechanics rather than of one particular layout.
        Maps.Platform ledge = null;
        for (Maps.Platform p : dusk.platforms) {
            if (p.r.height() <= 32f && p.r.width() > 80f
                    && p.r.top < dusk.platforms.get(0).r.top - 60f) {
                ledge = p;
                break;
            }
        }
        assertNotNull("Rooftop Dusk must have a thin overhead ledge", ledge);
        float ledgeX = ledge.r.centerX();
        Fighter f = new Fighter(0, "P1", ledgeX, dusk.platforms.get(0).r.top - Fighter.FEET, false);
        f.spawnT = 0f;
        f.update(1f / 60f, dusk, true, true);
        assertTrue("fighter starts grounded on floor below ledge", f.onGround);

        f.jump();
        assertTrue("jump velocity is calm and controlled", f.vy > -735f && f.vy < -640f);

        float prevY = f.y;
        boolean landedOnOverhead = false;
        for (int frame = 0; frame < 90; frame++) {
            f.input(0f, 1f, 0f, false, false, false);
            f.update(1f / 60f, dusk, true, true);
            float stepDy = Math.abs(f.y - prevY);
            assertTrue("frame " + frame + " vertical step too large (teleport): " + stepDy,
                    stepDy <= 14.5f);
            assertEquals("jumping straight through a one-way ledge must never trigger mantle",
                    0f, f.mantleT, 0.001f);
            // Verify Ragdoll joints never get yanked onto the 660 ledge while rising through it
            if (f.body != null) {
                float headOffset = f.y - f.body.y[Ragdoll.HEAD];
                float footOffset = f.body.y[Ragdoll.FOOT_L] - f.y;
                assertTrue("head joint yanked out of pose at frame " + frame + ": " + headOffset,
                        headOffset > 8f && headOffset < 52f);
                assertTrue("foot joint yanked out of pose at frame " + frame + ": " + footOffset,
                        footOffset > -8f && footOffset < 48f);
            }
            prevY = f.y;
            if (f.onGround && Math.abs(f.y - (ledge.r.top - Fighter.FEET)) < 2f) {
                landedOnOverhead = true;
                break;
            }
        }
        assertTrue("fighter must smoothly land atop the overhead platform", landedOnOverhead);
    }

    @Test
    public void impossibleDifficultyCyclesAndDominatesAggressiveOpponent() {
        boot();
        tapAction("A_QUICK");
        assertEquals(8, game.debugScreen());
        int startDiff = game.profile.difficulty;
        for (int step = 1; step <= 5; step++) {
            assertTrue("lobby CPU difficulty pill must be tappable", tapAction("A_DIFF"));
            assertEquals((startDiff + step) % 5, game.profile.difficulty);
        }

        // Verify IMPOSSIBLE (difficulty 4) beats an aggressive armed challenger across seeds
        for (long seed = 1L; seed <= 3L; seed++) {
            game.profile.difficulty = 4;
            game.debugSeed(seed * 997L);
            game.debugStartMatch(0, 3);
            game.debugSuppressPickups();
            game.debugStartFight();
            Fighter p1 = game.debugFighter(0);
            Fighter cpuF = game.debugFighter(1);
            p1.giveWeapon(Weapons.SWORD);
            cpuF.giveWeapon(Weapons.KATANA);
            p1.spawnT = cpuF.spawnT = 0f;

            for (int f = 0; f < 60 * 25 && !p1.dead && !cpuF.dead; f++) {
                float dir = cpuF.x >= p1.x ? 1f : -1f;
                game.pointerDown(1, 120f, 448f);
                game.pointerMove(1, 120f + dir * 70f, 448f);
                if ((f % 14) == 10) {
                    game.pointerUp(1, 120f + dir * 70f, 448f);
                }
                game.tick(1f / 60f);
            }
            game.pointerUp(1, 120f, 448f);
            assertTrue("IMPOSSIBLE CPU must defeat challenger on seed " + seed,
                    p1.dead && !cpuF.dead);
        }
        game.profile.difficulty = 1;
    }

    @Test
    public void interactiveStagePadsBarrelsAndOrbsWorkCleanly() {
        assertEquals("expanded roster should have 36 arenas (9x4 / 6x6 grid)", 36, Maps.ALL.length);
        assertEquals("Sky Citadel", Maps.ALL[10].name);
        assertEquals("Cyber Foundry", Maps.ALL[11].name);
        assertEquals("Factory Belt", Maps.ALL[12].name);
        assertEquals("Pendulum Rift", Maps.ALL[13].name);
        assertEquals("Neon Pinball", Maps.ALL[14].name);
        assertEquals("Sumo Shrine", Maps.ALL[15].name);
        assertEquals("Warp Citadel", Maps.ALL[16].name);
        assertEquals("Cyclone Spire", Maps.ALL[17].name);
        assertEquals("Quantum Lab", Maps.ALL[18].name);
        assertEquals("Sky Gale", Maps.ALL[19].name);
        assertEquals("Gravity Core", Maps.ALL[20].name);
        assertEquals("Bumper Dome", Maps.ALL[21].name);
        assertEquals("Solar Forge", Maps.ALL[22].name);
        assertEquals("Astral Nexus", Maps.ALL[23].name);
        assertEquals("Hyperion Spire", Maps.ALL[24].name);
        assertEquals("Alchemist Vault", Maps.ALL[25].name);
        assertEquals("Thunder Sanctum", Maps.ALL[26].name);
        assertEquals("Omega Reactor", Maps.ALL[27].name);

        // 1. Kinetic Jump Pad launches jumping fighter cleanly above -850 vy
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 1); // Neon Alley: jump pad at (640, 780)
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p1.reset(640f, 780f - Fighter.FEET);
        p1.spawnT = p2.spawnT = 0f;
        p1.onGround = true;
        game.pointerDown(1, 140f, 600f);
        game.pointerMove(1, 140f, 460f); // push stick UP on the jump pad
        game.tick(1f / 60f);
        game.pointerUp(1, 140f, 460f);
        assertTrue("Jump Pad must boost upward launch beyond -850 vy (got " + p1.vy + ")",
                p1.vy < -850f);

        // 2. Destructible Explosive Barrel detonates when struck and damages nearby foe
        game.debugStartMatch(1, 1); // Neon Alley barrel at (1050, 640)
        game.debugStartFight();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        assertTrue("Neon Alley spawns interactive barrel", game.debugActiveBarrels() >= 1);
        p1.reset(920f, 640f - Fighter.FEET);
        p2.reset(1110f, 640f - Fighter.FEET);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.PISTOL);
        p2.giveWeapon(Weapons.FIST);
        int beforeBarrels = game.debugActiveBarrels();
        game.pointerDown(1, 140f, 600f);
        game.pointerMove(1, 280f, 600f); // aim & fire RIGHT straight into volatile barrel
        for (int i = 0; i < 55 && game.debugActiveBarrels() == beforeBarrels; i++) {
            game.tick(1f / 60f);
        }
        game.pointerUp(1, 280f, 600f);
        assertTrue("striking volatile barrel must detonate it",
                game.debugActiveBarrels() < beforeBarrels);
        assertTrue("barrel blast must damage nearby opponent", p2.health < p2.maxHealth);

        // 3. Vitality & Overcharge Power Orbs heal and recharge skills
        p1.health = 50f;
        game.debugSpawnPowerOrb(0, p1.x, p1.y - 4f);
        game.tick(1f / 60f);
        assertTrue("Vitality Orb must restore HP", p1.health >= 75f);

        p1.abilityT = 4.0f;
        p1.shield = 10f;
        p1.shieldBroken = true;
        game.debugSpawnPowerOrb(1, p1.x, p1.y - 4f);
        game.tick(1f / 60f);
        assertEquals("Overcharge Orb must reset skill cooldown", 0f, p1.abilityT, 0.01f);
        assertFalse("Overcharge Orb must clear shield break", p1.shieldBroken);
    }

    @Test
    public void customMapEditorSerializesPersistsAndPlaysInteractiveStage() {
        boot();
        // Navigate Title -> Quick Lobby -> All Maps -> Map Editor
        assertTrue(tapAction("A_QUICK"));
        assertTrue(tapAction("A_LOADOUT_NEXT"));
        assertTrue(tapAction("A_MAP_EDITOR_TOGGLE"));
        assertTrue(game.debugIsMapEditorOpen());

        // Clear starter blueprint to base floor, then cycle theme from NEON(1) -> INFERNO(2)
        assertTrue(tapAction("A_ED_CLEAR"));
        assertEquals(1, game.debugCustomArena().platforms.size());
        assertTrue(tapAction("A_ED_THEME"));
        assertEquals(2, game.debugCustomArena().themeIdx);

        // Place LEDGE, BLOCK, JUMP PAD, FUSION BARREL, and LAVA on canvas
        // SCREEN_W = 1600, SCREEN_H = 720 -> scale = 4/3, viewW = 1200, viewH = 540
        float s = 720f / 540f;
        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 0)); // LEDGE
        game.draw(canvas);
        game.pointerDown(1, 500f * s, 260f * s);
        game.pointerUp(1, 500f * s, 260f * s);

        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 1)); // BLOCK
        game.draw(canvas);
        game.pointerDown(1, 760f * s, 320f * s);
        game.pointerUp(1, 760f * s, 320f * s);

        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 2)); // PAD
        game.draw(canvas);
        game.pointerDown(1, 360f * s, 392f * s);
        game.pointerUp(1, 360f * s, 392f * s);

        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 3)); // BARREL
        game.draw(canvas);
        game.pointerDown(1, 600f * s, 392f * s);
        game.pointerUp(1, 600f * s, 392f * s);

        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 4)); // LAVA
        game.draw(canvas);
        game.pointerDown(1, 900f * s, 440f * s);
        game.pointerUp(1, 900f * s, 440f * s);

        Maps.Arena custom = game.debugCustomArena();
        assertEquals("base floor + ledge + block", 3, custom.platforms.size());
        assertEquals(1, custom.pads.size());
        assertEquals(1, custom.barrelSpawns.size());
        assertEquals(1, custom.hazards.size());
        assertEquals("editor mutations count as one saved custom map, not one save per brush tap",
                1, game.profile.customMapsSaved);
        assertTrue("saving custom map unlocks Architect achievement",
                game.profile.isAchievementUnlocked(7));

        // Verify ERASE never deletes base floor (index 0), only placed items
        assertTrue(tapAction(Game.A_ED_TOOL_BASE + 6)); // ERASE
        game.draw(canvas);
        game.pointerDown(1, 900f * s, 440f * s); // erase the lava pool
        game.pointerUp(1, 900f * s, 440f * s);
        assertEquals(0, custom.hazards.size());
        assertEquals("base floor remains intact", 3, custom.platforms.size());

        // Launch match directly from PLAY! button inside Map Editor
        assertTrue(tapAction("A_PLAY_CUSTOM"));
        assertFalse(game.debugIsMapEditorOpen());
        assertTrue(custom == game.debugActiveArena());
        assertEquals("custom barrel spawned into live match", 1, game.debugActiveBarrels());

        // Reload a fresh Game instance from SharedPreferences and verify round-trip persistence
        Game reloaded = new Game(RuntimeEnvironment.getApplication(), new FakeHost());
        reloaded.resize(SCREEN_W, SCREEN_H);
        Maps.Arena restored = reloaded.debugCustomArena();
        assertEquals(2, restored.themeIdx);
        assertEquals(3, restored.platforms.size());
        assertEquals(1, restored.pads.size());
        assertEquals(1, restored.barrelSpawns.size());
        assertEquals(0, restored.hazards.size());
    }

    @Test
    public void playerProgressionRanksAchievementsAndDailyChestWorkEndToEnd() {
        boot();
        assertEquals(1, game.profile.level());
        assertEquals("ROOKIE", Profile.rankTitle(game.profile.level()));

        // Win a 2-round match and verify XP is awarded without altering exact coin delta
        int startCoins = game.profile.coins;
        game.debugStartMatch(0, 0);
        for (int r = 0; r < 2; r++) {
            game.debugStartFight();
            game.debugFighter(1).kill(0);
            game.tick(1f / 60f);
            for (int t = 0; t < 320 && game.debugPhase() != 1 && game.debugScreen() != 6; t++) {
                game.tick(1f / 60f);
            }
        }
        assertEquals(6, game.debugScreen()); // S_RESULT
        assertEquals("win payout stays exact +70 coins", startCoins + 70, game.profile.coins);
        assertTrue("match awards progression XP", game.profile.xp >= 48);
        assertTrue("First Blood achievement unlocks after 1st win",
                game.profile.isAchievementUnlocked(0));
        assertFalse("achievement coins wait for explicit claim",
                game.profile.isAchievementClaimed(0));

        // Return to Title, open Trophies modal, and claim Daily Chest + First Blood achievement
        assertTrue(tapAction("A_MENU"));
        assertTrue(tapAction("A_TROPHIES_TOGGLE"));
        assertTrue(game.debugIsTrophiesOpen());

        int beforeClaim = game.profile.coins;
        assertTrue(tapAction("A_CLAIM_DAILY"));
        assertEquals("Day 1 daily chest pays +105 coins", beforeClaim + 105, game.profile.coins);
        // Same-day duplicate claim must be a no-op
        assertEquals(0, game.profile.claimDaily(System.currentTimeMillis() / 86_400_000L));

        int beforeAch = game.profile.coins;
        assertTrue(tapAction(Game.A_CLAIM_ACH_BASE + 0));
        assertEquals("First Blood claim pays +80 coins", beforeAch + 80, game.profile.coins);
        assertTrue(game.profile.isAchievementClaimed(0));

        // Consecutive-day streak escalates Daily Chest reward up to Day 7 (+255)
        long baseDay = 30_000L;
        game.profile.lastDailyDay = baseDay;
        game.profile.dailyStreak = 1;
        assertEquals(130, game.profile.claimDaily(baseDay + 1L));
        assertEquals(2, game.profile.dailyStreak);
        assertEquals(155, game.profile.claimDaily(baseDay + 2L));
        assertEquals(3, game.profile.dailyStreak);
    }

    @Test
    public void trophiesModalAndMapEditorPassResponsiveHitboxAudit() {
        int[][] sizes = {{720, 720}, {1280, 720}, {1920, 1080}};
        for (int[] sz : sizes) {
            float k = sz[1] / 540f;
            Game g = new Game(RuntimeEnvironment.getApplication(), new FakeHost());
            g.resize(sz[0], sz[1]);
            g.profile.wins = 10;
            g.profile.evaluateAchievements();
            Canvas c = new Canvas(Bitmap.createBitmap(sz[0], sz[1], Bitmap.Config.ARGB_8888));

            // 1. Audit Trophies & Daily Modal hitboxes
            g.draw(c);
            float[] tBtn = g.debugBtnCenter(Game.A_TROPHIES_TOGGLE);
            assertNotNull(tBtn);
            g.pointerDown(1, tBtn[0] * k, tBtn[1] * k);
            g.pointerUp(1, tBtn[0] * k, tBtn[1] * k);
            g.draw(c);
            assertTrue(g.debugIsTrophiesOpen());
            assertButtonsInBoundsAndDisjoint(g, sz[0], sz[1], "trophies@" + sz[0] + "x" + sz[1]);
            assertTrue(g.backPressed());
            assertFalse(g.debugIsTrophiesOpen());

            // 2. Audit Map Editor hitboxes
            g.draw(c);
            float[] qBtn = g.debugBtnCenter(1); // A_QUICK
            g.pointerDown(1, qBtn[0] * k, qBtn[1] * k);
            g.pointerUp(1, qBtn[0] * k, qBtn[1] * k);
            g.draw(c);
            float[] mBtn = g.debugBtnCenter(19); // A_LOADOUT_NEXT -> S_MAPS
            g.pointerDown(1, mBtn[0] * k, mBtn[1] * k);
            g.pointerUp(1, mBtn[0] * k, mBtn[1] * k);
            g.draw(c);
            float[] edBtn = g.debugBtnCenter(Game.A_MAP_EDITOR_TOGGLE);
            assertNotNull(edBtn);
            g.pointerDown(1, edBtn[0] * k, edBtn[1] * k);
            g.pointerUp(1, edBtn[0] * k, edBtn[1] * k);
            g.draw(c);
            assertTrue(g.debugIsMapEditorOpen());
            assertButtonsInBoundsAndDisjoint(g, sz[0], sz[1], "editor@" + sz[0] + "x" + sz[1]);
        }
    }

    private static void assertButtonsInBoundsAndDisjoint(Game g, int w, int h, String tag) {
        int n = g.debugUiBtnCount();
        assertTrue(tag + " must expose interactive buttons", n >= 3);
        for (int i = 0; i < n; i++) {
            android.graphics.RectF a = g.debugUiBtnPixelRect(i);
            assertTrue(tag + " btn " + i + " out of bounds: " + a,
                    a.left >= -1f && a.top >= -1f && a.right <= w + 1f && a.bottom <= h + 1f);
            for (int j = i + 1; j < n; j++) {
                android.graphics.RectF b = g.debugUiBtnPixelRect(j);
                float ox = Math.min(a.right, b.right) - Math.max(a.left, b.left);
                float oy = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
                assertFalse(tag + " overlap between btn " + i + " and " + j,
                        ox > 1.5f && oy > 1.5f);
            }
        }
    }

    @Test
    public void partyFfaAnd2v2TeamModesSupportFourCornerJoysticksAndTeamRules() {
        boot();
        game.draw(canvas);
        // Open Party Arena from Title chip
        assertTrue(tapAction("A_PARTY"));
        game.draw(canvas);
        assertButtonsInBoundsAndDisjoint(game, SCREEN_W, SCREEN_H, "party-lobby");

        // Configure 4P FFA with 4 local human players (4 corner joysticks)
        game.debugConfigureParty(0, 4);
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        assertEquals(4, game.debugActiveFighterCount());
        Fighter[] fs = game.debugFighters();
        for (int i = 0; i < 4; i++) {
            assertFalse("4-human party sets fighter " + i + " to human control", fs[i].cpu);
            assertEquals("FFA assigns distinct team per fighter", i, fs[i].team);
            fs[i].spawnT = 0f;
            fs[i].giveWeapon(Weapons.FIST);
        }

        // Drive all 4 corner joysticks simultaneously via multi-touch pointers 1..4
        float k = SCREEN_H / 540f;
        float viewW = SCREEN_W / k;
        game.pointerDown(1, 118f * k, 434f * k);
        game.pointerMove(1, 165f * k, 434f * k); // P1 right
        game.pointerDown(2, (viewW - 118f) * k, 434f * k);
        game.pointerMove(2, (viewW - 165f) * k, 434f * k); // P2 left
        game.pointerDown(3, 118f * k, 152f * k);
        game.pointerMove(3, 165f * k, 152f * k); // P3 right
        game.pointerDown(4, (viewW - 118f) * k, 152f * k);
        game.pointerMove(4, (viewW - 165f) * k, 152f * k); // P4 left
        step(8);
        game.draw(canvas);
        assertTrue("P1 stick moves fighter 0 right", fs[0].vx > 40f);
        assertTrue("P2 stick moves fighter 1 left", fs[1].vx < -40f);
        assertTrue("P3 top-left stick moves fighter 2 right", fs[2].vx > 40f);
        assertTrue("P4 top-right stick moves fighter 3 left", fs[3].vx < -40f);
        for (int p = 1; p <= 4; p++) {
            game.pointerUp(p, 0f, 0f);
        }

        // Eliminating 2 rivals leaves 2 alive -> round continues; eliminating 3rd awards P1 a crown!
        fs[1].kill(0);
        fs[2].kill(0);
        step(2);
        assertEquals("FFA continues while 2 fighters remain alive", 1, game.debugPhase());
        fs[3].kill(0);
        step(2);
        assertEquals("last survivor earns FFA crown", 1, game.debugPartyCrown(0));

        // Verify 2V2 TEAM mode: P1 & P3 share team 0 (no friendly fire) vs P2 & P4 on team 1
        game.debugConfigureParty(1, 4);
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        fs = game.debugFighters();
        assertEquals(0, fs[0].team);
        assertEquals(0, fs[2].team);
        assertEquals(1, fs[1].team);
        assertEquals(1, fs[3].team);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        fs[0].reset(600f, floorY);
        fs[2].reset(632f, floorY); // ally standing right in front of P1's blade!
        fs[1].reset(648f, floorY); // enemy right beside ally!
        fs[3].reset(1200f, floorY);
        for (int i = 0; i < 4; i++) {
            fs[i].spawnT = 0f;
            fs[i].giveWeapon(Weapons.FIST);
        }
        fs[0].giveWeapon(Weapons.SWORD);
        fs[0].cooldown = 0f;
        fs[0].facing = 1;
        fs[0].startAttack();
        step(12);
        assertEquals("2v2 ally takes zero friendly-fire sword damage", 100f, fs[2].health, 0.001f);
        assertTrue("2v2 enemy takes sword damage", fs[1].health < 100f);

        // Knocking out only 1 enemy does not end 2v2 round until teammate is also down
        fs[1].kill(0);
        step(2);
        assertEquals("2v2 round continues while enemy teammate lives", 1, game.debugPhase());
        fs[3].kill(0);
        step(2);
        assertTrue("2v2 round ends once whole opposing team is KO'd", game.debugPhase() != 1);
    }

    @Test
    public void phase10SixNewSupremeDuelistWeaponsDeliverDistinctMechanicsAndSkills() {
        boot();
        assertEquals(50, Weapons.COUNT);
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. HOVER_BOOTS: fist-style martial thrusters + jet uppercut shockwave skill
        p1.reset(640f, floorY);
        p2.reset(720f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.HOVER_BOOTS);
        p2.giveWeapon(Weapons.FIST);
        p1.abilityT = 0f;
        assertTrue(p1.isFistStyle());
        assertTrue(game.debugUseAbility(0, 0.85f, -0.52f));
        assertTrue("Hover Boots jet uppercut launches P1 upward and damages nearby foe",
                p1.vy < -150f && p2.health < 100f);

        // 2. SHURIKEN: spinning 4-blade star + twin cyclone star skill
        p1.reset(560f, floorY);
        p2.reset(740f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.SHURIKEN);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, -0.04f));
        step(24);
        assertTrue("Giant Shuriken cyclone stars strike ranged target", p2.health < 100f);

        // 3. CROSSBOW: 2H grip + backward recoil twin-piercer skill
        p1.reset(700f, floorY);
        p2.reset(940f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.CROSSBOW);
        p1.abilityT = 0f;
        step(2);
        assertTrue("Crossbow uses two-handed forward support grip", p1.offHandX() > p1.handX() + 2f);
        float preX = p1.x;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(18);
        assertTrue("Crossbow skill recoils shooter backward and pierces foe",
                p1.x < preX - 15f && p2.health < 100f);

        // 4. BATTLE_GUITAR: 2H grip + amplified power-chord shockwave
        p1.reset(660f, floorY);
        p2.reset(760f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.BATTLE_GUITAR);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(2);
        assertTrue("Battle Guitar power-chord shockwave blasts nearby foe", p2.health < 100f);

        // 5. TRIDENT: 2H grip + tidal lunge + 3-prong frost wave chill
        p1.reset(620f, floorY);
        p2.reset(800f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p2.chillT = 0f;
        p1.giveWeapon(Weapons.TRIDENT);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(16);
        assertTrue("Trident hydro wave damages and chills enemy", p2.health < 100f && p2.chillT > 0f);

        // 6. PORTAL_GUN: dimensional rift blink + warp orb displacing hit enemy upward
        p1.reset(520f, floorY);
        p2.reset(860f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.PORTAL_GUN);
        p1.abilityT = 0f;
        float startX = p1.x;
        float foeStartY = p2.y;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Portal Gun skill warps P1 forward across space", p1.x > startX + 120f);
        step(16);
        assertTrue("Portal rift damages, warps and distorts the struck body",
                p2.health < 100f && p2.y < foeStartY - 10f && p2.voidFxT > 0f);
    }

    @Test
    public void radioactiveAndRandomGravityModifiersTransformCombatPhysics() {
        boot();
        // 1. RADIOACTIVE modifier: fallout drains down to 1 HP floor + +20% damage intake
        game.debugSetBattleModifier(6); // MOD_RADIOACTIVE
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        assertEquals(1.20f, p1.damageScale, 0.01f);
        p1.health = 3.0f;
        step(120); // 2.0s -> 5 HP fallout, clamped cleanly at 1.0 HP!
        assertEquals("Radioactive fallout clamps at 1 HP without sudden-death self-KO",
                1.0f, p1.health, 0.05f);
        assertFalse(p1.dead);

        // 2. RANDOM GRAV modifier: cycles gravityScale across fighters every 4.5s.
        // Seed the roll: otherwise six consecutive "normal gravity" results
        // (~0.14%) make this assertion flaky without indicating a real bug.
        game.debugSetBattleModifier(7); // MOD_RANDOM_GRAV
        game.debugSeed(1L);
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        boolean sawShiftedGrav = false;
        for (int cycle = 0; cycle < 6; cycle++) {
            step(275); // ~4.58s per cycle
            if (Math.abs(game.debugFighter(0).gravityScale - 1.0f) > 0.1f) {
                sawShiftedGrav = true;
                assertEquals(game.debugFighter(0).gravityScale,
                        game.debugFighter(1).gravityScale, 0.001f);
                break;
            }
        }
        assertTrue("Random Gravity modifier shifts world gravity across cycles", sawShiftedGrav);
    }

    @Test
    public void kooutSumoModeInfiniteHpEscalatingKnockbackAndRingOutWin() {
        boot();
        // Title screen exposes KOOUT chip -> opens M_KOOUT lobby on Sumo Shrine -> toggles 1P/2P
        assertTrue(tapAction("A_KOOUT"));
        assertEquals(8, game.debugScreen());
        assertEquals(1, game.debugKooutHumans());
        assertTrue(tapAction("A_KOOUT_HUMANS"));
        assertEquals(2, game.debugKooutHumans());
        assertTrue(tapAction("A_START_MATCH"));
        game.debugStartFight();
        game.debugSuppressPickups();

        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        assertTrue(p1.kooutMode && p2.kooutMode);
        assertFalse("2P Local KOOUT disables CPU on P2", p2.cpu);

        // 1. Infinite HP: 350+ cumulative damage never lowers health or kills from strikes
        float floorY = Maps.ALL[15].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(950f, floorY);
        p2.reset(1050f, floorY);
        p1.kooutMode = p2.kooutMode = true;
        p1.spawnT = p2.spawnT = 0f;

        p2.vx = 0f;
        p2.iframes = 0f;
        p2.damage(20f, 200f, -40f, true);
        float lowPctVx = p2.vx;
        assertEquals(100f, p2.health, 0.001f);
        assertFalse(p2.dead);

        for (int k = 0; k < 10; k++) {
            p2.iframes = 0f;
            p2.vx = 0f;
            p2.vy = 0f;
            p2.x = 1050f;
            p2.y = floorY;
            p2.damage(35f, 120f, -20f, true);
        }
        assertEquals("KOOUT fighter keeps full 100 HP even after >350 damage", 100f, p2.health, 0.001f);
        assertFalse("KOOUT fighter never dies from hit damage alone", p2.dead);
        assertTrue("KOOUT meter escalates past 200%", p2.kooutDamage > 200f);

        p2.iframes = 0f;
        p2.vx = 0f;
        p2.damage(20f, 200f, -40f, true);
        float highPctVx = p2.vx;
        assertTrue("Escalated KOOUT % multiplies knockback > 2.4x (" + lowPctVx + " -> " + highPctVx + ")",
                highPctVx > lowPctVx * 2.4f);

        // 2. Side Blast-Zone Ring-Out: a smash hit near the edge blasts even a knocked-down ragdoll out!
        p2.reset(Maps.ALL[15].bounds.right - 45f, floorY);
        p2.kooutMode = true;
        p2.kooutDamage = 230f;
        p2.spawnT = 0f;
        p2.iframes = 0f;
        p2.damage(32f, 620f, -260f, true);
        step(25);
        assertTrue("Crossing KOOUT side blast-zone triggers Ring-Out K.O.", p2.dead);
        assertEquals(1, game.debugRoundWinsA());

        // 3. Timeout in KOOUT awards round to fighter with LOWER knockback %
        game.debugStartMatch(Game.M_KOOUT, 0);
        game.debugStartFight();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.kooutDamage = 35f;
        p2.kooutDamage = 145f;
        game.debugSetRoundClock(0.01f);
        step(3);
        assertEquals("Lower knockback % wins KOOUT timeout", 1, game.debugRoundWinsA());
    }

    @Test
    public void kineticConveyorBeltsAndMovingHoverPlatformsCarryFightersAndBarrels() {
        boot();
        // 1. Factory Belt (stage 12): outer floor conveyor slides grounded fighter & jumping breaks contact
        game.debugConfigureKoout(2);
        game.debugStartMatch(Game.M_KOOUT, 12); // 2P local so CPU doesn't steer P2
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p1.reset(360f, 860f - Fighter.FEET); // on left conveyor (210..530, speed -185)
        p2.reset(1200f, 860f - Fighter.FEET); // off conveyor on stationary center floor
        p1.spawnT = p2.spawnT = 0f;
        p1.onGround = p2.onGround = true;
        float startX1 = p1.x;
        float startX2 = p2.x;
        step(20);
        assertTrue("Conveyor belt pushes grounded fighter leftward (dx=" + (p1.x - startX1) + ")",
                p1.x < startX1 - 35f);
        assertEquals("Center non-belt floor does not drift fighter", startX2, p2.x, 1.5f);

        // 2. Pendulum Rift (stage 13): oscillating hover platform moves and carries grounded rider
        game.debugStartMatch(Game.M_KOOUT, 13);
        game.debugStartFight();
        game.debugSuppressPickups();
        Maps.Platform hover = Maps.ALL[13].platforms.get(1); // addMoving(360, 725, 320, 20, 3, 42f, 14f, ...)
        assertEquals("resetMatch restores moving platform baseX", hover.baseX, hover.r.left, 0.01f);
        p1 = game.debugFighter(0);
        p1.reset(hover.r.centerX(), hover.r.top - Fighter.FEET);
        p1.spawnT = 0f;
        p1.onGround = true;
        float initPlatX = hover.r.left;
        float initRiderX = p1.x;
        step(45);
        float platShift = hover.r.left - initPlatX;
        float riderShift = p1.x - initRiderX;
        assertTrue("Moving hover platform shifts horizontally", Math.abs(platShift) > 15f);
        assertEquals("Grounded rider tracks moving platform delta cleanly", platShift, riderShift, 3.0f);
        assertTrue("Rider stays grounded on oscillating platform", p1.onGround);
    }

    @Test
    public void phase11SixNewSupremeDuelistWeaponsDeliverDistinctMechanicsAndSkills() {
        boot();
        game.debugConfigureParty(0, 4); // 4P local FFA so we can test multi-target laser pierce too!
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter[] fs = game.debugFighters();
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. LASER_GUN: hyper-velocity beam pierces 2 distinct targets + 3-beam recoil skill
        fs[0].reset(500f, floorY);
        fs[1].reset(680f, floorY);
        fs[2].reset(790f, floorY);
        fs[3].reset(1500f, floorY);
        for (int i = 0; i < 4; i++) {
            fs[i].spawnT = 0f;
            fs[i].giveWeapon(Weapons.FIST);
        }
        fs[0].giveWeapon(Weapons.LASER_GUN);
        Projectile beam = new Projectile(Weapons.LASER_GUN, 0, 530f, floorY - 6f, 1950f, 0f);
        game.debugAddShot(beam);
        step(18);
        assertTrue("Laser beam pierces both rivals and leaves plasma cuts",
                fs[1].health < 100f && fs[2].health < 100f
                        && fs[1].plasmaFxT > 0f && fs[2].plasmaFxT > 0f);

        // 2. FLAIL: 360-degree whirlwind chain-maul rush damages foes on both sides
        fs[0].reset(700f, floorY);
        fs[1].reset(610f, floorY);
        fs[2].reset(790f, floorY);
        fs[1].health = fs[2].health = 100f;
        fs[0].spawnT = fs[1].spawnT = fs[2].spawnT = 0f;
        fs[0].giveWeapon(Weapons.FLAIL);
        fs[0].abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(3);
        assertTrue("Flail 360 whirlwind skill hits enemies behind and ahead",
                fs[1].health < 100f && fs[2].health < 100f);

        // 3. CARDS: Royal Flush 5-card razor spread fan
        fs[0].reset(560f, floorY);
        fs[1].reset(760f, floorY);
        fs[1].health = 100f;
        fs[0].spawnT = fs[1].spawnT = 0f;
        fs[0].giveWeapon(Weapons.CARDS);
        fs[0].abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(16);
        assertTrue("Razor Cards 5-card fan pelts target", fs[1].health < 100f);

        // 4. PICKAXE: extra shield-chip armor crack + seismic quake slam
        float sScale = SCREEN_H / 540f;
        float sAx = 80f * sScale;
        float sAy = (540f - 80f) * sScale;
        fs[0].reset(640f, floorY);
        fs[1].reset(686f, floorY);
        fs[0].spawnT = fs[1].spawnT = 0f;
        fs[0].shield = 100f;
        fs[0].giveWeapon(Weapons.FIST);
        fs[1].giveWeapon(Weapons.PICKAXE);
        fs[1].cooldown = 0f;
        fs[1].facing = -1;
        game.pointerDown(1, sAx, sAy);
        game.pointerMove(1, sAx, sAy + 75f); // P1 holds energy shield raised
        step(2);
        assertTrue("P1 shield raised", fs[0].shieldOn);
        fs[1].startAttack();
        step(18);
        game.pointerUp(1, sAx, sAy);
        assertTrue("War Pickaxe cracks > 28 shield points in a single blow (left=" + fs[0].shield + ")",
                fs[0].shield < 72f);

        // 5. UMBRELLA: canopy air-glide caps terminal fall speed <= 216 px/s + gust vault launches upward
        fs[0].reset(700f, floorY - 260f);
        fs[0].spawnT = 0f;
        fs[0].onGround = false;
        fs[0].giveWeapon(Weapons.UMBRELLA);
        fs[0].abilityT = 0f;
        assertTrue("Battle Parasolgust vault launches fighter skyward",
                game.debugUseAbility(0, 1f, -0.2f) && fs[0].vy < -500f);
        step(48);
        assertTrue("Battle Parasol canopy caps airborne descent <= 216 vy (got " + fs[0].vy + ")",
                fs[0].vy <= 216f);

        // 6. SCEPTER: dark-matter orb pulls rival inward toward vortex
        fs[0].reset(520f, floorY);
        fs[1].reset(820f, floorY);
        fs[1].health = 100f;
        fs[0].spawnT = fs[1].spawnT = 0f;
        fs[0].giveWeapon(Weapons.SCEPTER);
        Projectile orb = new Projectile(Weapons.SCEPTER, 0, 740f, floorY - 8f, 760f, 0f);
        float preFoeX = fs[1].x;
        game.debugAddShot(orb);
        step(5);
        assertTrue("Void Scepter orb tugs enemy inward before/on impact",
                fs[1].x < preFoeX || fs[1].health < 100f);
        assertTrue("Void residue distorts the struck body", fs[1].voidFxT > 0f);
    }

    @Test
    public void mirrorAndBlindHpModifiersWorkEndToEnd() {
        boot();
        assertEquals(10, Game.MODIFIER_COUNT);

        // 1. MOD_MIRROR (8): both fighters start with identical weapon and mirror-swap together at 10s
        game.debugSetBattleModifier(Game.MOD_MIRROR);
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        int startWep = p1.weapon;
        assertEquals("Mirror Match starts both fighters with identical weapon", startWep, p2.weapon);
        step(605); // > 10.0s
        assertEquals("Mirror Match swaps both fighters to the same new weapon", p1.weapon, p2.weapon);
        assertTrue("Mirror Match advances away from initial weapon", p1.weapon != startWep);

        // 2. MOD_NO_HP_BAR (9): conceals overhead & HUD health bars while drawing cleanly
        game.debugSetBattleModifier(Game.MOD_NO_HP_BAR);
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        assertTrue(game.debugFighter(0).hideHealthBar && game.debugFighter(1).hideHealthBar);
        game.debugFighter(0).health = 45f;
        game.draw(canvas);
        game.debugSetBattleModifier(0);
    }

    @Test
    public void crownRushModePickupsDropsRespawnsAndWinsRound() {
        boot();
        // Tap CROWN chip from Title -> opens Crown Rush lobby on Warp Citadel (stage 16)
        game.draw(canvas);
        float k = SCREEN_H / 540f;
        float[] crownBtn = game.debugBtnCenter(Game.A_CROWN);
        assertNotNull("Title must expose CROWN mode chip", crownBtn);
        game.pointerDown(1, crownBtn[0] * k, crownBtn[1] * k);
        game.pointerUp(1, crownBtn[0] * k, crownBtn[1] * k);
        game.tick(1f / 60f);
        assertEquals(8, game.debugScreen());
        assertEquals("Crown Rush lobby defaults to Warp Citadel", 16, game.debugArenaIndex());

        // Toggle 1P vs CPU <-> 2P LOCAL pill inside Crown Rush lobby
        game.draw(canvas);
        float[] humBtn = game.debugBtnCenter(Game.A_CROWN_HUMANS);
        assertNotNull("Crown Rush lobby must expose 1P/2P toggle", humBtn);
        game.pointerDown(1, humBtn[0] * k, humBtn[1] * k);
        game.pointerUp(1, humBtn[0] * k, humBtn[1] * k);
        game.tick(1f / 60f);

        // Start 2P Crown Rush on Classic (0) for deterministic physics
        game.debugStartMatch(Game.M_CROWN, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(420f, floorY);
        p2.reset(980f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p2.giveWeapon(Weapons.SWORD);

        // 1. Place loose Golden Crown onto P1 -> P1 claims it and accumulates hold time
        game.debugPlaceCrown(p1.x, p1.y - 6f);
        step(30);
        assertEquals("P1 should claim the Golden Crown", 0, game.debugCrownCarrier());
        assertTrue("Crown hold time should accumulate while carried", game.debugCrownHold(0) > 0.4f);

        // 2. Heavy unshielded melee hit from P2 knocks the Crown loose!
        p2.x = p1.x + 42f;
        p2.y = p1.y;
        p2.faceDirection(-1);
        p2.aimX = -1f;
        p2.aimY = 0f;
        p2.cooldown = 0f;
        p2.startAttack();
        step(12);
        assertEquals("Heavy unshielded hit must knock the Golden Crown off carrier",
                -1, game.debugCrownCarrier());

        // 3. An attributed non-round-ending K.O. grants +2.5s to the rival & respawns the fallen fighter.
        float preHold = game.debugCrownHold(0);
        p2.kill(0);
        game.debugSetLastHitBy(1, 0, 2f); // P1 caused the K.O.; self-inflicted deaths pay nothing.
        step(2);
        assertEquals("Crown Rush K.O. does not end round immediately", 1, game.debugPhase());
        assertTrue("Attributed K.O. awards +2.5s bonus Crown Time to rival",
                game.debugCrownHold(0) >= preHold + 2.4f);
        step(90); // > 1.35s respawn timer
        assertTrue("KO'd fighter respawns mid-round in Crown Rush", !p2.dead && p2.health > 50f);

        // 4. Holding Crown to 12.0s wins the round!
        p2.x = 1120f;
        p1.x = 320f;
        game.debugPlaceCrown(p1.x, p1.y - 6f);
        step(620);
        assertEquals("Reaching 12.0s Crown Time wins Round 1", 1, game.debugRoundWinsA());
    }

    @Test
    public void portalPairsAndWindZonesWarpAndAccelerateCleanly() {
        boot();
        // 1. Warp Citadel (16): linked PortalPair teleports fighter and projectile across stage
        game.debugStartMatch(1, 16);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p1.spawnT = p2.spawnT = 0f;
        p2.x = 800f;
        Maps.PortalPair pp = Maps.ALL[16].portals.get(0);
        p1.reset(pp.ax, pp.ay);
        p1.spawnT = 0f;
        p1.portalCd = 0f;
        step(2);
        assertTrue("Fighter entering portal node A warps to portal node B",
                Math.hypot(p1.x - pp.bx, p1.y - pp.by) < 48f && p1.portalCd > 0f);

        Projectile shot = new Projectile(Weapons.PISTOL, 0, pp.bx - 8f, pp.by, 600f, 0f);
        game.debugAddShot(shot);
        step(2);
        assertTrue("Projectile entering portal node B warps to portal node A",
                shot.portalCd > 0f && Math.abs(shot.x - pp.ax) < 80f);

        // 2. Cyclone Spire (17): central WindZone updraft boosts rising jump against gravity
        game.debugStartMatch(1, 17);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        Maps.WindZone wz = Maps.ALL[17].winds.get(0);
        p1.reset(wz.r.centerX(), wz.r.centerY());
        p1.spawnT = 0f;
        p1.onGround = false;
        p1.vy = -120f;
        step(12);
        assertTrue("Updraft WindZone accelerates rising jump upward against gravity", p1.vy < -130f);
    }

    @Test
    public void phase12SixNewWeaponsAndBackGearWorkEndToEnd() {
        boot();
        // 1. Back Gear wardrobe customization + persistence
        game.profile.backGear = 3;   // Demon Wings
        game.profile.p2BackGear = 6; // Raijin Ring
        game.profile.save();
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertEquals(3, reloaded.backGear);
        assertEquals(6, reloaded.p2BackGear);

        // Tap through all 8 Back Gear chips on CUSTOMIZE screen
        game.draw(canvas);
        float k = SCREEN_H / 540f;
        float[] styleBtn = game.debugBtnCenter(6); // A_STYLE
        assertNotNull(styleBtn);
        game.pointerDown(1, styleBtn[0] * k, styleBtn[1] * k);
        game.pointerUp(1, styleBtn[0] * k, styleBtn[1] * k);
        game.tick(1f / 60f);
        for (int bg = 0; bg < Game.BACK_GEAR_NAMES.length; bg++) {
            game.draw(canvas);
            float[] bgBtn = game.debugBtnCenter(Game.A_BACK_GEAR_BASE + bg);
            assertNotNull("CUSTOMIZE must expose Back Gear button " + bg, bgBtn);
            game.pointerDown(1, bgBtn[0] * k, bgBtn[1] * k);
            game.pointerUp(1, bgBtn[0] * k, bgBtn[1] * k);
            game.tick(1f / 60f);
            assertEquals(bg, game.profile.backGear);
        }

        // 2. Test new weapons 30..35 combat signatures
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // YOYO (31): tethered throw returns to hand and charges weapon skill on catch
        p1.reset(500f, floorY);
        p2.reset(1080f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.YOYO);
        p1.abilityT = 3.0f;
        Projectile yoyo = new Projectile(Weapons.YOYO, 0, p1.x + 80f, p1.y - 6f, 680f, 0f);
        game.debugAddShot(yoyo);
        step(56);
        assertTrue("Returning Yo-Yo catch charges weapon skill cooldown", p1.abilityT < 2.2f);

        // PAINT_BRUSH (32): melee rainbow stroke leaves body-attached paint, not fake frost
        p1.reset(560f, floorY);
        p2.reset(612f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.PAINT_BRUSH);
        p2.giveWeapon(Weapons.FIST);
        p1.faceDirection(1);
        p1.aimX = 1f;
        p1.aimY = 0f;
        p1.cooldown = 0f;
        p1.startAttack();
        step(12);
        assertTrue("Paint Brush hit leaves chromatic paint on the body", p2.paintT > 0.2f);
        assertEquals("paint is not a frost slow", 0f, p2.chillT, 0f);

        // CHAINSAW (33): shreds +14 extra energy shield on guarded foe
        p1.reset(560f, floorY);
        p2.reset(612f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.CHAINSAW);
        p2.giveWeapon(Weapons.FIST);
        p2.shield = 100f;
        game.pointerDown(2, 1480f, 600f);
        game.pointerMove(2, 1480f, 680f); // P2 holds stick DOWN to raise energy shield
        p1.faceDirection(1);
        p1.aimX = 1f;
        p1.aimY = 0f;
        p1.cooldown = 0f;
        p1.startAttack();
        step(12);
        game.pointerUp(2, 1480f, 680f);
        assertTrue("Chainsaw shreds guarded energy shield heavily", p2.shield < 80f);

        // SNIPER (34): Deadeye rail shot + recoil backflip vault
        p1.reset(500f, floorY);
        p2.reset(860f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.shieldOn = false;
        p2.health = 100f;
        p1.giveWeapon(Weapons.SNIPER);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Sniper skill vaults shooter backward", p1.vx < -200f && p1.vy < -200f);
        step(18);
        assertTrue("Sniper rail round strikes distant target", p2.health < 80f);

        // TITAN_GAUNTLET (35): Cosmic Snap reflects nearby enemy projectile & chills nearby foe
        p1.reset(640f, floorY);
        p2.reset(740f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p2.chillT = 0f;
        p1.giveWeapon(Weapons.TITAN_GAUNTLET);
        p1.abilityT = 0f;
        assertTrue(p1.isFistStyle());
        Projectile enemyBullet = new Projectile(Weapons.PISTOL, 1, 710f, floorY - 8f, -600f, 0f);
        game.debugAddShot(enemyBullet);
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Titan Gauntlet Cosmic Snap reflects nearby projectile & chills foe",
                enemyBullet.deflected && enemyBullet.owner == 0 && p2.chillT > 0.3f && p2.health < 100f);
        game.draw(canvas);
    }

    @Test
    public void bombTagModePassesFuseAndDetonatesToWinRound() {
        boot();
        // Title Screen exposes TAG chip -> opens BOMB TAG lobby on Gravity Core (20)
        game.draw(canvas);
        float k = SCREEN_H / 540f;
        float[] tagBtn = game.debugBtnCenter(Game.A_BOMBTAG);
        assertNotNull("Title screen must expose TAG mode chip", tagBtn);
        game.pointerDown(1, tagBtn[0] * k, tagBtn[1] * k);
        game.pointerUp(1, tagBtn[0] * k, tagBtn[1] * k);
        game.tick(1f / 60f);
        assertEquals(8, game.debugScreen()); // S_LOADOUT
        game.draw(canvas);
        float[] humBtn = game.debugBtnCenter(Game.A_BOMBTAG_HUMANS);
        assertNotNull("BOMB TAG lobby must expose 1P/2P toggle", humBtn);
        game.pointerDown(1, humBtn[0] * k, humBtn[1] * k);
        game.pointerUp(1, humBtn[0] * k, humBtn[1] * k);
        game.tick(1f / 60f);

        // Start 2P Local Bomb Tag on Gravity Core (stage 20)
        game.debugConfigureBombTag(2);
        game.debugStartMatch(Game.M_BOMBTAG, 20);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[20].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(800f, floorY);
        p2.reset(1200f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        game.debugSetBombTagState(0, 1.4f); // P1 holds bomb at 1.4s fuse

        // 1. Projectile hit from carrier P1 passes bomb to P2 AND clamps fuse floor >= 2.2s!
        p1.giveWeapon(Weapons.PISTOL);
        p2.giveWeapon(Weapons.FIST);
        Projectile shot = new Projectile(Weapons.PISTOL, 0, 1170f, floorY - 8f, 700f, 0f);
        game.debugAddShot(shot);
        step(3);
        assertEquals("Unshielded hit passes Bomb Tag bomb to rival", 1, game.debugBombTagCarrier());
        assertTrue("Passing late-fuse bomb grants >= 2.1s survival floor", game.debugBombTagFuse() >= 2.1f);
        assertEquals("Non-lethal tag hit keeps rival HP at 100 in Bomb Tag", 100f, p2.health, 0.1f);

        // 2. Expiring fuse detonates bomb carrier (P2) and awards Round 1 to P1!
        p1.x = 650f;
        p2.x = 1350f;
        game.debugSetBombTagState(1, 0.15f);
        game.draw(canvas);
        step(15);
        assertTrue("Zero-second Bomb Tag detonation K.O.s carrier", p2.dead);
        assertEquals("Surviving Bomb Tag detonation wins Round 1", 1, game.debugRoundWinsA());
    }

    @Test
    public void energyBounceBumpersAndEditorUpgradesWorkEndToEnd() {
        boot();
        // 1. Bumper Dome (stage 21): touching shock-ring Bumper radially launches fighter & reflects shots
        game.debugStartMatch(1, 21);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Maps.Bumper bm = Maps.ALL[21].bumpers.get(0);
        p1.reset(bm.x + 12f, bm.y - 6f);
        p1.spawnT = 0f;
        p1.bumperCd = 0f;
        step(2);
        assertTrue("Shock bumper launches touching fighter radially with upward lift",
                p1.vx > 200f && p1.vy < -240f && p1.bumperCd > 0f);

        Projectile shot = new Projectile(Weapons.PISTOL, 0, bm.x - bm.r - 4f, bm.y, 700f, 0f);
        game.debugAddShot(shot);
        step(2);
        assertTrue("Shock bumper bounces incoming projectile back", shot.vx < -200f && shot.bumperCd > 0f);

        // 2. Custom Map Editor: new BUMPER (7) & PORTAL (8) brushes serialize & deserialize cleanly!
        Maps.Arena custom = Maps.createCustomArena();
        custom.bumper(840f, 520f, 28f, 650f, 0xFFFF2E93);
        custom.portal(320f, 640f, 1880f, 640f, 0xFF00F5D4);
        String encoded = Maps.serializeCustom(custom);
        Maps.Arena restored = Maps.createCustomArena();
        Maps.deserializeCustom(restored, encoded);
        assertEquals(1, restored.bumpers.size());
        assertEquals(840f, restored.bumpers.get(0).x, 1f);
        assertEquals(1, restored.portals.size());
        assertEquals(320f, restored.portals.get(0).ax, 1f);
        assertEquals(1880f, restored.portals.get(0).bx, 1f);
    }

    @Test
    public void phase13SixNewWeaponsAndThermalBurnWorkEndToEnd() {
        boot();
        game.debugStartMatch(1, 0); // Rooftop Dusk (has outer water hazards at x < 140)
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. WRENCH (36): release skill deploys hovering Auto-Turret Drone that fires bolts at foe!
        p1.reset(540f, floorY);
        p2.reset(860f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.WRENCH);
        p2.giveWeapon(Weapons.FIST);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals(1, game.debugShotCount());
        assertEquals(13, game.debugShot(0).special);
        step(55); // > 0.35s turretFireCd + flight time -> drone fires auto-aimed bolt that strikes P2!
        assertTrue("Engi Wrench Auto-Turret Drone fires bolts that damage rival", p2.health < 100f);

        // 2. FLAMETHROWER (37): ignites target with burnT thermal DoT (clamped >= 1 HP) & Frost douses burn!
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.reset(540f, floorY);
        p2.reset(680f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.FLAMETHROWER);
        Projectile flame = new Projectile(Weapons.FLAMETHROWER, 0, 665f, floorY - 8f, 550f, 0f);
        game.debugAddShot(flame);
        step(3);
        assertTrue("Pyro Torch fireball ignites target (burnT > 1.5s)", p2.burnT > 1.5f);
        float hpAfterHit = p2.health;
        step(30);
        assertTrue("Thermal burn ticks non-lethal fire DoT", p2.health < hpAfterHit);
        p2.health = 2f;
        p2.burnT = 2.0f;
        step(60);
        assertEquals("Thermal burn never self-executes below 1.0 HP", 1.0f, p2.health, 0.05f);
        p2.burnT = 2.0f;
        p2.chillT = 0.8f;
        step(2);
        assertEquals("Frost immediately extinguishes thermal burn", 0f, p2.burnT, 0.001f);

        // 3. LIGHT_WHEELS (38): Chakram Ring ricochets off platform floor instead of vanishing!
        p1.reset(540f, floorY);
        p2.reset(1100f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        Projectile chakram = new Projectile(Weapons.LIGHT_WHEELS, 0, 700f, floorY + Fighter.FEET - 14f, 500f, 360f);
        game.debugAddShot(chakram);
        step(4);
        assertTrue("Chakram Ring bounces upward off arena floor", !chakram.dead && chakram.bounceCount >= 1 && chakram.vy < 0f);

        // 4. SCROLL (39) & GRIMOIRE (40): Substitution blink + Tri-Cast Fire/Frost/Volt cycle
        p1.reset(560f, floorY);
        p2.reset(980f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SCROLL);
        p1.abilityT = 0f;
        float preBlinkX = p1.x;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Ninja Scroll Substitution Jutsu blinks forward safely", p1.x > preBlinkX + 90f);

        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p1.reset(520f, floorY);
        p1.spawnT = 0f;
        p1.giveWeapon(Weapons.GRIMOIRE);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals(3, game.debugShotCount());
        assertEquals(0, game.debugShot(0).elemKind);
        assertEquals(1, game.debugShot(1).elemKind);
        assertEquals(2, game.debugShot(2).elemKind);

        // 5. TWINBLADE (41): rear plasma emitter strikes enemy standing behind attacker!
        p1.reset(700f, floorY);
        p2 = game.debugFighter(1);
        p2.reset(662f, floorY); // BEHIND P1 while P1 faces right (+1)!
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.TWINBLADE);
        p2.giveWeapon(Weapons.FIST);
        p1.faceDirection(1);
        p1.aimX = 1f;
        p1.aimY = 0f;
        p1.cooldown = 0f;
        p1.startAttack();
        step(12);
        assertTrue("Plasma Glaive rear emitter damages foe standing behind grip", p2.health < 100f);
        game.draw(canvas);
    }

    @Test
    public void phase14SpecialSkillGuardReleasePeelBufferAndCliffBrakeWorkEndToEnd() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(0, 0); // Solo on Rooftop Dusk (floating stickA anchors wherever pointerDown lands)
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(800f, floorY);
        p2.reset(1500f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p1.abilityT = 0f;
        float hx = 220f;
        float hy = 400f;

        // 1. Holding straight down to shield (>= 0.12s) and releasing straight down does NOT waste skill!
        game.pointerDown(1, hx, hy);
        game.pointerMove(1, hx, hy + 130f); // dy = +1.0 straight down
        step(14); // > 0.17s downward blade-parry transition -> active shield hold!
        assertTrue("shield should be held active", p1.shieldOn);
        game.pointerUp(1, hx, hy + 130f);
        assertEquals("releasing straight-down shield must not spend ability cooldown", 0f, p1.abilityT, 0.001f);

        // Flicking sideways out of shield hold DOES fire a Guard-Counter Special Skill!
        game.pointerDown(1, hx, hy);
        game.pointerMove(1, hx, hy + 130f);
        step(14);
        game.pointerUp(1, hx + 130f, hy); // sideways flick
        assertTrue("sideways flick from shield hold triggers guard-counter skill", p1.abilityT > 0f);

        // 2. Thumb Peel-Off Stabilizer (0.09s): brief inward drift into deadzone right before lift still fires!
        p1.reset(800f, floorY);
        p1.spawnT = 0f;
        p1.giveWeapon(Weapons.BOW);
        p1.abilityT = 0f;
        game.pointerDown(2, hx, hy);
        game.pointerMove(2, hx + 130f, hy); // full right deflection
        step(2); // records intentDx/intentDy
        game.pointerMove(2, hx + 12f, hy); // thumb peels inward (< 0.35f deadzone) 1 frame before lift
        step(1);
        game.pointerUp(2, hx + 12f, hy);
        assertTrue("peel-off stabilizer preserves intended rightward skill", p1.abilityT > 0f);
        assertEquals("Bow fan-of-3 skill fires cleanly", 3, game.debugShotCount());

        // 3. Skill Input Buffer (0.22s): releasing in final 0.08s of cooldown fires on the exact recharge frame!
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p2.cpu = false;
        p1.reset(800f, floorY);
        p2.reset(1500f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.PISTOL);
        p1.abilityT = 0.08f; // 5 frames before ready
        game.pointerDown(3, hx, hy);
        game.pointerMove(3, hx + 130f, hy);
        game.pointerUp(3, hx + 130f, hy);
        assertTrue("skill buffers into queuedSkillT when nearly charged", p1.queuedSkillT > 0f && p1.abilityT > 0f);
        step(7);
        assertTrue("buffered skill fires automatically once cooldown hits 0", p1.abilityT > 1.0f && game.debugShotCount() >= 3);

        // pointerCancel clears queuedSkillT immediately!
        p1.abilityT = 0.08f;
        game.pointerDown(4, hx, hy);
        game.pointerMove(4, hx + 130f, hy);
        game.pointerUp(4, hx + 130f, hy);
        assertTrue(p1.queuedSkillT > 0f);
        game.pointerCancel();
        assertEquals("pointerCancel clears buffered skill", 0f, p1.queuedSkillT, 0.001f);

        // 4. Cliff-Edge Safety Brake: dash towards Lava Core's current left drop.
        game.debugStartMatch(1, 2);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        float lavaFloorY = Maps.ALL[2].platforms.get(0).r.top - Fighter.FEET;
        float lavaFloorLeft = Maps.ALL[2].platforms.get(0).r.left;
        p1.reset(lavaFloorLeft + 75f, lavaFloorY);
        p2.reset(1500f, lavaFloorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SWORD);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, -1f, 0f));
        step(25);
        // The brake's contract is "the dash does not throw you off the stage".
        // The pit now overlaps the lip, so a fighter that grazes it is expected
        // to be hurt and shoved back -- but it must still be alive and on the
        // island rather than deleted by the dash.
        assertTrue("cliff-edge safety brake keeps horizontal dash fighter alive on stage",
                !p1.dead && p1.x >= lavaFloorLeft - 2f);

        // 5. Ranged Reload Synergy: firing a ranged Special Skill while reloading cuts reloadT!
        p1.giveWeapon(Weapons.PISTOL);
        p1.ammo = 0;
        p1.reloadT = 1.20f;
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("ranged skill quick-reloads magazine timer", p1.reloadT < 0.65f);
    }

    @Test
    public void phase14SkillPylonsCustomCodecAndFourNewArenasWorkCleanly() {
        boot();
        for (int idx = 24; idx < 28; idx++) {
            assertTrue("stage " + idx + " should feature SkillPylons", !Maps.ALL[idx].pylons.isEmpty());
            game.debugStartMatch(1, idx);
            game.debugStartFight();
            step(10);
            game.draw(canvas);
        }

        // Touching a ready SkillPylon recharges abilityT -> 0 and boosts shield!
        game.debugStartMatch(1, 24); // Hyperion Spire
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Maps.SkillPylon sp = game.debugActiveArena().pylons.get(0);
        sp.cooldown = 0f;
        p1.reset(sp.x, sp.y - Fighter.FEET);
        p1.spawnT = 0f;
        p1.abilityT = 2.4f;
        p1.shield = 40f;
        step(2);
        assertEquals("SkillPylon instantly refills Special Skill", 0f, p1.abilityT, 0.001f);
        assertTrue("SkillPylon boosts shield energy and enters recharge",
                p1.shield > 55f && sp.cooldown > 6.0f);

        // Custom Map Editor codec round-trips ;K,x,y,color cleanly!
        Maps.Arena custom = Maps.createCustomArena();
        custom.pylons.add(new Maps.SkillPylon(1100f, 620f, 0xFFFACC15));
        String encoded = Maps.serializeCustom(custom);
        assertTrue("serialized custom map includes ;K pylon token", encoded.contains(";K,"));
        Maps.Arena decoded = Maps.createCustomArena();
        Maps.deserializeCustom(decoded, encoded);
        assertEquals(1, decoded.pylons.size());
        assertEquals(1100f, decoded.pylons.get(0).x, 0.5f);
        assertEquals(620f, decoded.pylons.get(0).y, 0.5f);
    }

    @Test
    public void phase14SixNewWeapons42To47DeliverDistinctMechanicsAndSkills() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. TONFA (42) & WHIP (46): dual-baton / long-reach melee + bullet deflection
        p1.reset(700f, floorY);
        p2.reset(748f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.TONFA);
        p2.giveWeapon(Weapons.FIST);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Tonfa Vaulting Spin Breaker damages adjacent rival", p2.health < 100f);

        p1.reset(700f, floorY);
        p2.reset(784f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.WHIP);
        p1.faceDirection(1);
        p1.aimX = 1f;
        p1.aimY = 0f;
        p1.cooldown = 0f;
        p1.startAttack();
        step(12);
        assertTrue("Chain Whip 90f reach strikes mid-range rival", p2.health < 100f);

        // 2. POTION (43): Alchemist Flask shatters and applies true corrosion / Cryo Chill
        p1.reset(640f, floorY);
        p2.reset(710f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p2.burnT = 0f;
        p2.chillT = 0f;
        p2.acidT = 0f;
        p1.giveWeapon(Weapons.POTION);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals(3, game.debugShotCount());
        step(12);
        assertTrue("Alchemist Tri-Brew applies corrosion or cryogenic coating",
                p2.health < 100f && (p2.acidT > 0f || p2.chillT > 0f));

        // 3. BELL (44): Mystic Bell Grand Toll stuns and launches nearby foe!
        p1.reset(700f, floorY);
        p2.reset(760f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p2.hurtT = 0f;
        p1.giveWeapon(Weapons.BELL);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertTrue("Mystic Bell Grand Toll damages, stuns and resonates through the body",
                p2.health < 100f && p2.hurtT > 0f && p2.sonicFxT > 0f);

        // 4. ROCKET (45) & METEOR_STAFF (47): AoE Rocket detonation + Solar Meteor Starfire burn!
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.reset(620f, floorY);
        p2.reset(760f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        Projectile rocket = new Projectile(Weapons.ROCKET, 0, 740f, floorY - 6f, 650f, 0f);
        game.debugAddShot(rocket);
        step(4);
        assertTrue("Rocket blast damages and leaves body-attached soot",
                rocket.dead && p2.health < 100f && p2.sootT > 0f);

        p2.reset(760f, floorY);
        p2.spawnT = 0f;
        p2.health = 100f;
        p2.burnT = 0f;
        Projectile meteor = new Projectile(Weapons.METEOR_STAFF, 0, 735f, floorY - 6f, 600f, 0f);
        game.debugAddShot(meteor);
        step(4);
        assertTrue("Meteor Staff starfire orb ignites target with burnT", p2.health < 100f && p2.burnT > 0f);
        game.draw(canvas);
    }

    @Test
    public void alternatingFistJabsDualArcKnockbackAndPaintSplatterWorkReliably() {
        boot();
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. Both alternating left-jab (punchHand=1) and right-cross (punchHand=0) connect at 72px!
        for (int w : new int[]{Weapons.FIST, Weapons.GAUNTLETS, Weapons.HOVER_BOOTS}) {
            p1.reset(700f, floorY);
            p2.reset(772f, floorY);
            p1.spawnT = p2.spawnT = 0f;
            p2.maxHealth = p2.health = 200f;
            p1.giveWeapon(w);
            p2.giveWeapon(Weapons.FIST);
            p1.faceDirection(1);
            p1.aimX = 1f;
            p1.aimY = 0f;
            p1.cooldown = 0f;
            p1.startAttack();
            for (int t = 0; t < 40; t++) {
                p1.vx = 0f;
                game.tick(1f / 60f);
            }
            assertTrue(Weapons.name(w) + " first punch (left jab) must hit at 72px", p2.health < 200f);

            p1.x = 700f;
            p1.y = floorY;
            p1.vx = p1.vy = 0f;
            p2.x = 772f;
            p2.y = floorY;
            p2.vx = p2.vy = 0f;
            p2.iframes = 0f;
            p2.hurtT = 0f;
            p2.down = false;
            float hpBeforeSecond = p2.health;
            p1.cooldown = 0f;
            p1.attacking = false;
            p1.startAttack();
            for (int t = 0; t < 40; t++) {
                p1.vx = 0f;
                game.tick(1f / 60f);
            }
            assertTrue(Weapons.name(w) + " second punch (right cross) must hit at 72px",
                    p2.health < hpBeforeSecond);
        }

        // 2. Dual Sabers, Nunchucks, and Cyber Tonfa knock foes forward (+vx), never backward!
        for (int w : new int[]{Weapons.DUAL_SABERS, Weapons.NUNCHUCKS, Weapons.TONFA}) {
            p1.reset(700f, floorY);
            p2.reset(752f, floorY);
            p1.spawnT = p2.spawnT = 0f;
            p1.giveWeapon(w);
            p2.giveWeapon(Weapons.FIST);
            p1.faceDirection(1);
            p1.aimX = 1f;
            p1.aimY = 0.25f;
            p1.cooldown = 0f;
            p1.startAttack();
            float minFoeVx = 0f;
            float maxFoeVx = 0f;
            for (int t = 0; t < 25; t++) {
                game.tick(1f / 60f);
                minFoeVx = Math.min(minFoeVx, p2.vx);
                maxFoeVx = Math.max(maxFoeVx, p2.vx);
            }
            assertTrue(Weapons.name(w) + " must push foe forward (+vx), not backward (" + minFoeVx + ")",
                    maxFoeVx > 40f && minFoeVx >= -5f);
        }

        // 3. Paint Brush basic swing flings a short-range chromatic ink splatter droplet!
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p1.reset(600f, floorY);
        p1.spawnT = 0f;
        p1.giveWeapon(Weapons.PAINT_BRUSH);
        p1.faceDirection(1);
        p1.aimX = 1f;
        p1.aimY = 0f;
        p1.cooldown = 0f;
        p1.startAttack();
        boolean spawnedInk = false;
        for (int t = 0; t < 16; t++) {
            game.tick(1f / 60f);
            if (game.debugShotCount() > 0) {
                spawnedInk = true;
                break;
            }
        }
        assertTrue("Paint Brush basic sweep flings an ink splatter droplet", spawnedInk);
    }

    @Test
    public void bombSelfSafetyTetherReturnAndProjectileDeflectionRulesHold() {
        boot();
        game.profile.controlConfig = Profile.CTRL_CONFIG_A;
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. Bomb & Cluster Bomb skill at close range deal zero self-damage to owner!
        p1.reset(700f, floorY);
        p2.reset(758f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.health = 100f;
        p2.maxHealth = p2.health = 200f;
        p1.giveWeapon(Weapons.BOMB);
        p2.giveWeapon(Weapons.FIST);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(45);
        assertEquals("Bomb cluster skill must not self-damage thrower", 100f, p1.health, 0.01f);
        assertTrue("Bomb cluster skill heavily damages close foe", p2.health < 150f);

        // 2. Yo-Yo grazing floor reverses into returning=true instead of vanishing, and blade parry preserves owner!
        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.reset(620f, floorY);
        p2.reset(960f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        Projectile yoyo = new Projectile(Weapons.YOYO, 0, 700f, floorY - 6f, 620f, 380f);
        game.debugAddShot(yoyo);
        step(4);
        assertTrue("Yo-Yo grazing floor bounces onto return tether instead of dying",
                !yoyo.dead && yoyo.returning && yoyo.owner == 0);

        p2.reset(760f, floorY);
        p2.giveWeapon(Weapons.SWORD);
        p2.faceDirection(-1);
        p2.triggerDownwardSlash();
        game.tick(1f / 60f);
        Projectile thrownBoom = new Projectile(Weapons.BOOMERANG, 0, p2.x - 32f, p2.y - 6f, 820f, 0f);
        game.debugAddShot(thrownBoom);
        game.tick(1f / 60f);
        assertEquals("Parried Boomerang keeps original owner instead of hijacking tether",
                0, thrownBoom.owner);
        assertTrue("Parried Boomerang enters returning state", thrownBoom.returning);

        // 3. Pyro Torch flames bypass sword deflection, and Ninja Scroll blink turns to hit close foe!
        p2.reset(760f, floorY);
        p2.health = 100f;
        p2.iframes = 0f;
        p2.giveWeapon(Weapons.SWORD);
        p2.faceDirection(-1);
        p2.triggerDownwardSlash();
        Projectile flame = new Projectile(Weapons.FLAMETHROWER, 0, p2.x - 24f, p2.y - 6f, 700f, 0f);
        game.debugAddShot(flame);
        step(3);
        assertFalse("Flame stream must not be reflected like a solid bullet", flame.deflected);
        assertTrue("Flame stream ignites unshielded sword wielder", p2.health < 100f && p2.burnT > 0f);

        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p1.reset(640f, floorY);
        p2.reset(720f, floorY); // close rival within 80px!
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.SCROLL);
        p1.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        step(24);
        assertTrue("Ninja Scroll Substitution Jutsu turns and hits close foe after blink",
                p2.health < 100f);
    }

    @Test
    public void phase15ArmsRaceGunGameLadderClimbsSixTiersToGoldenFistsVictory() {
        boot();
        assertTrue(tapAction(action("A_GUNGAME")));
        assertEquals("ARMS title chip opens Supreme Duelist loadout", 8, game.debugScreen());
        assertTrue(tapAction(action("A_START_MATCH")));
        assertEquals("Play screen starts for Arms Race", 5, game.debugScreen());
        game.debugStartFight();
        game.debugSuppressPickups();

        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        assertEquals(0, game.debugGunGameTier(0));
        assertEquals(0, game.debugGunGameTier(1));
        assertFalse(p1.goldenFists);

        // Step into Laser Vault's active Plasma Laser Gate window and capture showcase frame!
        p1.giveWeapon(Weapons.TESLA_COIL);
        p2.giveWeapon(Weapons.VORTEX_BLADE);
        step(250);
        shot("arms-race-lasers");
        p1.health = 100f;
        p2.health = 100f;
        game.debugSetGunGameTier(0, 0);
        game.debugSetGunGameTier(1, 0);

        int coinsBefore = game.profile.coins;
        int armsBefore = game.profile.armsWins;
        for (int expectedNext = 1; expectedNext <= 5; expectedNext++) {
            p2.kill(0);
            step(4);
            assertEquals("1P advances to tier " + expectedNext, expectedNext, game.debugGunGameTier(0));
            assertEquals("Match remains live before final Golden Fists K.O.", 5, game.debugScreen());
            step(70); // 1.05s respawn
            assertFalse("Rival respawns continuously in Arms Race", p2.dead);
        }
        assertEquals("Final tier 6 equips bare Golden Fists", Weapons.FIST, p1.weapon);
        assertTrue("Final tier 6 activates Golden Fists aura & haste", p1.goldenFists);

        // Final K.O. at Tier 6 wins the match immediately!
        p2.kill(0);
        step(100);
        assertEquals("Final Golden Fists K.O. reaches Result screen", 6, game.debugScreen());
        assertEquals(armsBefore + 1, game.profile.armsWins);
        assertTrue("Arms Champion achievement unlocks", game.profile.isAchievementUnlocked(8));
        assertTrue("Arms Race victory pays 85+ coins", game.profile.coins >= coinsBefore + 85);
        game.draw(canvas);
    }

    @Test
    public void phase15PlasmaLaserGatesCycleZapAndSerializeInCustomMapEditor() {
        boot();
        assertEquals(36, Maps.ALL.length);
        assertEquals("Laser Vault", Maps.ALL[28].name);
        assertEquals("Prism Citadel", Maps.ALL[29].name);
        assertEquals("Dynamo Foundry", Maps.ALL[30].name);
        assertEquals("Apex Colosseum", Maps.ALL[31].name);
        assertFalse("Laser Vault includes Plasma Laser Gates", Maps.ALL[28].lasers.isEmpty());

        Maps.LaserGate gate = new Maps.LaserGate(900f, 580f, 840f, 5.0f, 1.0f, 1.25f, 0f, 0xFFFF2E63);
        assertEquals(Maps.LaserGate.SAFE, gate.stateAt(1.0f));
        assertEquals(Maps.LaserGate.CHARGING, gate.stateAt(3.1f));
        assertEquals(Maps.LaserGate.ACTIVE, gate.stateAt(4.2f));

        game.debugStartMatch(1, 28);
        game.debugStartFight();
        game.debugSuppressPickups();
        Maps.Arena custom = Maps.createCustomArena();
        Maps.resetCustomArena(custom, true);
        custom.lasers.add(gate);
        game.debugSetArena(custom);
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = custom.platforms.get(0).r.top - Fighter.FEET;
        p1.reset(900f, floorY);
        p1.spawnT = 0f;
        p1.health = 100f;

        // Safe phase (0..2.75s) deals zero damage
        step(60); // 1.0s into match -> SAFE
        assertEquals(100f, p1.health, 0.01f);

        // Advance match past CHARGING (2.75..3.75s) into ACTIVE (3.75..5.0s)
        p1.x = 900f;
        p1.y = floorY;
        step(190); // total ~4.17s -> ACTIVE beam!
        assertTrue("Active Plasma Laser Gate zaps fighter inside beam", p1.health < 100f);
        assertTrue("Laser zap sets immunity cooldown & burn", p1.laserZapCd > 0f && p1.burnT > 0f);
        game.draw(canvas);

        // Custom Arena serialization & deserialization preserves LaserGate (;G,...)
        String encoded = Maps.serializeCustom(custom);
        assertTrue("Serialized custom arena contains ;G, laser gate token", encoded.contains(";G,900,"));
        Maps.Arena restored = Maps.createCustomArena();
        Maps.deserializeCustom(restored, encoded);
        assertEquals("Deserialized custom arena restores LaserGate", 1, restored.lasers.size());
        assertEquals(900f, restored.lasers.get(0).x, 0.5f);
    }

    @Test
    public void phase15TeslaCannonVortexBladeAndWeaponMasteryProgression() {
        boot();
        assertEquals(50, Weapons.COUNT);
        assertEquals("Tesla Cannon", Weapons.name(Weapons.TESLA_COIL));
        assertEquals("Vortex Blade", Weapons.name(Weapons.VORTEX_BLADE));

        game.debugStartMatch(1, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. Tesla Cannon (48): volt bolt stuns target on impact & fires 3-bolt Storm Trident skill
        p1.reset(640f, floorY);
        p2.reset(740f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.TESLA_COIL);
        Projectile volt = new Projectile(Weapons.TESLA_COIL, 0, 716f, floorY - 6f, 900f, 0f);
        game.debugAddShot(volt);
        step(3);
        assertTrue("Tesla bolt damages, stuns and crawls across body joints",
                p2.health < 100f && p2.hurtT > 0f && p2.voltFxT > 0f);

        // 2. Vortex Blade (49): Cyclone Vacuum Pull + Gyro Disc skill + deflects incoming bullet
        p1.reset(620f, floorY);
        p2.reset(780f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.VORTEX_BLADE);
        p1.abilityT = 0f;
        float p2StartX = p2.x;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals("Vortex Blade skill launches returning Gyro Vortex Disc", 1, game.debugShotCount());
        assertTrue("Vortex Blade cyclone pulls nearby rival inward", p2.vx < 0f || p2.x < p2StartX);

        // 3. Per-Weapon Mastery ranks (Bronze 15 -> Silver 45 -> Gold 100) + Weapon Master achievement
        game.profile.weaponMasteryXp[Weapons.VORTEX_BLADE] = 0;
        assertEquals(0, game.profile.masteryRank(Weapons.VORTEX_BLADE));
        assertEquals(1, game.profile.addWeaponMastery(Weapons.VORTEX_BLADE, 15));
        assertEquals(2, game.profile.addWeaponMastery(Weapons.VORTEX_BLADE, 30));
        assertEquals(3, game.profile.addWeaponMastery(Weapons.VORTEX_BLADE, 55));
        assertEquals("GOLD \u2605", Profile.masteryLabel(game.profile.masteryRank(Weapons.VORTEX_BLADE)));
        assertTrue("Gold Mastery unlocks Weapon Master achievement (index 9)",
                game.profile.isAchievementUnlocked(9));
        int c0 = game.profile.coins;
        int bounty = game.profile.claimAchievement(9);
        assertEquals(220, bounty);
        assertEquals(c0 + 220, game.profile.coins);
        game.draw(canvas);
    }

    @Test
    public void phase16JoystickDoubleMoveEvadeTechniquesAndPerfectDodgeCounterSurge() {
        boot();
        game.debugStartMatch(1, 33); // Sawblade Sanctum
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = Maps.ALL[33].platforms.get(0).r.top - Fighter.FEET;
        float sScale = SCREEN_H / 540f;
        float sx = 80f * sScale;
        float sy = (540f - 80f) * sScale;

        // 1. Held-Thumb Double-Nudge (right -> relax near center -> right) triggers Ground Phantom Roll
        //    even while skill ring is 100% ready (abilityT == 0f), WITHOUT firing release skill!
        p1.reset(620f, floorY);
        p2.reset(1500f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.KATANA);
        p1.abilityT = 0f;
        game.pointerDown(1, sx, sy);
        game.pointerMove(1, sx + 64f, sy);
        step(3);
        game.pointerMove(1, sx + 6f, sy); // relax thumb near stick center without lifting!
        step(2);
        game.pointerMove(1, sx + 68f, sy); // second quick push in same direction!
        step(1);
        assertTrue("Held-thumb double-nudge triggers Ground Phantom Roll", p1.evadeT > 0f);
        assertEquals("Ground evade selects kind 0 in +1 direction", 0, p1.evadeKind);
        assertEquals(1, p1.evadeDir);
        assertEquals("Held double-nudge preserves weapon skill cooldown", 0f, p1.abilityT, 0.01f);
        game.pointerUp(1, sx, sy);

        // 2. Quick Lift-and-Flick Double-Tap (tap left -> lift -> tap left) triggers Phantom Roll
        step(80); // let evade cooldown reset
        p1.abilityT = 2.5f;
        game.pointerDown(1, sx, sy);
        game.pointerMove(1, sx - 66f, sy);
        step(3);
        game.pointerUp(1, sx - 66f, sy);
        step(3);
        game.pointerDown(1, sx, sy);
        game.pointerMove(1, sx - 68f, sy);
        step(1);
        assertTrue("Lift-and-flick double-tap triggers Phantom Roll left",
                p1.evadeT > 0f && p1.evadeDir == -1);
        game.pointerUp(1, sx, sy);

        // 3. Guard-Cancel Vault Roll (shield raised -> double-move sideways -> evadeKind == 1)
        step(80);
        p1.reset(700f, floorY);
        p1.spawnT = 0f;
        p1.shield = 100f;
        game.pointerDown(1, sx, sy);
        game.pointerMove(1, sx, sy + 72f);
        step(4);
        assertTrue("Shield raised before guard-cancel", p1.shieldOn);
        game.pointerMove(1, sx + 66f, sy);
        step(2);
        game.pointerMove(1, sx + 5f, sy);
        step(2);
        game.pointerMove(1, sx + 68f, sy);
        step(1);
        assertTrue("Guard-cancel triggers Vault Roll (evadeKind == 1)",
                p1.evadeT > 0f && p1.evadeKind == 1 && !p1.shieldOn);
        game.pointerUp(1, sx, sy);

        // 4. Aerial Phantom Air-Dash (once per airtime, resets upon landing)
        step(80);
        p1.reset(700f, floorY - 190f);
        p1.spawnT = 0f;
        p1.onGround = false;
        p1.vy = 140f;
        game.pointerDown(1, sx, sy);
        game.pointerMove(1, sx + 66f, sy);
        step(2);
        game.pointerMove(1, sx + 4f, sy);
        step(2);
        game.pointerMove(1, sx + 68f, sy);
        step(1);
        assertTrue("Airborne double-move triggers Aerial Phantom Air-Dash (kind == 2)",
                p1.evadeT > 0f && p1.evadeKind == 2 && p1.airEvadeUsed);
        assertFalse("Air-Dash locked until fighter lands", p1.canEvade());
        game.pointerUp(1, sx, sy);
        step(90);
        assertTrue("Landing resets airEvadeUsed", p1.onGround && !p1.airEvadeUsed);

        // 5. Perfect Dodge through rival bullet -> 0 damage, skill refund, +25% Counter-Strike Surge!
        p1.reset(720f, floorY);
        p2.reset(980f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.backGear = 2; // Archangel Wings
        p2.backGear = 4; // Cyber Jetpack
        p1.health = 100f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.KATANA);
        p2.giveWeapon(Weapons.TESLA_COIL);
        p2.facing = -1;
        p1.abilityT = 3.0f;
        int dodgesBefore = game.profile.perfectDodges;
        Projectile sniperShot = new Projectile(Weapons.TESLA_COIL, 1, 756f, floorY - 8f, -900f, 0f);
        game.debugAddShot(sniperShot);
        assertTrue(game.triggerFighterEvade(p1, 1));
        step(4);
        shot("phantom-evasion-saws");
        assertEquals("Evade i-frames phase cleanly through rival bolt", 100f, p1.health, 0.01f);
        assertTrue("Narrow-margin evade awards Perfect Dodge + Counter Surge",
                p1.evadeRewarded && p1.counterSurgeT > 0f && p1.abilityT < 2.0f);
        assertEquals(dodgesBefore + 1, game.profile.perfectDodges);

        // Counter-Strike Surge boosts next unshielded attack by +25% and consumes surge!
        p1.reset(700f, floorY);
        p2.reset(742f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.SWORD);
        p1.facing = 1;
        p1.counterSurgeT = 0.60f;
        p1.startAttack();
        step(12);
        float normalMax = Weapons.DEFS[Weapons.SWORD].damage * 1.15f; // even above non-headshot body hit
        assertTrue("Counter-Strike Surge deals empowered damage and consumes counterSurgeT",
                p2.health < 100f - Weapons.DEFS[Weapons.SWORD].damage * 1.05f && p1.counterSurgeT == 0f);
        assertTrue(normalMax > 0f);

        // Unlock & claim Phantom Dancer achievement (index 10, +200c)
        game.profile.perfectDodges = 5;
        game.profile.evaluateAchievements();
        assertTrue("5 Perfect Dodges unlock Phantom Dancer achievement (index 10)",
                game.profile.isAchievementUnlocked(10));
        int cBefore = game.profile.coins;
        assertEquals(200, game.profile.claimAchievement(10));
        assertEquals(cBefore + 200, game.profile.coins);
    }

    /**
     * A thumb held at a steady lateral deflection is walking. It became a
     * dodge because "lateral" started at 0.28 and "back at centre" accepted
     * anything up to 0.32, so both halves of the held double-nudge gesture came
     * true on consecutive frames without the thumb ever moving twice.
     * docs/CONTROLS-AUDIT.md, probe ControlsAudit.
     */
    @Test
    public void phase16bSteadyStickDeflectionIsNeverADodge() {
        boot();
        game.debugStartMatch(1, 33); // local duel: Config A joystick, fixed base
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = Maps.ALL[33].platforms.get(0).r.top - Fighter.FEET;
        p1.reset(620f, floorY);
        p2.reset(1500f, floorY);
        p1.maxHealth = p2.maxHealth = 100000f;
        p1.health = p2.health = 100000f;
        p1.spawnT = p2.spawnT = 0f;
        p1.evadeCd = 0f;
        step(4);

        float k = SCREEN_H / 540f;
        float baseX = 92f, baseY = 540f - 92f;              // fixed Config A stick
        // 0.30 of an 74-unit stick radius: the band the old code mistook for
        // "pushed out" and "returned to centre" at the same time.
        float deflected = baseX + 74f * 0.30f;

        game.pointerDown(1, baseX * k, baseY * k);
        for (int frame = 0; frame < 60; frame++) {
            game.pointerMove(1, deflected * k, baseY * k);
            step(1);
            assertEquals("steady deflection must never dodge (frame " + frame + ")",
                    0f, p1.evadeT, 0.0001f);
            assertEquals("steady deflection must never spend the dodge (frame " + frame + ")",
                    0f, p1.evadeCd, 0.0001f);
        }
        game.pointerUp(1, deflected * k, baseY * k);
        assertEquals("releasing after a steady walk must not leave a dodge queued",
                0f, p1.evadeT, 0.0001f);
    }

    @Test
    public void phase16SawbladesMultiSlotCustomMapEditorAndFourNewArenas() {
        boot();
        assertEquals(36, Maps.ALL.length);
        assertEquals("Phantom Dojo", Maps.ALL[32].name);
        assertEquals("Sawblade Sanctum", Maps.ALL[33].name);
        assertEquals("Mirage Rift", Maps.ALL[34].name);
        assertEquals("Eclipse Bastion", Maps.ALL[35].name);
        assertFalse("Phantom Dojo features patrolling Plasma Sawblades", Maps.ALL[32].saws.isEmpty());
        assertFalse("Eclipse Bastion combines Sawblades + Laser Gates",
                Maps.ALL[35].saws.isEmpty() || Maps.ALL[35].lasers.isEmpty());

        // SawBlade contact damages normal fighter, while evading fighter phases right through!
        game.debugStartMatch(1, 32);
        game.debugStartFight();
        game.debugSuppressPickups();
        Maps.Arena custom = Maps.createCustomArena();
        Maps.resetCustomArena(custom, true);
        Maps.SawBlade saw = new Maps.SawBlade(900f, 822f, 0f, 0f, 1.4f, 0f, 26f, 0xFFFF9F1C);
        custom.saws.add(saw);
        game.debugSetArena(custom);

        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = custom.platforms.get(0).r.top - Fighter.FEET;

        // Phasing through saw via evade triggers Perfect Dodge with zero damage
        p1.reset(900f, floorY);
        p1.spawnT = 0f;
        p1.health = 100f;
        assertTrue(game.triggerFighterEvade(p1, 1));
        p1.x = 900f;
        step(2);
        assertEquals("Phantom Roll phases safely through Plasma Sawblade", 100f, p1.health, 0.01f);
        assertTrue("Phasing through Sawblade awards Perfect Dodge", p1.evadeRewarded);

        // Standing in Sawblade without evade deals non-lethal slice damage + immunity window
        step(30);
        p1.reset(900f, floorY);
        p1.spawnT = 0f;
        p1.health = 100f;
        step(3);
        assertTrue("Exposed contact with Plasma Sawblade deals slice damage + sets sawHitCd",
                p1.health < 100f && p1.sawHitCd > 0f);
        game.draw(canvas);

        // Custom Arena ;S, serialization + 3-Slot Custom Map switching
        String encoded = Maps.serializeCustom(custom);
        assertTrue("Serialized custom arena contains ;S, sawblade token", encoded.contains(";S,900,822,"));
        Maps.Arena restored = Maps.createCustomArena();
        Maps.deserializeCustom(restored, encoded);
        assertEquals("Deserialized custom arena restores SawBlade", 1, restored.saws.size());

        // Place a SAW hazard with the new SAW brush (tool 11) in Slot 1, then cycle Slot 1 -> 2 -> 3 -> 1!
        boot();
        assertTrue(tapAction("A_QUICK"));
        assertTrue(tapAction("A_LOADOUT_NEXT"));
        assertTrue(tapAction("A_MAP_EDITOR_TOGGLE"));
        assertTrue("Map Editor opened", game.debugIsMapEditorOpen());
        assertTrue(tapAction("A_ED_CLEAR"));
        float k = SCREEN_H / 540f;
        game.draw(canvas);
        float[] sawToolBtn = game.debugBtnCenter(Game.A_ED_TOOL_BASE + 11); // SAW brush
        assertNotNull("Map Editor palette exposes 12th brush SAW", sawToolBtn);
        game.pointerDown(1, sawToolBtn[0] * k, sawToolBtn[1] * k);
        game.pointerUp(1, sawToolBtn[0] * k, sawToolBtn[1] * k);
        // Tap stage canvas center to place a patrolling Plasma Sawblade in Slot 1
        game.pointerDown(1, (SCREEN_W * 0.5f), 220f * k);
        game.pointerUp(1, (SCREEN_W * 0.5f), 220f * k);
        assertEquals("SAW brush places a patrolling SawBlade in Slot 1",
                1, game.debugCustomArena().saws.size());
        assertTrue(game.profile.getActiveCustomMap().contains(";S,"));

        assertTrue("Map Editor toolbar exposes SLOT 1..3 button", tapAction("A_ED_SLOT"));
        assertEquals("Tapping SLOT advances to Slot 2 (index 1)", 1, game.profile.customMapSlot);
        assertEquals("Slot 2 starts clean without overwriting Slot 1", 0, game.debugCustomArena().saws.size());
        assertTrue(tapAction("A_ED_SLOT"));
        assertEquals(2, game.profile.customMapSlot);
        assertTrue(tapAction("A_ED_SLOT"));
        assertEquals("Cycling past Slot 3 wraps back to Slot 1 with saved sawblade arena intact",
                0, game.profile.customMapSlot);
        assertEquals("Slot 1 restores its saved SawBlade", 1, game.debugCustomArena().saws.size());
        assertTrue(game.profile.getActiveCustomMap().contains(";S,"));
    }

    @Test
    public void phase16CpuTacticalEvasionAndDailyBountyBout() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter cpuF = game.debugFighter(1);
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;

        // 1. High-tier CPU tactically phantom-dodges an imminent incoming projectile!
        p1.reset(480f, floorY);
        cpuF.reset(800f, floorY);
        p1.spawnT = cpuF.spawnT = 0f;
        p1.cpu = false;
        cpuF.cpu = true;
        cpuF.shield = 10f; // low shield -> CPU prioritizes Phantom Roll evasion!
        game.profile.difficulty = 4; // IMPOSSIBLE
        Projectile incoming = new Projectile(Weapons.SNIPER, 0, 680f, floorY - 8f, 920f, 0f);
        game.debugAddShot(incoming);
        boolean cpuEvaded = false;
        for (int f = 0; f < 8; f++) {
            step(1);
            if (cpuF.evadeT > 0f) {
                cpuEvaded = true;
                break;
            }
        }
        assertTrue("High-tier CPU triggers evasion against imminent incoming Sniper round", cpuEvaded);

        // 2. Daily Bounty bout launches from Trophies modal, pays +150 bonus once per day, & unlocks Bounty Hunter
        boot();
        game.profile.lastBountyDay = -1L;
        game.profile.bountyClears = 0;
        assertTrue(tapAction("A_TROPHIES_TOGGLE"));
        assertTrue(game.debugIsTrophiesOpen());
        int coinsStart = game.profile.coins;
        assertTrue("Trophies modal exposes and launches DAILY BOUNTY button", tapAction("A_DAILY_BOUNTY"));
        assertEquals("Daily Bounty launches Play screen", 5, game.debugScreen());
        for (int r = 0; r < 2; r++) {
            game.debugStartFight();
            game.debugFighter(1).kill(0);
            game.tick(1f / 60f);
            for (int t = 0; t < 320 && game.debugPhase() != 1 && game.debugScreen() != 6; t++) {
                game.tick(1f / 60f);
            }
        }
        assertEquals("Winning Daily Bounty reaches Result screen", 6, game.debugScreen());
        assertEquals(1, game.profile.bountyClears);
        assertTrue("Daily Bounty victory awards +150 bounty bonus on top of match payout",
                game.profile.coins >= coinsStart + 185);
        assertTrue("Clearing a Daily Bounty unlocks Bounty Hunter achievement (index 11)",
                game.profile.isAchievementUnlocked(11));
        int cPreClaim = game.profile.coins;
        assertEquals(180, game.profile.claimAchievement(11));
        assertEquals(cPreClaim + 180, game.profile.coins);

        // Replaying Daily Bounty on the same day awards standard match coins only (no duplicate +150c)
        int coinsBeforeReplay = game.profile.coins;
        assertTrue(tapAction("A_MENU"));
        assertTrue(tapAction("A_TROPHIES_TOGGLE"));
        assertTrue(tapAction("A_DAILY_BOUNTY"));
        for (int r = 0; r < 2; r++) {
            game.debugStartFight();
            game.debugFighter(1).kill(0);
            game.tick(1f / 60f);
            for (int t = 0; t < 320 && game.debugPhase() != 1 && game.debugScreen() != 6; t++) {
                game.tick(1f / 60f);
            }
        }
        assertTrue("Same-day Daily Bounty replay does not double-pay +150c bonus",
                game.profile.coins < coinsBeforeReplay + 150);
    }

    @Test
    public void dedicatedAttackAndSpecialSkillButtonsSeamlessCombatAndCustomIcons() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        assertTrue("1P combat enables dedicated Attack & Skill buttons", game.debugActionBtnsEnabled(0));
        assertFalse("1P combat keeps P2 action cluster disabled", game.debugActionBtnsEnabled(1));

        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false; // keep target deterministic for precision ballistics assertions
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        float k = SCREEN_H / 540f;
        float atkSx = game.debugAtkBtnX(0) * k;
        float atkSy = game.debugAtkBtnY(0) * k;
        float sklSx = game.debugSkillBtnX(0) * k;
        float sklSy = game.debugSkillBtnY(0) * k;

        // 1. Standing-Still Sniper Shot: zero horizontal foot drift at 580px range without touching stick!
        p1.reset(260f, floorY);
        p2.reset(840f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.facing = -1; // facing away initially — smart sightline lock turns & snipes!
        p1.giveWeapon(Weapons.SNIPER);
        p1.cooldown = 0f;
        step(1);
        float startX = p1.x;
        game.pointerDown(2, atkSx, atkSy);
        for (int f = 0; f < 36; f++) {
            step(1);
        }
        game.pointerUp(2, atkSx, atkSy);
        assertEquals("Sniper stays 100% motionless horizontally when firing with Target button",
                startX, p1.x, 0.01f);
        assertEquals("Sniper smart-turns toward distant enemy", 1, p1.facing);
        assertTrue("Standing-still Sniper shot strikes distant enemy (hp=" + p2.health + ")",
                p2.health < 100f);

        // 2. 360-degree Drag-Aim on Target Button + Plasma Gun HUD Screenshot:
        while (game.debugShotCount() > 0) step(1);
        // Stage the target on the arena's own upper ledge and stand the shooter
        // on the floor below-left of it. The drag vector is a fixed ~24 degrees
        // up-right, so the shooter has to sit about 315 px left of the ledge to
        // line up with a target standing on its near end. Both coordinates are
        // read from the map instead of the old fixed 640 / 990 pair.
        float floorTop = Maps.ALL[0].platforms.get(0).r.top;
        Maps.Platform highLedge = null;
        for (Maps.Platform p : Maps.ALL[0].platforms) {
            if (!p.isMoving() && p.r.top < floorTop - 60f && p.r.centerX() > 900f
                    && p.r.width() >= 120f && p.r.height() <= 32f) {
                if (highLedge == null || p.r.top < highLedge.r.top) highLedge = p;
            }
        }
        assertNotNull("arena must expose an upper right ledge for the drag-shot test", highLedge);
        float targetX = highLedge.r.left + 60f;
        float shooterX = targetX - 315f;
        p1.reset(shooterX, floorY);
        p2.reset(targetX, highLedge.r.top - Fighter.FEET);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.LASER_GUN);
        p1.abilityT = 0f;
        p1.cooldown = 0f;
        p1.backGear = 4; // Cyber Jetpack
        p2.backGear = 2; // Archangel Wings
        game.pointerDown(2, atkSx, atkSy);
        game.pointerMove(2, atkSx + 36f * k, atkSy - 16f * k);
        step(3);
        shot("sniper-target-skill-hud");
        assertEquals("360 drag-aim on Target button keeps feet completely planted", shooterX, p1.x, 0.01f);
        assertTrue("360 drag-aim angles weapon diagonally up-right",
                p1.aimX > 0.65f && p1.aimY < -0.25f);
        assertTrue("Plasma Gun fires bolt along dragged sightline without moving",
                game.debugShotCount() >= 1 || p2.health < 100f);
        for (int f = 0; f < 24; f++) {
            step(1);
        }
        assertTrue("Dragged diagonal Plasma shot strikes enemy on upper ledge (hp=" + p2.health + ")",
                p2.health < 100f);
        game.pointerUp(2, atkSx + 36f * k, atkSy - 16f * k);

        // 3. Backpedal Kiting: pull left stick AWAY from chasing foe while holding Target button ->
        // walks backward while shooting forward, and lifting stick does NOT dump Special Skill!
        while (game.debugShotCount() > 0) step(1);
        p1.reset(520f, floorY);
        p2.reset(700f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.PISTOL);
        p1.cooldown = 0f;
        p1.abilityT = 0f;
        game.pointerDown(1, 150f * k, 430f * k);
        game.pointerMove(1, 75f * k, 430f * k); // retreat LEFT
        game.pointerDown(2, atkSx, atkSy);       // fire Target button
        for (int f = 0; f < 16; f++) {
            step(1);
        }
        assertTrue("Backpedal kiting moves fighter away from enemy (x=" + p1.x + ")", p1.x < 495f);
        assertEquals("Backpedal kiting keeps gun aimed forward at chasing enemy", 1, p1.facing);
        assertTrue("Backpedal kiting lands shots on chasing enemy", p2.health < 100f);
        game.pointerUp(1, 75f * k, 430f * k);
        step(1);
        assertEquals("Lifting movement stick during two-thumb combat never wastes Special Skill",
                0f, p1.abilityT, 0.001f);
        game.pointerUp(2, atkSx, atkSy);

        // 4. Dedicated Special Skill Button: Quick Tap, 360 Drag-Aim, & Stationary Hold Auto-Fire!
        while (game.debugShotCount() > 0) step(1);
        p1.reset(320f, floorY);
        p2.reset(740f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.LASER_GUN);
        p1.abilityT = 0f;
        // 4a. Quick tap while standing completely still:
        game.pointerDown(3, sklSx, sklSy);
        step(1);
        game.pointerUp(3, sklSx, sklSy);
        step(1);
        assertEquals("Quick-tapping Special Skill button applies zero walking input", 0f, p1.moveX, 0.001f);
        assertTrue("Quick-tapping Plasma Skill button keeps fighter in place aside from beam recoil",
                Math.abs(p1.x - 320f) < 8f);
        assertTrue("Quick-tapping Plasma Skill button unleashes Plasma Tri-Beam",
                p1.abilityT > 1.0f && game.debugShotCount() >= 3);

        // 4b. 360-degree Drag-Aim on Special Skill button:
        while (game.debugShotCount() > 0) step(1);
        p1.reset(640f, floorY);
        p1.spawnT = 0f;
        p1.giveWeapon(Weapons.LASER_GUN);
        p1.abilityT = 0f;
        game.pointerDown(3, sklSx, sklSy);
        game.pointerMove(3, sklSx - 38f * k, sklSy - 26f * k); // drag up-left
        step(2);
        game.pointerUp(3, sklSx - 38f * k, sklSy - 26f * k);
        step(1);
        assertTrue("360 drag-release on Skill button fires Plasma burst up-left",
                game.debugShotCount() >= 3 && game.debugShot(0).vx < -200f && game.debugShot(0).vy < -100f);

        // 4c. Stationary hold auto-fires the moment cooldown finishes:
        while (game.debugShotCount() > 0) step(1);
        p1.abilityT = 0.06f;
        game.pointerDown(3, sklSx, sklSy);
        for (int f = 0; f < 14; f++) {
            step(1);
        }
        assertTrue("Holding Special Skill button auto-fires as soon as cooldown completes",
                p1.abilityT > 1.0f);
        game.pointerUp(3, sklSx, sklSy);

        // 5. Melee Hand Button + Custom Zero-Text Vector Icon Verification across all 50 Weapons:
        p1.reset(460f, floorY);
        p2.reset(512f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.ENERGY_BLADE);
        p1.cooldown = 0f;
        p1.abilityT = 0f;
        game.pointerDown(2, atkSx, atkSy);
        step(4);
        shot("melee-hand-skill-hud");
        for (int f = 0; f < 8; f++) {
            step(1);
        }
        game.pointerUp(2, atkSx, atkSy);
        assertTrue("Melee Hand button slashes adjacent rival cleanly", p2.health < 100f);

        final int[] textCalls = { 0 };
        final int[] circleCalls = { 0 };
        final int[] rrectCalls = { 0 };
        final int[] hvLines = { 0 };
        android.graphics.Canvas auditCanvas = new android.graphics.Canvas() {
            @Override
            public void drawText(String text, float x, float y, android.graphics.Paint paint) {
                textCalls[0]++;
            }

            @Override
            public void drawCircle(float cx, float cy, float radius, android.graphics.Paint paint) {
                circleCalls[0]++;
            }

            @Override
            public void drawRoundRect(float left, float top, float right, float bottom,
                                      float rx, float ry, android.graphics.Paint paint) {
                rrectCalls[0]++;
            }

            @Override
            public void drawLine(float startX, float startY, float stopX, float stopY,
                                 android.graphics.Paint paint) {
                if (Math.abs(startY - stopY) < 0.01f || Math.abs(startX - stopX) < 0.01f) {
                    hvLines[0]++;
                }
            }
        };
        Painter auditPainter = new Painter(auditCanvas);

        // Ranged weapon Attack glyph = Target (circle + crossed horizontal & vertical lines, 0 text)
        circleCalls[0] = rrectCalls[0] = hvLines[0] = textCalls[0] = 0;
        Weapons.drawAttackGlyph(auditPainter, Weapons.SNIPER, 100f, 100f, 1.5f, false);
        assertEquals("Ranged Attack glyph draws zero text", 0, textCalls[0]);
        assertTrue("Ranged Attack glyph draws target circles & crossed H/V sightlines",
                circleCalls[0] >= 2 && hvLines[0] >= 2 && rrectCalls[0] == 0);

        // Melee weapon Attack glyph = Clenched Hand/Fist (knuckle fingers + palm + thumb, 0 text)
        circleCalls[0] = rrectCalls[0] = hvLines[0] = textCalls[0] = 0;
        Weapons.drawAttackGlyph(auditPainter, Weapons.SWORD, 100f, 100f, 1.5f, false);
        assertEquals("Melee Attack glyph draws zero text", 0, textCalls[0]);
        assertTrue("Melee Attack glyph draws 4-finger clenched hand geometry",
                rrectCalls[0] >= 6);

        // Every one of the 50 weapons renders bespoke Attack & Special Skill vector icons with 0 text!
        textCalls[0] = 0;
        for (int w = 0; w < Weapons.COUNT; w++) {
            Weapons.drawAttackGlyph(auditPainter, w, 100f, 100f, 1.4f, false);
            Weapons.drawAttackGlyph(auditPainter, w, 100f, 100f, 1.4f, true);
            Weapons.drawSkillGlyph(auditPainter, w, 100f, 100f, 1.4f, false);
            Weapons.drawSkillGlyph(auditPainter, w, 100f, 100f, 1.4f, true);
        }
        assertEquals("Zero text labels drawn across all 50 Attack & Special Skill icons", 0, textCalls[0]);

        // 6. Config B is 1P-combat-only: local multiplayer always uses joystick controls.
        game.profile.controlConfig = Profile.CTRL_CONFIG_B;
        game.debugStartMatch(1, 0); // M_LOCAL
        game.debugStartFight();
        assertFalse("2P Local hides the P1 action cluster", game.debugActionBtnsEnabled(0));
        assertFalse("2P Local hides the P2 action cluster", game.debugActionBtnsEnabled(1));
        assertFalse("Config B is inactive in 2P Local", game.debugConfigBActive());
        assertEquals("2P Local does not mutate the saved Config B setting",
                Profile.CTRL_CONFIG_B, game.profile.controlConfig);

        game.debugStartMatch(0, 0); // back to 1P Quick Fight
        assertTrue("1P combat re-enables Config B", game.debugConfigBActive());
        assertTrue("1P combat re-enables the P1 action cluster", game.debugActionBtnsEnabled(0));
        assertFalse("1P combat still hides the P2 action cluster", game.debugActionBtnsEnabled(1));
    }

    @Test
    public void controlConfigurationsAAndBSeparateStickVsButtonCombatAndPersist() {
        // 1. Fresh default Profile starts in Configuration B (Buttons Only for Attack & Special Skills)
        boot();
        assertEquals("Fresh profile defaults to Configuration B (Buttons Only)",
                Profile.CTRL_CONFIG_B, game.profile.controlConfig);
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        assertTrue("Configuration B enables dedicated Attack & Skill buttons",
                game.debugActionBtnsEnabled(0));

        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p2.cpu = false;
        float floorY = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        float k = SCREEN_H / 540f;

        // 2a. Config B with Ranged Weapon (Sniper): moving & releasing joystick NEVER shoots or fires skill!
        p1.reset(420f, floorY);
        p2.reset(760f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p1.giveWeapon(Weapons.SNIPER);
        p1.cooldown = 0f;
        p1.abilityT = 0f;
        game.pointerDown(1, 140f * k, 430f * k);
        game.pointerMove(1, 220f * k, 430f * k); // hold stick full RIGHT
        for (int f = 0; f < 16; f++) {
            step(1);
            assertFalse("Config B joystick never triggers ranged attack", p1.attacking);
        }
        assertTrue("Config B joystick still moves fighter smoothly", p1.x > 450f);
        assertEquals("Config B joystick movement fires zero shots", 0, game.debugShotCount());
        assertEquals("Config B distant enemy untouched while moving stick", 100f, p2.health, 0.001f);
        game.pointerUp(1, 220f * k, 430f * k); // release fully deflected stick while abilityT == 0!
        step(1);
        assertEquals("Config B joystick release NEVER fires Special Skill", 0f, p1.abilityT, 0.001f);

        // 2b. Config B with Melee Blade (Katana): moving, spinning, & flicking stick adjacent to enemy
        // NEVER swings, NEVER stick-whips, and NEVER fires skill!
        p1.reset(500f, floorY);
        p2.reset(542f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.KATANA);
        p1.cooldown = 0f;
        p1.abilityT = 0f;
        game.pointerDown(1, 150f * k, 410f * k);
        for (int i = 0; i < 12; i++) {
            float ang = i * 0.55f;
            game.pointerMove(1, (150f + (float) Math.cos(ang) * 70f) * k,
                    (410f + (float) Math.sin(ang) * 70f) * k);
            step(1);
            assertFalse("Config B joystick rotation never triggers melee attack", p1.attacking);
            assertFalse("Config B joystick rotation never triggers blade whip", p1.whipSwinging());
        }
        assertEquals("Config B adjacent rival takes zero damage from stick movement/rotation",
                100f, p2.health, 0.001f);
        game.pointerUp(1, 220f * k, 410f * k);
        step(1);
        assertEquals("Config B melee stick release NEVER fires Special Skill", 0f, p1.abilityT, 0.001f);

        // 3. Switch to Configuration A in SETTINGS -> persists, hides buttons, & restores 1-stick attack + skill!
        boot();
        assertTrue("Title opens Settings", tapAction("A_SETTINGS"));
        assertTrue("Settings exposes CONFIG A button", tapAction("A_CTRL_CFG_A"));
        assertEquals("Profile switched to CONFIG A", Profile.CTRL_CONFIG_A, game.profile.controlConfig);
        Profile reloadedA = new Profile(RuntimeEnvironment.getApplication());
        assertEquals("CONFIG A persists across app restart", Profile.CTRL_CONFIG_A, reloadedA.controlConfig);

        game.debugStartMatch(0, 0);
        game.debugStartFight();
        assertFalse("CONFIG A hides separate Attack & Skill buttons", game.debugActionBtnsEnabled(0));
        p1 = game.debugFighter(0);
        p2 = game.debugFighter(1);
        p2.cpu = false;
        p1.reset(500f, floorY);
        p2.reset(544f, floorY);
        p1.spawnT = p2.spawnT = 0f;
        p2.health = 100f;
        p1.giveWeapon(Weapons.KATANA);
        p1.cooldown = 0f;
        p1.abilityT = 0f;
        game.pointerDown(1, 140f * k, 430f * k);
        game.pointerMove(1, 220f * k, 430f * k);
        for (int f = 0; f < 12; f++) {
            step(1);
        }
        assertTrue("CONFIG A joystick movement attacks & damages enemy", p2.health < 100f);
        game.pointerUp(1, 220f * k, 430f * k);
        step(1);
        assertTrue("CONFIG A joystick release unleashes Special Skill", p1.abilityT > 0.5f);

        // 4. Switch back to Configuration B in SETTINGS -> persists & re-enables strict Button-Only combat!
        boot();
        assertTrue(tapAction("A_SETTINGS"));
        assertTrue("Settings exposes CONFIG B button", tapAction("A_CTRL_CFG_B"));
        shot("13-settings");
        assertEquals("Profile switched back to CONFIG B", Profile.CTRL_CONFIG_B, game.profile.controlConfig);
        Profile reloadedB = new Profile(RuntimeEnvironment.getApplication());
        assertEquals("CONFIG B persists across app restart", Profile.CTRL_CONFIG_B, reloadedB.controlConfig);
    }

    @Test
    public void developerUnlockShortCodeUnlocksAll50WeaponsWithoutSpendingCoins() {
        boot();
        int startCoins = game.profile.coins;
        assertEquals("Fresh profile starts with only Fists unlocked", 1, game.profile.ownedCount());
        assertFalse("Energy Blade starts locked", game.profile.unlocked(Weapons.ENERGY_BLADE));
        assertFalse("Tesla Cannon starts locked", game.profile.unlocked(Weapons.TESLA_COIL));
        assertFalse("Vortex Blade starts locked", game.profile.unlocked(Weapons.VORTEX_BLADE));

        // 1. Open SETTINGS -> tap ENTER CODE -> keypad modal opens
        assertTrue(tapAction("A_SETTINGS"));
        assertTrue("Settings exposes ENTER CODE button", tapAction("A_DEV_CODE_TOGGLE"));
        assertTrue("Developer code modal is open", game.debugIsDevCodeOpen());

        // 2. Entering a wrong 4-digit code ("1234") does NOT unlock weapons!
        int digitBase = action("A_DEV_CODE_DIGIT_BASE");
        assertTrue(tapAction(digitBase + 1));
        assertTrue(tapAction(digitBase + 2));
        assertTrue(tapAction(digitBase + 3));
        assertTrue(tapAction(digitBase + 4));
        assertEquals("Wrong code leaves weapon unlocks unchanged", 1, game.profile.ownedCount());

        // 3. Partial entry + CLR resets cleanly, then entering "7777" unlocks all 50 weapons!
        assertTrue(tapAction(digitBase + 9));
        assertTrue(tapAction("A_DEV_CODE_CLEAR"));
        assertTrue(tapAction(digitBase + 7));
        assertTrue(tapAction(digitBase + 7));
        assertTrue(tapAction(digitBase + 7));
        assertTrue(tapAction(digitBase + 7));
        shot("dev-unlock-code");

        assertEquals("Short code 7777 unlocks all 50 weapons", Weapons.COUNT, game.profile.ownedCount());
        assertEquals("Short code 7777 spends zero coins", startCoins, game.profile.coins);
        for (int w = 0; w < Weapons.COUNT; w++) {
            assertTrue("Weapon " + Weapons.name(w) + " unlocked", game.profile.unlocked(w));
        }

        // 4. Close modal & verify persistence across app restart + immediate equip in Loadout!
        assertTrue(tapAction("A_DEV_CODE_CLOSE"));
        assertFalse("CLOSE dismisses developer code modal", game.debugIsDevCodeOpen());
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertEquals("All 50 unlocked weapons persist across app restart",
                Weapons.COUNT, reloaded.ownedCount());

        assertTrue(tapAction("A_BACK"));
        assertTrue(tapAction("A_QUICK"));
        assertTrue(tapAction("A_TOGGLE_P1_WEAPONS"));
        // Equip highest-tier weapon (Energy Blade) directly without buying!
        game.profile.starter = Weapons.ENERGY_BLADE;
        assertTrue(tapAction("A_START_MATCH"));
        assertEquals("P1 spawns holding Energy Blade unlocked via dev code",
                Weapons.ENERGY_BLADE, game.debugFighter(0).weapon);
    }

    @Test
    public void diagnosticsRecorderWritesAndExportsJsonl() throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"),
                "duelist-diag-smoke-" + System.nanoTime());
        System.setProperty("duelist.external.dir", dir.getAbsolutePath());
        Context ctx = RuntimeEnvironment.getApplication();
        Diagnostics d = Diagnostics.get();
        d.attach(ctx);

        assertTrue("Diagnostics starts", d.start(ctx, "SMOKE TEST"));
        d.onReport("frames=300 p50=8.2ms p95=17.9ms p99=31.4ms dropped=12 "
                + "gcCountDelta=2 gcTimeDelta=6 battery=78% thermal=0 api=29");
        d.mark("action_cancel");
        File src = d.currentFile();
        assertNotNull("Report file exists", src);
        d.stop();
        assertFalse("Recording stopped", d.isRecording());

        String text = readAll(src);
        assertTrue("Meta line present", text.contains("\"type\":\"meta\""));
        assertTrue("Session recorded", text.contains("\"session\":\"SMOKE TEST\""));
        assertTrue("Percentile parsed", text.contains("\"p95\":17.9"));
        assertTrue("Event recorded", text.contains("\"name\":\"action_cancel\""));
        assertTrue("Stop event recorded", text.contains("\"name\":\"recording_stopped\""));

        File exported = new File(dir, "export.jsonl");
        assertTrue("Report exports", d.copyToFile(exported));
        assertEquals("Exported bytes match", text, readAll(exported));

        // The settings screen exposes the recorder modal.
        boot();
        assertTrue(tapAction("A_SETTINGS"));
        assertTrue(tapAction("A_DIAG_OPEN"));
        assertTrue("Diagnostics modal opens", game.debugIsDiagOpen());
        assertTrue(tapAction("A_DIAG_CLOSE"));
        assertFalse("Diagnostics modal closes", game.debugIsDiagOpen());
    }

    @Test
    public void adaptiveGraphicsQualityRespondsToFrameCost() {
        boot();
        assertEquals("AUTO is the default", Profile.QUALITY_AUTO, game.profile.quality);
        assertEquals("AUTO starts at native resolution", 1f, game.debugRenderScale(), 0.001f);

        for (int i = 0; i < 30; i++) {
            game.noteFrameTime(35_000_000L); // includes any Surface wait
        }
        assertEquals("sustained slow frames lower the internal scale promptly",
                0.82f, game.debugRenderScale(), 0.001f);

        game.profile.quality = Profile.QUALITY_PERFORMANCE;
        assertEquals("PERFORMANCE requests a 0.55 scale at this screen size",
                0.55f, game.debugRenderScale(), 0.001f);
        game.draw(canvas); // must not throw with an offscreen bitmap target
        game.draw(canvas); // target is reused, not reallocated per frame

        game.profile.save();
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertEquals("graphics quality persists across restart",
                Profile.QUALITY_PERFORMANCE, reloaded.quality);
    }

    @Test
    public void renderScaleDoesNotMoveSettingsHitboxes() {
        boot();
        assertTrue(tapAction("A_SETTINGS"));
        game.draw(canvas);
        String full = hitboxSnapshot();

        game.profile.quality = Profile.QUALITY_PERFORMANCE;
        game.draw(canvas);
        String scaled = hitboxSnapshot();
        assertEquals("scaled drawing registers the same hitboxes", full, scaled);
    }

    /** Explicit field values: the headless RectF stub has no value-based toString(). */
    private String hitboxSnapshot() {
        StringBuilder b = new StringBuilder();
        int n = game.debugUiBtnCount();
        b.append(n).append(':');
        for (int i = 0; i < n; i++) {
            android.graphics.RectF r = game.debugUiBtnPixelRect(i);
            b.append(Math.round(r.left)).append(',').append(Math.round(r.top))
                    .append(',').append(Math.round(r.right)).append(',')
                    .append(Math.round(r.bottom)).append(';');
        }
        return b.toString();
    }

    @Test
    public void skillPressDuringHitstunIsBufferedAndFires() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugSuppressPickups();
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.dead = false;
        p.down = false;
        p.spawnT = 0f;
        p.mantleT = 0f;
        p.abilityT = 0f;
        p.hurtT = 0.30f;
        p.burstReady = false; // isolate the ordinary skill from Burst Escape

        float inv = SCREEN_H / 540f;
        float sx = game.debugSkillBtnX(0) * inv;
        float sy = game.debugSkillBtnY(0) * inv;
        game.pointerDown(9, sx, sy);
        game.pointerUp(9, sx, sy);
        assertTrue("a tap while hurt is buffered, not lost", p.queuedSkillT > 0.2f);
        assertTrue("buffering does not silently start the cooldown", p.abilityT <= 0f);

        step(24);
        assertTrue("the buffered skill fires when hitstun ends", p.abilityT > 0f);
        assertTrue("the queue is cleared after firing", p.queuedSkillT <= 0f);
    }

    @Test
    public void combatFeelSettingsPersistAndModalOwnsInput() {
        boot();
        game.profile.feelRealism = true;
        game.profile.feelReadAttacks = true;
        game.profile.feelReduceEffects = false;
        game.profile.save();
        assertTrue(tapAction("A_SETTINGS"));
        assertTrue("combat-feel entry is available", tapAction("A_FEEL_OPEN"));
        assertTrue(tapAction("A_FEEL_REALISM"));
        assertTrue(tapAction("A_FEEL_READ"));
        assertTrue(tapAction("A_FEEL_REDUCE"));
        assertFalse(game.feel.realism);
        assertFalse(game.feel.readAttacks);
        assertTrue(game.feel.reduceEffects);
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertFalse(reloaded.feelRealism);
        assertFalse(reloaded.feelReadAttacks);
        assertTrue(reloaded.feelReduceEffects);
        assertTrue("modal can be closed", tapAction("A_FEEL_CLOSE"));
        game.draw(canvas);
    }

    @Test
    public void feelEffectsRenderWithoutChangingHitGeometry() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p = game.debugFighter(0);
        p.reset(600f, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
        p.giveWeapon(Weapons.SWORD);
        p.spawnT = 0f;
        p.startAttack();
        int active = 0;
        for (int i = 0; i < 35; i++) {
            p.update(1f / 60f, Maps.ALL[0], true, false);
            if (p.meleeActive()) {
                active++;
                assertEquals(p.currentWeaponAngle(), p.visualAngle(), 0f);
                assertEquals(p.tipX(), p.visualTipX(), 0.001f);
                assertEquals(p.tipY(), p.visualTipY(), 0.001f);
            }
        }
        assertTrue("swing crossed a real active hit window", active > 0);
        game.feel.onHit(0, 1, 20f, 1f, -0.2f, Weapons.SWORD, false, false, p.x, p.y);
        game.feel.onKO(1, 0, p.x + 40f, p.y, 1f, 0f, Weapons.SWORD, 5, false, 0.5f);
        game.draw(canvas); // Native Android canvas exercises the actual feel renderer.
        assertTrue("special finish is contextual", game.feel.rareFinish);
    }

    @Test
    public void projectileContactsResolveByTimeOfImpactAcrossWallsBarrelsAndBodies() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        Maps.Arena empty = new Maps.Arena("Order", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        p1.reset(100f, 500f);
        p2.reset(900f, 500f);
        p1.spawnT = p2.spawnT = 0f;
        p1.iframes = p2.iframes = 0f;
        p1.shieldOn = p2.shieldOn = false;

        // Array slot zero is farther away than slot one. List order used to
        // damage the far barrel even though the near barrel was hit first.
        game.debugSpawnBarrel(0, 650f, 516f, 50f);
        game.debugSpawnBarrel(1, 300f, 516f, 50f);
        Projectile barrelShot = new Projectile(Weapons.PISTOL, 0,
                100f, 494f, 1200f, 0f);
        barrelShot.damage = 4f;
        game.debugAddShot(barrelShot);
        game.debugUpdateShots(0.60f);
        assertEquals("near barrel takes the first swept hit", 46f,
                game.debugBarrelHealth(1), 0.01f);
        assertEquals("farther earlier array slot is untouched", 50f,
                game.debugBarrelHealth(0), 0.01f);

        // A platform before a fighter blocks the same fast segment.
        Maps.Arena wallFirst = new Maps.Arena("Wall first", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        wallFirst.add(310f, 390f, 20f, 220f, 0);
        game.debugSetArena(wallFirst);
        game.debugSuppressPickups();
        p2.reset(520f, 500f);
        p2.spawnT = p2.iframes = 0f;
        float health = p2.health;
        Projectile blocked = new Projectile(Weapons.PISTOL, 0,
                100f, 494f, 1200f, 0f);
        blocked.damage = 9f;
        game.debugAddShot(blocked);
        game.debugUpdateShots(0.60f);
        assertEquals("wall contact wins before fighter contact", health, p2.health, 0.001f);

        // Reversing geometry must reverse the result: the body wins before the wall.
        Maps.Arena bodyFirst = new Maps.Arena("Body first", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        bodyFirst.add(610f, 390f, 20f, 220f, 0);
        game.debugSetArena(bodyFirst);
        p2.reset(330f, 500f);
        p2.spawnT = p2.iframes = 0f;
        health = p2.health;
        Projectile direct = new Projectile(Weapons.PISTOL, 0,
                100f, 494f, 1200f, 0f);
        direct.damage = 9f;
        game.debugAddShot(direct);
        game.debugUpdateShots(0.60f);
        assertTrue("fighter contact wins before farther wall", p2.health < health);
    }

    @Test
    public void projectilePayloadPropertiesAreIndependentFromClashBehavior() {
        Projectile acid = new Projectile(Weapons.POTION, 0, 0f, 0f, 1f, 0f);
        acid.elemKind = 0;
        acid.configureClashTraits();
        assertEquals(Weapons.CLASH_VOLATILE, acid.clashBehavior);
        assertEquals(Weapons.IMPACT_ACID, acid.impactProperty);

        Projectile cryo = new Projectile(Weapons.POTION, 0, 0f, 0f, 1f, 0f);
        cryo.elemKind = 1;
        cryo.configureClashTraits();
        assertEquals(Weapons.CLASH_VOLATILE, cryo.clashBehavior);
        assertEquals(Weapons.IMPACT_FROST, cryo.impactProperty);

        Projectile paint = new Projectile(Weapons.PAINT_BRUSH, 0, 0f, 0f, 1f, 0f);
        assertEquals(Weapons.IMPACT_PAINT, paint.impactProperty);
        assertEquals(Weapons.IMPACT_FIRE,
                Weapons.impactProperty(Weapons.FLAMETHROWER, 0));
        assertEquals(Weapons.IMPACT_VOLT,
                Weapons.impactProperty(Weapons.TESLA_COIL, 0));
        assertEquals(Weapons.IMPACT_VOID,
                Weapons.impactProperty(Weapons.SCEPTER, 0));
        assertEquals(Weapons.IMPACT_VOID,
                Weapons.impactProperty(Weapons.PORTAL_GUN, 0));
        assertEquals(Weapons.IMPACT_PLASMA,
                Weapons.impactProperty(Weapons.LASER_GUN, 0));
        assertEquals(Weapons.IMPACT_EXPLOSIVE,
                Weapons.impactProperty(Weapons.ROCKET, 0));
        assertEquals(Weapons.IMPACT_SONIC,
                Weapons.impactProperty(Weapons.BELL, 0));
    }

    @Test
    public void acidFlaskCorrodesInsteadOfApplyingGenericFire() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Acid reaction", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        Fighter source = game.debugFighter(0);
        Fighter target = game.debugFighter(1);
        source.reset(100f, 500f);
        target.reset(400f, 500f);
        source.spawnT = target.spawnT = 0f;
        source.iframes = target.iframes = 0f;
        target.shieldOn = target.shieldHeld = false;

        Projectile flask = new Projectile(Weapons.POTION, 0,
                100f, 494f, 2000f, 0f);
        flask.elemKind = 0;
        flask.configureClashTraits();
        game.debugAddShot(flask);
        game.debugUpdateShots(0.18f);
        assertTrue("acid adheres to the fighter", target.acidT >= 2.3f);
        assertEquals("acid is no longer disguised as thermal burn", 0f, target.burnT, 0f);
        assertEquals(1f, target.acidStrength, 0.001f);
        assertEquals(source.id, target.acidSource);
        for (int i = 0; i < 4; i++) {
            target.applyAcid(2.4f, source.id, target.x, target.y - 8f);
        }
        assertEquals("repeat splashes cap rather than growing without bound",
                1.75f, target.acidStrength, 0.001f);

        float health = target.health;
        source.poise = target.poise = 20f;
        source.poiseT = target.poiseT = 0f;
        source.update(0.50f, empty, true, false);
        target.update(0.50f, empty, true, false);
        assertTrue("corrosion deals gradual damage", target.health < health);
        assertTrue("corrosion slows poise recovery", target.poise > source.poise);
        target.health = 1.2f;
        target.update(1f, empty, true, false);
        assertEquals("corrosion cannot take the final health point", 1f, target.health, 0f);
    }

    @Test
    public void shieldsContainAcidWhileCryoAndPaintUseTheirOwnReactions() {
        Maps.Arena empty = new Maps.Arena("Payload reactions", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        Fighter guarded = game.debugFighter(1);
        game.debugFighter(0).reset(100f, 500f);
        guarded.reset(400f, 500f);
        guarded.spawnT = guarded.iframes = guarded.justGuardT = 0f;
        guarded.shieldHeld = guarded.shieldOn = true;
        float shield = guarded.shield;
        Projectile acid = new Projectile(Weapons.POTION, 0,
                100f, 494f, 2000f, 0f);
        acid.elemKind = 0;
        acid.configureClashTraits();
        game.debugAddShot(acid);
        game.debugUpdateShots(0.18f);
        assertEquals("blocked acid does not adhere to health", 0f, guarded.acidT, 0f);
        assertTrue("acid visibly/mechanically corrodes shield durability", guarded.shield < shield);
        float acidShieldRemaining = guarded.shield;

        guarded.reset(400f, 500f);
        guarded.spawnT = guarded.iframes = guarded.justGuardT = 0f;
        guarded.shieldHeld = guarded.shieldOn = true;
        Projectile blockedCryo = new Projectile(Weapons.POTION, 0,
                100f, 494f, 2000f, 0f);
        blockedCryo.elemKind = 1;
        blockedCryo.configureClashTraits();
        game.debugAddShot(blockedCryo);
        game.debugUpdateShots(0.18f);
        assertEquals("blocked cryo flashes on the guard without coating the body",
                0f, guarded.chillT, 0f);
        assertTrue("acid takes extra guard durability beyond an equal cryo flask",
                acidShieldRemaining < guarded.shield);

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        Fighter target = game.debugFighter(1);
        target.reset(400f, 500f);
        target.spawnT = target.iframes = 0f;
        target.shieldHeld = target.shieldOn = false;
        Projectile cryo = new Projectile(Weapons.POTION, 0,
                100f, 494f, 2000f, 0f);
        cryo.elemKind = 1;
        cryo.configureClashTraits();
        game.debugAddShot(cryo);
        game.debugUpdateShots(0.18f);
        assertTrue(target.chillT > 0f);
        assertEquals(0f, target.acidT, 0f);

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        target = game.debugFighter(1);
        target.reset(400f, 500f);
        target.spawnT = target.iframes = 0f;
        target.shieldHeld = target.shieldOn = false;
        Projectile paint = new Projectile(Weapons.PAINT_BRUSH, 0,
                100f, 494f, 2000f, 0f);
        game.debugAddShot(paint);
        game.debugUpdateShots(0.18f);
        assertTrue("paint remains attached as paint", target.paintT > 0f);
        assertEquals("paint no longer pretends to be frost", 0f, target.chillT, 0f);
    }

    @Test
    public void vitalityElixirCleansesAttachedWeaponProperties() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter fighter = game.debugFighter(0);
        fighter.reset(400f, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
        fighter.spawnT = fighter.hurtT = fighter.abilityT = 0f;
        fighter.applyAcid(2.4f, 1, fighter.x, fighter.y);
        fighter.burnT = fighter.chillT = 1f;
        fighter.applyPaint(2f, 0xFFFF2E63, fighter.x, fighter.y);
        fighter.voltFxT = fighter.voidFxT = fighter.plasmaFxT = 0.4f;
        fighter.sootT = fighter.sonicFxT = 0.5f;
        fighter.giveWeapon(Weapons.POTION);
        fighter.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals(0f, fighter.acidT, 0f);
        assertEquals(0f, fighter.burnT, 0f);
        assertEquals(0f, fighter.chillT, 0f);
        assertEquals(0f, fighter.paintT, 0f);
        assertEquals(0f, fighter.voltFxT, 0f);
        assertEquals(0f, fighter.voidFxT, 0f);
        assertEquals(0f, fighter.plasmaFxT, 0f);
        assertEquals(0f, fighter.sootT, 0f);
        assertEquals(0f, fighter.sonicFxT, 0f);
        assertEquals(-1, fighter.acidSource);
    }

    @Test
    public void attachedPropertyEffectsRenderOnStandingAndRagdollBodies() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter fighter = game.debugFighter(1);
        fighter.reset(700f, Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET);
        fighter.spawnT = 0f;
        fighter.ensureBody();
        fighter.applyAcid(2.4f, 0, fighter.x, fighter.y - 8f);
        fighter.burnT = 1.2f;
        fighter.chillT = 0.8f;
        fighter.applyPaint(2f, 0xFFFF2E63, fighter.x, fighter.y);
        fighter.voltFxT = fighter.voidFxT = fighter.plasmaFxT = 0.4f;
        fighter.sootT = fighter.sonicFxT = 0.5f;
        game.draw(canvas);
        fighter.kill(220f);
        game.draw(canvas);
        assertNotNull(fighter.body);
    }

    @Test
    public void weaponPropertyReactionShowcaseRenders() {
        boot();
        game.debugStartMatch(Game.M_PARTY, 0);
        game.debugStartFight();
        float floor = Maps.ALL[0].platforms.get(0).r.top - Fighter.FEET;
        for (int i = 0; i < 4; i++) {
            Fighter f = game.debugFighter(i);
            f.reset(360f + i * 170f, floor);
            f.spawnT = 0f;
            f.ensureBody();
        }
        Fighter acid = game.debugFighter(0);
        acid.applyAcid(2.4f, 1, acid.x, acid.y - 8f);
        Fighter frost = game.debugFighter(1);
        frost.chillT = 2.2f;
        frost.markPropertyHit(frost.x, frost.y - 12f);
        Fighter paint = game.debugFighter(2);
        paint.applyPaint(2.5f, 0xFFFFD166, paint.x, paint.y - 5f);
        Fighter energy = game.debugFighter(3);
        energy.voltFxT = 0.42f;
        energy.markPropertyHit(energy.x, energy.y - 8f);
        game.tick(1f / 60f); // frame the deliberately repositioned four-fighter lineup
        shot("weapon-property-reactions");
    }

    @Test
    public void projectileClashMetadataCoversNormalSkillAndReadableClasses() {
        Projectile pistol = new Projectile(Weapons.PISTOL, 0, 0f, 0f, 1f, 0f);
        assertEquals(2, pistol.clashPower);
        assertEquals(Weapons.CLASH_SOLID, pistol.clashBehavior);
        pistol.skillShot = true;
        pistol.configureClashTraits();
        assertEquals("skill shots gain one class", 3, pistol.clashPower);

        Projectile rocket = new Projectile(Weapons.ROCKET, 0, 0f, 0f, 1f, 0f);
        rocket.skillShot = true;
        rocket.configureClashTraits();
        assertEquals("skill bonus is capped", 4, rocket.clashPower);
        assertEquals(Weapons.CLASH_VOLATILE, rocket.clashBehavior);
        assertEquals("SIEGE VOLATILE", Weapons.clashLabel(Weapons.ROCKET));
        assertEquals("PHASING", Weapons.clashLabel(Weapons.TESLA_COIL));
    }

    @Test
    public void skillSpawnCarriesClashAdvantage() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Fighter fighter = game.debugFighter(0);
        fighter.giveWeapon(Weapons.PAINT_BRUSH);
        fighter.spawnT = fighter.hurtT = fighter.abilityT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        assertEquals(1, game.debugShotCount());
        Projectile wave = game.debugShot(0);
        assertTrue(wave.skillShot);
        assertEquals("LIGHT paint becomes STANDARD as a skill", 2, wave.clashPower);

        fighter.giveWeapon(Weapons.SCEPTER);
        fighter.abilityT = fighter.hurtT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        Projectile singularity = game.debugShot(1);
        assertTrue(singularity.skillShot);
        assertEquals(4, singularity.clashPower);

        fighter.giveWeapon(Weapons.SNIPER);
        fighter.abilityT = fighter.hurtT = 0f;
        assertTrue(game.debugUseAbility(0, 1f, 0f));
        Projectile deadeye = game.debugShot(2);
        assertTrue(deadeye.skillShot);
        assertEquals("HEAVY sniper becomes SIEGE as a skill", 4, deadeye.clashPower);
    }

    @Test
    public void hostileProjectileClashesUseRelativeSweepsAndPowerSubtraction() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Clash sweep", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);

        // Endpoints do not overlap: only relative swept motion sees this impact.
        Projectile left = new Projectile(Weapons.PISTOL, 0, 100f, 200f, 2000f, 0f);
        Projectile right = new Projectile(Weapons.PISTOL, 1, 500f, 200f, -2000f, 0f);
        game.debugAddShot(left);
        game.debugAddShot(right);
        game.debugUpdateShots(0.15f);
        assertEquals("equal classes neutralize both", 0, game.debugShotCount());

        Projectile heavy = new Projectile(Weapons.ROCKET, 0, 100f, 200f, 2000f, 0f);
        Projectile standard = new Projectile(Weapons.PISTOL, 1, 500f, 200f, -2000f, 0f);
        float originalDamage = heavy.damage;
        game.debugAddShot(heavy);
        game.debugAddShot(standard);
        game.debugUpdateShots(0.15f);
        assertEquals(1, game.debugShotCount());
        assertTrue(game.debugShot(0) == heavy);
        assertEquals("SIEGE spends two power on STANDARD", 2, heavy.clashPower);
        assertEquals("damage loses 15% per consumed power",
                originalDamage * 0.70f, heavy.damage, 0.001f);
    }

    @Test
    public void friendlyAndPhasingProjectilesPassWhileFireAndFrostMakeSteam() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Clash exceptions", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        game.debugFighter(1).team = game.debugFighter(0).team;

        Projectile friendlyA = new Projectile(Weapons.PISTOL, 0, 100f, 180f, 2000f, 0f);
        Projectile friendlyB = new Projectile(Weapons.PISTOL, 1, 500f, 180f, -2000f, 0f);
        game.debugAddShot(friendlyA);
        game.debugAddShot(friendlyB);
        game.debugUpdateShots(0.15f);
        assertEquals("same-team shots never clash", 2, game.debugShotCount());

        // Use a fresh game because the two friendly shots intentionally remain alive.
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile flame = new Projectile(Weapons.FLAMETHROWER, 0,
                100f, 200f, 2000f, 0f);
        Projectile bullet = new Projectile(Weapons.PISTOL, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(flame);
        game.debugAddShot(bullet);
        game.debugUpdateShots(0.15f);
        assertEquals("Pyro phases through ordinary shots", 2, game.debugShotCount());

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile fire = new Projectile(Weapons.FLAMETHROWER, 0,
                100f, 200f, 2000f, 0f);
        Projectile frost = new Projectile(Weapons.ICE_STAFF, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(fire);
        game.debugAddShot(frost);
        game.debugUpdateShots(0.15f);
        assertEquals("fire/frost opposition overrides phasing and power", 0,
                game.debugShotCount());
    }

    @Test
    public void volatileInterceptionFizzlesEarlyAndCounterDetonatesWhenArmed() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Volatile clash", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        Fighter originalOwner = game.debugFighter(0);
        Fighter interceptor = game.debugFighter(1);
        originalOwner.reset(300f, 280f);
        interceptor.reset(900f, 500f);
        originalOwner.spawnT = interceptor.spawnT = 0f;
        originalOwner.iframes = interceptor.iframes = 0f;

        Projectile earlyBomb = new Projectile(Weapons.BOMB, 0,
                100f, 200f, 2000f, 0f);
        Projectile siege = new Projectile(Weapons.ROCKET, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(earlyBomb);
        game.debugAddShot(siege);
        float health = originalOwner.health;
        game.debugUpdateShots(0.10f);
        assertEquals("pre-arm payload simply fizzles", health, originalOwner.health, 0.001f);
        assertEquals(1, game.debugShotCount());

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        originalOwner = game.debugFighter(0);
        interceptor = game.debugFighter(1);
        originalOwner.reset(300f, 280f);
        interceptor.reset(900f, 500f);
        originalOwner.spawnT = interceptor.spawnT = 0f;
        originalOwner.iframes = interceptor.iframes = 0f;
        Projectile armedBomb = new Projectile(Weapons.BOMB, 0,
                100f, 200f, 2000f, 0f);
        armedBomb.timer = 0.30f;
        siege = new Projectile(Weapons.ROCKET, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(armedBomb);
        game.debugAddShot(siege);
        health = originalOwner.health;
        float interceptorHealth = interceptor.health;
        game.debugUpdateShots(0.10f);
        assertTrue("armed counter-blast remains hazardous to the payload team",
                originalOwner.health < health);
        assertEquals("interceptor's team receives counter-credit immunity",
                interceptorHealth, interceptor.health, 0.001f);
    }

    @Test
    public void piercingWinnerContinuesAfterSpendingClashPower() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Piercing clash", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile sniper = new Projectile(Weapons.SNIPER, 0,
                100f, 200f, 2000f, 0f);
        Projectile lightBolt = new Projectile(Weapons.WAND, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(sniper);
        game.debugAddShot(lightBolt);
        game.debugUpdateShots(0.15f);
        assertEquals(1, game.debugShotCount());
        assertTrue(game.debugShot(0) == sniper);
        assertEquals(Weapons.CLASH_PIERCING, sniper.clashBehavior);
        assertEquals("HEAVY piercer continues after consuming LIGHT", 2, sniper.clashPower);
    }

    @Test
    public void returningAndTetheredShotsRetractInsteadOfDisappearing() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Return clash", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);

        Projectile boomerang = new Projectile(Weapons.BOOMERANG, 0,
                100f, 200f, 2000f, 0f);
        Projectile rocket = new Projectile(Weapons.ROCKET, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(boomerang);
        game.debugAddShot(rocket);
        game.debugUpdateShots(0.10f);
        assertTrue(boomerang.returning);
        assertFalse(boomerang.dead);
        assertEquals(0f, boomerang.damage, 0f);

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile hook = new Projectile(Weapons.CHAIN_HOOK, 0,
                100f, 200f, 2000f, 0f);
        Projectile equalRocket = new Projectile(Weapons.ROCKET, 1,
                500f, 200f, -2000f, 0f);
        game.debugAddShot(hook);
        game.debugAddShot(equalRocket);
        game.debugUpdateShots(0.10f);
        assertTrue(hook.returning);
        assertFalse(hook.dead);
        assertEquals("equal pre-arm rocket fizzles while tether retracts", 1,
                game.debugShotCount());
    }

    @Test
    public void projectileClashesRespectEarlierWorldEventsAndVoidCanBeOverloaded() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena wallFirst = new Maps.Arena("Clash order", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        wallFirst.add(290f, 120f, 20f, 180f, 0);
        game.debugSetArena(wallFirst);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile wallBound = new Projectile(Weapons.PISTOL, 0,
                100f, 200f, 2000f, 0f);
        Projectile laterOpponent = new Projectile(Weapons.PISTOL, 1,
                500f, 200f, -500f, 0f);
        game.debugAddShot(wallBound);
        game.debugAddShot(laterOpponent);
        game.debugUpdateShots(0.20f);
        assertTrue("earlier wall prevents a later pair clash", laterOpponent.clashPower > 0);
        assertEquals(1, game.debugShotCount());

        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Void overload", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        game.debugFighter(0).reset(100f, 500f);
        game.debugFighter(1).reset(900f, 500f);
        Projectile voidOrb = new Projectile(Weapons.SCEPTER, 0,
                100f, 200f, 2000f, 0f);
        Projectile firstRound = new Projectile(Weapons.PISTOL, 1,
                350f, 200f, -2000f, 0f);
        Projectile secondRound = new Projectile(Weapons.PISTOL, 1,
                600f, 200f, -2000f, 0f);
        game.debugAddShot(voidOrb);
        game.debugAddShot(firstRound);
        game.debugAddShot(secondRound);
        game.debugUpdateShots(0.20f);
        assertEquals("Void absorbs one STANDARD shot then collapses under the next", 0,
                game.debugShotCount());
    }

    @Test
    public void barrelMeleeHitIdentitySurvivesOverlappingFighterSwings() {
        boot();
        game.debugStartMatch(0, 0);
        game.debugStartFight();
        Maps.Arena empty = new Maps.Arena("Swing ids", 0, 0, 0, 0, 0,
                1000f, 700f, 100f, 900f, 560f);
        game.debugSetArena(empty);
        game.debugSuppressPickups();
        Fighter p1 = game.debugFighter(0);
        Fighter p2 = game.debugFighter(1);
        p1.reset(260f, 500f);
        p2.reset(800f, 500f);
        p1.giveWeapon(Weapons.SWORD);
        p2.giveWeapon(Weapons.SWORD);
        p1.aimX = p2.aimX = 1f;
        p1.aimY = p2.aimY = 0f;
        p1.facing = p2.facing = 1;
        p1.startAttack();
        p1.attackT = p1.attackDur * 0.5f;
        float barrelX = (p1.handX() + p1.tipX()) * 0.5f;
        float barrelY = (p1.handY() + p1.tipY()) * 0.5f + 22f;
        game.debugSpawnBarrel(0, barrelX, barrelY, 100f);

        game.debugCheckBarrelMelee(p1);
        float afterFirst = game.debugBarrelHealth(0);
        game.debugCheckBarrelMelee(p1);
        assertEquals("one attack cannot hit a barrel twice", afterFirst,
                game.debugBarrelHealth(0), 0.001f);

        // Keep another fighter in an active window while P1 starts a new swing.
        // The old global-idle reset never cleared P1's reusable tag here.
        p1.attacking = false;
        p2.startAttack();
        p2.attackT = p2.attackDur * 0.5f;
        game.debugUpdateStageInteractives(0f);
        p1.startAttack();
        p1.attackT = p1.attackDur * 0.5f;
        game.debugCheckBarrelMelee(p1);
        assertTrue("a later P1 swing still hits while P2 overlaps",
                game.debugBarrelHealth(0) < afterFirst);
    }

    @Test
    public void rivalryRecordsPersistPerWeaponAndDifficulty() {
        Context ctx = RuntimeEnvironment.getApplication();
        Profile profile = new Profile(ctx);
        profile.resetRivalry();
        profile.save();
        profile.recordRivalResult(Weapons.BOW, 1, false);
        profile.recordRivalResult(Weapons.BOW, 1, false);
        profile.recordRivalResult(Weapons.SWORD, 1, true);
        profile.recordRivalResult(Weapons.BOW, 2, true);
        profile.save();
        Profile reloaded = new Profile(ctx);
        assertEquals(2, reloaded.rivalLosses(Weapons.BOW, 1));
        assertEquals(0, reloaded.rivalWins(Weapons.BOW, 1));
        assertEquals(1, reloaded.rivalWins(Weapons.SWORD, 1));
        assertEquals(1, reloaded.rivalWins(Weapons.BOW, 2));
        reloaded.resetRivalry();
        reloaded.save();
        assertEquals(0, new Profile(ctx).rivalLosses(Weapons.BOW, 1));
    }

    private static String readAll(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

}
