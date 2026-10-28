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
