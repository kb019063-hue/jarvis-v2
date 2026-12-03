package com.arena.duelist;

import android.graphics.RectF;

import java.util.List;
import java.util.Random;

/** Opponent AI: 5-tier tactical reaction (EASY..IMPOSSIBLE), predictive aim, parries & punishes. */
public final class Cpu {

    private static final float MAX_ROUTE_RISE = 155f;
    /**
     * Gap a jump can actually clear while also gaining height. Anything wider
     * is advertised to BFS but not executable, which deadlocks the route.
     */
    private static final float MAX_ROUTE_GAP_GAPPED = 260f;

    private final Random rnd = new Random();
    private float thinkTimer;
    private float attackTimer;
    private float move;
    private boolean jump, attack, shield;
    private int evadeDir;
    private float aimX = 1f, aimY = 0f;

    /** Committed landing platform while airborne; prevents panic jump spam. */
    private int routePlatform = -1;
    private float routeLandingX;
    private float jumpCooldown;
    private float shieldHoldT;
    private float shieldCooldown;
    private float parryCooldown;

    public void reset() {
        thinkTimer = 0;
        attackTimer = 0;
        move = 0;
        jump = false;
        attack = false;
        shield = false;
        evadeDir = 0;
        aimX = 1f;
        aimY = 0f;
        routePlatform = -1;
        routeLandingX = 0f;
        jumpCooldown = 0f;
        shieldHoldT = 0f;
        shieldCooldown = 0f;
        parryCooldown = 0f;
    }

    void seed(long seed) { rnd.setSeed(seed); }

    public float move() {
        return move;
    }

    public float aimX() {
        return aimX;
    }

    public float aimY() {
        return aimY;
    }

    public boolean jump() {
        boolean j = jump;
        jump = false;
        return j;
    }

    public int consumeEvade() {
        int e = evadeDir;
        evadeDir = 0;
        return e;
    }

    public boolean attack() {
        boolean a = attack;
        attack = false;
        return a;
    }

    public boolean shield() {
        return shield;
    }

    public void think(Fighter me, Fighter foe, Maps.Arena arena, float dt, int level) {
        think(me, foe, arena, dt, level, null);
    }

    public void think(Fighter me, Fighter foe, Maps.Arena arena, float dt, int level,
                      List<Projectile> shots) {
        think(me, foe, arena, dt, level, shots, null, 0);
    }

