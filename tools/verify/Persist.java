import android.content.Context;
import android.content.SharedPreferences;
import com.arena.duelist.*;
public final class Persist {
    static int checks=0, fails=0;
    static void check(String n, boolean ok, String d){checks++; if(!ok){fails++;System.out.println("FAIL "+n+"  ["+d+"]");}}
    public static void main(String[] a){
        Context ctx=new Context();
        Profile def=new Profile(ctx);
        check("default controlConfig is CONFIG B (1)", def.controlConfig==Profile.CTRL_CONFIG_B,
                "ctrl="+def.controlConfig);
        Profile p=new Profile(ctx);
        p.controlConfig=Profile.CTRL_CONFIG_A;
        p.coins=1234; p.wins=7; p.losses=3; p.streak=4; p.bestStreak=9;
        p.bestWave=11; p.bossClears=3;
        p.skinColor=0xFF112233; p.hairStyle=2; p.p2SkinColor=0xFF445566; p.p2HairStyle=3; p.starter=3;
        p.gravity=false; p.instantKO=false; p.energyShield=false; p.fixedStick=true;
        p.stickOffsetX=61.5f; p.stickOffsetY=-37.25f;
        p.attackOffsetX=22.5f; p.attackOffsetY=-18f;
        p.skillOffsetX=-31f; p.skillOffsetY=27.5f;
        p.pauseOffsetX=12f; p.pauseOffsetY=44f;
        p.stickScale=1.2f; p.attackScale=0.9f; p.skillScale=1.1f; p.pauseScale=0.8f;
        p.controlOpacity=0.65f; p.controlMirrored=true;
        p.sound=false; p.music=false; p.voice=false; p.sfxVolume=0.6f; p.musicVolume=0.8f; p.voiceVolume=0.4f; p.sfxFoley=false; p.difficulty=3;
        p.xp=420; p.totalShieldBreaks=6; p.maxComboEver=9; p.customMapsSaved=2;
        p.achUnlocked=0b00000101; p.achClaimed=0b00000101;
        p.lastDailyDay=20751L; p.dailyStreak=4;
        p.customMapData="T,4;P,600,620,320,26,2;J,1100,820,100";
        for(int i=0;i<Weapons.COUNT;i++) p.weaponUnlocked[i]=(i%2==0);
        p.weaponUnlocked[3]=true;   // starter must be owned or load() resets it
        p.save();
        Profile q=new Profile(ctx);
        check("coins persist", q.coins==1234, "coins="+q.coins);
        check("wins persist", q.wins==7, "wins="+q.wins);
        check("losses persist", q.losses==3, "losses="+q.losses);
        check("streak persists", q.streak==4, "streak="+q.streak);
        check("best streak persists", q.bestStreak==9, "best="+q.bestStreak);
        check("best wave persists", q.bestWave==11, "bestWave="+q.bestWave);
        check("boss clears persist", q.bossClears==3, "bossClears="+q.bossClears);
        check("xp persists", q.xp==420, "xp="+q.xp);
        check("shield breaks persist", q.totalShieldBreaks==6, "sb="+q.totalShieldBreaks);
        check("max combo persists", q.maxComboEver==9, "mc="+q.maxComboEver);
        check("legacy custom-map mutation counts normalize to one saved-map milestone",
                q.customMapsSaved==1, "cms="+q.customMapsSaved);
        check("achUnlocked persists & evaluates", q.achUnlocked==0xFF, "au="+q.achUnlocked);
        check("achClaimed persists without auto-claiming", q.achClaimed==0b00000101, "ac="+q.achClaimed);
        check("lastDailyDay persists", q.lastDailyDay==20751L, "day="+q.lastDailyDay);
        check("dailyStreak persists", q.dailyStreak==4, "ds="+q.dailyStreak);
        check("customMapData persists",
                "T,4;P,600,620,320,26,2;J,1100,820,100".equals(q.customMapData),
                "cmd="+q.customMapData);
        check("skin persists", q.skinColor==0xFF112233, "skin="+Integer.toHexString(q.skinColor));
        check("hair persists", q.hairStyle==2, "hair="+q.hairStyle);
        check("p2 skin persists", q.p2SkinColor==0xFF445566, "p2Skin="+Integer.toHexString(q.p2SkinColor));
        check("p2 hair persists", q.p2HairStyle==3, "p2Hair="+q.p2HairStyle);
        check("starter persists", q.starter==3, "starter="+q.starter);
        check("gravity persists", !q.gravity, "gravity="+q.gravity);
        check("instant KO persists", !q.instantKO, "instantKO="+q.instantKO);
        check("shield rule persists", !q.energyShield, "shield="+q.energyShield);
        check("fixed stick persists", q.fixedStick, "fixedStick="+q.fixedStick);
        check("joystick placement offset persists", q.stickOffsetX==61.5f && q.stickOffsetY==-37.25f,
                "dx="+q.stickOffsetX+" dy="+q.stickOffsetY);
        check("untouched placement still loads as the historical (0,0) offset",
                def.stickOffsetX==0f && def.stickOffsetY==0f,
                "dx="+def.stickOffsetX+" dy="+def.stickOffsetY);
        check("independent action and pause offsets persist",
                q.attackOffsetX==22.5f && q.attackOffsetY==-18f
                        && q.skillOffsetX==-31f && q.skillOffsetY==27.5f
                        && q.pauseOffsetX==12f && q.pauseOffsetY==44f, "control offsets");
        check("per-control sizes opacity and mirroring persist",
                q.stickScale==1.2f && q.attackScale==0.9f && q.skillScale==1.1f
                        && q.pauseScale==0.8f && q.controlOpacity==0.65f && q.controlMirrored,
                "scales="+q.stickScale+","+q.attackScale+","+q.skillScale+","+q.pauseScale
                        +" opacity="+q.controlOpacity+" mirrored="+q.controlMirrored);
        check("untouched layout customization uses safe defaults",
                def.attackOffsetX==0f && def.skillOffsetX==0f && def.pauseOffsetX==0f
                        && def.stickScale==1f && def.attackScale==1f && def.skillScale==1f
                        && def.pauseScale==1f && def.controlOpacity==1f && !def.controlMirrored,
                "default control layout");
        check("controlConfig persists", q.controlConfig==Profile.CTRL_CONFIG_A, "ctrl="+q.controlConfig);
        check("sound persists", !q.sound, "sound="+q.sound);
        check("music persists", !q.music, "music="+q.music);
        check("voice persists", !q.voice, "voice="+q.voice);
        check("granular audio volumes and foley persist",
                Math.abs(q.sfxVolume - 0.6f) < 0.001f
                        && Math.abs(q.musicVolume - 0.8f) < 0.001f
                        && Math.abs(q.voiceVolume - 0.4f) < 0.001f
                        && !q.sfxFoley,
                "sfxVol=" + q.sfxVolume + " musicVol=" + q.musicVolume
                        + " voiceVol=" + q.voiceVolume + " foley=" + q.sfxFoley);
        check("difficulty persists", q.difficulty==3, "diff="+q.difficulty);
        boolean unlocks=true;
        for(int i=0;i<Weapons.COUNT;i++) unlocks &= q.weaponUnlocked[i]==(i%2==0 || i==3);
        check("unlocks persist", unlocks, "mismatch");

        // buying with exactly enough coins
        Profile r=new Profile(ctx);
        int paid=-1; for(int i=0;i<Weapons.COUNT;i++) if(Weapons.DEFS[i].cost>0){paid=i;break;}
        r.weaponUnlocked[paid]=false; r.coins=Weapons.DEFS[paid].cost; r.save();
        int before=r.coins;
        boolean bought=r.buy(paid);
        check("a purchase at exactly the price succeeds", bought && r.coins==0, "bought="+bought+" coins="+r.coins);
        check("buying twice does not charge twice", !r.buy(paid) && r.coins==0, "coins="+r.coins);
        // negative coins can never be stored
        r.addCoins(-9999);
        check("coins never go negative", r.coins==0, "coins="+r.coins);

        // Corrupt/hand-edited preferences must not index ordinal arrays out of range.
        SharedPreferences bad = ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE);
        bad.edit().clear().commit();
        bad.edit().putInt("difficulty", 99)
                .putInt("hair", -7)
                .putInt("p2hair", 123)
                .putInt("backgear", 999)
                .putInt("p2backgear", -5)
                .putInt("ctrl_cfg", 77)
                .putInt("custom_slot", 99)
                .putInt("starter", 999)
                // Hand-edited / half-written placement floats: NaN poisons every
                // later layout and a huge value would strand the ring off-screen.
                .putFloat("stick_dx", Float.NaN)
                .putFloat("stick_dy", 1e9f)
                .putFloat("attack_scale", Float.NaN)
                .putFloat("skill_scale", 99f)
                .putFloat("control_opacity", -4f)
                .putFloat("sfx_vol", Float.NaN)
                .putFloat("voice_vol", -3f)
                .commit();
        Profile bp = new Profile(ctx);
        check("corrupt audio volumes clamp to valid range on load",
                bp.sfxVolume == 1f && bp.voiceVolume == Profile.AUDIO_VOLUME_MIN,
                "sfxVol=" + bp.sfxVolume + " voiceVol=" + bp.voiceVolume);
        check("corrupt enum-like ordinals clamp on load",
                bp.difficulty == Profile.DIFFICULTY_COUNT - 1
                        && bp.hairStyle == 0
                        && bp.p2HairStyle == Profile.HAIR_STYLE_COUNT - 1
                        && bp.backGear == 7 && bp.p2BackGear == 0
                        && bp.controlConfig == 1
                        && bp.customMapSlot == Profile.CUSTOM_SLOTS - 1,
                "diff=" + bp.difficulty + " hair=" + bp.hairStyle + " p2hair=" + bp.p2HairStyle
                        + " back=" + bp.backGear + " p2back=" + bp.p2BackGear
                        + " cfg=" + bp.controlConfig + " slot=" + bp.customMapSlot);
        check("corrupt joystick placement is rejected on load",
                bp.stickOffsetX == 0f && bp.stickOffsetY == Profile.STICK_OFFSET_LIMIT,
                "dx=" + bp.stickOffsetX + " dy=" + bp.stickOffsetY);
        check("corrupt control sizes and opacity are clamped on load",
                bp.attackScale==1f && bp.skillScale==Profile.CONTROL_SCALE_MAX
                        && bp.controlOpacity==Profile.CONTROL_OPACITY_MIN,
                "attack="+bp.attackScale+" skill="+bp.skillScale+" opacity="+bp.controlOpacity);
        check("out-of-range starter falls back to Fists", bp.starter == 0,
                "starter=" + bp.starter);

        int commits = android.content.MemoryPrefs.COMMIT_COUNT;
        bp.sound = !bp.sound;
        bp.saveAsync();
        check("routine save uses apply without a synchronous commit",
                android.content.MemoryPrefs.COMMIT_COUNT == commits,
                "commits=" + android.content.MemoryPrefs.COMMIT_COUNT);
        bp.saveDurable();
        check("durability boundary performs exactly one commit",
                android.content.MemoryPrefs.COMMIT_COUNT == commits + 1,
                "commits=" + android.content.MemoryPrefs.COMMIT_COUNT);
        System.out.println("checks="+checks+" failures="+fails);
    }
}
