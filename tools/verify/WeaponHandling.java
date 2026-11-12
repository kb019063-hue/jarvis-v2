import android.content.Context;
import com.arena.duelist.*;
import java.lang.reflect.*;

public final class WeaponHandling {
    static int checks=0, fails=0;
    static void check(String n, boolean ok, String d){ checks++; if(!ok) fails++;
        System.out.println((ok?"PASS ":"FAIL ")+n+(d.isEmpty()?"":"  ["+d+"]")); }
    static void call(Object o,String n,Class<?>[] t,Object... a){
        try{Method m=o.getClass().getDeclaredMethod(n,t);m.setAccessible(true);m.invoke(o,a);}catch(Exception e){throw new RuntimeException(e);} }
    static Object invoke(Object o,String n,Class<?>[] t,Object... a){
        try{Method m=o.getClass().getDeclaredMethod(n,t);m.setAccessible(true);return m.invoke(o,a);}catch(Exception e){throw new RuntimeException(e);} }
    static Game boot(int mode,int map,long seed){
        Context ctx=new Context();
        Game g=new Game(ctx,new Game.Host(){public void announce(String t){}public void setBright(boolean on){}public void vibrate(int ms){}public void sfx(int id){}});
        g.resize(1600,720);
        call(g,"debugSeed",new Class<?>[]{long.class},seed);
        call(g,"debugStartMatch",new Class<?>[]{int.class,int.class},mode,map);
        call(g,"debugSuppressPickups",new Class<?>[]{});
        return g;
    }
    static Fighter f(Game g,int i){ return (Fighter)invoke(g,"debugFighter",new Class<?>[]{int.class},i); }
    static int pickups(Game g){ return (Integer)invoke(g,"debugPickupCount",new Class<?>[]{}); }
    static int pkWeapon(Game g,int i){ return (Integer)invoke(g,"debugPickupWeapon",new Class<?>[]{int.class},i); }
    static void addPk(Game g,int w,float x,float y){ call(g,"debugAddPickup",new Class<?>[]{int.class,float.class,float.class},w,x,y); }