    public void think(Fighter me, Fighter foe, Maps.Arena arena, float dt, int level,
                      List<Projectile> shots, Fighter[] fighters, int fighterCount) {
        if (me.dead || foe.dead || me.down) {
            move = 0;
            attack = false;
            shield = false;
            jump = false;
            routePlatform = -1;
            shieldHoldT = 0f;
            return;
        }

        int tier = Math.max(0, Math.min(4, level));
        thinkTimer -= dt;
        attackTimer = Math.max(0f, attackTimer - dt);
        jumpCooldown = Math.max(0f, jumpCooldown - dt);
        shieldCooldown = Math.max(0f, shieldCooldown - dt);
        parryCooldown = Math.max(0f, parryCooldown - dt);

        float reaction = tier == 0 ? 0.40f
                : (tier == 1 ? 0.26f : (tier == 2 ? 0.16f : (tier == 3 ? 0.09f : 0.0f)));

        float dx = foe.x - me.x;
        float dy = foe.y - me.y;
        float dist = Math.abs(dx);
        float dir = dx >= 0 ? 1f : -1f;

        boolean ranged = Weapons.DEFS[me.weapon].type != Weapons.MELEE;
        // Predictive ballistic lead on higher difficulty tiers for ranged weapons.
        float aimDx = dx;
        float aimDy = dy;
        if (ranged && tier >= 1) {
            float leadScale = tier == 1 ? 0.28f : (tier == 2 ? 0.50f : 0.66f);
            float defSpd = Weapons.DEFS[me.weapon].speed;
            float projSpeed = defSpd > 100f ? defSpd : 900f;
            float tFlight = Math.min(0.34f, dist / projSpeed) * leadScale;
            aimDx += foe.vx * tFlight;
            aimDy += Math.max(-24f, Math.min(24f, foe.vy * tFlight * 0.16f));
            // spawnShot already adds baseline sight-loft for BOW/KUNAI/POTION/BOMB;
            // add only residual long-arc gravity compensation beyond 240px.
            float farT = Math.max(0f, (dist - 240f) / projSpeed) * leadScale;
            if (me.weapon == Weapons.BOMB) {
                aimDy -= 0.5f * 620f * farT * farT;
            } else if (me.weapon == Weapons.POTION) {
                aimDy -= 0.5f * 320f * farT * farT;
            } else if (me.weapon == Weapons.BOW || me.weapon == Weapons.KUNAI) {
                aimDy -= 0.5f * 130f * farT * farT;
            } else if (me.weapon == Weapons.CHAIN_HOOK) {
                aimDy -= 0.5f * 85f * tFlight * tFlight;
            } else if (me.weapon == Weapons.FLAMETHROWER) {
                aimDy += 0.5f * 38f * tFlight * tFlight;
            }
        }
        float aimLength = (float) Math.sqrt(aimDx * aimDx + aimDy * aimDy);
        aimX = aimLength > 1f ? aimDx / aimLength : dir;
        aimY = aimLength > 1f ? aimDy / aimLength : 0f;

        // Punish openings immediately on HARD / INSANE when foe's guard shatters or reloads.
        boolean punishWindow = tier >= 2
                && (foe.shieldBroken || foe.down || foe.reloadT > 0.30f);
        if (punishWindow && thinkTimer > 0.04f) {
            thinkTimer = 0f;
        }

        // Once a route jump starts, commit to its landing. Changing decision
        // every frame over a pit was how the old AI steered itself into water.
        if (routePlatform >= 0 && !me.onGround
                && (dist > me.weaponReach() + 44f || Math.abs(dy) > 65f)) {
            followRoute(me, arena);
            return;
        }
        if (me.onGround) {
            routePlatform = -1;
        }

        // Actual danger and look-ahead are different. Most importantly, backing
        // away from a hazard must not request another jump on every landing.
        boolean hazardHere = hazardDanger(me, arena, me.x, Fighter.HALF_W);
        if (hazardHere) {
            attack = false;
            shield = false;
            shieldHoldT = 0f;
            jump = false;
            // Standing in a clearable pit with the foe on the far side must not
            // mean "back out the way I came". Retreating here is what made the
            // CPU oscillate against a pit edge forever: it stepped in, bailed
            // out, walked back, stepped in again, and the match never resolved.
            // Hop across instead when the far bank is safe ground.
            if (me.onGround && jumpableHazard(me, arena, dir)) {
                move = dir;
                jump = true;
                return;
            }
            move = hazardEscape(me, arena);
            return;
        }

        // Reach is measured from the physical hand, not the catalogue's blade
        // length alone. Fists used to stop attacking at 30.6px while body push
        // kept fighters >=32px apart: an unreachable attack condition.
        float strikeRange = me.weaponReach() + 44f;
        boolean sameHeight = Math.abs(dy) < (ranged ? 225f : 65f);
        boolean close = sameHeight && dist <= strikeRange;
        boolean ready = !me.attacking && me.cooldown <= 0f
                && me.hurtT <= 0f && me.spawnT <= 0f;
        attack = false;
        evadeDir = 0;

        // Tactical Evasion Techniques (Phantom Roll / Cross-Up / Air-Dash) for NORMAL..IMPOSSIBLE:
        if (tier >= 1 && me.canEvade() && !arena.saws.isEmpty()) {
            for (int si = 0; si < arena.saws.size(); si++) {
                Maps.SawBlade sw = arena.saws.get(si);
                float sx = sw.xAt(arena.worldTime);
                float sy = sw.yAt(arena.worldTime);
                if (Math.hypot(me.x - sx, (me.y - 6f) - sy) < sw.r + 34f) {
                    int pref = dir != 0 ? (int) dir : (me.x >= sx ? 1 : -1);
                    evadeDir = safeEvadeDir(me, arena, pref);
                    break;
                }
            }
        }

        // Tactical projectile & melee defense for HARD (2), INSANE (3), and IMPOSSIBLE (4).
        float shotThreatT = incomingProjectileEta(me, shots, fighters, fighterCount);
        if (evadeDir == 0 && tier >= 2 && me.canEvade()) {
            boolean dodgeShot = shotThreatT > 0f
                    && shotThreatT <= (tier == 4 ? 0.24f : 0.18f)
                    && (me.shieldBroken || me.shield < 24f || (tier >= 3 && rnd.nextFloat() < 0.36f));
            boolean dodgeMelee = foe.attacking && Math.abs(dy) < 58f
                    && dist <= foe.weaponReach() + 40f
                    && (foe.skillDashT > 0f || me.shieldBroken
                    || (tier >= 3 && !ready && rnd.nextFloat() < (tier == 4 ? 0.52f : 0.24f)));
            if (dodgeShot || dodgeMelee) {
                int pref = ranged ? (int) -dir : (int) dir; // melee cross-ups through foe; ranged backsteps
                evadeDir = safeEvadeDir(me, arena, pref);
            }
        }
        boolean canParryBlade = !ranged && !me.isFistStyle()
                && me.weapon != Weapons.HAMMER
                && me.hurtT <= 0f && me.spawnT <= 0f
                && me.mantleT <= 0f && me.evadeT <= 0f;
        float parryWindow = tier == 4 ? 0.28f : 0.19f;
        if (tier >= 3 && shotThreatT > 0f && shotThreatT <= parryWindow
                && canParryBlade && parryCooldown <= 0f && !me.shieldBroken) {
            // INSANE / IMPOSSIBLE: active downward-torso blade parry deflects bullets back!
            shield = false;
            shieldHoldT = 0f;
            me.faceDirection(dx >= 0 ? 1 : -1);
            me.triggerDownwardSlash();
            parryCooldown = tier == 4 ? 0.04f : 0.55f;
        } else if (tier >= 2 && !me.shieldBroken
                && me.shield > (tier == 4 ? 8f : 28f) && shieldCooldown <= 0f) {
            boolean imminentMelee = foe.attacking && (tier == 4 || !ready)
                    && Math.abs(dy) < 62f && dist <= foe.weaponReach() + 48f;
            boolean imminentShot = shotThreatT > 0f
                    && shotThreatT <= (tier == 4 ? 0.34f : (tier >= 3 ? 0.30f : 0.24f));
            float maxHold = tier == 4 ? 0.15f : 0.34f;
            if (imminentShot || (tier >= 3 && imminentMelee)) {
                shieldHoldT += dt;
                if (shieldHoldT <= maxHold) {
                    shield = true;
                    move = 0f;
                    return;
                }
                shield = false;
                shieldHoldT = 0f;
                shieldCooldown = tier == 4 ? 0.12f : 0.72f;
            } else {
                if (shieldHoldT > 0f) {
                    shieldCooldown = tier == 4 ? 0.08f : 0.35f;
                }
                shield = false;
                shieldHoldT = 0f;
            }
        } else {
            shield = false;
            shieldHoldT = 0f;
        }

        // INSANE / IMPOSSIBLE evasive hop over incoming projectiles when shield is unavailable.
        if (tier >= 3 && shotThreatT > 0f && shotThreatT <= 0.26f
                && me.onGround && !hazardDanger(me, arena, me.x + dir * 36f, 36f)) {
            requestJump(me);
        }

        // Bomb Tag evasion: if foe carries the live bomb, kite away across safe floor/ledges!
        if (foe.bombTagHaste && !me.bombTagHaste && dist < 340f) {
            if (safeStep(me, arena, -dir)) {
                move = -dir;
                if (dist < 130f && me.onGround && !hazardDanger(me, arena, me.x - dir * 50f, 36f)) {
                    requestJump(me);
                }
                return;
            } else if (me.onGround && dist < 175f) {
                // Cornered near pit: vault over the bomb carrier toward arena center!
                move = dir;
                requestJump(me);
                return;
            }
        }

        // Close combat takes precedence over routing. Even on different ledges,
        // an opponent already in reach must not be ignored to plan another jump.
        if (!ranged && close) {
            routePlatform = -1;
            jump = false;
            float ideal = tier == 4
                    ? Math.max(32f, me.weaponReach() * 0.78f + 22f)
                    : Math.max(34f, me.weaponReach() * 0.65f + 28f);
            if (tier == 4 && !ready && dist < foe.weaponReach() + 34f
                    && safeStep(me, arena, -dir)) {
                // Micro-shimmy out of foe's counter-swing during own recovery, then snap back in!
                move = -dir * 0.95f;
            } else {
                move = dist > ideal + 4f ? dir * (tier == 4 ? 1.0f : (punishWindow ? 0.85f : 0.45f)) : 0f;
            }
            attack = requestAttack(ready, tier, punishWindow);
            return;
        }

        if (me.onGround && navigate(me, foe, arena)) return;

        // Probe ahead only as far as the opponent. A fixed 85 px look-ahead
        // reached past a foe standing near the arena wall, into the edge lava
        // below, so the CPU kept retreating instead of closing in for the kill.
        float probe = Math.min(85f, Math.max(0f, dist - 30f));
        boolean hazardAhead = probe > 8f && hazardDanger(me, arena, me.x + dir * probe, 48f);
        if (hazardAhead) {
            // A pit that can be cleared should be cleared, not treated as a
            // wall. The old code always backed off, so a hazard sitting between
            // the CPU and a hurt player became an unbreakable stalemate and the
            // match never resolved. Hop it when the far side is safe ground and
            // the gap is inside one jump's reach.
            if (me.onGround && clearablePitAhead(me, arena, dir)) {
                // Walk up to the pit, then hop it. Reversing the moment the
                // probe grazed the pit meant the CPU never got within jump
                // range, so it paced between two pits for the whole match and
                // the round never ended.
                move = dir;
                jump = jumpableHazard(me, arena, dir);
                attack = false;
                return;
            }
            jump = false;
            move = -dir;
            // A ranged fighter can still fire while retreating from an edge.
            attack = requestAttack(ranged && sameHeight && ready && clearShot(me, foe, arena),
                    tier, punishWindow);
            return;
        }

        if (ranged) {
            boolean reloading = me.reloadT > 0.05f;
            boolean shortTether = me.weapon == Weapons.YOYO || me.weapon == Weapons.BOOMERANG
                    || me.weapon == Weapons.FLAMETHROWER || me.weapon == Weapons.CHAIN_HOOK;
            float maxShotDist = me.weapon == Weapons.FLAMETHROWER ? 380f
                    : (me.weapon == Weapons.YOYO || me.weapon == Weapons.BOOMERANG ? 360f
                    : (me.weapon == Weapons.CHAIN_HOOK ? 460f : 720f));
            attack = requestAttack(!reloading && sameHeight && dist < maxShotDist
                    && ready && clearShot(me, foe, arena), tier, punishWindow);
            if (thinkTimer <= 0f) {
                thinkTimer = reaction;
                if (me.bombTagHaste) {
                    // Carrying the Bomb Tag fuse: close in aggressively to tag or hit!
                    move = dir;
                    if (!safeStep(me, arena, move)) move = 0f;
                } else {
                    float keepAway = me.weapon == Weapons.CHAIN_HOOK ? 115f
                            : (shortTether ? 140f : (reloading && tier >= 2 ? 245f : 185f));
                    float closeIn = me.weapon == Weapons.FLAMETHROWER ? 250f
                            : (shortTether ? 265f : 355f);
                    move = dist > closeIn ? dir : (dist < keepAway ? -dir * 0.92f : 0f);
                    if (!safeStep(me, arena, move)) {
                        boolean meleeRush = Weapons.DEFS[foe.weapon].type == Weapons.MELEE
                                && (foe.attacking || dist < 105f);
                        if (meleeRush && move * dir < 0f && dist < 120f
                                && me.onGround && jumpCooldown <= 0f && tier >= 2
                                && !hasOverheadLedge(me, arena, dir)
                                && !hazardDanger(me, arena, me.x + dir * 75f, 36f)) {
                            move = dir;
                            requestJump(me);
                        } else {
                            move = 0f;
                        }
                    }
                }
            }
            return;
        }

        if (thinkTimer <= 0f) {
            thinkTimer = reaction;
            move = dir;
            if (dy < -70f && me.onGround) requestJump(me);
        }
    }

