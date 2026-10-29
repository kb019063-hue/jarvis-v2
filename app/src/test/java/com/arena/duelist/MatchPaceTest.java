package com.arena.duelist;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Real Android API tests for discoverable character controls and match pacing. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class MatchPaceTest {
    private static final Game.Host HOST = new Game.Host() {
        public void announce(String s) { }
        public void setBright(boolean b) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
    };
    private Context context() { return RuntimeEnvironment.getApplication(); }
    private Game boot() {
        context().getSharedPreferences("duelist", Context.MODE_PRIVATE).edit().clear().commit();
        Game g = new Game(context(), HOST);
        g.resize(1600,720);
        return g;
    }
    private Canvas canvas() {
        return new Canvas(Bitmap.createBitmap(1600,720,Bitmap.Config.ARGB_8888));
    }
    private static int action(String name) {
        try {
            java.lang.reflect.Field f = Game.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    private void tap(Game g, Canvas c, int action) {
        g.draw(c);
        float[] xy = g.debugBtnCenter(action);
        assertNotNull("missing action " + action, xy);
        float scale = 720f/540f;
        g.pointerDown(0,xy[0]*scale,xy[1]*scale);
        g.pointerUp(0,xy[0]*scale,xy[1]*scale);
        g.tick(1f/60f);
    }

    @Test public void paceDefaultsToSlowAndPersistsWithoutChangingStats() {
        Game g=boot();
        assertEquals(Profile.PACE_SLOW,g.profile.matchPace);
        int diff=g.profile.difficulty, coins=g.profile.coins;
        g.profile.matchPace=Profile.PACE_SLOWER;
        g.profile.save();
        Profile loaded=new Profile(context());
        assertEquals(Profile.PACE_SLOWER,loaded.matchPace);
        assertEquals(diff,loaded.difficulty);
        assertEquals(coins,loaded.coins);
        context().getSharedPreferences("duelist",Context.MODE_PRIVATE).edit().putInt("match_pace",999).commit();
        assertEquals(Profile.PACE_SLOW,new Profile(context()).matchPace);
    }

    @Test public void lobbyCyclesCharactersAndSpeedIndependentlyFromHeadgear() {
        Game g=boot(); Canvas c=canvas();
        tap(g,c,action("A_QUICK"));
        int hair=g.profile.hairStyle, color=g.profile.skinColor;
        tap(g,c,Game.A_P1_CHARACTER_NEXT);
        tap(g,c,Game.A_P1_CHARACTER_NEXT);
        tap(g,c,Game.A_P1_CHARACTER_NEXT);
        assertEquals(CharacterMotion.NINJA,g.profile.character);
        assertEquals(hair,g.profile.hairStyle);
        assertEquals(color,g.profile.skinColor);
        g.draw(c);
        assertNotNull(g.debugBtnCenter(action("A_P1_HAIR_NEXT")));
        tap(g,c,Game.A_MATCH_PACE);
        assertEquals(Profile.PACE_SLOWER,g.profile.matchPace);
        tap(g,c,Game.A_MATCH_PACE);
        assertEquals(Profile.PACE_NORMAL,g.profile.matchPace);
        tap(g,c,action("A_START_MATCH"));
        assertEquals(CharacterMotion.NINJA,g.debugFighter(0).character);
        assertEquals(100,g.loopPacePercent());
    }

    @Test public void partyHumanP2KeepsTheirChosenLook() {
        Game g=boot();
        g.profile.skinColor=0xFF11AA22;
        g.profile.p2SkinColor=0xFF2288CC;
        g.profile.p2HairStyle=4;
        g.profile.p2BackGear=2;
        g.profile.p2Character=CharacterMotion.NINJA;
        g.debugConfigureParty(0,2);
        g.debugStartMatch(Game.M_PARTY,0);
        Fighter p2=g.debugFighter(1);
        assertFalse(p2.cpu);
        assertEquals(g.profile.p2SkinColor,p2.color);
        assertEquals(g.profile.p2HairStyle,p2.hair);
        assertEquals(g.profile.p2BackGear,p2.backGear);
        assertEquals(CharacterMotion.NINJA,p2.character);
    }

    @Test public void pauseOffersPaceInEveryModeIncludingFootball() {
        Game g=boot(); Canvas c=canvas();
        for(int mode=0;mode<=10;mode++) {
            g.profile.matchPace=Profile.PACE_SLOW;
            g.debugStartMatch(mode,0);
            g.suspend();
            tap(g,c,Game.A_MATCH_PACE);
            assertTrue(g.debugPaused());
            assertEquals(Profile.PACE_SLOWER,g.profile.matchPace);
            assertEquals("paused UI remains real-time",100,g.loopPacePercent());
            tap(g,c,action("A_RESUME"));
            assertEquals(65,g.loopPacePercent());
        }
    }

    @Test public void fixedStepClockDoesNotRunAheadAtDifferentRenderRates() {
        for(int hz : new int[]{10,24,30,60,120,144}) {
            for(int percent : new int[]{65,80,100}) {
                GameView.StepClock clock=new GameView.StepClock(0);
                int ticks=0;
                for(int i=1;i<=hz*10;i++) {
                    long now=i*1_000_000_000L/hz;
                    ticks+=clock.advance(now,percent);
                    assertTrue("simulation cannot run ahead of elapsed time",
                            ticks*100_000_000_000L<=now*60L*percent);
                }
                assertEquals(10*60*percent/100,ticks);
            }
        }
        GameView.StepClock c=new GameView.StepClock(0);
        assertEquals(6,c.advance(100_000_000L,100));
        assertEquals(0,c.advance(50_000_000L,100));
        assertEquals(0,c.advance(100_000_000L,100));
        assertEquals(6,c.advance(1_100_000_000L,100));
    }

    private long fightTrace(int pacePercent,int renderFrames) {
        Game g=boot();
        g.debugSeed(887L);
        g.debugStartMatch(0,0);
        g.debugStartFight();
        Fighter p=g.debugFighter(0),cpu=g.debugFighter(1);
        float floor=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
        p.reset(650f,floor); cpu.reset(735f,floor);
        p.giveWeapon(Weapons.SWORD); cpu.giveWeapon(Weapons.BOW);
        p.faceDirection(1); cpu.faceDirection(-1);
        p.maxHealth=p.health=10000f;
        cpu.maxHealth=cpu.health=10000f;
        p.spawnT=cpu.spawnT=0f;
        g.debugSuppressPickups();
        GameView.StepClock clock=new GameView.StepClock(0);
        long hash=0xcbf29ce484222325L;
        int tick=0, attackFrames=0, shotFrames=0;
        for(int frame=1;frame<=renderFrames;frame++) {
            int steps=clock.advance(frame*50_000_000L,pacePercent);
            for(int n=0;n<steps;n++) {
                if(tick==1) g.pointerDown(1,1488f,608f);
                if(tick==50) { g.pointerDown(2,130f,600f); g.pointerMove(2,210f,600f); }
                if(tick==175) g.pointerUp(2,210f,600f);
                if(tick==230) g.pointerUp(1,1488f,608f);
                g.tick(1f/60f);
                if(p.attacking) attackFrames++;
                if(g.debugShotCount()>0) shotFrames++;
                for(Fighter f:new Fighter[]{p,cpu}) {
                    hash=(hash^Float.floatToIntBits(f.x))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.y))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.vx))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.vy))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.health))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.attackT))*0x100000001b3L;
                    hash=(hash^Float.floatToIntBits(f.abilityT))*0x100000001b3L;
                    if(f.body!=null) for(int j=0;j<Ragdoll.N;j++) {
                        hash=(hash^Float.floatToIntBits(f.body.x[j]))*0x100000001b3L;
                        hash=(hash^Float.floatToIntBits(f.body.y[j]))*0x100000001b3L;
                    }
                }
                hash=(hash^g.debugShotCount())*0x100000001b3L;
                tick++;
            }
        }
        assertEquals(312,tick);
        assertTrue("exercise real attacks, projectiles and damage",
                attackFrames>2 && shotFrames>0 && p.health+cpu.health<20000f);
        return hash;
    }

    @Test public void slowerPacesKeepExactlyTheSamePerTickFightTrace() {
        // 20 render frames per second: all three runs produce 312 identical
        // fixed simulation ticks, but at different real-world durations.
        long normal=fightTrace(100,104);
        assertEquals(normal,fightTrace(80,130));
        assertEquals(normal,fightTrace(65,160));
    }

    @Test public void installedApkVersionUsesTheActualPackageManager() throws Exception {
        Context c=context();
        PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
        String expected=info.versionName==null || info.versionName.isEmpty() ? "unknown" : info.versionName;
        assertEquals(expected,AppVersion.name(c));
        assertEquals(info.versionCode,AppVersion.code(c));
    }
}
