package com.arena.duelist;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Android-runtime regressions for character selection and draw-only animation. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class CharacterMotionTest {
    private static final Game.Host HOST = new Game.Host() {
        public void announce(String s) { }
        public void setBright(boolean b) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
    };

    private Game boot() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE).edit().clear().commit();
        Game g = new Game(ctx, HOST);
        g.resize(1600, 720);
        return g;
    }

    private int action(String name) {
        try {
            java.lang.reflect.Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) { throw new AssertionError(e); }
    }

    private void tap(Game g, Canvas c, int action) {
        g.draw(c);
        float[] pos = g.debugBtnCenter(action);
        assertNotNull("missing menu action " + action, pos);
        float scale = 720f / 540f;
        g.pointerDown(9, pos[0] * scale, pos[1] * scale);
        g.pointerUp(9, pos[0] * scale, pos[1] * scale);
        g.tick(1f / 60f);
    }

    @Test public void selectableCharactersPersistWithoutOverwritingWardrobeOrCoins() {
        Game g = boot();
        Canvas canvas = new Canvas(Bitmap.createBitmap(1600, 720, Bitmap.Config.ARGB_8888));
        int skin = g.profile.skinColor, hair = g.profile.hairStyle;
        int back = g.profile.backGear, coins = g.profile.coins;
        tap(g, canvas, action("A_STYLE"));
        tap(g, canvas, Game.A_CHARACTER_BASE + CharacterMotion.NINJA);
        tap(g, canvas, action("A_STYLE_P2"));
        tap(g, canvas, Game.A_CHARACTER_BASE + CharacterMotion.TRAINED);
        Profile reloaded = new Profile(RuntimeEnvironment.getApplication());
        assertEquals(CharacterMotion.NINJA, reloaded.character);
        assertEquals(CharacterMotion.TRAINED, reloaded.p2Character);
        assertEquals(skin, reloaded.skinColor);
        assertEquals(hair, reloaded.hairStyle);
        assertEquals(back, reloaded.backGear);
        assertEquals(coins, reloaded.coins);
        g.debugStartMatch(1, 0);
        assertEquals(CharacterMotion.NINJA, g.debugFighter(0).character);
        assertEquals(CharacterMotion.TRAINED, g.debugFighter(1).character);
    }

    @Test public void everyModeUsesTheChosenCharacters() {
        Game g = boot();
        g.profile.character = CharacterMotion.NINJA;
        g.profile.p2Character = CharacterMotion.EVERYDAY;
        for (int mode = 0; mode <= 10; mode++) {
            if (mode == Game.M_PARTY) g.debugConfigureParty(0, 4);
            if (mode >= Game.M_KOOUT) g.debugConfigureObjectiveHumans(mode, 2);
            g.debugStartMatch(mode, 0);
            assertEquals("P1 mode " + mode, CharacterMotion.NINJA, g.debugFighter(0).character);
            if (mode == 1 || mode == 5 || mode >= 6)
                assertEquals("P2 mode " + mode, CharacterMotion.EVERYDAY, g.debugFighter(1).character);
            if (mode == Game.M_PARTY) {
                assertEquals(CharacterMotion.NINJA, g.debugFighter(2).character);
                assertEquals(CharacterMotion.EVERYDAY, g.debugFighter(3).character);
            }
        }
    }

    @Test public void invalidSavedIdsAndOldProfilesUseClassic() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE).edit().clear().commit();
        Profile old = new Profile(ctx);
        assertEquals(CharacterMotion.CLASSIC, old.character);
        assertEquals(CharacterMotion.CLASSIC, old.p2Character);
        ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE).edit()
                .putInt("character", -9).putInt("p2character", 999).commit();
        Profile corrupt = new Profile(ctx);
        assertEquals(CharacterMotion.CLASSIC, corrupt.character);
        assertEquals(CharacterMotion.CLASSIC, corrupt.p2Character);
    }

    @Test public void movementStylesAreDistinctButKeepHandsAndFeetAtContact() {
        Fighter f = new Fighter(0, "test", 600, 600, false);
        f.onGround = true; f.vx = 250; f.walkPhase = 1.1f; f.anim = 1.4f;
        float[] px = new float[Ragdoll.N], py = new float[Ragdoll.N];
        for (int i=0;i<Ragdoll.N;i++) { px[i]=600+i; py[i]=590+i; }
        float[] heads = new float[CharacterMotion.COUNT];
        for (int style=0;style<CharacterMotion.COUNT;style++) {
            f.character=style;
            CharacterMotion.Rig rig=new CharacterMotion.Rig();
            for(int i=0;i<90;i++)rig.update(f,1f/60f);
            float[] x=px.clone(),y=py.clone();
            rig.apply(f,px,py,x,y,true);
            heads[style]=x[Ragdoll.HEAD];
            assertEquals(px[Ragdoll.HAND_L],x[Ragdoll.HAND_L],0f);
            assertEquals(py[Ragdoll.HAND_R],y[Ragdoll.HAND_R],0f);
            assertEquals(px[Ragdoll.FOOT_L],x[Ragdoll.FOOT_L],0f);
            assertEquals(py[Ragdoll.FOOT_R],y[Ragdoll.FOOT_R],0f);
            assertEquals("physical head was never changed",600f,px[Ragdoll.HEAD],0f);
        }
        for(int i=0;i<heads.length;i++)for(int j=i+1;j<heads.length;j++)
            assertTrue("characters must not share the same run pose",Math.abs(heads[i]-heads[j])>0.05f);
    }

    private long fighterTrace(int character, int weapon) {
        Fighter f = new Fighter(0, "test", 600, Maps.ALL[0].spawnAy, false);
        f.reset(600, Maps.ALL[0].spawnAy);
        f.character=character; f.giveWeapon(weapon); f.spawnT=0f;
        long hash=0xcbf29ce484222325L;
        for(int frame=0;frame<120;frame++) {
            float mx=frame<70 ? 1f : -0.7f;
            f.input(mx,1f,0f,frame==20,frame==45,frame>85 && frame<100);
            f.update(1f/60f,Maps.ALL[0],true,true);
            hash=(hash^Float.floatToIntBits(f.x))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(f.y))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(f.vx))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(f.vy))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(f.attackT))*0x100000001b3L;
            for(int j=0;j<Ragdoll.N;j++) {
                hash=(hash^Float.floatToIntBits(f.body.x[j]))*0x100000001b3L;
                hash=(hash^Float.floatToIntBits(f.body.y[j]))*0x100000001b3L;
            }
        }
        return hash;
    }

    @Test public void everyWeaponKeepsIdenticalPhysicalMotionAcrossCharacters() {
        for(int weapon=0;weapon<Weapons.COUNT;weapon++) {
            long base=fighterTrace(CharacterMotion.CLASSIC,weapon);
            for(int c=1;c<CharacterMotion.COUNT;c++)
                assertEquals("weapon " + weapon + " character " + c,base,fighterTrace(c,weapon));
        }
    }
}
