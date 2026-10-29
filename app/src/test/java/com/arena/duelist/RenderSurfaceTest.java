package com.arena.duelist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Native-Skia bitmap checks; a real SurfaceView/compositor still needs device testing. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class RenderSurfaceTest {
    private static final int VIEW_W = 1600;
    private static final int VIEW_H = 720;

    private Game game() {
        Game g = new Game(RuntimeEnvironment.getApplication(), new Game.Host() {
            public void announce(String text) { }
            public void setBright(boolean on) { }
            public void vibrate(int ms) { }
            public void sfx(int id) { }
        });
        g.resize(VIEW_W, VIEW_H);
        return g;
    }

    private void tap(Game g, int action) {
        float[] p = g.debugBtnCenter(action);
        assertNotNull("button " + action, p);
        float viewPixelsPerUnit = VIEW_H / 540f;
        g.pointerDown(9, p[0] * viewPixelsPerUnit, p[1] * viewPixelsPerUnit);
        g.pointerUp(9, p[0] * viewPixelsPerUnit, p[1] * viewPixelsPerUnit);
    }

    private void assertCovered(Bitmap bitmap) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        assertEquals(255, bitmap.getPixel(0, 0) >>> 24);
        assertEquals(255, bitmap.getPixel(w - 1, 0) >>> 24);
        assertEquals(255, bitmap.getPixel(0, h - 1) >>> 24);
        assertEquals(255, bitmap.getPixel(w - 1, h - 1) >>> 24);
        assertTrue("scene fills the left half, not just the clear color",
                bitmap.getPixel(w / 4, h / 2) != 0xFF0B0F17);
        assertTrue("scene fills the right half, not just the clear color",
                bitmap.getPixel(w * 3 / 4, h / 2) != 0xFF0B0F17);
    }

    @Test
    public void reducedSurfaceCoversBufferAndAcceptsViewCoordinateTaps() {
        Game g = game();
        g.profile.quality = Profile.QUALITY_PERFORMANCE;
        Bitmap small = Bitmap.createBitmap(880, 396, Bitmap.Config.ARGB_8888);
        Canvas surface = new Canvas(small);
        g.drawToSurface(surface);
        assertCovered(small);
        tap(g, 5); // Settings
        g.drawToSurface(surface);
        tap(g, 930); // Combat Feel
        g.drawToSurface(surface);
        assertNotNull("modal rendered after tapping at full view coordinates", g.debugBtnCenter(934));
        boolean before = g.profile.feelReduceEffects;
        tap(g, 934);
        assertTrue("touch reaches the modal toggle", g.profile.feelReduceEffects != before);
        g.drawToSurface(surface);
        assertCovered(small);
    }

    @Test
    public void distinctSceneryFamiliesRasterizeInBothQualityModes() throws Exception {
        long previous = 0;
        for (int map : new int[] { 0, 2, 3, 6 }) { // city, lava, sky, orbital
            for (int quality : new int[] { Profile.QUALITY_HIGH, Profile.QUALITY_PERFORMANCE }) {
                Game g = game();
                g.debugStartMatch(1, map);
                g.debugStartFight();
                g.profile.quality = quality;
                Bitmap bitmap = Bitmap.createBitmap(1200, 540, Bitmap.Config.ARGB_8888);
                java.lang.reflect.Method method = Game.class.getDeclaredMethod("drawBackdrop", Painter.class);
                method.setAccessible(true);
                method.invoke(g, new Painter(new Canvas(bitmap)));
                int painted = 0;
                long signature = 17;
                for (int y = 110; y < 370; y += 6) {
                    for (int x = 0; x < 1200; x += 6) {
                        int pixel = bitmap.getPixel(x, y);
                        if ((pixel >>> 24) != 0) painted++;
                        signature = 31 * signature + pixel;
                    }
                }
                assertTrue("scenery is visible for map " + map + " quality " + quality, painted > 25);
                if (quality == Profile.QUALITY_HIGH) {
                    if (previous != 0) assertTrue("scenery families must look different", previous != signature);
                    previous = signature;
                }
            }
        }
    }

    @Test
    public void expandedWingPadDrawsWhenOnCamera() throws Exception {
        Game g = game();
        g.debugStartMatch(1, 0);
        g.debugStartFight();
        Maps.JumpPad pad = Maps.ALL[0].pads.get(Maps.ALL[0].pads.size() - 2);
        for (String name : new String[] { "camX", "camY", "zoom" }) {
            java.lang.reflect.Field field = Game.class.getDeclaredField(name);
            field.setAccessible(true);
            field.setFloat(g, name.equals("camX") ? pad.x - 200f : name.equals("camY") ? pad.y - 250f : 1f);
        }
        Bitmap bitmap = Bitmap.createBitmap(1200, 540, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(-(pad.x - 200f), -(pad.y - 250f));
        java.lang.reflect.Method method = Game.class.getDeclaredMethod("drawArena", Painter.class);
        method.setAccessible(true);
        method.invoke(g, new Painter(canvas));
        assertEquals("the culling pass must not erase a visible wing pad", 0xFF39ECFF,
                bitmap.getPixel(200, 247));
    }

    @Test
    public void surfaceSizeTransitionsAndBitmapFallbackCoverEveryFrame() {
        Game g = game();
        g.profile.quality = Profile.QUALITY_PERFORMANCE;
        Bitmap full = Bitmap.createBitmap(VIEW_W, VIEW_H, Bitmap.Config.ARGB_8888);
        Bitmap small = Bitmap.createBitmap(880, 396, Bitmap.Config.ARGB_8888);
        // OEM ignores / has not yet applied setFixedSize: old fallback remains usable.
        g.drawToSurface(new Canvas(full));
        assertCovered(full);
        // Requested small buffer arrives: direct draw covers it.
        g.drawToSurface(new Canvas(small));
        assertCovered(small);
        // A HIGH request can draw into the still-small buffer until it grows.
        g.profile.quality = Profile.QUALITY_HIGH;
        g.drawToSurface(new Canvas(small));
        assertCovered(small);
        g.drawToSurface(new Canvas(full));
        assertCovered(full);
        g.debugStartMatch(0, 0);
        g.debugStartFight();
        g.profile.quality = Profile.QUALITY_PERFORMANCE;
        for (int i = 0; i < 120; i++) {
            g.tick(1f / 60f);
            g.drawToSurface(new Canvas(small));
        }
        assertCovered(small);
    }
}