    /** Returns shortest positive time-to-impact (seconds) of a hostile projectile, or -1f. */
    private float incomingProjectileEta(Fighter me, List<Projectile> shots,
                                        Fighter[] fighters, int fighterCount) {
        if (shots == null || shots.isEmpty()) {
            return -1f;
        }
        float best = -1f;
        for (int i = 0, n = shots.size(); i < n; i++) {
            Projectile p = shots.get(i);
            if (p.owner == me.id || p.life <= 0f) {
                continue;
            }
            if (fighters != null && p.owner >= 0 && p.owner < fighterCount
                    && fighters[p.owner] != null && fighters[p.owner].team == me.team) {
                continue;
            }
            float rx = me.x - p.x;
            float ry = (me.y - 8f) - p.y;
            float v2 = p.vx * p.vx + p.vy * p.vy;
            if (v2 < 900f) {
                continue;
            }
            float dot = rx * p.vx + ry * p.vy;
            if (dot <= 0f) {
                continue; // moving away
            }
            float eta = dot / v2;
            if (eta > 0.42f) {
                continue;
            }
            float hitX = p.x + p.vx * eta;
            float hitY = p.y + p.vy * eta;
            if (Math.abs(hitX - me.x) <= 44f + p.r && Math.abs(hitY - (me.y - 6f)) <= 56f + p.r) {
                if (best < 0f || eta < best) {
                    best = eta;
                }
            }
        }
        return best;
    }

