import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import com.arena.duelist.*;
import java.lang.reflect.*;
import java.util.ArrayList;
import java.util.Arrays;

/** Character selection, real mode wiring, cosmetic pose and combat invariance. */
public final class CharacterMotionAudit {
    static int checks, failures;
    static final Class<?>[] NONE = new Class<?>[0];
    static void check(String name, boolean ok, String detail) {
        checks++;
        if (!ok) failures++;
        System.out.println((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : "  [" + detail + "]"));
    }
    static Object call(Object o, String n, Class<?>[] types, Object... args) {
        try {
            Method m = o.getClass().getDeclaredMethod(n, types);
            m.setAccessible(true);
            return m.invoke(o, args);
        } catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object field(Object o, String n) {
        try { Field f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static int constant(String name) {
        try { Field f = Game.class.getDeclaredField(name); f.setAccessible(true); return f.getInt(null); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static final Game.Host HOST = new Game.Host() {
        public void announce(String s) { }
        public void setBright(boolean b) { }
        public void vibrate(int ms) { }
        public void sfx(int id) { }
    };
    static Game boot() {
        Game g = new Game(new Context(), HOST);
        g.resize(1600, 720);
        g.profile.voice = false;
        g.profile.sound = false;
        return g;
    }
    static Fighter fighter(Game g, int id) {
        return (Fighter) call(g, "debugFighter", new Class<?>[]{int.class}, id);
    }
    static void start(Game g, int mode) {
        call(g, "debugStartMatch", new Class<?>[]{int.class, int.class}, mode, 0);
    }
    static float[] find(Game g, int action) {
        for (float[] b : LayoutAudit.buttons(g)) if ((int)b[0] == action) return b;
        return null;
    }
    static void tap(Game g, int action, float scale) {
        float[] b = find(g, action);
        if (b == null) throw new IllegalStateException("missing button " + action);
        LayoutAudit.tap(g, b, scale);
    }
    static boolean finite(float x) { return !Float.isNaN(x) && !Float.isInfinite(x); }
    static boolean same(float a, float b) { return Float.floatToIntBits(a) == Float.floatToIntBits(b); }
    static float[] seedX() {
        float[] x = new float[Ragdoll.N];
        x[Ragdoll.HEAD] = 600; x[Ragdoll.CHEST] = 600; x[Ragdoll.HIPS] = 600;
        x[Ragdoll.ELBOW_L] = 591; x[Ragdoll.HAND_L] = 584;
        x[Ragdoll.ELBOW_R] = 609; x[Ragdoll.HAND_R] = 617;
        x[Ragdoll.KNEE_L] = 590; x[Ragdoll.FOOT_L] = 589;
        x[Ragdoll.KNEE_R] = 610; x[Ragdoll.FOOT_R] = 611;
        return x;
    }
    static float[] seedY() {
        float[] y = new float[Ragdoll.N];
        y[Ragdoll.HEAD] = 570; y[Ragdoll.CHEST] = 582; y[Ragdoll.HIPS] = 606;
        y[Ragdoll.ELBOW_L] = y[Ragdoll.ELBOW_R] = 592;
        y[Ragdoll.HAND_L] = y[Ragdoll.HAND_R] = 598;
        y[Ragdoll.KNEE_L] = y[Ragdoll.KNEE_R] = 615;
        y[Ragdoll.FOOT_L] = y[Ragdoll.FOOT_R] = 630;
        return y;
    }

    static void selectionAndPersistence() {
        Context ctx = new Context();
        SharedPreferences prefs = ctx.getSharedPreferences("duelist", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        Profile initial = new Profile(ctx);
        check("upgrades default both saved characters to Classic",
                initial.character == 0 && initial.p2Character == 0, "");

        int[][] sizes = {{800,480}, {1600,720}, {2400,1080}, {720,720}};
        boolean allTaps = true, unchanged = true, noOverlap = true;
        for (int[] sz : sizes) {
            prefs.edit().clear().commit();
            Game g = new Game(ctx, HOST); g.resize(sz[0], sz[1]);
            float scale = sz[1] / 540f;
            LayoutAudit.goTo(g, 4, scale);
            int base = constant("A_CHARACTER_BASE");
            int hair = g.profile.hairStyle, back = g.profile.backGear, skin = g.profile.skinColor;
            int starter = g.profile.starter, coins = g.profile.coins;
            for (int type = 0; type < CharacterMotion.COUNT; type++) {
                float[] b = find(g, base + type);
                allTaps &= b != null && b[1] >= 0 && b[2] >= 0
                        && b[3] <= sz[0] / scale && b[4] <= 540;
                if (b != null) { tap(g, base + type, scale); allTaps &= g.profile.character == type; }
            }
            unchanged &= g.profile.hairStyle == hair && g.profile.backGear == back
                    && g.profile.skinColor == skin && g.profile.starter == starter && g.profile.coins == coins;
            tap(g, constant("A_STYLE_P2"), scale);
            tap(g, base + CharacterMotion.TRAINED, scale);
            Profile reloaded = new Profile(ctx);
            allTaps &= reloaded.character == CharacterMotion.NINJA
                    && reloaded.p2Character == CharacterMotion.TRAINED;
            ArrayList<float[]> bs = LayoutAudit.buttons(g);
            for (int i=0; i<bs.size(); i++) for (int j=i+1; j<bs.size(); j++) {
                float[] a=bs.get(i), b=bs.get(j);
                boolean overlap = a[1]<b[3]-1 && b[1]<a[3]-1 && a[2]<b[4]-1 && b[2]<a[4]-1;
                if ((a[0]>=base && a[0]<base+4) || (b[0]>=base && b[0]<base+4)) noOverlap &= !overlap;
            }
        }
        check("P1 and P2 choose all four characters through real touch UI and persist", allTaps, "four screen sizes");
        check("character selection preserves colors, gear, weapons and coins", unchanged, "");
        check("character buttons stay visible and never overlap existing buttons", noOverlap, "four screen sizes");
        prefs.edit().putInt("character", -20).putInt("p2character", 999).commit();
        Profile bad = new Profile(ctx);
        check("invalid stored character ids safely fall back to Classic", bad.character == 0 && bad.p2Character == 0, "");
        prefs.edit().clear().commit();
    }

    static void modes() {
        Game g = boot();
        g.profile.character = CharacterMotion.NINJA;
        g.profile.p2Character = CharacterMotion.EVERYDAY;
        boolean p1 = true, p2 = true, cpu = true;
        for (int mode = 0; mode <= 10; mode++) {
            if (mode == 6) call(g, "debugConfigureParty", new Class<?>[]{int.class,int.class}, 0, 4);
            if (mode >= 7) call(g, "debugConfigureObjectiveHumans", new Class<?>[]{int.class,int.class}, mode, 2);
            start(g, mode);
            p1 &= fighter(g,0).character == CharacterMotion.NINJA;
            if (mode == 1 || mode == 5 || mode >= 6) p2 &= fighter(g,1).character == CharacterMotion.EVERYDAY;
            else cpu &= fighter(g,1).character >= CharacterMotion.EVERYDAY && fighter(g,1).character < CharacterMotion.COUNT;
            if (mode == 6) p2 &= fighter(g,2).character == CharacterMotion.NINJA
                    && fighter(g,3).character == CharacterMotion.EVERYDAY;
        }
        check("P1 character appears across all 11 modes", p1, "");
        check("P2, P3 and P4 use their existing wardrobe owner in local modes", p2, "");
        check("CPU and boss receive a valid distinct presentation", cpu, "");
        start(g, 2);
        call(g, "spawnWave", NONE);
        boolean wave = fighter(g,0).character == CharacterMotion.NINJA
                && fighter(g,1).character >= 1 && fighter(g,1).character < CharacterMotion.COUNT;
        start(g, 3);
        call(g, "spawnBoss", new Class<?>[]{int.class}, 2);
        check("survival waves and Ninja boss keep their intended characters", wave && fighter(g,1).character == CharacterMotion.NINJA, "");
        boolean[] seen = new boolean[CharacterMotion.COUNT];
        try {
            Method m = Game.class.getDeclaredMethod("cpuCharacter", int.class, int.class); m.setAccessible(true);
            for (int w=0; w<Weapons.COUNT; w++) for (int salt=0; salt<6; salt++) {
                int c = (Integer)m.invoke(null, w, salt); seen[c] = true;
            }
        } catch (Exception e) { throw new RuntimeException(e); }
        check("CPU roster varies without consuming gameplay randomness", seen[1] && seen[2] && seen[3], "");
    }

    static void visualPose() {
        Fighter f = new Fighter(0, "test", 600, 600, false);
        f.onGround = true; f.vx = 260; f.vy = 0; f.walkPhase = 1.13f; f.anim = 1.5f;
        float[] px = seedX(), py = seedY();
        float[][] positions = new float[CharacterMotion.COUNT][Ragdoll.N * 2];
        boolean bounded = true, untouched = true, hands = true, footPlant = true;
        for (int style=0; style<CharacterMotion.COUNT; style++) {
            f.character = style;
            CharacterMotion.Rig rig = new CharacterMotion.Rig();
            for (int k=0;k<90;k++) rig.update(f, 1f/60f);
            float[] x=px.clone(), y=py.clone(), beforeX=px.clone(), beforeY=py.clone();
            rig.apply(f, px, py, x, y, false);
            for (int i=0;i<Ragdoll.N;i++) {
                positions[style][i*2]=x[i]; positions[style][i*2+1]=y[i];
                bounded &= finite(x[i]) && finite(y[i]) && Math.abs(x[i]-px[i]) <= 5.001f
                        && Math.abs(y[i]-py[i]) <= 5.001f;
            }
            untouched &= Arrays.equals(px,beforeX) && Arrays.equals(py,beforeY);
            hands &= x[Ragdoll.HAND_L]==px[Ragdoll.HAND_L] && y[Ragdoll.HAND_L]==py[Ragdoll.HAND_L]
                    && x[Ragdoll.HAND_R]==px[Ragdoll.HAND_R] && y[Ragdoll.HAND_R]==py[Ragdoll.HAND_R];
            footPlant &= x[Ragdoll.FOOT_L]==px[Ragdoll.FOOT_L] && y[Ragdoll.FOOT_L]==py[Ragdoll.FOOT_L]
                    && x[Ragdoll.FOOT_R]==px[Ragdoll.FOOT_R] && y[Ragdoll.FOOT_R]==py[Ragdoll.FOOT_R];
        }
        boolean distinct = true;
        float smallest = Float.MAX_VALUE;
        for (int i=0;i<4;i++) for (int j=i+1;j<4;j++) {
            float sum=0;
            for (int k=0;k<positions[i].length;k++) sum += Math.abs(positions[i][k]-positions[j][k]);
            smallest=Math.min(smallest,sum); distinct &= sum>2f;
        }
        check("four characters have measurably distinct running poses", distinct, "smallest pairwise joint difference=" + smallest);
        check("cosmetic joints remain finite, bounded and never mutate physical joints", bounded && untouched, "max 5 units per axis");
        check("both hands and grounded support feet remain attached to physics", hands && footPlant, "");

        boolean uniqueAir = true, contactFeet = true, ragdollExact = true;
        float[] heads = new float[4];
        f.onGround=false; f.vy=-500; f.vx=180;
        for (int style=0;style<4;style++) {
            f.character=style;
            CharacterMotion.Rig rig=new CharacterMotion.Rig();
            for (int k=0;k<90;k++) rig.update(f,1f/60f);
            float[] x=px.clone(),y=py.clone();
            rig.apply(f,px,py,x,y,false); heads[style]=y[Ragdoll.KNEE_L];
            f.weapon=Weapons.HOVER_BOOTS;
            x=px.clone(); y=py.clone(); rig.apply(f,px,py,x,y,false);
            contactFeet &= same(x[Ragdoll.FOOT_L],px[Ragdoll.FOOT_L]) && same(y[Ragdoll.FOOT_R],py[Ragdoll.FOOT_R]);
            f.weapon=Weapons.FIST;
            x=px.clone(); y=py.clone(); rig.apply(f,px,py,x,y,true);
            contactFeet &= same(x[Ragdoll.FOOT_L],px[Ragdoll.FOOT_L]) && same(y[Ragdoll.FOOT_R],py[Ragdoll.FOOT_R]);
            f.down=true; x=px.clone(); y=py.clone(); rig.apply(f,px,py,x,y,true);
            ragdollExact &= Arrays.equals(x,px) && Arrays.equals(y,py); f.down=false;
        }
        for (int i=0;i<4;i++) for (int j=i+1;j<4;j++) uniqueAir &= Math.abs(heads[i]-heads[j]) > 0.05f;
        check("jump-tuck differs among all four characters", uniqueAir, Arrays.toString(heads));
        check("Hover Boots and active contact use the exact physical feet", contactFeet, "");
        check("knockdown and ragdoll fully retain physics", ragdollExact, "");
    }

    static void actualDrawPath() {
        Fighter f=new Fighter(0,"draw",650f,Maps.ALL[0].spawnAy,false);
        f.reset(650f,Maps.ALL[0].spawnAy); f.giveWeapon(Weapons.FIST); f.spawnT=0f;
        for(int i=0;i<90;i++) {
            f.input(1f,1f,0f,false,false,false);
            f.update(1f/60f,Maps.ALL[0],true,true);
        }
        Painter painter=new Painter(new Canvas());
        float[][] drawn=new float[4][Ragdoll.N*2];
        float[] beforeX=f.body.x.clone(),beforeY=f.body.y.clone();
        boolean physical=true;
        for(int style=0;style<4;style++) {
            f.character=style; f.draw(painter);
            float[] x=(float[])field(f,"visX"), y=(float[])field(f,"visY");
            for(int j=0;j<Ragdoll.N;j++) {
                drawn[style][j*2]=x[j]; drawn[style][j*2+1]=y[j];
                physical &= same(beforeX[j],f.body.x[j]) && same(beforeY[j],f.body.y[j]);
            }
        }
        boolean different=true;
        for(int i=0;i<4;i++)for(int j=i+1;j<4;j++) {
            float d=0; for(int k=0;k<drawn[i].length;k++)d+=Math.abs(drawn[i][k]-drawn[j][k]);
            different &= d>2f;
        }
        check("live Fighter.draw actually uses four distinct character poses", different && physical,
                "same simulated body and input");
    }

    static void symmetryAndTransitions() {
        boolean mirrored = true;
        for (int style=0;style<CharacterMotion.COUNT;style++) {
            Fighter right = new Fighter(0, "right", 600, 600, false);
            Fighter left = new Fighter(0, "left", 600, 600, false);
            right.character = left.character = style;
            right.onGround = left.onGround = true;
            right.vx = 230f; left.vx = -230f;
            right.facing = 1; left.facing = -1;
            right.walkPhase = left.walkPhase = 1.13f;
            right.anim = left.anim = 2.2f;
            float[] px = seedX(), py = seedY(), mx=px.clone(), my=py.clone();
            // Include a lifted foot to exercise the swing path as well.
            py[Ragdoll.FOOT_L] -= 5f; my[Ragdoll.FOOT_L] -= 5f;
            for(int j=0;j<Ragdoll.N;j++) mx[j] = 1200f - px[j];
            CharacterMotion.Rig r1=new CharacterMotion.Rig(), r2=new CharacterMotion.Rig();
            for(int i=0;i<90;i++) { r1.update(right,1f/60f); r2.update(left,1f/60f); }
            float[] x1=px.clone(), y1=py.clone(), x2=mx.clone(), y2=my.clone();
            r1.apply(right,px,py,x1,y1,false); r2.apply(left,mx,my,x2,y2,false);
            for(int j=0;j<Ragdoll.N;j++)
                mirrored &= Math.abs((x1[j]+x2[j])-1200f)<0.002f && Math.abs(y1[j]-y2[j])<0.002f;
        }
        check("character motion mirrors left and right, including a swinging foot", mirrored, "all four styles");

        boolean smooth=true; float worst=0f;
        for(int style=0;style<CharacterMotion.COUNT;style++) {
            Fighter f=new Fighter(0,"transition",600,600,false); f.character=style;
            CharacterMotion.Rig rig=new CharacterMotion.Rig();
            float[] px=seedX(),py=seedY(), prevX=null,prevY=null;
            for(int frame=0;frame<170;frame++) {
                f.onGround=frame<50 || frame>=115;
                f.vx=frame<20 ? frame*12f : (frame<130 ? 240f : Math.max(0f,240f-(frame-130)*12f));
                f.vy=frame<50 ? 0f : (frame<115 ? -600f+(frame-50)*20f : 0f);
                f.landSquashT=frame>=115 && frame<127 ? 0.20f-(frame-115)/60f : 0f;
                f.walkPhase+=Math.abs(f.vx)*(1f/60f)*0.035f; f.anim=frame/60f;
                rig.update(f,1f/60f);
                float[] x=px.clone(),y=py.clone(); rig.apply(f,px,py,x,y,false);
                if(prevX!=null) for(int j=0;j<Ragdoll.N;j++) {
                    float delta=Math.max(Math.abs(x[j]-prevX[j]),Math.abs(y[j]-prevY[j]));
                    worst=Math.max(worst,delta); smooth &= delta<2.5f;
                }
                prevX=x;prevY=y;
            }
        }
        check("cosmetic start, run, jump, fall, landing and stop blend smoothly", smooth,
                "largest per-axis offset change/frame=" + worst);
    }

    static void weapons() {
        boolean hand = true, feet = true, cap = true, sameBody = true, angle = true;
        int contacts = 0;
        try {
            Method vx = Fighter.class.getDeclaredMethod("visualJointsX", float[].class);
            Method vy = Fighter.class.getDeclaredMethod("visualJointsY", float[].class);
            vx.setAccessible(true); vy.setAccessible(true);
            for (int style=0;style<4;style++) for (int w=0;w<Weapons.COUNT;w++) {
                Fighter f=new Fighter(0,"tester",600,500,false);
                CombatFeel feel=new CombatFeel(); f.feel=feel; f.feelRig=feel.rigs[0];
                f.reset(600,500); f.character=style; f.giveWeapon(w); f.spawnT=0f; f.startAttack();
                CharacterMotion.Rig rig=(CharacterMotion.Rig)field(f,"characterRig");
                for (int n=0;n<45;n++) {
                    f.update(1f/60f, Maps.ALL[0], true, false);
                    float[] ox=f.body.x.clone(), oy=f.body.y.clone();
                    float[] x=(float[])vx.invoke(f,(Object)f.body.x);
                    float[] y=(float[])vy.invoke(f,(Object)f.body.y);
                    boolean contact=f.meleeActive() || f.activeBladeParry();
                    rig.apply(f,f.body.x,f.body.y,x,y,contact);
                    for(int j=0;j<Ragdoll.N;j++) {
                        cap &= finite(x[j]) && finite(y[j]) && Math.abs(x[j]-ox[j])<=5.001f && Math.abs(y[j]-oy[j])<=5.001f;
                        sameBody &= same(ox[j],f.body.x[j]) && same(oy[j],f.body.y[j]);
                    }
                    hand &= x[Ragdoll.HAND_L]==f.body.x[Ragdoll.HAND_L] && y[Ragdoll.HAND_L]==f.body.y[Ragdoll.HAND_L]
                            && x[Ragdoll.HAND_R]==f.handX() && y[Ragdoll.HAND_R]==f.handY();
                    if(contact || f.weapon==Weapons.HOVER_BOOTS) {
                        feet &= x[Ragdoll.FOOT_L]==f.body.x[Ragdoll.FOOT_L] && y[Ragdoll.FOOT_L]==f.body.y[Ragdoll.FOOT_L]
                                && x[Ragdoll.FOOT_R]==f.body.x[Ragdoll.FOOT_R] && y[Ragdoll.FOOT_R]==f.body.y[Ragdoll.FOOT_R];
                    }
                    if(contact) {
                        contacts++;
                        angle &= f.visualAngle()==f.currentWeaponAngle()
                                && Math.abs(f.visualTipX()-f.tipX())<0.001f && Math.abs(f.visualTipY()-f.tipY())<0.001f;
                    }
                }
            }
        } catch(Exception e) { throw new RuntimeException(e); }
        check("all 50 weapons retain exact drawn hand origins across all characters", hand, "200 weapon/character cases");
        check("active blade/parry segments stay aligned with hit detection", angle && contacts>100, "contact frames="+contacts);
        check("contact and hover-boot feet remain aligned in real fighter updates", feet, "");
        check("real weapon poses stay finite/bounded and never mutate ragdoll joints", cap && sameBody, "9,000 frames");
    }

    static final class Trace {
        long hash=0xcbf29ce484222325L;
        int attacks, shotFrames; float damage;
        void add(int v){hash^=v; hash*=0x100000001b3L;}
        void add(float v){add(Float.floatToIntBits(v));}
    }
    static Trace trace(int style, int weapon, int enemyWeapon, long seed) {
        Game g=boot(); g.profile.controlConfig=Profile.CTRL_CONFIG_B;
        call(g,"debugSeed",new Class<?>[]{long.class},seed); start(g,0);
        call(g,"debugStartFight",NONE); call(g,"debugSuppressPickups",NONE);
        Fighter a=fighter(g,0),b=fighter(g,1);
        float floor=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
        a.reset(650,floor); b.reset(770,floor);
        a.character=style; b.character=(style+1)%4;
        a.giveWeapon(weapon); b.giveWeapon(enemyWeapon);
        a.health=a.maxHealth=10000; b.health=b.maxHealth=10000;
        a.spawnT=b.spawnT=0; a.faceDirection(1); b.faceDirection(-1);
        g.pointerDown(41,1488,608);
        Canvas c=new Canvas(); Trace t=new Trace(); boolean was=false;
        for(int frame=0;frame<900;frame++) {
            if(frame==240)g.pointerDown(42,250,580);
            if(frame==241)g.pointerMove(42,320,580);
            if(frame==360)g.pointerUp(42,320,580);
            g.tick(1f/60f); if(frame%2==0)g.draw(c);
            if(a.attacking && !was)t.attacks++; was=a.attacking;
            for(Fighter f:new Fighter[]{a,b}) {
                t.add(f.x);t.add(f.y);t.add(f.vx);t.add(f.vy);t.add(f.health);t.add(f.shield);
                t.add(f.cooldown);t.add(f.attackT);t.add(f.abilityT);t.add(f.weaponAngle);
                t.add(f.poise);t.add(f.weapon);t.add(f.dead?1:0);t.add(f.down?1:0);t.add(f.attacking?1:0);
                if(f.body!=null && !f.dead) for(int j=0;j<Ragdoll.N;j++){t.add(f.body.x[j]);t.add(f.body.y[j]);}
            }
            int count=(Integer)call(g,"debugShotCount",NONE); t.add(count); if(count>0)t.shotFrames++;
            for(int i=0;i<count;i++) { Projectile p=(Projectile)call(g,"debugShot",new Class<?>[]{int.class},i); t.add(p.x);t.add(p.y);t.add(p.vx);t.add(p.vy);t.add(p.damage); }
        }
        t.damage=20000-a.health-b.health;
        return t;
    }
    static void parity() {
        int[][] pairs={{Weapons.SWORD,Weapons.BOW},{Weapons.PISTOL,Weapons.HAMMER},
                {Weapons.HOVER_BOOTS,Weapons.KATANA}};
        boolean exact=true, real=true;
        for(int i=0;i<pairs.length;i++) {
            Trace baseline=trace(0,pairs[i][0],pairs[i][1],813+i);
            real &= baseline.attacks>3 && baseline.damage>0;
            if(Weapons.DEFS[pairs[i][0]].type!=Weapons.MELEE || Weapons.DEFS[pairs[i][1]].type!=Weapons.MELEE)
                real &= baseline.shotFrames>0;
            for(int c=1;c<4;c++) exact &= trace(c,pairs[i][0],pairs[i][1],813+i).hash==baseline.hash;
        }
        check("every character keeps identical live combat, movement, hitboxes and CPU traces", exact && real, "3 real matchups x 4 characters x 900 frames");
    }

    public static void main(String[] args) {
        selectionAndPersistence(); modes(); visualPose(); actualDrawPath(); symmetryAndTransitions(); weapons(); parity();
        System.out.println("checks="+checks+" failures="+failures);
        if(failures>0)System.exit(1);
    }
}