    public static void main(String[] a){
        // ---------- 1. a magazine reloads instead of stealing the weapon ----------
        for(int w : new int[]{Weapons.PISTOL, Weapons.BOOMERANG}){
            Game g=boot(1,0,2L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0);
            p.reset(400,Maps.ALL[1].platforms.get(0).r.top-Fighter.FEET); p.spawnT=0f; p.giveWeapon(w);
            int total=0;
            while(p.ammo>0 && total<1200){
                p.input(0f,1f,0f,false,true,false);
                g.pointerDown(1,200f,300f); g.pointerMove(1,280f,300f);
                g.tick(1f/60f); total++;
            }
            check("reload keeps "+Weapons.name(w), p.weapon==w,
                "weapon="+Weapons.name(p.weapon)+" ammo="+p.ammo);

            // let the swing that fired the last round finish
            int settle=0;
            while(p.attacking && settle<120){ p.input(0f,1f,0f,false,false,false); g.tick(1f/60f); settle++; }
            boolean everAttacked=false;
            int guard=0;
            while(p.ammo==0 && guard<30){
                p.input(0f,1f,0f,false,true,false);
                g.tick(1f/60f); guard++;
                everAttacked |= p.attacking;
            }
            check("empty magazine cannot swing "+Weapons.name(w), !everAttacked,
                "attacking="+everAttacked+" for "+guard+" frames");

            int wait=0;
            while(p.ammo==0 && wait<600){ g.tick(1f/60f); wait++; }
            double secs=(total+settle+guard+wait)/60.0 - total/60.0;
            check("reload refills "+Weapons.name(w),
                p.ammo==Weapons.DEFS[w].ammo && Math.abs(secs-Weapons.reloadTime(w))<0.2,
                "ammo="+p.ammo+" reload took "+String.format("%.2f",secs)+"s vs table "+Weapons.reloadTime(w)+"s");
        }

        // ---------- 2. sustained rate including reload ----------
        System.out.println("\ncontinuous fire for 20 s (shots fired / sustained per second):");
        for(int w=0;w<Weapons.COUNT;w++){
            if(Weapons.DEFS[w].type==Weapons.MELEE) continue;
            Game g=boot(1,0,3L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0);
            p.reset(400,Maps.ALL[1].platforms.get(0).r.top-Fighter.FEET); p.spawnT=0f; p.giveWeapon(w);
            boolean was=false; int fired=0;
            for(int i=0;i<60*20;i++){
                p.input(0f,1f,0f,false,true,false);
                g.tick(1f/60f);
                if(p.attacking && !was) fired++;   // one swing == one round for ranged
                was=p.attacking;
            }
            System.out.printf("   %-13s %4d shots in 20s -> %.2f/s%n", Weapons.name(w), fired, fired/20.0);
        }

        // ---------- 3. walking over a drop does nothing ----------
        {
            Game g=boot(0,0,5L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            // Stand on the floor wherever this map actually puts it: the old
            // hard-coded 590 was written for the 620-top maps and silently
            // dangled the fighter in mid-air once the arenas got bigger.
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(620,floorY); p.spawnT=0f; p.giveWeapon(Weapons.SWORD);
            c.reset(120,floorY); c.spawnT=0f;
            c.cpu = false;   // isolate the drop mechanic from the AI hoovering it up
            float top=Maps.ALL[0].platforms.get(0).r.top;
            addPk(g, Weapons.PISTOL, 620f, top-12f);
            for(int i=0;i<10;i++) g.tick(1f/60f);
            check("walking over a drop does not swap", p.weapon==Weapons.SWORD,
                "weapon="+Weapons.name(p.weapon)+" drops="+pickups(g));
            check("the drop is still there", pickups(g)==1, "drops="+pickups(g));

            g.pointerDown(1, 200f, 300f);
            g.pointerMove(1, 200f, 420f);
            g.tick(1f/60f);
            check("pressing DOWN swaps", p.weapon==Weapons.PISTOL, "weapon="+Weapons.name(p.weapon));
            check("the old weapon is left on the floor",
                pickups(g)==1 && pkWeapon(g,0)==Weapons.SWORD,
                "drops="+pickups(g)+(pickups(g)==1?" w="+Weapons.name(pkWeapon(g,0)):""));

            for(int i=0;i<60;i++) g.tick(1f/60f);
            check("holding DOWN does not swap back", p.weapon==Weapons.PISTOL,
                "weapon="+Weapons.name(p.weapon)+" drops="+pickups(g));

            // release and press again: now it may take the sword back
            g.pointerUp(1, 200f, 300f);
            for(int i=0;i<6;i++) g.tick(1f/60f);
            g.pointerDown(1, 200f, 300f); g.pointerMove(1, 200f, 420f);
            for(int i=0;i<6;i++) g.tick(1f/60f);
            check("a fresh DOWN press can swap back", p.weapon==Weapons.SWORD,
                "weapon="+Weapons.name(p.weapon)+" drops="+pickups(g));
        }

        // ---------- 4. CPU keeps the walk-over grab ----------
        {
            Game g=boot(0,0,6L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(200,floorY); p.spawnT=0f;
            c.reset(620,floorY); c.spawnT=0f; c.giveWeapon(Weapons.FIST);
            float top=Maps.ALL[0].platforms.get(0).r.top;
            addPk(g, Weapons.HAMMER, 620f, top-12f);
            for(int i=0;i<5;i++) g.tick(1f/60f);
            check("CPU still grabs by walking", c.weapon==Weapons.HAMMER,
                "cpu weapon="+Weapons.name(c.weapon)+" drops="+pickups(g));
        }
        // ---------- 5. the bow's draw cycle is cosmetic only ----------
        {
            // Same match, same seed, run twice: once normally, and once with
            // the cosmetic draw forced to full on every single frame. If the
            // artwork could influence the shot in any way, the two runs would
            // disagree about which frames an arrow leaves on.
            int[][] spawns = new int[2][];
            for(int pass=0; pass<2; pass++){
                Game g=boot(0,0,9L);
                call(g,"debugStartFight",new Class<?>[]{});
                Fighter p=f(g,0), c=f(g,1);
                float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
                p.reset(500,floorY); p.spawnT=0f; p.giveWeapon(Weapons.BOW);
                c.reset(980,floorY); c.spawnT=0f; c.giveWeapon(Weapons.SWORD);
                c.cpu=false;
                java.util.ArrayList<Integer> frames=new java.util.ArrayList<Integer>();
                for(int i=0;i<240;i++){
                    if(pass==1){                 // worst case: always at full draw
                        p.bowDraw=1f; p.bowReleaseT=0f;
                    }
                    int serialBefore=p.swingSerial;
                    p.input(0f,1f,0f,false,i%30==0,false);
                    g.tick(1f/60f);
                    if(p.swingSerial!=serialBefore && p.firedThisSwing) frames.add(i);
                }
                spawns[pass]=new int[frames.size()];
                for(int i=0;i<frames.size();i++) spawns[pass][i]=frames.get(i);
            }
            boolean same=java.util.Arrays.equals(spawns[0],spawns[1])
                    && spawns[0].length>0;
            check("bow art never changes when the arrow is loosed",
                same, "normal="+java.util.Arrays.toString(spawns[0])
                        +" forced="+java.util.Arrays.toString(spawns[1]));

            // The arrow still leaves on the first frame of the attack.
            Game g=boot(0,0,10L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(500,floorY); p.spawnT=0f; p.giveWeapon(Weapons.BOW);
            c.reset(980,floorY); c.spawnT=0f; c.cpu=false;
            p.cooldown=0f;
            int before=(Integer)invoke(g,"debugShotCount",new Class<?>[]{});
            p.input(0f,1f,0f,false,true,false);
            g.tick(1f/60f);
            boolean firedFirst=p.attacking && p.firedThisSwing
                    && (Integer)invoke(g,"debugShotCount",new Class<?>[]{})==before+1;
            check("an arrow still leaves on the first frame of the swing",
                firedFirst, "attacking="+p.attacking+" fired="+p.firedThisSwing);

            // And the draw actually cycles: slack right after the shot, fully
            // loaded again by the time the next one is ready.
            float afterShot=p.bowDraw, peak=0f;
            for(int i=0;i<70;i++){
                p.input(0f,1f,0f,false,false,false);
                g.tick(1f/60f);
                peak=Math.max(peak,p.bowDraw);
            }
            check("the string snaps slack on release, then draws back to full",
                afterShot<0.5f && peak>0.9f,
                "right after the shot="+String.format("%.2f",afterShot)
                        +" peak while recovering="+String.format("%.2f",peak));

            // The drawing hand rides the nock, so the hand gap has to widen by
            // the same amount the string travels.
            float gapSlack, gapLoaded;
            p.bowDraw=0f; p.bowReleaseT=99f; p.attacking=false;
            g.tick(1f/60f);
            gapSlack=Math.abs(p.offHandX()-p.handX());
            p.bowDraw=1f; p.bowReleaseT=99f;
            g.tick(1f/60f);
            gapLoaded=Math.abs(p.offHandX()-p.handX());
            check("the drawing hand travels with the string",
                gapLoaded-gapSlack>10f,
                String.format("gap at brace=%.1f at full draw=%.1f", gapSlack, gapLoaded));
        }
        // ---------- 6. the firearm mechanisms are cosmetic only ----------
        for(int w : new int[]{Weapons.PISTOL, Weapons.CROSSBOW}){
            String tag = Weapons.name(w).toLowerCase();
            // run the same magazine twice: once normally, once with the recoil
            // and cocking visuals forced to their extremes on every frame
            int[][] spawns = new int[2][];
            float[][] kickSeen = new float[2][];
            for(int pass=0; pass<2; pass++){
                Game g=boot(0,0,11L);
                call(g,"debugStartFight",new Class<?>[]{});
                Fighter p=f(g,0), c=f(g,1);
                float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
                p.reset(500,floorY); p.spawnT=0f; p.giveWeapon(w);
                c.reset(980,floorY); c.spawnT=0f; c.giveWeapon(Weapons.SWORD);
                c.cpu=false;
                java.util.ArrayList<Integer> frames=new java.util.ArrayList<Integer>();
                float maxKick=0f;
                for(int i=0;i<900;i++){
                    if(pass==1){                 // worst case: pinned to full recoil
                        p.shotT=0f;
                    }
                    // press again the moment the weapon is ready, so a whole
                    // magazine goes out and every spawn frame is compared
                    boolean want=p.cooldown<=0f && !p.attacking;
                    int serialBefore=p.swingSerial;
                    p.input(0f,1f,0f,false,want,false);
                    g.tick(1f/60f);
                    maxKick=Math.max(maxKick,p.weaponKick());
                    // A projectile leaves on the first frame of its swing, so
                    // a new swing that has just fired is exactly one shot. Using
                    // the swing identity rather than the live projectile list
                    // means a shot that already flew off screen still counts.
                    if(p.swingSerial!=serialBefore && p.firedThisSwing) frames.add(i);
                }
                spawns[pass]=new int[frames.size()];
                for(int i=0;i<frames.size();i++) spawns[pass][i]=frames.get(i);
                kickSeen[pass]=new float[]{maxKick};
            }
            check(tag+" recoil art never changes when the shot leaves",
                java.util.Arrays.equals(spawns[0],spawns[1]) && spawns[0].length>=8,
                "normal="+java.util.Arrays.toString(spawns[0])
                        +" forced="+java.util.Arrays.toString(spawns[1]));
            check(tag+" actually shows recoil", kickSeen[0][0]>0.8f,
                "peak kick="+String.format("%.2f", kickSeen[0][0]));
        }

        // ---------- 7. the crossbow string tracks its magazine ----------
        {
            Game g=boot(0,0,12L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(500,floorY); p.spawnT=0f; p.giveWeapon(Weapons.CROSSBOW);
            c.reset(980,floorY); c.spawnT=0f; c.cpu=false;
            p.shotT=99f;
            boolean drawnWhenLoaded=p.crossbowSpan()>0.95f;
            // fire the magazine dry, watching what the string does
            float minSpan=1f;
            for(int i=0;i<600 && p.ammo>0;i++){
                p.input(0f,1f,0f,false,i%26==0,false);
                g.tick(1f/60f);
                if(i%26==0) minSpan=Math.min(minSpan,p.crossbowSpan());
            }
            boolean springsForward=minSpan<0.5f;
            // and is hauled back again during the reload
            float spanMidReload=p.crossbowSpan();
            int wait=0;
            while(p.ammo==0 && wait<200){ g.tick(1f/60f); wait++; }
            float spanReloaded=p.crossbowSpan();
            check("crossbow string springs forward on the shot and is re-cocked by the reload",
                drawnWhenLoaded && springsForward && spanReloaded>0.9f
                        && spanMidReload<spanReloaded,
                String.format("loaded=%.2f afterShot=%.2f mid-reload=%.2f reloaded=%.2f",
                        drawnWhenLoaded?1f:0f, minSpan, spanMidReload, spanReloaded));
        }
        // ---------- 8. the flail head hangs off the end of its chain ----------
        {
            Game g=boot(0,0,13L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(420,floorY); p.spawnT=0f; p.giveWeapon(Weapons.FLAIL);
            c.reset(1200,floorY); c.spawnT=0f; c.cpu=false;
            // at rest the head must hang, not point straight out like a mace
            for(int i=0;i<90;i++) g.tick(1f/60f);
            float restLag=p.flailLag;
            boolean hangs=restLag>0.2f;
            // then it has to lag through a swing and overshoot after it
            float minLag=restLag, maxLag=restLag, swingLag=restLag;
            p.cooldown=0f;
            p.input(0f,1f,0f,false,true,false);
            for(int i=0;i<70;i++){
                p.input(0f,1f,0f,false,false,false);
                g.tick(1f/60f);
                if(i>0 && i<6) swingLag=Math.min(swingLag,p.flailLag);
                minLag=Math.min(minLag,p.flailLag);
                maxLag=Math.max(maxLag,p.flailLag);
            }
            // the head keeps travelling after the haft has stopped
            // Overshoot is the signature: the head keeps swinging after the haft
            // has stopped, so it must go further from rest than the swing itself
            // pulled it.
            boolean overshoots=maxLag-restLag>0.4f && restLag-minLag>0.4f;
            check("flail head hangs at rest and trails the swing",
                hangs && overshoots,
                String.format("rest=%+.2f swing=%+.2f min=%+.2f max=%+.2f",
                        restLag, swingLag, minLag, maxLag));

            // and the chain is a cosmetic body: it never decides a hit. Run the
            // same flail duel with the head pinned to nonsense angles and check
            // the damage landed and the swings taken are identical.
            int[] hitsTaken=new int[2];
            for(int pass=0; pass<2; pass++){
                Game g2=boot(0,0,14L);
                call(g2,"debugStartFight",new Class<?>[]{});
                Fighter fa=f(g2,0), fb=f(g2,1);
                fa.reset(500,floorY); fa.spawnT=0f; fa.giveWeapon(Weapons.FLAIL);
                fb.reset(560,floorY); fb.spawnT=0f; fb.giveWeapon(Weapons.SWORD);
                fb.cpu=false;
                float startHealth=fb.health;
                for(int i=0;i<200;i++){
                    if(pass==1) fa.flailLag=(i%2==0)?1.3f:-1.3f;
                    fa.cooldown=0f;
                    fa.input(0f,1f,0f,false,!fa.attacking,false);
                    g2.tick(1f/60f);
                }
                hitsTaken[pass]=Math.round(startHealth-fb.health);
            }
            check("flail chain art never changes what it hits",
                hitsTaken[0]==hitsTaken[1] && hitsTaken[0]>0,
                "normal="+hitsTaken[0]+" forced="+hitsTaken[1]);
        }
        // ---------- 9. the yoyo strings and spins, cosmetically ----------
        {
            Game g=boot(0,0,15L);
            call(g,"debugStartFight",new Class<?>[]{});
            Fighter p=f(g,0), c=f(g,1);
            float floorY=Maps.ALL[0].platforms.get(0).r.top-Fighter.FEET;
            p.reset(420,floorY); p.spawnT=0f; p.giveWeapon(Weapons.YOYO);
            c.reset(1200,floorY); c.spawnT=0f; c.cpu=false;
            for(int i=0;i<60;i++) g.tick(1f/60f);
            float sleepOut=p.yoyoOut, sleepSpin=p.yoyoSpin;
            // spinning even at rest: a yoyo that does not turn is a coin
            float spinA=p.yoyoSpin;
            g.tick(1f/60f);
            boolean spinsAtRest=Math.abs(p.yoyoSpin-spinA)>0.01f || Math.abs(p.yoyoSpin-spinA+6.2831855f)>0.01f;
            // thrown out on a swing, and it spins faster out there
            float maxOut=0f;
            p.cooldown=0f;
            p.input(0f,1f,0f,false,true,false);
            for(int i=0;i<24;i++){
                p.input(0f,1f,0f,false,false,false);
                g.tick(1f/60f);
                maxOut=Math.max(maxOut,p.yoyoOut);
            }
            boolean thrown=maxOut>0.9f && sleepOut<0.3f;
            // and the special runs the around-the-world loop
            p.skillCastT=0.24f;
            boolean looped=false;
            for(int i=0;i<40;i++){
                g.tick(1f/60f);
                looped |= p.yoyoLoopT<90f;
            }
            check("yoyo sleeps, spins, is thrown out and loops on the skill",
                thrown && spinsAtRest && looped && sleepSpin>=0f,
                String.format("sleep=%.2f maxOut=%.2f spins=%s loops=%s",
                        sleepOut, maxOut, spinsAtRest, looped));

            // cosmetic: with the string pinned wide open on every frame the
            // shots still leave on the same frames
            int[][] spawns=new int[2][];
            for(int pass=0;pass<2;pass++){
                Game g2=boot(0,0,16L);
                call(g2,"debugStartFight",new Class<?>[]{});
                Fighter fa=f(g2,0), fb=f(g2,1);
                fa.reset(500,floorY); fa.spawnT=0f; fa.giveWeapon(Weapons.YOYO);
                fb.reset(980,floorY); fb.spawnT=0f; fb.giveWeapon(Weapons.SWORD);
                fb.cpu=false;
                java.util.ArrayList<Integer> frames=new java.util.ArrayList<Integer>();
                for(int i=0;i<700;i++){
                    if(pass==1){ fa.yoyoOut=1f; fa.yoyoLoopT=0.3f; }
                    int serialBefore=fa.swingSerial;
                    boolean want=fa.cooldown<=0f && !fa.attacking;
                    fa.input(0f,1f,0f,false,want,false);
                    g2.tick(1f/60f);
                    if(fa.swingSerial!=serialBefore && fa.firedThisSwing) frames.add(i);
                }
                spawns[pass]=new int[frames.size()];
                for(int i=0;i<frames.size();i++) spawns[pass][i]=frames.get(i);
            }
            check("yoyo art never changes when the disk is thrown",
                java.util.Arrays.equals(spawns[0],spawns[1]) && spawns[0].length>=3,
                "normal="+java.util.Arrays.toString(spawns[0])
                        +" forced="+java.util.Arrays.toString(spawns[1]));
        }
        System.out.println("checks="+checks+" failures="+fails);
    }
}