    private boolean requestAttack(boolean ready, int level, boolean punish) {
        if (!ready || attackTimer > 0f) return false;
        // Difficulty changes cadence across all 5 tiers; IMPOSSIBLE (4) has 0-frame hesitation.
        int tier = Math.max(0, Math.min(4, level));
        if (tier == 4) {
            attackTimer = 0f;
            return true;
        }
        float baseCd = tier == 0 ? 0.46f : (tier == 1 ? 0.30f : (tier == 2 ? 0.18f : 0.09f));
        if (punish) {
            baseCd *= 0.55f;
        }
        attackTimer = baseCd + rnd.nextFloat() * 0.07f;
        return true;
    }

    private boolean clearShot(Fighter me, Fighter foe, Maps.Arena arena) {
        for (int i = 0, n = arena.platforms.size(); i < n; i++) {
            Maps.Platform platform = arena.platforms.get(i);
            if (Projectile.segmentRectEntry(platform.r, me.handX(), me.handY(),
                    foe.x, foe.y - 8f, 3f) >= 0f) return false;
        }
        return true;
    }

    private boolean hasOverheadLedge(Fighter me, Maps.Arena arena, float dir) {
        float x0 = Math.min(me.x, me.x + dir * 85f);
        float x1 = Math.max(me.x, me.x + dir * 85f);
        float footY = me.y + Fighter.FEET;
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (r.right > x0 && r.left < x1 && r.top < footY - 30f && r.top > footY - 210f) {
                return true;
            }
        }
        return false;
    }

    /** No blind retreat/dash off a ledge. A supported floor must be ahead. */
    private boolean safeStep(Fighter me, Maps.Arena arena, float direction) {
        if (Math.abs(direction) < 0.01f) return true;
        float x = me.x + Math.signum(direction) * 90f;
        if (me.kooutMode && (x <= arena.bounds.left + 44f || x >= arena.bounds.right - 44f)) {
            return false;
        }
        for (int i = 0, n = arena.platforms.size(); i < n; i++) {
            Maps.Platform p = arena.platforms.get(i);
            if (x >= p.r.left + 20f && x <= p.r.right - 20f
                    && Math.abs(p.r.top - (me.y + Fighter.FEET)) < 40f) return true;
        }
        return false;
    }

    /** Safe horizontal objective pursuit: avoids walking into pits, void edges, or active hazards. */
    boolean safeObjectiveStep(Fighter me, Maps.Arena arena, float direction) {
        if (Math.abs(direction) < 0.01f) return true;
        float stepX = me.x + Math.signum(direction) * 68f;
        if (stepX <= arena.bounds.left + 36f || stepX >= arena.bounds.right - 36f) {
            return false;
        }
        if (hazardDanger(me, arena, stepX, 38f)) {
            return false;
        }
        float feetY = me.y + Fighter.FEET;
        for (int i = 0, n = arena.platforms.size(); i < n; i++) {
            RectF r = arena.platforms.get(i).r;
            if (stepX >= r.left + 12f && stepX <= r.right - 12f
                    && r.top >= feetY - 24f && r.top <= feetY + 180f
                    && !dropHitsHazard(arena, stepX, r.top)) {
                return true;
            }
        }
        return false;
    }

    boolean skillSafe(Fighter me, Maps.Arena arena) {
        if (me.weapon == Weapons.CROSSBOW || me.weapon == Weapons.LASER_GUN
                || me.weapon == Weapons.SNIPER || me.weapon == Weapons.YOYO
                || me.weapon == Weapons.FLAMETHROWER || me.weapon == Weapons.ROCKET) {
            return Math.abs(aimY) < 0.30f && safeStep(me, arena, -aimX);
        }
        boolean dash = me.weapon == Weapons.FIST || me.weapon == Weapons.SWORD
                || me.weapon == Weapons.SPEAR || me.weapon == Weapons.DUAL_SABERS
                || me.weapon == Weapons.ENERGY_BLADE
                || me.weapon == Weapons.KATANA || me.weapon == Weapons.GAUNTLETS
                || me.weapon == Weapons.BLINK_DAGGER || me.weapon == Weapons.SCYTHE
                || me.weapon == Weapons.HOVER_BOOTS || me.weapon == Weapons.TRIDENT
                || me.weapon == Weapons.PORTAL_GUN || me.weapon == Weapons.FLAIL
                || me.weapon == Weapons.UMBRELLA || me.weapon == Weapons.NUNCHUCKS
                || me.weapon == Weapons.CHAINSAW || me.weapon == Weapons.SCROLL
                || me.weapon == Weapons.TWINBLADE || me.weapon == Weapons.TONFA
                || me.weapon == Weapons.VORTEX_BLADE;
        return !dash || (Math.abs(aimY) < 0.30f && safeStep(me, arena, aimX));
    }

    /** Difficulty-scaled tactical release-skill decision for Game's CPU ability hook. */
    boolean wantsSkill(Fighter me, Fighter foe, Maps.Arena arena, float dt, int level) {
        if (me.abilityT > 0f || me.dead || me.down || foe.dead || me.shieldOn) {
            return false;
        }
        int tier = Math.max(0, Math.min(4, level));
        if (tier == 0 && rnd.nextFloat() > 0.35f * dt) {
            return false;
        }
        if (!skillSafe(me, arena)) {
            return false;
        }
        float dist = Math.abs(foe.x - me.x);
        float dy = Math.abs(foe.y - me.y);
        if (dy > 110f) {
            return false;
        }
        float maxSkillDist = (me.weapon == Weapons.BLINK_DAGGER || me.weapon == Weapons.CHAIN_HOOK
                || me.weapon == Weapons.BOW || me.weapon == Weapons.PISTOL
                || me.weapon == Weapons.WAND || me.weapon == Weapons.ICE_STAFF
                || me.weapon == Weapons.SHURIKEN || me.weapon == Weapons.CROSSBOW
                || me.weapon == Weapons.PORTAL_GUN || me.weapon == Weapons.LASER_GUN
                || me.weapon == Weapons.CARDS || me.weapon == Weapons.SCEPTER
                || me.weapon == Weapons.YOYO || me.weapon == Weapons.PAINT_BRUSH
                || me.weapon == Weapons.SNIPER || me.weapon == Weapons.LIGHT_WHEELS
                || me.weapon == Weapons.SCROLL || me.weapon == Weapons.GRIMOIRE
                || me.weapon == Weapons.POTION || me.weapon == Weapons.ROCKET
                || me.weapon == Weapons.WHIP || me.weapon == Weapons.METEOR_STAFF
                || me.weapon == Weapons.TESLA_COIL || me.weapon == Weapons.VORTEX_BLADE) ? 380f : 235f;
        if (dist > maxSkillDist) {
            return false;
        }
        if (tier == 4) {
            return true;
        }
        boolean tacticalTrigger = tier >= 2 && (foe.shieldOn || foe.shieldBroken
                || foe.reloadT > 0.25f || (me.weapon == Weapons.SCYTHE && me.health < me.maxHealth * 0.75f));
        float rate = tier == 0 ? 0.35f : (tier == 1 ? 0.85f : (tier == 2 ? 1.8f : 3.2f));
        if (tacticalTrigger) {
            rate *= 2.4f;
        }
        return rnd.nextFloat() < rate * dt;
    }

    /** Choose and execute one platform-to-platform step toward the opponent. */
    private boolean navigate(Fighter me, Fighter foe, Maps.Arena arena) {
        int current = supportingPlatform(me, arena);
        if (current < 0) {
            return false;
        }
        int foePlatform = supportingPlatform(foe, arena);
        if (current == foePlatform) {
            return false;
        }

        int next = chooseNextPlatform(me, foe, arena, current, foePlatform);
        if (next < 0) {
            return false;
        }

        RectF from = arena.platforms.get(current).r;
        RectF to = arena.platforms.get(next).r;
        float dir = to.centerX() >= from.centerX() ? 1f : -1f;
        float rise = from.top - to.top;
        float overlapLeft = Math.max(from.left, to.left);
        float overlapRight = Math.min(from.right, to.right);

        // A higher ledge overhead can be reached by jumping through its one-way
        // underside and landing on top. Align first, then commit to the jump.
        if (rise > 24f && overlapRight > overlapLeft) {
            float landing = clamp(me.x, overlapLeft + 24f, overlapRight - 24f);
            if (Math.abs(me.x - landing) > 24f) {
                move = landing > me.x ? 1f : -1f;
                jump = false;
                return true;
            }
            move = 0f;
            attack = false;
            shield = false;
            if (jumpCooldown <= 0f) {
                routePlatform = next;
                routeLandingX = landing;
                requestJump(me);
            } else {
                jump = false;
            }
            return true;
        }

        // Dropping to a lower platform needs a committed walk off the edge, not
        // a jump. The airborne controller then steers to the selected landing.
        if (to.top > from.top + 24f) {
            routePlatform = next;
            // Land as close to the opponent as the lower platform allows.
            routeLandingX = clamp(foe.x, to.left + 24f, to.right - 24f);
            // Walk to the ledge edge that actually drops onto safe `to` ground.
            // Wing platforms hug the arena wall / edge pit on their outer side,
            // so dropping off that outer lip either hits the wall or lands in
            // lava (triggering hazardEscape back onto the wing forever).
            float leftDropX = from.left - 24f;
            float rightDropX = from.right + 24f;
            boolean canDropLeft = leftDropX >= to.left + 16f
                    && leftDropX > arena.bounds.left + 30f
                    && !dropHitsHazard(arena, leftDropX, to.top);
            boolean canDropRight = rightDropX <= to.right - 16f
                    && rightDropX < arena.bounds.right - 30f
                    && !dropHitsHazard(arena, rightDropX, to.top);
            float exitX;
            if (canDropLeft && !canDropRight) {
                exitX = from.left - 40f;
            } else if (canDropRight && !canDropLeft) {
                exitX = from.right + 40f;
            } else if (foe.x < from.left) {
                exitX = from.left - 40f;
            } else if (foe.x > from.right) {
                exitX = from.right + 40f;
            } else {
                exitX = me.x < from.centerX() ? from.left - 40f : from.right + 40f;
            }
            move = exitX > me.x ? 1f : -1f;
            attack = false;
            shield = false;
            jump = false;
            return true;
        }

        // Separated level/higher ledges need a takeoff near the current edge.
        //
        // The takeoff must be the edge of `from` that FACES the target, and it
        // must stop short of actually leaving the platform. Aiming at the far
        // edge of a wide deck sent the CPU on a long walk to a spot with no
        // target above it: on the main floor (which spans the whole arena) it
        // walked to the arena's own edge and then jumped at nothing, forever.
        // Clamping the takeoff into the band that is actually under the target
        // keeps the walk short and the jump meaningful.
        float reachLo = Math.max(from.left + 14f, to.left + 14f);
        float reachHi = Math.min(from.right - 14f, to.right - 14f);
        float takeoff;
        if (reachHi >= reachLo) {
            // `from` and `to` overlap: aim for the middle of the shared band.
            // Clamping to the fighter's own x here made takeoff track the CPU,
            // so it never decided it had arrived and simply walked past every
            // platform without ever jumping.
            takeoff = (reachLo + reachHi) * 0.5f;
        } else {
            // Genuine gap: take off from the edge of `from` facing the target.
            takeoff = dir > 0f ? from.right - 14f : from.left + 14f;
        }
        if (Math.abs(me.x - takeoff) > 30f) {
            move = takeoff > me.x ? 1f : -1f;
            jump = false;
        } else if (jumpCooldown <= 0f) {
            routePlatform = next;
            routeLandingX = dir > 0f ? to.left + 24f : to.right - 24f;
            move = dir;
            attack = false;
            shield = false;
            requestJump(me);
        } else {
            // Wait safely for a deliberate jump instead of walking into the pit.
            move = 0f;
            jump = false;
        }
        return true;
    }

    /**
     * First hop of the shortest platform route to the opponent's platform.
     *
     * This used to be a greedy score ("how close is this landing to the centre
     * of the level / to the opponent"), which dithered: the moment the CPU
     * crossed the opponent's x, the winning platform flipped, and on the
     * three-ledge maps it bounced between two routes forever without arriving.
     * A breadth-first search depends only on the two platforms, so the answer
     * is stable for as long as the CPU stands on the same one.
     */
    private int[] bfsPrev = new int[16];
    private boolean[] bfsSeen = new boolean[16];
    private int[] bfsQueue = new int[16];

    private int chooseNextPlatform(Fighter me, Fighter foe, Maps.Arena arena,
                                   int current, int foePlatform) {
        int n = arena.platforms.size();
        if (current == foePlatform || current < 0 || foePlatform < 0) {
            return -1;
        }
        if (n > bfsPrev.length) {
            bfsPrev = new int[n];
            bfsSeen = new boolean[n];
            bfsQueue = new int[n];
        }
        int[] prev = bfsPrev;
        boolean[] seen = bfsSeen;
        for (int i = 0; i < n; i++) {
            prev[i] = -1;
            seen[i] = false;
        }
        int[] queue = bfsQueue;
        int head = 0, tail = 0;
        queue[tail++] = current;
        seen[current] = true;
        while (head < tail) {
            int c = queue[head++];
            if (c == foePlatform) {
                break;
            }
            for (int i = 0; i < n; i++) {
                if (seen[i] || i == c) {
                    continue;
                }
                if (!canStep(arena, c, i)) {
                    continue;
                }
                seen[i] = true;
                prev[i] = c;
                queue[tail++] = i;
            }
        }
        if (!seen[foePlatform]) {
            return -1;   // no route: let the normal chase take over
        }
        int node = foePlatform;
        while (prev[node] != -1 && prev[node] != current) {
            node = prev[node];
        }
        return prev[node] == current ? node : -1;
    }

    /** One platform-to-platform hop a fighter can actually perform. */
    private boolean canStep(Maps.Arena arena, int fromIndex, int toIndex) {
        RectF from = arena.platforms.get(fromIndex).r;
        RectF to = arena.platforms.get(toIndex).r;
        float rise = from.top - to.top;
        if (rise > MAX_ROUTE_RISE) {
            return false;   // higher than the jump can reach
        }
        float gap = horizontalGap(from, to);
        if (gap <= 0f) {
            return true;    // overlapping decks: a straight-up jump always works
        }
        // A gap is only routable if the jump arc can actually cover it. The
        // old limit of 260 px admitted hops the executor cannot perform: from
        // one ledge to a ledge 155 px away and 140 px up needs ~193 px of air
        // travel, but a 140 px rise only buys ~116 px of it. BFS would pick
        // that edge, the jump would fall short, and the CPU retried forever.
        // Overlapping hops remain the reliable path, so gaps are held to a
        // distance the arc comfortably covers.
        return gap <= MAX_ROUTE_GAP_GAPPED;
    }

    private void followRoute(Fighter me, Maps.Arena arena) {
        if (routePlatform < 0 || routePlatform >= arena.platforms.size()) {
            routePlatform = -1;
            move = 0f;
            return;
        }
        float dx = routeLandingX - me.x;
        move = Math.abs(dx) < 8f ? 0f : clamp(dx / 45f, -1f, 1f);
        attack = false;
        shield = false;
        jump = false;
    }

    private int supportingPlatform(Fighter f, Maps.Arena arena) {
        if (!f.onGround) {
            return -1;
        }
        float feet = f.y + Fighter.FEET;
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (f.x > r.left - Fighter.HALF_W && f.x < r.right + Fighter.HALF_W
                    && Math.abs(feet - r.top) < 16f) {
                return i;
            }
        }
        return -1;
    }

    private float horizontalGap(RectF a, RectF b) {
        if (a.right < b.left) {
            return b.left - a.right;
        }
        if (b.right < a.left) {
            return a.left - b.right;
        }
        return 0f;
    }

    private void requestJump(Fighter me) {
        if (me.onGround && jumpCooldown <= 0f) {
            jump = true;
            jumpCooldown = 0.9f;
        }
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Picks a cliff- and hazard-safe horizontal dodge direction (+1 or -1), or 0 if boxed in. */
    private int safeEvadeDir(Fighter me, Maps.Arena arena, int preferred) {
        int p = preferred >= 0 ? 1 : -1;
        float checkSpan = 128f;
        if (me.x + p * checkSpan > arena.bounds.left + 44f
                && me.x + p * checkSpan < arena.bounds.right - 44f
                && !hazardDanger(me, arena, me.x + p * 84f, 44f)
                && (!me.onGround || hasFooting(arena, me.x + p * 92f, me.y + Fighter.FEET))) {
            return p;
        }
        int alt = -p;
        if (me.x + alt * checkSpan > arena.bounds.left + 44f
                && me.x + alt * checkSpan < arena.bounds.right - 44f
                && !hazardDanger(me, arena, me.x + alt * 84f, 44f)
                && (!me.onGround || hasFooting(arena, me.x + alt * 92f, me.y + Fighter.FEET))) {
            return alt;
        }
        return 0;
    }

    /** True when a horizontal position leads into a hazard on this level. */
    private boolean hazardDanger(Fighter me, Maps.Arena arena, float x, float margin) {
        if (me.kooutMode && (x <= arena.bounds.left + 30f + margin * 0.35f
                || x >= arena.bounds.right - 30f - margin * 0.35f)) {
            return true;
        }
        float feet = me.y + Fighter.FEET;
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard h = arena.hazards.get(i);
            boolean nearX = x > h.r.left - margin && x < h.r.right + margin;
            boolean relevantY = feet > h.r.top - 175f
                    && me.y - Fighter.HEAD < h.r.bottom + 20f;
            // Lava sitting below a solid floor is not a threat. Without this,
            // the CPU saw the edge lava under the main floor (which is 80 px
            // above it) as lethal, refused to approach a player standing near
            // the arena wall and left the match unfinished.
            if (relevantY && h.r.top > feet + 6f && hasFooting(arena, x, feet)) {
                relevantY = false;
            }
            if (nearX && relevantY) {
                return true;
            }
        }
        for (int i = 0; i < arena.lasers.size(); i++) {
            Maps.LaserGate lg = arena.lasers.get(i);
            int st = lg.stateAt(arena.worldTime);
            if (st == Maps.LaserGate.ACTIVE
                    || (st == Maps.LaserGate.CHARGING && lg.stateProgress(arena.worldTime) >= 0.45f)) {
                boolean nearX = Math.abs(x - lg.x) < 22f + margin * 0.65f;
                boolean relevantY = feet > lg.y1 + 6f && (me.y - Fighter.HEAD) < lg.y2 - 4f;
                if (nearX && relevantY) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * True when the hazard directly ahead is narrow enough to hop and there is
     * solid, hazard-free ground on the far side. Keeps the CPU from wading into
     * a lethal pit while still letting it reach a player across one.
     */
    /**
     * True when the next pit in {@code dir} is one the CPU can hop, regardless
     * of how far away it still is. This is what tells the approach branch to
     * keep walking toward the pit instead of treating it as a wall.
     */
    private boolean clearablePitAhead(Fighter me, Maps.Arena arena, float dir) {
        float feet = me.y + Fighter.FEET;
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard h = arena.hazards.get(i);
            if (feet <= h.r.top - 175f || me.y - Fighter.HEAD >= h.r.bottom + 20f) continue;
            float nearEdge = dir > 0f ? h.r.left : h.r.right;
            float farEdge = dir > 0f ? h.r.right : h.r.left;
            float toNear = (nearEdge - me.x) * dir;
            // Behind us, or far enough away that a normal route should win.
            if (toNear < -40f || toNear > 340f) continue;
            if (h.r.width() > 150f) return false;
            float landing = farEdge + dir * 40f;
            if (!hasFooting(arena, landing, feet)) return false;
            for (int j = 0; j < arena.hazards.size(); j++) {
                Maps.Hazard o = arena.hazards.get(j);
                if (landing > o.r.left - 24f && landing < o.r.right + 24f
                        && feet > o.r.top - 175f) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private boolean jumpableHazard(Fighter me, Maps.Arena arena, float dir) {
        float feet = me.y + Fighter.FEET;
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard h = arena.hazards.get(i);
            if (feet <= h.r.top - 175f || me.y - Fighter.HEAD >= h.r.bottom + 20f) continue;
            float nearEdge = dir > 0f ? h.r.left : h.r.right;
            float farEdge = dir > 0f ? h.r.right : h.r.left;
            // Must actually be the next hazard in the direction of travel.
            // Generous approach window. The retreat branch triggers at probe
            // range (~85 px past the fighter), so a pit counted as "ahead" from
            // further out than this window would make the CPU back off forever
            // without ever being close enough to commit to the hop. That exact
            // mismatch deadlocked Omega Reactor: the CPU sat 155 px from the
            // edge, retreating and never jumping, while the hurt player waited
            // on the far side.
            float toNear = (nearEdge - me.x) * dir;
            if (toNear < -20f || toNear > 90f) continue;
            // One held jump clears ~170 px; leave margin for the landing.
            if (h.r.width() > 150f) return false;
            // The landing side must be standable and clear of this hazard.
            float landing = farEdge + dir * 40f;
            if (!hasFooting(arena, landing, feet)) return false;
            for (int j = 0; j < arena.hazards.size(); j++) {
                Maps.Hazard o = arena.hazards.get(j);
                if (landing > o.r.left - 24f && landing < o.r.right + 24f
                        && feet > o.r.top - 175f) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private boolean dropHitsHazard(Maps.Arena arena, float x, float feetY) {
        for (int i = 0, n = arena.hazards.size(); i < n; i++) {
            RectF r = arena.hazards.get(i).r;
            if (x > r.left - 24f && x < r.right + 24f
                    && feetY > r.top - 90f && feetY - Fighter.FEET - Fighter.HEAD < r.bottom + 20f) {
                return true;
            }
        }
        return false;
    }

    /** True when a platform's top surface is under this x at the given height. */
    private boolean hasFooting(Maps.Arena arena, float x, float feetY) {
        for (int i = 0; i < arena.platforms.size(); i++) {
            RectF r = arena.platforms.get(i).r;
            if (x > r.left + 6f && x < r.right - 6f && Math.abs(r.top - feetY) < 24f) {
                return true;
            }
        }
        return false;
    }

    /** Direction of the nearest horizontal exit from the hazard underfoot. */
    private float hazardEscape(Fighter me, Maps.Arena arena) {
        for (int i = 0; i < arena.hazards.size(); i++) {
            Maps.Hazard h = arena.hazards.get(i);
            boolean insideX = me.x > h.r.left - Fighter.HALF_W
                    && me.x < h.r.right + Fighter.HALF_W;
            boolean relevantY = me.y + Fighter.FEET > h.r.top - 175f
                    && me.y - Fighter.HEAD < h.r.bottom + 20f;
            if (insideX && relevantY) {
                boolean safeLeft = h.r.left - arena.bounds.left > 48f;
                boolean safeRight = arena.bounds.right - h.r.right > 48f;
                if (!safeLeft && safeRight) {
                    return 1f;
                }
                if (!safeRight && safeLeft) {
                    return -1f;
                }
                return me.x < h.r.centerX() ? -1f : 1f;
            }
        }
        for (int i = 0; i < arena.lasers.size(); i++) {
            Maps.LaserGate lg = arena.lasers.get(i);
            if (lg.stateAt(arena.worldTime) != Maps.LaserGate.SAFE
                    && Math.abs(me.x - lg.x) < 28f
                    && me.y + Fighter.FEET > lg.y1 + 6f
                    && (me.y - Fighter.HEAD) < lg.y2 - 4f) {
                return me.x <= lg.x ? -1f : 1f;
            }
        }
        return arena.bounds.centerX() > me.x ? 1f : -1f;
    }
}
