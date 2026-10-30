package com.arena.duelist;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Rendering/interaction regressions for the 0.4.6 arcade UI refresh. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class UiPolishTest {
    private static final int[][] SIZES = {
            {2280, 1080}, {1600, 720}, {1280, 720},
            {800, 480}, {720, 720}, {640, 360}
    };
    private static final Game.Host HOST = new Game.Host() {
        public void announce(String s) { }
        public void setBright(boolean b) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
    };

    /** Records the text at the point of draw, including the real Paint width. */
    private static final class Label {
        final String text;
        final float x, y, size, width;
        final Paint.Align align;
        Label(String text, float x, float y, Paint paint) {
            this.text = text;
            this.x = x;
            this.y = y;
            size = paint.getTextSize();
            width = paint.measureText(text);
            align = paint.getTextAlign();
        }
        float left() { return x - (align == Paint.Align.RIGHT ? width : align == Paint.Align.CENTER ? width / 2f : 0f); }
        float right() { return left() + width; }
        @Override public String toString() { return text + " x=" + x + " y=" + y + " width=" + width; }
    }

    private static final class TextCanvas extends Canvas {
        final List<Label> labels = new ArrayList<Label>();
        TextCanvas() { super(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)); }
        @Override public void drawText(String text, float x, float y, Paint paint) {
            if (text != null && !text.isEmpty()) labels.add(new Label(text, x, y, paint));
        }
        @Override public void drawText(CharSequence text, int start, int end, float x, float y, Paint paint) {
            if (text != null && end > start) labels.add(new Label(text.subSequence(start, end).toString(), x, y, paint));
        }
        Label find(String text) {
            for (Label l : labels) if (l.text.equals(text)) return l;
            return null;
        }
    }

    private static int action(String name) throws Exception {
        Field f = Game.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(null);
    }
    private static void act(Game g, int action) throws Exception {
        Method m = Game.class.getDeclaredMethod("act", int.class);
        m.setAccessible(true);
        m.invoke(g, action);
    }
    private static Game boot(int w, int h) {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("duelist", Context.MODE_PRIVATE).edit().clear().commit();
        Game g = new Game(c, HOST);
        g.resize(w, h);
        g.profile.quality = Profile.QUALITY_HIGH;
        g.profile.sound = false;
        g.profile.voice = false;
        return g;
    }
    private static void tap(Game g, TextCanvas c, int action, int height) {
        g.draw(c);
        float[] xy = g.debugBtnCenter(action);
        assertNotNull("missing button " + action, xy);
        float scale = height / 540f;
        g.pointerDown(1, xy[0] * scale, xy[1] * scale);
        g.pointerUp(1, xy[0] * scale, xy[1] * scale);
    }

    @Test public void titleNamesAndUtilityCaptionsStayDiscoverableAcrossSizes() throws Exception {
        String[] tops = {"BOMB", "CROWN", "SUMO", "PARTY", "BOSS", "FOOTBALL", "FOOTBALL", "ARMS"};
        String[] bottoms = {"TAG", "RUSH", "KO-OUT", "ARENA", "TOURNAMENT", "1 PLAYER", "2 PLAYERS", "RACE"};
        String[] actions = {"A_BOMBTAG", "A_CROWN", "A_KOOUT", "A_PARTY", "A_BOSS", "A_FOOTBALL_CPU", "A_FOOTBALL_LOCAL", "A_GUNGAME"};
        for (int[] size : SIZES) {
            Game g = boot(size[0], size[1]);
            TextCanvas c = new TextCanvas();
            g.draw(c);
            for (int i = 0; i < tops.length; i++) {
                float[] xy = g.debugBtnCenter(action(actions[i]));
                assertNotNull("missing tap target for " + actions[i], xy);
                Label top = null, bottom = null;
                for (Label label : c.labels) {
                    if (Math.abs(label.x - xy[0]) > 2f || Math.abs(label.y - xy[1]) > 17f) continue;
                    if (label.text.equals(tops[i])) top = label;
                    if (label.text.equals(bottoms[i])) bottom = label;
                }
                assertNotNull("missing top of " + actions[i], top);
                assertNotNull("missing bottom of " + actions[i], bottom);
                assertTrue("title chip text too small", top.size >= 9f && bottom.size >= 9f);
            }
            assertNotNull(c.find("SETTINGS"));
            assertNotNull(c.find("HELP"));
            assertNotNull(c.find("REWARDS"));
            assertNotNull(c.find("CHARACTERS"));
            tap(g, c, action("A_QUICK"), size[1]);
            assertEquals("1 PLAYER still opens the lobby", 8, g.debugScreen());
            g.draw(c);
            assertNotNull(g.debugBtnCenter(Game.A_P1_CHARACTER_NEXT));
            assertNotNull(g.debugBtnCenter(Game.A_MATCH_PACE));
        }
    }

    @Test public void guideHasReadableGroupedCopyAndCorrectControlScope() throws Exception {
        for (int[] size : SIZES) {
            Game g = boot(size[0], size[1]);
            TextCanvas c = new TextCanvas();
            act(g, action("A_HOW"));
            g.draw(c);
            assertNotNull(c.find("01  MOVE & DEFEND"));
            assertNotNull(c.find("02  CONTROL CONFIGS"));
            assertNotNull(c.find("03  ATTACK & SKILL"));
            assertNotNull(c.find("ATTACK: hand or target icon."));
            assertNotNull(c.find("SKILL is the gold-ring icon."));
            assertNotNull(c.find("Shots: LIGHT to SIEGE."));
            assertNotNull(c.find("Equal cancels; stronger wins."));
            assertNotNull(c.find("Cards show shot behavior."));
            assertNotNull(c.find("04  MODES & ARENAS"));
            assertNotNull(c.find("B works in 1P combat only."));
            assertNotNull(c.find("2+ humans use Config A."));
            assertNotNull(c.find("Football also uses Config A."));
            assertNotNull(c.find("CROWN: hold for 12 seconds."));
            float vw = size[0] / (size[1] / 540f);
            float margin = Math.max(40f, (vw - 1040f) * 0.5f);
            float cardW = (vw - 2f * margin - 14f) * 0.5f;
            float rightX = margin + cardW + 14f;
            int lines = 0;
            for (Label l : c.labels) {
                if (l.y < 115f || l.y > 438f || l.x < margin || l.x > vw - margin) continue;
                float cardX = l.x < rightX ? margin : rightX;
                assertTrue("guide text leaves its card: " + l, l.left() >= cardX - 0.3f
                        && l.right() <= cardX + cardW - 10f + 0.3f);
                assertTrue("guide line is too small: " + l, l.size >= 10f);
                lines++;
            }
            assertTrue("guide should contain all four groups", lines >= 30);
        }
    }

    @Test public void settingsShowOnOffAndStillToggleTheSameSavedRule() throws Exception {
        for (int[] size : SIZES) {
            Game g = boot(size[0], size[1]);
            TextCanvas c = new TextCanvas();
            tap(g, c, action("A_SETTINGS"), size[1]);
            c.labels.clear();
            g.draw(c);
            assertNotNull(c.find("RULES & AUDIO"));
            assertNotNull(c.find("ON"));
            assertNotNull(c.find("OFF"));
            boolean old = g.profile.gravity;
            tap(g, c, action("A_GRAVITY"), size[1]);
            assertEquals(!old, g.profile.gravity);
            assertEquals(g.profile.gravity, new Profile(RuntimeEnvironment.getApplication()).gravity);
            assertEquals(Profile.CTRL_CONFIG_B, g.profile.controlConfig);
        }
    }

    @Test public void hudTextFitsItsLanesInEveryModeAndForAllWeapons() throws Exception {
        Method drawHud = Game.class.getDeclaredMethod("drawHud", Painter.class);
        drawHud.setAccessible(true);
        Field round = Game.class.getDeclaredField("roundClock"); round.setAccessible(true);
        Field match = Game.class.getDeclaredField("matchClock"); match.setAccessible(true);
        int samples = 0;
        for (int[] size : SIZES) {
            float vw = size[0] / (size[1] / 540f);
            Game g = boot(size[0], size[1]);
            TextCanvas c = new TextCanvas();
            Painter p = new Painter(c);
            for (int mode = 0; mode <= 10; mode++) {
                if (mode == Game.M_PARTY) g.debugConfigureParty(0, 4);
                g.debugStartMatch(mode, 0);
                g.debugStartFight();
                float beforeRound = round.getFloat(g), beforeMatch = match.getFloat(g);
                float side = mode == Game.M_PARTY ? Math.min(220f, vw * 0.24f) : Math.min(260f, vw * 0.26f);
                float edge = mode == Game.M_PARTY ? 18f : 20f;
                float centerW = Math.min(300f, vw - 2f * (side + 32f));
                float centerL = (vw - centerW) * 0.5f + 10f;
                float centerR = (vw + centerW) * 0.5f - 10f;
                for (int weapon = 0; weapon < Weapons.COUNT; weapon++) {
                    for (int i = 0; i < g.debugActiveFighterCount(); i++) {
                        Fighter f = g.debugFighter(i);
                        f.weapon = weapon;
                        f.ammo = 123;
                        f.reloadT = weapon % 2 == 0 ? 1f : 0f;
                    }
                    c.labels.clear();
                    drawHud.invoke(g, p);
                    int left = 0, middle = 0, right = 0;
                    List<Label> leftTop = new ArrayList<Label>();
                    List<Label> rightTop = new ArrayList<Label>();
                    for (Label l : c.labels) {
                        if (l.y < 0f || l.y > 76f) continue; // modifier/effects are below the HUD
                        boolean inLeft = l.left() >= edge - 0.5f && l.right() <= edge + side + 0.5f;
                        boolean inRight = l.left() >= vw - edge - side - 0.5f && l.right() <= vw - edge + 0.5f;
                        boolean inMiddle = l.left() >= centerL - 0.5f && l.right() <= centerR + 0.5f;
                        assertTrue("HUD lane overflow mode=" + mode + " size=" + size[0] + "x" + size[1] + " " + l,
                                inLeft || inMiddle || inRight);
                        if (inLeft) { left++; if (Math.abs(l.y - 18f) < 0.1f) leftTop.add(l); }
                        if (inRight) { right++; if (Math.abs(l.y - 18f) < 0.1f) rightTop.add(l); }
                        if (inMiddle) middle++;
                    }
                    assertTrue("left fighter panel", left >= 2);
                    assertTrue("center clock and score", middle >= 2);
                    assertTrue("right fighter panel", right >= 2);
                    if (mode != Game.M_PARTY && mode != 4 && mode != 5) {
                        assertEquals("name and ammo on left", 2, leftTop.size());
                        assertEquals("name and ammo on right", 2, rightTop.size());
                        assertSeparate(leftTop);
                        assertSeparate(rightTop);
                    }
                    samples++;
                }
                assertEquals("drawing cannot advance the round", beforeRound, round.getFloat(g), 0f);
                assertEquals("drawing cannot advance the match", beforeMatch, match.getFloat(g), 0f);
            }
        }
        assertEquals(SIZES.length * 11 * Weapons.COUNT, samples);
    }

    private static void assertSeparate(List<Label> labels) {
        Label a = labels.get(0), b = labels.get(1);
        assertTrue("name overlaps ammo: " + a + " / " + b,
                a.right() <= b.left() + 0.5f || b.right() <= a.left() + 0.5f);
    }
}
