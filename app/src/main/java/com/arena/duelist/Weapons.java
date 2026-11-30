package com.arena.duelist;

import android.graphics.Path;
import android.graphics.RectF;

/** Weapon catalogue. Melee, thrown and projectile weapons. */
public final class Weapons {

    public static final int MELEE = 0;
    public static final int RANGED = 1;
    public static final int THROW = 2;

    // Projectile clash capabilities. These describe how a shot behaves rather
    // than naming a specific counter-weapon, so new weapons can join the
    // system without extending a brittle pair-by-pair matchup table.
    public static final int CLASH_NONE = 0;
    public static final int CLASH_SOLID = 1;
    public static final int CLASH_PIERCING = 2;
    public static final int CLASH_RETURNING = 3;
    public static final int CLASH_TETHERED = 4;
    public static final int CLASH_VOLATILE = 5;
    public static final int CLASH_ABSORBING = 6;
    public static final int CLASH_PHASING = 7;

    public static final int ELEMENT_NONE = 0;
    public static final int ELEMENT_FIRE = 1;
    public static final int ELEMENT_FROST = 2;
    public static final int ELEMENT_VOLT = 3;

    // Material/energy carried into a target. This is deliberately independent
    // from clash behavior: a volatile flask can corrode a fighter, while its
    // glass body still resolves against another projectile as VOLATILE.
    public static final int IMPACT_NONE = 0;
    public static final int IMPACT_ACID = 1;
    public static final int IMPACT_FIRE = 2;
    public static final int IMPACT_FROST = 3;
    public static final int IMPACT_VOLT = 4;
    public static final int IMPACT_VOID = 5;
    public static final int IMPACT_PAINT = 6;
    public static final int IMPACT_PLASMA = 7;
    public static final int IMPACT_EXPLOSIVE = 8;
    public static final int IMPACT_SONIC = 9;

    public static final class Def {
        public final String name;
        public final int type;
        public final float damage;
        public final float reach;
        public final float cooldown;
        public final float knock;
        public final int color;
        public final int cost;
        public final float speed;
        public final int ammo;
        public final int special; // 0 none, 1 explosive, 2 homing, 3 boomerang
        public final String blurb;

        Def(String name, int type, float damage, float reach, float cooldown, float knock,
            int color, int cost, float speed, int ammo, int special, String blurb) {
            this.name = name;
            this.type = type;
            this.damage = damage;
            this.reach = reach;
            this.cooldown = cooldown;
            this.knock = knock;
            this.color = color;
            this.cost = cost;
            this.speed = speed;
            this.ammo = ammo;
            this.special = special;
            this.blurb = blurb;
        }
    }

    public static final int FIST = 0;
    public static final int SWORD = 1;
    public static final int SPEAR = 2;
    public static final int DUAL_SABERS = 3;
    public static final int KUNAI = 4;
    public static final int HAMMER = 5;
    public static final int BOW = 6;
    public static final int WAND = 7;
    public static final int BOMB = 8;
    public static final int BOOMERANG = 9;
    public static final int PISTOL = 10;
    public static final int ENERGY_BLADE = 11;
    public static final int KATANA = 12;
    public static final int GAUNTLETS = 13;
    public static final int BLINK_DAGGER = 14;
    public static final int CHAIN_HOOK = 15;
    public static final int ICE_STAFF = 16;
    public static final int SCYTHE = 17;
    public static final int HOVER_BOOTS = 18;
    public static final int SHURIKEN = 19;
    public static final int CROSSBOW = 20;
    public static final int BATTLE_GUITAR = 21;
    public static final int TRIDENT = 22;
    public static final int PORTAL_GUN = 23;
    public static final int LASER_GUN = 24;
    public static final int FLAIL = 25;
    public static final int CARDS = 26;
    public static final int PICKAXE = 27;
    public static final int UMBRELLA = 28;
    public static final int SCEPTER = 29;
    public static final int NUNCHUCKS = 30;
    public static final int YOYO = 31;
    public static final int PAINT_BRUSH = 32;
    public static final int CHAINSAW = 33;
    public static final int SNIPER = 34;
    public static final int TITAN_GAUNTLET = 35;
    public static final int WRENCH = 36;
    public static final int FLAMETHROWER = 37;
    public static final int LIGHT_WHEELS = 38;
    public static final int SCROLL = 39;
    public static final int GRIMOIRE = 40;
    public static final int TWINBLADE = 41;
    public static final int TONFA = 42;
    public static final int POTION = 43;
    public static final int BELL = 44;
    public static final int ROCKET = 45;
    public static final int WHIP = 46;
    public static final int METEOR_STAFF = 47;
    public static final int TESLA_COIL = 48;
    public static final int VORTEX_BLADE = 49;

    /**
     * Attack cadence, in seconds between the starts of two swings.
     *
     * The 0.3.1 table fired the light weapons 3.5-4.6 times per second, which
     * on a phone reads as "everything is too fast": holding the one stick
     * auto-attacks, so the player machine-guns without ever committing. These
     * values cap the fastest weapon at ~2.5 swings/s and give slow weapons a
     * readable wind-up. Balance of damage/reach is unchanged.
     */
    public static final Def[] DEFS = {
            new Def("Fists", MELEE, 10.5f, 38f, 0.38f, 270f, 0xFFE8E8E8, 0, 0, -1, 0,
                    "Release: rushing power jab."),
            new Def("Sword", MELEE, 17f, 56f, 0.58f, 360f, 0xFFD8E4FF, 120, 0, -1, 0,
                    "Release: directional dash slash."),
            new Def("Spear", MELEE, 15f, 88f, 0.66f, 320f, 0xFFC0E0D0, 320, 0, -1, 0,
                    "Release: long spear lunge."),
            new Def("Dual Sabers", MELEE, 11.5f, 48f, 0.42f, 210f, 0xFFFFD9A0, 520, 0, -1, 0,
                    "Release: all-around saber spin."),
            new Def("Kunai", THROW, 17f, 0f, 0.44f, 280f, 0xFFBFD8FF, 260, 1220f, 6, 0,
                    "Release: three-blade fan. 6 ammo."),
            new Def("Hammer", MELEE, 27f, 52f, 1.00f, 760f, 0xFFE0B080, 700, 0, -1, 0,
                    "Release: heavy shockwave."),
            new Def("Bow", RANGED, 20f, 0f, 0.62f, 300f, 0xFFB8E0A0, 460, 1300f, 6, 0,
                    "Release: triple-arrow volley. 6 ammo."),
            new Def("Wand", RANGED, 11.0f, 0f, 0.52f, 190f, 0xFFD9A0FF, 760, 640f, 7, 2,
                    "Release: five seeking bolts. 7 ammo."),
            new Def("Bomb", THROW, 28f, 0f, 0.82f, 620f, 0xFFE86B6B, 880, 820f, 3, 1,
                    "Release: bomb cluster. 3 ammo."),
            new Def("Boomerang", THROW, 16f, 0f, 0.78f, 260f, 0xFFFFC46B, 960, 920f, 3, 3,
                    "Release: twin returning blades. 3 ammo."),
            new Def("Pistol", RANGED, 9.5f, 0f, 0.38f, 150f, 0xFFCFCFCF, 1100, 1680f, 9, 0,
                    "Release: three-bullet spread. 9 ammo."),
            new Def("Energy Blade", MELEE, 18.5f, 68f, 0.60f, 440f, 0xFF7DF9FF, 1500, 0, -1, 0,
                    "Release: dash plus plasma wave."),
            new Def("Katana", MELEE, 15.5f, 62f, 0.52f, 310f, 0xFFFF7A90, 220, 0, -1, 0,
                    "Release: lightning iaido flash cut."),
            new Def("Gauntlets", MELEE, 13f, 42f, 0.43f, 420f, 0xFFFFB347, 380, 0, -1, 0,
                    "Release: leaping meteor slam."),
            new Def("Blink Dagger", MELEE, 11.0f, 48f, 0.55f, 260f, 0xFF64DFDF, 620, 0, -1, 0,
                    "Release: phase blink behind foe."),
            new Def("Chain Hook", RANGED, 20.5f, 0f, 0.56f, 520f, 0xFF7AE582, 820, 1260f, 5, 4,
                    "Release: harpoon yank pull. 5 ammo."),
            new Def("Ice Staff", RANGED, 17.5f, 0f, 0.46f, 220f, 0xFF72EFDD, 1040, 1160f, 6, 5,
                    "Release: frost fan & chill nova. 6 ammo."),
            new Def("Reaper Scythe", MELEE, 21f, 74f, 0.78f, 500f, 0xFFC77DFF, 1350, 0, -1, 0,
                    "Hits heal +3 HP. Release: soul reap."),
            new Def("Hover Boots", MELEE, 13.5f, 48f, 0.44f, 380f, 0xFF4AD8FF, 420, 0, -1, 0,
                    "Release: jet uppercut boost."),
            new Def("Giant Shuriken", THROW, 19.5f, 0f, 0.50f, 320f, 0xFFA5F3FC, 580, 1180f, 5, 7,
                    "Release: twin cyclone stars. 5 ammo."),
            new Def("Crossbow", RANGED, 22f, 0f, 0.68f, 410f, 0xFFFFB703, 740, 1700f, 4, 0,
                    "Release: recoil twin piercer. 4 ammo."),
            new Def("Battle Guitar", MELEE, 19f, 58f, 0.66f, 460f, 0xFFFF4DA6, 860, 0, -1, 0,
                    "Release: power-chord shockwave."),
            new Def("Trident", MELEE, 17f, 84f, 0.62f, 390f, 0xFF38BDF8, 1080, 0, -1, 0,
                    "Release: tidal lunge & hydro fan."),
            new Def("Portal Gun", RANGED, 18f, 0f, 0.44f, 260f, 0xFFFF8C42, 1420, 1200f, 7, 6,
                    "Warps foes. Release: rift blink. 7 ammo."),
            new Def("Laser Gun", RANGED, 16.5f, 0f, 0.46f, 230f, 0xFFFF3864, 1280, 1950f, 7, 8,
                    "Piercing beam. Release: tri-beam. 7 ammo."),
            new Def("Flail", MELEE, 21f, 68f, 0.76f, 560f, 0xFFFF9F1C, 660, 0, -1, 0,
                    "Spiked chain. Release: 360 maul."),
            new Def("Razor Cards", THROW, 14.5f, 0f, 0.38f, 215f, 0xFFF72585, 500, 1400f, 7, 0,
                    "Spinning deck. Release: 5-card fan. 7 ammo."),
            new Def("War Pickaxe", MELEE, 20f, 60f, 0.72f, 520f, 0xFF4CC9F0, 560, 0, -1, 0,
                    "Guard-breaker. Release: quake slam."),
            new Def("Battle Parasol", MELEE, 14.5f, 58f, 0.52f, 350f, 0xFFFF70A6, 780, 0, -1, 0,
                    "Air-glide canopy. Release: gust vault."),
            new Def("Void Scepter", RANGED, 19.5f, 0f, 0.50f, 340f, 0xFFB5179E, 1460, 920f, 6, 9,
                    "Gravity orb. Release: singularity. 6 ammo."),
            new Def("Nunchucks", MELEE, 11f, 44f, 0.40f, 220f, 0xFFFFB703, 440, 0f, -1, 0,
                    "Rapid twin batons. Release: dragon flurry."),
            new Def("Yo-Yo", THROW, 13.5f, 0f, 0.62f, 240f, 0xFFFF2E63, 540, 920f, 4, 10,
                    "Tethered trick blade. Release: twin orbit. 4 ammo."),
            new Def("Paint Brush", MELEE, 14.5f, 58f, 0.54f, 310f, 0xFF00F5D4, 680, 840f, -1, 11,
                    "Ink splatter sweeps. Release: chromatic wave."),
            new Def("Chainsaw", MELEE, 12f, 52f, 0.42f, 270f, 0xFFFF6B35, 840, 0f, -1, 0,
                    "Shield-shred teeth. Release: rev-dash."),
            new Def("Sniper Rifle", RANGED, 25f, 0f, 0.74f, 460f, 0xFF38BDF8, 1160, 1780f, 4, 12,
                    "Laser-sight rail shot. Release: recoil vault. 4 ammo."),
            new Def("Titan Gauntlet", MELEE, 19.5f, 56f, 0.63f, 540f, 0xFFFFD166, 1480, 0f, -1, 0,
                    "Six-gem cosmic fist. Release: infinity nova."),
            new Def("Engi Wrench", MELEE, 14.5f, 50f, 0.52f, 320f, 0xFF94A3B8, 480, 920f, -1, 0,
                    "Heavy pipe wrench. Release: deploy auto-turret."),
            new Def("Pyro Torch", RANGED, 9.5f, 0f, 0.34f, 165f, 0xFFFF6B35, 720, 760f, 10, 14,
                    "Ignites targets. Release: dragon breath. 10 ammo."),
            new Def("Chakram Rings", THROW, 16.5f, 0f, 0.46f, 240f, 0xFF00F5D4, 920, 1080f, 5, 15,
                    "3-bounce ricochet disc. Release: prism fan. 5 ammo."),
            new Def("Ninja Scroll", RANGED, 18.5f, 0f, 0.46f, 320f, 0xFFFDE047, 1060, 1160f, 6, 16,
                    "Talisman seals. Release: substitution blink. 6 ammo."),
            new Def("Spell Grimoire", RANGED, 17.5f, 0f, 0.50f, 310f, 0xFFA855F7, 1320, 980f, 6, 17,
                    "Fire/Frost/Volt cycle. Release: tri-cast. 6 ammo."),
            new Def("Plasma Glaive", MELEE, 18f, 66f, 0.59f, 420f, 0xFFFF2E93, 1490, 0f, -1, 0,
                    "Twin-emitter plasma staff. Release: vortex dash."),
            new Def("Cyber Tonfa", MELEE, 11f, 42f, 0.42f, 260f, 0xFF38BDF8, 400, 0f, -1, 0,
                    "Dual guard batons. Release: counter blitz."),
            new Def("Alchemist Flask", THROW, 17.5f, 0f, 0.52f, 290f, 0xFF4ADE80, 640, 960f, 5, 18,
                    "Acid/cryo flasks. Release: elixir + 3 brews. 5 ammo."),
            new Def("Thunder Bell", MELEE, 18.5f, 56f, 0.66f, 450f, 0xFFFBBF24, 800, 0f, -1, 0,
                    "Resonance temple bell. Release: sonic gong."),
            new Def("Rocket Launcher", RANGED, 26f, 0f, 0.68f, 560f, 0xFFFB7185, 1220, 1060f, 4, 19,
                    "HE warhead tube. Release: salvo rocket-jump. 4 ammo."),
            new Def("Plasma Whip", MELEE, 17f, 90f, 0.60f, 350f, 0xFFF472B6, 1380, 0f, -1, 0,
                    "Long-reach energy lash. Release: snare crack."),
            new Def("Astral Staff", RANGED, 19.5f, 0f, 0.56f, 360f, 0xFFFB923C, 1470, 980f, 5, 20,
                    "Solar meteor staff. Release: starfall barrage. 5 ammo."),
            new Def("Tesla Cannon", RANGED, 14.0f, 0f, 0.58f, 270f, 0xFF22D3EE, 1180, 1280f, 5, 21,
                    "Arc-volt coil gun. Release: storm trident. 5 ammo."),
            new Def("Vortex Blade", MELEE, 16.5f, 66f, 0.56f, 420f, 0xFFC084FC, 1340, 960f, -1, 3,
                    "Gyro chakram glaive. Release: cyclone disc."),
    };

    public static final int COUNT = DEFS.length;

    /** Base projectile class before the +1 skill-shot bonus (always capped at four). */
    public static int clashPower(int weapon) {
        switch (weapon) {
            case WAND:
            case CARDS:
            case PAINT_BRUSH:
            case SCROLL:
            case POTION:
            case FLAMETHROWER:
            case TESLA_COIL:
                return 1;
            case KUNAI:
            case BOW:
            case PISTOL:
            case ENERGY_BLADE:
            case ICE_STAFF:
            case PORTAL_GUN:
            case GRIMOIRE:
                return 2;
            case BOMB:
            case BOOMERANG:
            case SHURIKEN:
            case CROSSBOW:
            case LASER_GUN:
            case YOYO:
            case SNIPER:
            case LIGHT_WHEELS:
            case METEOR_STAFF:
            case VORTEX_BLADE:
                return 3;
            case CHAIN_HOOK:
            case SCEPTER:
            case ROCKET:
                return 4;
            default:
                return 0;
        }
    }

    /** Capability used when a projectile's clash power is depleted. */
    public static int clashBehavior(int weapon) {
        switch (weapon) {
            case CROSSBOW:
            case LASER_GUN:
            case SNIPER:
                return CLASH_PIERCING;
            case BOOMERANG:
            case YOYO:
            case VORTEX_BLADE:
                return CLASH_RETURNING;
            case CHAIN_HOOK:
                return CLASH_TETHERED;
            case BOMB:
            case POTION:
            case ROCKET:
            case METEOR_STAFF:
                return CLASH_VOLATILE;
            case SCEPTER:
                return CLASH_ABSORBING;
            case FLAMETHROWER:
            case TESLA_COIL:
                return CLASH_PHASING;
            default:
                return clashPower(weapon) > 0 ? CLASH_SOLID : CLASH_NONE;
        }
    }

    /** Base element; cycling projectiles refine this after they are spawned. */
    public static int clashElement(int weapon) {
        switch (weapon) {
            case FLAMETHROWER:
            case METEOR_STAFF:
                return ELEMENT_FIRE;
            case ICE_STAFF:
                return ELEMENT_FROST;
            case TESLA_COIL:
                return ELEMENT_VOLT;
            default:
                return ELEMENT_NONE;
        }
    }

    /** Property applied after an unshielded hit; elemKind selects cycling payloads. */
    public static int impactProperty(int weapon, int elemKind) {
        switch (weapon) {
            case POTION:
                return elemKind == 1 ? IMPACT_FROST : IMPACT_ACID;
            case GRIMOIRE:
                return elemKind == 0 ? IMPACT_FIRE
                        : (elemKind == 1 ? IMPACT_FROST : IMPACT_VOLT);
            case FLAMETHROWER:
            case METEOR_STAFF:
                return IMPACT_FIRE;
            case ICE_STAFF:
                return IMPACT_FROST;
            case TESLA_COIL:
            case KATANA:
                return IMPACT_VOLT;
            case SCEPTER:
            case PORTAL_GUN:
                return IMPACT_VOID;
            case PAINT_BRUSH:
                return IMPACT_PAINT;
            case ENERGY_BLADE:
            case LASER_GUN:
            case TWINBLADE:
            case VORTEX_BLADE:
                return IMPACT_PLASMA;
            case BOMB:
            case ROCKET:
                return IMPACT_EXPLOSIVE;
            case BATTLE_GUITAR:
            case BELL:
                return IMPACT_SONIC;
            default:
                return IMPACT_NONE;
        }
    }

    public static String clashClassName(int power) {
        switch (power) {
            case 1: return "LIGHT";
            case 2: return "STANDARD";
            case 3: return "HEAVY";
            case 4: return "SIEGE";
            default: return "NO SHOT";
        }
    }

    /** Concise, allocation-free capability copy for the arsenal detail card. */
    public static String clashLabel(int weapon) {
        int power = clashPower(weapon);
        if (power == 0) return "MELEE";
        switch (clashBehavior(weapon)) {
            case CLASH_PIERCING: return power == 3 ? "HEAVY PIERCING" : "PIERCING";
            case CLASH_RETURNING: return power == 3 ? "HEAVY RETURNING" : "RETURNING";
            case CLASH_TETHERED: return "SIEGE TETHERED";
            case CLASH_VOLATILE:
                return power == 4 ? "SIEGE VOLATILE"
                        : (power == 3 ? "HEAVY VOLATILE" : "LIGHT VOLATILE");
            case CLASH_ABSORBING: return "SIEGE ABSORBING";
            case CLASH_PHASING: return "PHASING";
            default: return clashClassName(power);
        }
    }

    /**
     * Seconds an empty magazine needs before it refills.
     *
     * Ranged and thrown weapons used to be one-shot-per-round: firing the last
     * bullet replaced the weapon with bare fists for the rest of the round, so
     * a 960-coin boomerang bought exactly one throw. A magazine now reloads
     * instead, which keeps the weapon and gives the ammo count a real rhythm.
     * Sustained output stays below a melee weapon's, so reloading is not a
     * straight damage upgrade.
     */
    public static float reloadTime(int weapon) {
        switch (weapon) {
            case KUNAI: return 1.45f;
            case BOW: return 1.55f;
            case WAND: return 1.75f;
            case BOMB: return 1.55f;
            case BOOMERANG: return 1.40f;
            case PISTOL: return 1.45f;
            case CHAIN_HOOK: return 1.45f;
            case ICE_STAFF: return 1.55f;
            case SHURIKEN: return 1.45f;
            case CROSSBOW: return 1.60f;
            case PORTAL_GUN: return 1.45f;
            case LASER_GUN: return 1.50f;
            case CARDS: return 1.35f;
            case SCEPTER: return 1.55f;
            case YOYO: return 1.35f;
            case SNIPER: return 1.70f;
            case FLAMETHROWER: return 1.40f;
            case LIGHT_WHEELS: return 1.40f;
            case SCROLL: return 1.45f;
            case GRIMOIRE: return 1.50f;
            case POTION: return 1.50f;
            case ROCKET: return 1.45f;
            case METEOR_STAFF: return 1.60f;
            case TESLA_COIL: return 1.70f;
            default: return 0f;
        }
    }

    public static String name(int i) {
        if (i < 0 || i >= COUNT) {
            return "Fists";
        }
        return DEFS[i].name;
    }

    public static int color(int i) {
        if (i < 0 || i >= COUNT) {
            return 0xFFFFFFFF;
        }
        return DEFS[i].color;
    }

    /**
     * Draws a weapon glyph centred on (x, y) in the shop grid.
     *
     * The cards used to show a plain coloured dot, which said nothing about
     * what the weapon is; these are the same silhouettes the fighter holds, at
     * card size. Everything is strokes and rects so the menu still allocates
     * nothing per frame.
     *
     * @param s    scale, 1 = about 40 units wide
    /**
     * Draws a weapon glyph centred on (x, y) in the shop grid.
     *
     * Every card used to be at best a hint and at worst a lie: the hammer was a
     * brown bar and a box, the flail was a plus sign, the wyrm staff was three
     * parallel sticks, and about a dozen cards joined the same "kinetic
     * chevrons" fallback. A player picking a weapon off this grid only had the
     * name to go on.
     *
     * These are drawn as recognisable small illustrations instead: real
     * silhouettes with the parts that name the object (a flail needs its chain
     * and spikes, a hook needs its barb, a bell needs its flared skirt and
     * clapper). Each card stays within about 36 units of its centre, so it
     * still reads at card size.
     *
     * Everything is circles, rounded rects, strokes and short paths, all sharing
     * one scratch Path, so the menu still allocates nothing per frame.
     *
     * @param s    scale, 1 = about 40 units wide
     * @param tint the weapon's signature colour (already dimmed by the caller)
     */
    private static final int[] TITAN_GEMS = {
        0xFFEF4444, 0xFFF97316, 0xFFFACC15, 0xFF22C55E, 0xFF3B82F6, 0xFFA855F7
    };
    private static final float[] SPREAD_GLYPH_ANGLES = { -0.46f, 0f, 0.46f };

    public static void icon(Painter g, int w, float x, float y, float s, int tint) {
        if (w < 0 || w >= COUNT) {
            return;
        }
        int savedAlpha = g.currentAlpha();
        int c = tint;
        int hi = mixKeep(c, 0xFFFFFFFF, 0.42f);
        int lo = mixKeep(c, 0xFF060A12, 0.38f);

        // Shared palette. Metals and woods are fixed so the silhouette reads
        // the same in every card; the weapon's own colour carries its identity.
        final int WOOD = 0xFF8A6B3A;
        final int WOOD_D = 0xFF5A4023;
        final int STEEL = 0xFFC7D2E0;
        final int STEEL_HI = 0xFFF2F7FF;
        final int STEEL_D = 0xFF78848F;
        final int IRON = 0xFF454F5F;
        final int IRON_D = 0xFF232A35;
        final int GOLD = 0xFFE3B75C;
        final int GOLD_D = 0xFF9A6E22;

        g.c.save();
        g.c.translate(x, y);
        g.c.scale(s, s);
        switch (w) {
            case FIST: {
                // Bare clenched fist: wrapped wrist, square palm, four separate
                // curl knuckles (each outlined so they do not merge), thumb over
                // the fingers.
                g.rrect(-15f, -5.2f, 7f, 10.4f, 2.6f, IRON_D);
                g.stroke(-12f, -3.6f, -12f, 3.6f, 1.2f, STEEL_D);
                g.stroke(-9.5f, -3.6f, -9.5f, 3.6f, 1.2f, STEEL_D);
                g.rrect(-8.5f, -7.5f, 16f, 15f, 4.2f, c);
                g.rrect(-8.5f, -7.5f, 16f, 15f, 4.2f, 0x1A000000);
                for (int k = 0; k < 4; k++) {
                    float ky = -5.8f + k * 3.9f;
                    g.circle(7.4f, ky, 2.5f, hi);
                    g.stroke(5.6f, ky + 2.2f, 9.2f, ky + 2.2f, 0.8f, 0x66000000);
                }
                // thumb folded across the front
                g.rrect(-6.5f, 1.2f, 10f, 4.6f, 2.2f, mixKeep(c, 0xFFFFFFFF, 0.34f));
                g.stroke(-5.4f, 3.5f, 2.4f, 3.5f, 1f, lo);
                break;
            }
            case SWORD: {
                // Cruciform arming sword standing point-up: pommel, wrapped
                // grip, straight crossguard, tapered blade with a fuller.
                g.circle(0f, 15f, 2.6f, GOLD);
                g.rrect(-2.2f, 5.5f, 4.4f, 9f, 1.6f, WOOD_D);
                g.stroke(-1.4f, 7f, 1.4f, 9f, 1.1f, WOOD);
                g.stroke(-1.4f, 10f, 1.4f, 12f, 1.1f, WOOD);
                g.rrect(-9.5f, 2.4f, 19f, 3.4f, 1.7f, GOLD);
                g.circle(-9.5f, 4f, 1.7f, GOLD_D);
                g.circle(9.5f, 4f, 1.7f, GOLD_D);
                poly(g, STEEL, -3.4f, 2.4f, 3.4f, 2.4f, 3.0f, -8f, 0f, -17f,
                        -3.0f, -8f);
                poly(g, STEEL_HI, -1.5f, 1.6f, 0.7f, 1.6f, 0.5f, -9f, 0f, -15f);
                g.stroke(-3.0f, -1f, -1.9f, -6f, 1.0f, STEEL);
                g.stroke(3.0f, -1f, 1.9f, -6f, 1.0f, STEEL);
                break;
            }
            case SPEAR: {
                // Long ash shaft, socketed leaf blade with barbs, and the red
                // tassel that makes a spear read at a glance.
                g.stroke(-16f, 13f, 8.5f, -8.5f, 3.4f, WOOD);
                g.stroke(-16f, 13f, -12f, 9.5f, 3.4f, WOOD_D);
                g.circle(-17f, 14f, 2.2f, STEEL_D);
                g.stroke(-1f, -1f, 2f, -3.5f, 2.4f, GOLD_D);
                poly(g, c, 8f, -8f, 16.5f, -14.5f, 19f, -19f, 13f, -17f,
                        6.5f, -12f);
                poly(g, hi, 9f, -8.6f, 15.5f, -14f, 17.4f, -17f, 12.5f, -15.6f);
                // tassel under the socket
                g.stroke(4f, -5f, 1.5f, 1.5f, 2.0f, 0xFFCE4B5A);
                g.stroke(4f, -5f, 3.5f, 2.2f, 1.6f, 0xFF9C3140);
                break;
            }
            case DUAL_SABERS: {
                // Two matched sabers crossed at the wrists, hilts low.
                for (int i = 0; i < 2; i++) {
                    g.c.save();
                    g.c.rotate(i == 0 ? 42f : -42f);
                    g.rrect(-19f, -2.2f, 8f, 4.4f, 1.8f, WOOD_D);
                    g.rrect(-12.5f, -4.6f, 2.6f, 9.2f, 1.2f, GOLD);
                    poly(g, i == 0 ? c : hi, -10f, -2.6f, 12f, -1.9f, 17.5f, -0.4f,
                            12f, 1.9f, -10f, 2.6f);
                    g.stroke(-8f, -0.6f, 12f, -0.6f, 0.9f, STEEL_HI);
                    g.c.restore();
                }
                break;
            }
            case KUNAI: {
                // Downward-pointing thrower's knife: ring pommel, red-wrapped
                // grip, steel collar, double-edged blade.
                ringLine(g, 0f, 15.5f, 3.4f, 1.9f, STEEL);
                g.rrect(-2.8f, 5f, 5.6f, 8f, 1.4f, IRON_D);
                g.rrect(-2.2f, 6.6f, 4.4f, 1.4f, 2f, 0xFFCE4B5A);
                g.rrect(-2.2f, 9.6f, 4.4f, 1.4f, 2f, 0xFFCE4B5A);
                g.rrect(-5.6f, 2.2f, 11.2f, 3.4f, 1.6f, STEEL_D);
                poly(g, c, -5.6f, 2.2f, 0f, -16f, 5.6f, 2.2f);
                poly(g, hi, -2.6f, 1.4f, 0f, -12f, 1.4f, 1.4f);
                g.stroke(-1.4f, 0f, -1.4f, -7f, 0.9f, STEEL_HI);
                break;
            }
            case HAMMER: {
                // Two-handed warhammer: long haft, banded neck, block head with
                // a bevel face and a spiked peen.
                g.c.save();
                g.c.rotate(-32f);
                g.stroke(-16f, 0f, 6f, 0f, 3.8f, WOOD);
                g.rrect(-14f, -2.6f, 4f, 5.2f, 1.8f, WOOD_D);
                g.circle(-17.5f, 0f, 2.4f, STEEL_D);
                g.rrect(4f, -3.2f, 4f, 6.4f, 1.4f, GOLD_D);
                g.rrect(7f, -11f, 11f, 22f, 2.6f, STEEL_D);
                g.rrect(8.4f, -9.6f, 8.2f, 19.2f, 2f, c);
                g.stroke(12f, -8f, 12f, 8f, 1.1f, STEEL_HI);
                g.rrect(17f, -4.4f, 3.6f, 8.8f, 1.6f, STEEL);
                poly(g, STEEL, 20.5f, -3.4f, 24.5f, 0f, 20.5f, 3.4f);
                g.c.restore();
                break;
            }
            case BOW: {
                // Recurve bow with a strung arrow: the shape that says "bow"
                // is the double curve, so it gets four segments per limb.
                poly(g, c, 5f, 0f, 8.5f, -6f, 8f, -12f, 3f, -16.5f, -2f, -18f,
                        1.5f, -15f, 5f, -11f, 5.5f, -5.5f, 3f, 0f, 5.5f, 5.5f,
                        5f, 11f, 1.5f, 15f, -2f, 18f, 3f, 16.5f, 8f, 12f,
                        8.5f, 6f);
                g.stroke(-2.4f, -17.5f, -2.4f, 17.5f, 1.2f, STEEL_HI);
                g.rrect(-8f, -1.6f, 26f, 3.2f, 1f, WOOD);
                poly(g, STEEL, 17f, -3.4f, 22.5f, 0f, 17f, 3.4f);
                // fletching
                g.stroke(-8f, 0f, -12f, -3.6f, 1.6f, STEEL);
                g.stroke(-8f, 0f, -12f, 3.6f, 1.6f, STEEL);
                g.circle(-8f, 0f, 1.6f, GOLD);
                break;
            }
            case WAND: {
                // Wizard's wand: a long slim shaft with a flared collar and a
                // small elongated crystal on the tip. The crystal is narrow on
                // purpose - a broad pale blob on a short shaft reads as a
                // lollipop, not a wand.
                g.c.save();
                g.c.rotate(-36f);
                g.stroke(-20f, 0f, 6f, 0f, 3.2f, 0xFF3C2A1E);
                g.stroke(-19f, 0f, 5f, 0f, 1f, 0xFF6E4B2E);
                g.rrect(-2.4f, -4f, 3.2f, 8f, 1.4f, GOLD_D);
                g.rrect(-1f, -2.4f, 2.4f, 4.8f, 1f, GOLD);
                poly(g, lo, 2f, -3.4f, 10f, -2.2f, 12.6f, 0f, 10f, 2.2f, 2f, 3.4f);
                poly(g, c, 2f, -3.4f, 10f, -2.2f, 12.6f, 0f, 6.6f, 0.4f);
                g.stroke(3.4f, -1.6f, 10.4f, -1.2f, 0.9f, hi);
                g.circle(5.4f, -0.6f, 1.1f, 0xF2FFFFFF);
                g.c.restore();
                g.circle(-12f, -10f, 1.4f, hi);
                g.circle(11f, 8f, 1.1f, hi);
                break;
            }
            case BOMB: {
                // Cartoon iron bomb: heavy sphere, cast band, capped fuse and a
                // lit spark. The band is what makes it read as ordnance.
                g.circle(0f, 2.5f, 9.5f, IRON_D);
                g.circle(-0.5f, 2f, 8.4f, 0xFF2B303B);
                g.circle(-3.4f, -1.8f, 3.2f, 0x55FFFFFF);
                g.circle(-4.4f, -2.8f, 1.6f, 0x99FFFFFF);
                g.rrect(-9.6f, 1f, 19.2f, 3.6f, 1.4f, mixKeep(c, 0xFF1A1E26, 0.45f));
                g.circle(-6.6f, 2.8f, 0.9f, GOLD_D);
                g.circle(6.6f, 2.8f, 0.9f, GOLD_D);
                g.rrect(-3.4f, -8.4f, 6.8f, 3.4f, 1.2f, IRON);
                g.stroke(0f, -9f, 4f, -13f, 1.9f, WOOD);
                glow(g, 4.6f, -13.6f, 3.4f, 0xFFFFC233, 90);
                g.circle(4.6f, -13.6f, 1.5f, 0xFFFFE9A8);
                g.stroke(5f, -15.5f, 7.5f, -19f, 0.9f, 0x88FFC233);
                break;
            }
            case BOOMERANG: {
                // Two tapered wings springing from one elbow, opening to the
                // right like a thrown boomerang. Both arms are drawn from the
                // shared corner, so they never cross into an X.
                g.c.save();
                g.c.rotate(-32f);
                g.rrect(-2f, -5.4f, 21f, 10.8f, 5f, c);
                g.rrect(1f, 1f, 18f, 3.4f, 1.7f, lo);
                g.c.restore();
                g.c.save();
                g.c.rotate(32f);
                g.rrect(-2f, -5.4f, 21f, 10.8f, 5f, c);
                g.rrect(1f, 1f, 18f, 3.4f, 1.7f, lo);
                g.c.restore();
                g.circle(0f, 0f, 5.2f, c);
                g.rrect(-4.6f, -2.4f, 5f, 4.8f, 1.8f, WOOD_D);
                g.stroke(-3.4f, 0f, -0.6f, 0f, 0.9f, WOOD);
                g.stroke(4f, -9f, 14f, -12.4f, 0.9f, 0x99FFFFFF);
                break;
            }
            case PISTOL: {
                // Service handgun in profile: slide, frame, angled grip, trigger
                // guard and sights.
                poly(g, IRON_D, -6f, 0f, -1f, 8.5f, 6.5f, 8.5f, 6.5f, 0f);
                g.rrect(-14f, -6.5f, 26f, 5.6f, 1.6f, IRON);
                g.rrect(-14f, -1f, 20f, 4.4f, 1.2f, 0xFF323A48);
                g.rrect(11f, -6.5f, 8f, 5.6f, 1.4f, IRON_D);
                g.rrect(-11f, -8.5f, 3.2f, 2.2f, 0.6f, STEEL_HI);
                g.rrect(9f, -8.6f, 2.6f, 2.3f, 0.6f, STEEL_HI);
                g.stroke(1f, -4.6f, 7f, -4.6f, 1.4f, 0xFF14181F);
                // trigger guard
                g.stroke(-3f, 3.4f, 0f, 6.6f, 1.3f, IRON);
                g.stroke(0f, 6.6f, 5f, 6.4f, 1.3f, IRON);
                g.stroke(2f, 3.4f, 3.4f, 6.2f, 1.2f, STEEL_D);
                g.rrect(-6.5f, 7.5f, 6f, 2f, 0.8f, GOLD_D);
                g.stroke(-2f, -7f, 10f, -7f, 0.8f, 0x66FFFFFF);
                break;
            }
            case ENERGY_BLADE: {
                // Plasma sword: vented emitter hilt and twin guard fins, then a
                // blade that keeps its width for most of its length and only
                // tapers at the very tip. A straight cone read as a party hat.
                g.rrect(-18f, -3.4f, 14f, 6.8f, 2.6f, IRON);
                for (int k = 0; k < 3; k++) {
                    g.rrect(-16f + k * 4f, -2.2f, 2f, 4.4f, 0.8f, IRON_D);
                }
                poly(g, c, -5f, -7.5f, -1f, 0f, -5f, 7.5f);
                poly(g, c, -4f, -4.4f, 11f, -3.6f, 20f, 0f, 11f, 3.6f, -4f, 4.4f);
                poly(g, hi, -3f, -2.2f, 10f, -1.7f, 15.5f, 0f, 10f, 1.7f, -3f, 2.2f);
                g.stroke(-2f, 0f, 12f, 0f, 1.2f, 0xFFFFFFFF);
                glow(g, 6f, 0f, 10f, c, 38);
                break;
            }
            case KATANA: {
                // Uchigatana at a classic diagonal: curved single-edged blade
                // with a hamon line, round tsuba, wrapped tsuka.
                g.c.save();
                g.c.rotate(-38f);
                g.rrect(-19f, -2.1f, 12f, 4.2f, 1.8f, 0xFF23202B);
                for (int k = 0; k < 3; k++) {
                    g.stroke(-18f + k * 3.6f, -2f, -15.4f + k * 3.6f, 2f, 1.1f,
                            0xFFE8DCEB);
                }
                g.circle(-19.5f, 0f, 2f, GOLD_D);
                g.circle(-7.4f, 0f, 4.2f, GOLD);
                g.circle(-7.4f, 0f, 2.3f, 0xFF6E4E16);
                poly(g, c, -6f, -2.4f, 6f, -4.4f, 14f, -6.4f, 18f, -5.2f,
                        12f, 0.2f, 2f, 1.4f, -6f, 2.4f);
                g.stroke(-4f, -1.6f, 12f, -3.6f, 1.0f, 0xCCFFFFFF);
                g.c.restore();
                break;
            }
            case GAUNTLETS: {
                // Plated fist: steel bracer with two rivet bands, then a heavy
                // armoured hand whose four knuckle plates are separated by dark
                // seams so the shape reads as fingers, not a block.
                g.rrect(-19f, -6.8f, 12f, 13.6f, 3f, IRON);
                g.rrect(-18f, -5.6f, 10f, 11.2f, 2.6f, mixKeep(c, 0xFF34404F, 0.55f));
                g.rrect(-16.5f, -7.2f, 2.4f, 14.4f, 1f, GOLD);
                g.rrect(-10f, -7.2f, 2.4f, 14.4f, 1f, GOLD);
                g.rrect(-9f, -8.4f, 15f, 15.4f, 3.6f, c);
                for (int k = 0; k < 4; k++) {
                    float ky = -6f + k * 4f;
                    g.rrect(3.2f, ky - 1.8f, 7.4f, 3.6f, 1.6f, hi);
                    g.rrect(3.2f, ky + 1.2f, 7.4f, 0.9f, 0.4f, lo);
                }
                g.rrect(-8f, -8.4f, 11f, 3.4f, 1.6f, lo);
                g.rrect(-7f, 2.4f, 9f, 5.2f, 2.4f, mixKeep(c, 0xFFFFFFFF, 0.26f));
                g.circle(-2.6f, 0.6f, 1.2f, STEEL_D);
                break;
            }
            case BLINK_DAGGER: {
                // Faceted phase crystal: two-tone blade, twin fang guard, ring
                // pommel and a sparkle.
                ringLine(g, -1f, 14.5f, 2.6f, 1.6f, STEEL);
                g.rrect(-2.4f, 6f, 4.8f, 7f, 1.4f, IRON_D);
                g.stroke(-2f, 7.5f, 2f, 10f, 1.0f, hi);
                g.stroke(-2f, 10f, 2f, 12.5f, 1.0f, hi);
                g.stroke(-2.6f, 5.6f, -8f, 1.6f, 2.2f, hi);
                g.stroke(2.6f, 5.6f, 8f, 1.6f, 2.2f, hi);
                poly(g, lo, -5.4f, 4.6f, 0f, -16f, 0f, 4.6f);
                poly(g, c, 0f, 4.6f, 5.4f, 4.6f, 0f, -16f);
                g.stroke(0f, 3f, 0f, -10f, 0.9f, 0xCCFFFFFF);
                g.circle(3.4f, -6.5f, 1.3f, 0xFFFFFFFF);
                break;
            }
            case CHAIN_HOOK: {
                // Winch launcher with chain and a grappling hook whose two
                // flukes curl back toward the shaft. Straight prongs read as a
                // tuning fork, so every fluke is built from three short
                // segments that bend back on themselves.
                g.rrect(-20f, -4.6f, 14f, 9.2f, 3f, IRON);
                g.circle(-13f, 0f, 4.4f, STEEL_D);
                g.circle(-13f, 0f, 1.9f, IRON_D);
                g.circle(-13f, 0f, 0.9f, STEEL_HI);
                g.rrect(-7f, -6.4f, 6.6f, 12.8f, 2.4f, c);
                g.stroke(-1f, -6f, -1f, 6f, 1.2f, hi);
                for (int k = 0; k < 3; k++) {
                    g.circle(-5.4f + k * 3.6f, 7.6f + k * 0.6f, 2.1f, STEEL_D);
                    g.circle(-5.4f + k * 3.6f, 7.6f + k * 0.6f, 0.9f, IRON_D);
                }
                g.stroke(-1f, 0f, 6f, 0f, 2.6f, STEEL_HI);
                // upper fluke: out, up and curling back
                Path fluke = scratch();
                fluke.reset();
                fluke.moveTo(5f, -1f);
                fluke.lineTo(12f, -8f);
                fluke.lineTo(13.5f, -14f);
                fluke.lineTo(10.5f, -14.5f);
                fluke.lineTo(9f, -9.5f);
                fluke.lineTo(4f, -3f);
                fluke.close();
                g.path(fluke, STEEL);
                // lower fluke mirrors it
                fluke.reset();
                fluke.moveTo(5f, 1f);
                fluke.lineTo(12f, 8f);
                fluke.lineTo(13.5f, 14f);
                fluke.lineTo(10.5f, 14.5f);
                fluke.lineTo(9f, 9.5f);
                fluke.lineTo(4f, 3f);
                fluke.close();
                g.path(fluke, STEEL);
                g.circle(6.2f, 0f, 2.2f, STEEL_HI);
                break;
            }
            case ICE_STAFF: {
                // Frost staff: iron-banded shaft under a clean six-armed
                // snowflake. The arms are straight and unbarred so they do not
                // weave into a web, and a dark diamond core keeps the centre
                // readable.
                g.c.save();
                g.c.rotate(-22f);
                g.stroke(-21f, 0f, 2f, 0f, 3.6f, 0xFF536B88);
                g.rrect(-13f, -2.8f, 4.4f, 5.6f, 1.4f, GOLD_D);
                g.rrect(-6f, -2.8f, 4.4f, 5.6f, 1.4f, GOLD_D);
                for (int k = 0; k < 6; k++) {
                    float a = k * 1.047f;
                    float c1 = (float) Math.cos(a);
                    float s1 = (float) Math.sin(a);
                    g.stroke(9f, 0f, 9f + 11f * c1, 11f * s1, 2f, hi);
                    // a short crossbar at two thirds out, along the arm's normal
                    g.stroke(9f + 7.4f * c1 - 2.6f * s1, 7.4f * s1 + 2.6f * c1,
                            9f + 7.4f * c1 + 2.6f * s1, 7.4f * s1 - 2.6f * c1,
                            1.5f, c);
                }
                g.circle(9f, 0f, 4.6f, c);
                g.circle(9f, 0f, 3.2f, 0xFF1C4A66);
                poly(g, hi, 9f, -4.6f, 12f, 0f, 9f, 4.6f, 6f, 0f);
                g.c.restore();
                break;
            }
            case SCYTHE: {
                // Reaper's scythe: long shaft with a broad crescent blade set
                // across the top, tapering to a point at the outer tip and
                // meeting the shaft in a blunt heel.
                g.c.save();
                g.c.rotate(-20f);
                g.stroke(-23f, 4f, 6f, 2f, 3.6f, 0xFF35293F);
                g.stroke(-23f, 4f, -19f, 4.4f, 3.6f, 0xFF241C2B);
                g.circle(-23.5f, 4f, 2.2f, 0xFF9D84B7);
                g.rrect(-6f, -1.4f, 4.6f, 7.4f, 1.6f, 0xFF6E578A);
                crescent(g, c, 9f, 6f, 19f, 9.5f, -1.72f, 1.62f);
                crescent(g, hi, 9f, 6f, 17f, 5f, -1.66f, 1.5f);
                g.circle(24f, -10f, 1.5f, 0xCCFFFFFF);
                g.c.restore();
                break;
            }
            case HOVER_BOOTS: {
                // Jet boot in profile, toe to the right: cuffed shin, ankle,
                // thick treaded sole and a lit thruster under the heel.
                poly(g, c, -13f, -13f, 2f, -13f, 3f, -4f, 4f, 3f, 16f, 3f,
                        16f, 9f, -13f, 9f);
                g.rrect(-14f, -14.6f, 17f, 4f, 1.8f, IRON);
                g.rrect(-12f, -11.4f, 13f, 2f, 0.9f, lo);
                g.rrect(-13f, 9f, 29f, 4.2f, 2f, IRON_D);
                for (int k = 0; k < 4; k++) {
                    g.rrect(-11f + k * 7f, 10f, 3.4f, 2.2f, 0.9f, IRON);
                }
                g.circle(1f, 5f, 4.4f, IRON);
                g.circle(1f, 5f, 2.8f, 0xFF7EE8FF);
                g.circle(1f, 5f, 1.2f, 0xFFFFFFFF);
                g.stroke(2f, 4f, 10f, 12.5f, 3.2f, 0x99FFB84D);
                g.stroke(-2f, 5.5f, 6f, 14.5f, 2.4f, 0x88FF8A3D);
                g.stroke(-10f, -9f, -3f, -9f, 0.9f, 0x66FFFFFF);
                break;
            }
            case SHURIKEN: {
                // Four-point throwing star with concave edges and a bored
                // centre, which is what separates it from a plus sign.
                Path star = scratch();
                star.moveTo(0f, -16f);
                star.lineTo(3.4f, -4.4f);
                star.lineTo(16f, 0f);
                star.lineTo(3.4f, 4.4f);
                star.lineTo(0f, 16f);
                star.lineTo(-3.4f, 4.4f);
                star.lineTo(-16f, 0f);
                star.lineTo(-3.4f, -4.4f);
                star.close();
                g.path(star, c);
                poly(g, hi, 0f, -15f, 1.8f, -4f, 15f, 0f, 1.8f, 4f, 0f, 6f,
                        -1.8f, 4f, -15f, 0f, -1.8f, -4f);
                g.circle(0f, 0f, 3.6f, IRON_D);
                g.circle(0f, 0f, 1.6f, 0xFF18202B);
                break;
            }
            case CROSSBOW: {
                // Crossbow seen from above: a wooden stock, a steel prod across
                // the front, the string drawn back to the nut, and a bolt lying
                // in the groove. Kept to five solid parts so it reads at card
                // size instead of collapsing into a bundle of lines.
                g.rrect(-19f, -2.6f, 33f, 5.2f, 2f, WOOD);
                g.rrect(-19f, 1.2f, 10f, 5.2f, 2f, WOOD_D);
                g.rrect(11f, -3.2f, 5f, 6.4f, 1.8f, STEEL_D);
                // prod: one curved bar across the front of the stock
                g.stroke(11f, -14f, 14.5f, -7f, 3.2f, c);
                g.stroke(14.5f, -7f, 14.5f, 7f, 3.6f, c);
                g.stroke(14.5f, 7f, 11f, 14f, 3.2f, c);
                g.stroke(13.4f, -13f, 13.4f, 13f, 1f, hi);
                // string drawn back to a nut on the stock
                g.stroke(11f, -13.4f, 1f, 0f, 1.2f, STEEL_HI);
                g.stroke(11f, 13.4f, 1f, 0f, 1.2f, STEEL_HI);
                // loaded bolt in the groove
                g.rrect(-2f, -1.3f, 20f, 2.6f, 0.9f, 0xFFEFE6D2);
                poly(g, STEEL, 16.5f, -3.2f, 22.5f, 0f, 16.5f, 3.2f);
                g.stroke(-2f, 0f, -6.4f, -2.8f, 1.4f, STEEL);
                g.stroke(-2f, 0f, -6.4f, 2.8f, 1.4f, STEEL);
                // trigger below the stock
                g.stroke(-11f, 3f, -7.4f, 7.4f, 1.4f, STEEL_D);
                g.stroke(-7.4f, 7.4f, -2.4f, 6.6f, 1.4f, STEEL_D);
                break;
            }
            case BATTLE_GUITAR: {
                // Battle guitar, upright: flying-V body with two swept horns, a
                // bound neck, angled headstock with three tuners a side, pickups
                // and strings. Upright keeps the neck out of the card corner.
                // body
                poly(g, c, -15f, 9f, 15f, 9f, 11f, 18f, -11f, 18f);
                poly(g, c, -15f, 9f, -11.5f, 1f, -6.5f, 6f);
                poly(g, c, 15f, 9f, 11.5f, 1f, 6.5f, 6f);
                poly(g, lo, -11f, 10.4f, 11f, 10.4f, 9f, 13f, -9f, 13f);
                g.rrect(-6f, 13.4f, 12f, 2.6f, 1f, 0xFF161219);
                g.rrect(-5f, 16.6f, 10f, 2f, 0.8f, GOLD_D);
                // neck, frets, headstock
                g.rrect(-3.4f, -13f, 6.8f, 22f, 1.4f, 0xFF241E2B);
                g.stroke(-3.4f, -13f, -3.4f, 9f, 1f, GOLD_D);
                g.stroke(3.4f, -13f, 3.4f, 9f, 1f, GOLD_D);
                for (int k = 0; k < 4; k++) {
                    g.stroke(-2.8f, -10f + k * 4.6f, 2.8f, -10f + k * 4.6f, 0.8f,
                            STEEL_D);
                }
                poly(g, 0xFF241E2B, -6.4f, -18.4f, 6.4f, -18.4f, 4.4f, -12.6f,
                        -4.4f, -12.6f);
                for (int k = 0; k < 3; k++) {
                    g.circle(-7.6f, -17.4f + k * 2.6f, 1.3f, STEEL_HI);
                    g.circle(7.6f, -17.4f + k * 2.6f, 1.3f, STEEL_HI);
                }
                // strings
                g.stroke(-1.6f, -13f, -1.6f, 14f, 0.7f, 0xCCFFFFFF);
                g.stroke(0f, -13f, 0f, 14f, 0.7f, 0xCCFFFFFF);
                g.stroke(1.6f, -13f, 1.6f, 14f, 0.7f, 0xCCFFFFFF);
                g.circle(-11f, 9f, 1.8f, GOLD);
                break;
            }
            case TRIDENT: {
                // Sea trident: shaft, a short crossbar, and three long prongs
                // with the middle one standing proud of the outer pair, each
                // tipped with a swept barb.
                g.stroke(-21f, 0f, 2f, 0f, 3.6f, 0xFF1B4D6B);
                g.rrect(-14f, -2.8f, 4.4f, 5.6f, 1.4f, GOLD);
                g.rrect(-2f, -9.5f, 3.4f, 19f, 1.6f, c);
                poly(g, c, 0f, -9.5f, 16f, -8f, 18.5f, -6.6f, 16f, -5.2f, 0f, -5.6f);
                poly(g, c, 0f, 5.6f, 16f, 5.2f, 18.5f, 6.6f, 16f, 8f, 0f, 9.5f);
                poly(g, c, 1f, -2.2f, 21.5f, -1.2f, 24.5f, 0f, 21.5f, 1.2f, 1f, 2.2f);
                poly(g, hi, 2f, -8.8f, 14f, -7.6f, 14f, -6.4f, 2f, -6.4f);
                poly(g, hi, 2f, -1.8f, 20f, -0.8f, 20f, 0.8f, 2f, 1.8f);
                poly(g, hi, 2f, 6.4f, 14f, 6.4f, 14f, 7.6f, 2f, 8.8f);
                // barbs swept back toward the shaft
                g.stroke(4f, -5.6f, 0.5f, -11f, 1.8f, c);
                g.stroke(4f, 5.6f, 0.5f, 11f, 1.8f, c);
                break;
            }
            case PORTAL_GUN: {
                // Two-portal emitter: white shell, forward ring glowing cyan,
                // aft ring glowing orange, pressure tank and pistol grip.
                g.rrect(-15f, -6.5f, 27f, 13f, 5f, 0xFFEDF3FA);
                g.rrect(-15f, 1.5f, 27f, 3.2f, 1.4f, 0xFFCBD5E1);
                g.circle(8f, 0f, 5.4f, 0xFF2B3444);
                g.circle(8f, 0f, 3.8f, 0xFF38BDF8);
                g.circle(8f, 0f, 1.8f, 0xFFFFFFFF);
                g.rrect(-13f, -3.4f, 5f, 6.8f, 2.4f, 0xFFFF8C42);
                g.circle(-15.5f, 0f, 3f, 0x99000000);
                g.rrect(-8f, 5.6f, 7f, 8f, 2.2f, IRON);
                g.rrect(-11f, -8.6f, 5f, 3f, 1.2f, 0xFFB7C4D4);
                break;
            }
            case LASER_GUN: {
                // Beam pistol: vented shroud, glowing core strip, heat fins and
                // an emitter lens with a bloom.
                g.rrect(-15f, -3.4f, 8f, 6.8f, 2.4f, IRON);
                g.rrect(-4f, -6.6f, 20f, 7f, 2.2f, 0xFF2E3644);
                for (int k = 0; k < 3; k++) {
                    g.rrect(0f + k * 4f, -5.4f, 1.8f, 4.6f, 0.7f, 0xFF151A22);
                }
                g.rrect(-2f, -1.4f, 16f, 2.8f, 1.2f, c);
                g.rrect(14f, -3.6f, 5.6f, 7.2f, 2.4f, IRON_D);
                glow(g, 19.5f, 0f, 5.4f, c, 90);
                g.circle(19.5f, 0f, 2.2f, hi);
                g.circle(19.5f, 0f, 1f, 0xFFFFFFFF);
                g.rrect(-10f, 3.4f, 6f, 8f, 2f, IRON);
                g.rrect(-7f, 8.6f, 4f, 2.4f, 1f, c);
                g.rrect(-13f, -8f, 4.4f, 2.6f, 1f, STEEL_D);
                break;
            }
            case FLAIL: {
                // Morning star: bound haft, three chain links and a heavy spiked
                // ball. The spikes are drawn before the ball so they grow out of
                // it, and they are thick enough to survive card-size rendering.
                g.c.save();
                g.c.rotate(-32f);
                g.stroke(-21f, 0f, -6f, 0f, 4f, WOOD_D);
                g.stroke(-21f, 0f, -18f, 0f, 4f, STEEL_D);
                g.rrect(-8f, -3.4f, 4.6f, 6.8f, 1.8f, STEEL);
                g.circle(-1f, 0f, 2.6f, STEEL_D);
                g.circle(2.8f, 0f, 2.6f, STEEL);
                g.circle(6.6f, 0f, 2.6f, STEEL_D);
                for (int k = 0; k < 6; k++) {
                    float a = k * 1.047f + 0.5f;
                    float c1 = (float) Math.cos(a);
                    float s1 = (float) Math.sin(a);
                    g.stroke(14f + 4f * c1, 4f * s1, 14f + 12.4f * c1,
                            12.4f * s1, 4.4f, STEEL);
                }
                g.circle(14f, 0f, 8.6f, lo);
                g.circle(14f, 0f, 7.6f, c);
                g.circle(11.4f, -3f, 2.8f, hi);
                g.stroke(9.6f, 4f, 18.4f, 4f, 1.2f, lo);
                g.c.restore();
                break;
            }
            case CARDS: {
                // Fanned deck with suit pips and a razor edge highlight.
                for (int k = 0; k < 3; k++) {
                    g.c.save();
                    g.c.rotate(-20f + k * 16f);
                    g.rrect(-6f, -13f, 12f, 26f, 2f, 0xFFF7FAFF);
                    g.rrect(-4.4f, -11.4f, 8.8f, 22.8f, 1.4f,
                            k == 2 ? c : mixKeep(c, 0xFFFFFFFF, 0.55f));
                    g.line.setColor(k == 2 ? 0xFFFFFFFF : lo);
                    g.line.setStrokeWidth(0.9f);
                    g.c.drawCircle(0f, -1f, 3f, g.line);
                    g.circle(0f, -1f, 1.4f, k == 2 ? 0xFFFFFFFF : lo);
                    g.c.restore();
                }
                break;
            }
            case PICKAXE: {
                // War pick, upright: bound haft, steel collar, a needle-pointed
                // beak curving down to the right and a short flat adze on the
                // left. The long taper is what makes it a pick, not a hammer.
                g.stroke(0f, 18f, 0f, -6f, 4f, WOOD);
                g.stroke(-2f, 16f, -2f, 12f, 4f, WOOD_D);
                for (int k = 0; k < 4; k++) {
                    g.stroke(-1.8f, 8f + k * 3f, 1.8f, 6.4f + k * 3f, 1.1f, 0xFF3E2C18);
                }
                g.rrect(-3.6f, -9f, 7.2f, 6.4f, 2f, STEEL_D);
                poly(g, c, 3f, -8.8f, 9f, -8f, 14.5f, -4.6f, 20.5f, 1.2f,
                        18.6f, 2.2f, 13f, -3f, 3f, -4.2f);
                poly(g, hi, 3.4f, -8.2f, 8.6f, -7.4f, 13.6f, -4.2f, 17f, -1.2f,
                        12f, -4.6f);
                poly(g, STEEL, -3f, -8.8f, -10.4f, -7.4f, -13.4f, -4.6f, -11.6f, -3f,
                        -4f, -4.2f);
                g.stroke(-5f, -6.6f, 8f, -6.4f, 1.3f, STEEL_HI);
                g.circle(0f, 18.5f, 2.2f, STEEL_D);
                break;
            }
            case UMBRELLA: {
                // Open parasol: scalloped canopy with ribs, hooked shaft and
                // finial. An open canopy is unmistakable; a folded one is not.
                g.stroke(0f, 8f, 0f, -14f, 2.4f, IRON);
                poly(g, c, -17f, 1f, -13f, -7f, -6f, -11f, 0f, -12.5f, 6f, -11f,
                        13f, -7f, 17f, 1f, 10f, -1.5f, 3.4f, -3f, -3.4f, -3f,
                        -10f, -1.5f);
                poly(g, hi, -13f, -1f, -9f, -7.4f, -3f, -10f, 0f, -11f, -1f, -3f);
                for (int k = -1; k <= 1; k++) {
                    g.stroke(k * 8f, -11f + Math.abs(k) * 2.4f, k * 11f, 0.6f,
                            1.1f, lo);
                }
                g.circle(0f, -14.5f, 2f, GOLD);
                g.stroke(0f, 8f, -3.6f, 12f, 2.4f, IRON);
                g.stroke(-3.6f, 12f, -7.4f, 10.5f, 2.4f, IRON);
                break;
            }
            case SCEPTER: {
                // Void scepter: a banded haft, a shallow gold cup, two caging
                // arms, and a black orb larger than the cup rim, crossed by a
                // tilted accretion ring. The orb must be the biggest thing on
                // the scepter, or the card reads as a goblet.
                g.stroke(0f, 18f, 0f, 1f, 3.8f, 0xFF2C1B45);
                g.rrect(-3.4f, 3f, 6.8f, 4.4f, 1.6f, GOLD_D);
                g.rrect(-3.4f, 9.6f, 6.8f, 4f, 1.4f, GOLD_D);
                g.circle(0f, 18.5f, 2.2f, 0xFF6E578A);
                poly(g, GOLD, -5.4f, 0.4f, 5.4f, 0.4f, 3.2f, 4.2f, -3.2f, 4.2f);
                // caging arms behind the orb
                g.stroke(-4.6f, -0.6f, -8.2f, -13f, 2.2f, GOLD);
                g.stroke(4.6f, -0.6f, 8.2f, -13f, 2.2f, GOLD);
                g.circle(-8.2f, -13f, 1.7f, GOLD);
                g.circle(8.2f, -13f, 1.7f, GOLD);
                // the void orb, bigger than the cup
                g.circle(0f, -5.4f, 8.4f, 0x44B5179E);
                g.circle(0f, -5.4f, 6.8f, 0xFF0E0616);
                g.circle(-2.4f, -8f, 1.8f, 0x99FFFFFF);
                g.line.setColor(c);
                g.line.setStrokeWidth(2.4f);
                g.c.drawOval(oval(-11.4f, -7.6f, 11.4f, -2.2f), g.line);
                g.circle(7.4f, -3.6f, 1.5f, c);
                break;
            }
            case NUNCHUCKS: {
                // Two batons on a swivel chain held in a guard V: the visible
                // gap and links are what make it nunchaku, not two sticks.
                g.c.save();
                g.c.rotate(27f);
                g.stroke(-17f, 0f, -4f, 0f, 5.6f, WOOD_D);
                g.stroke(-16f, 0f, -5f, 0f, 3.6f, 0xFF9A6236);
                g.rrect(-15f, -1.9f, 3f, 3.8f, 1.6f, GOLD_D);
                g.c.restore();
                g.c.save();
                g.c.rotate(-27f);
                g.stroke(4f, 0f, 17f, 0f, 5.6f, WOOD_D);
                g.stroke(5f, 0f, 16f, 0f, 3.6f, 0xFF9A6236);
                g.rrect(12f, -1.9f, 3f, 3.8f, 1.6f, GOLD_D);
                g.c.restore();
                g.circle(-3.8f, 0f, 2.3f, STEEL);
                g.circle(0f, 0f, 2.3f, STEEL_HI);
                g.circle(3.8f, 0f, 2.3f, STEEL);
                g.circle(-3.8f, 0f, 1f, IRON_D);
                g.circle(0f, 0f, 1f, IRON_D);
                g.circle(3.8f, 0f, 1f, IRON_D);
                break;
            }
            case YOYO: {
                // Trick yo-yo: rim, face plate, star decal and the string back
                // to the finger loop.
                g.stroke(3f, -6f, 12f, -15f, 1.2f, STEEL_HI);
                ringLine(g, 12.5f, -16.5f, 2.4f, 1.2f, STEEL);
                g.circle(0f, 1f, 12f, c);
                g.circle(0f, 1f, 9.2f, hi);
                g.circle(0f, 1f, 7.4f, c);
                g.circle(0f, 1f, 3f, IRON_D);
                g.circle(0f, 1f, 1.2f, STEEL_HI);
                g.stroke(-4.4f, -1.4f, 4.4f, 3.4f, 1.1f, 0xFFFFFFFF);
                g.stroke(-4.4f, 3.4f, 4.4f, -1.4f, 1.1f, 0xFFFFFFFF);
                g.stroke(-7f, 7f, -2f, 9.4f, 1.4f, 0x66000000);
                break;
            }
            case PAINT_BRUSH: {
                // Round brush: lacquered handle, crimped ferrule, splayed
                // bristles, and three flung paint blobs.
                g.c.save();
                g.c.rotate(-38f);
                g.rrect(-18f, -2.6f, 17f, 5.2f, 2.4f, 0xFF8B5E34);
                g.rrect(-18f, -1.2f, 15f, 1.6f, 0.8f, 0xFFB8875A);
                g.rrect(-2f, -3f, 5f, 6f, 1.2f, STEEL);
                poly(g, c, 3f, -3.4f, 13f, -2.2f, 15f, 0f, 13f, 2.2f, 3f, 3.4f);
                g.stroke(6f, -0.4f, 13.5f, -0.6f, 1f, hi);
                g.c.restore();
                g.circle(-13f, -10f, 2.4f, 0xFFFF2E63);
                g.circle(-9f, 12f, 1.8f, 0xFFFFD166);
                g.circle(12f, 10f, 1.4f, 0xFF00F5D4);
                break;
            }
            case CHAINSAW: {
                // Chainsaw in profile with the bar pointing right: compact engine
                // housing with a top wrap handle and pull start, then a long
                // guide bar whose full run of teeth makes it unmistakable.
                g.rrect(-18f, -6f, 14f, 12f, 3f, c);
                g.rrect(-16.4f, -4.6f, 10.6f, 9.2f, 2.4f, lo);
                g.rrect(-13f, -8.4f, 7.4f, 3.4f, 1.4f, IRON_D);
                g.rrect(-16.8f, 2.4f, 6f, 4.4f, 1.6f, 0xFF12181F);
                g.circle(-11f, 4.6f, 2.6f, IRON);
                g.stroke(-4f, 0f, 1f, 0f, 1.2f, 0xFF8C99AB);
                // guide bar, longer than the housing, teeth top and bottom + nose
                g.rrect(-1f, -3.6f, 23f, 7.2f, 3.4f, STEEL_D);
                g.rrect(0.4f, -1.8f, 20.4f, 3.6f, 1.8f, 0xFF8C99AB);
                for (int k = 0; k < 7; k++) {
                    float tx = 0.6f + k * 3.1f;
                    g.rect(tx, -5.6f, 1.9f, 1.9f, STEEL_HI);
                    g.rect(tx, 3.7f, 1.9f, 1.9f, STEEL_HI);
                }
                g.rect(21f, -3.6f, 2.6f, 7.2f, STEEL_HI);
                g.circle(2.4f, 0f, 2.2f, c);
                break;
            }
            case SNIPER: {
                // Bolt-action rifle: long barrel with a muzzle brake, a big
                // telescopic sight (the shape that says "sniper"), bolt handle
                // and box magazine.
                g.rrect(-20f, -1.6f, 33f, 4.4f, 1.8f, 0xFF2E3644);
                g.rrect(9f, -1.9f, 13f, 1.9f, 0.8f, 0xFF151A22);
                g.rrect(9f, 1f, 13f, 1.9f, 0.8f, 0xFF151A22);
                g.rrect(-19f, 1.4f, 11f, 5.4f, 2f, WOOD_D);
                g.stroke(-17f, 3f, -10f, 5f, 1.1f, WOOD);
                g.rrect(-6f, -9.8f, 19f, 6f, 2.6f, c);
                g.rrect(-6f, -9.8f, 19f, 2.4f, 1.2f, lo);
                g.rrect(-2.6f, -8.6f, 3f, 3.4f, 1f, IRON_D);
                g.rrect(8f, -8.6f, 3f, 3.4f, 1f, IRON_D);
                g.circle(12.4f, -6.8f, 3f, hi);
                g.circle(12.4f, -6.8f, 1.6f, 0xFF14202E);
                g.circle(-5.4f, -6.8f, 3f, 0xFF14202E);
                g.stroke(-3f, 2.4f, -8f, 6.4f, 2.2f, IRON);
                g.circle(-8.6f, 7f, 1.6f, IRON_D);
                g.rrect(-14f, 5.6f, 6f, 5f, 1.4f, IRON_D);
                g.stroke(-18f, 0f, 6f, 0f, 0.8f, 0x55FFFFFF);
                break;
            }
            case TITAN_GAUNTLET: {
                // Cosmic gauntlet: the same clenched fist that carries Fists,
                // cast in gold, with six set stones across the knuckles and one
                // huge power stone on the back of the hand.
                g.rrect(-15f, -5.2f, 8f, 10.4f, 2.6f, GOLD_D);
                g.stroke(-12f, -3.4f, -12f, 3.4f, 1.4f, GOLD);
                g.stroke(-9f, -3.4f, -9f, 3.4f, 1.4f, GOLD);
                g.rrect(-8.5f, -8f, 16f, 16f, 4.2f, GOLD_D);
                g.rrect(-7.6f, -7.1f, 14.2f, 14.2f, 3.8f, GOLD);
                for (int k = 0; k < 4; k++) {
                    float ky = -4.9f + k * 3.3f;
                    g.circle(6.6f, ky, 1.7f, TITAN_GEMS[k]);
                }
                g.circle(1.8f, 5.8f, 1.7f, TITAN_GEMS[4]);
                g.circle(1.8f, -5.8f, 1.7f, TITAN_GEMS[5]);
                // power stone on the back of the hand
                g.circle(-2f, 0.6f, 5.4f, 0xFFFFE59A);
                g.circle(-2f, 0.6f, 3.6f, 0xFFFFB703);
                g.circle(-3f, -0.6f, 1.6f, 0xFFFFFFFF);
                g.stroke(-7f, 7.4f, 9f, 7.4f, 1.2f, GOLD_D);
                break;
            }
            case WRENCH: {
                // Adjustable wrench: red grip, toothed worm gear, then a C-shaped
                // jaw head. The head is built from three solid bars, so the
                // opening is always a clean gap rather than overlapping shards.
                g.c.save();
                g.c.rotate(-38f);
                g.rrect(-19f, -3.4f, 16f, 6.8f, 2.8f, 0xFFDC2626);
                for (int k = 0; k < 3; k++) {
                    g.stroke(-17f + k * 3.6f, -2.8f, -15.6f + k * 3.6f, 2.8f, 1.2f,
                            0x77000000);
                }
                g.rrect(-5f, -3.8f, 13f, 7.6f, 2f, STEEL);
                for (int k = 0; k < 4; k++) {
                    g.stroke(-3f + k * 2.6f, -3.2f, -3f + k * 2.6f, 3.2f, 1f, STEEL_D);
                }
                // spine, then upper and lower jaws leaving a gap at the right
                g.rrect(6.6f, -11.4f, 5.6f, 22.8f, 1.6f, STEEL);
                g.rrect(9.4f, -11.4f, 11.6f, 4.6f, 1.8f, STEEL);
                g.rrect(9.4f, 6.8f, 11.6f, 4.6f, 1.8f, STEEL);
                g.rrect(8.2f, -9.6f, 2f, 3.2f, 0.6f, STEEL_HI);
                g.rrect(8.2f, 6.4f, 2f, 3.2f, 0.6f, STEEL_HI);
                g.rrect(7f, -6.8f, 2.6f, 13.6f, 1f, STEEL_D);
                g.c.restore();
                g.circle(-14f, 6f, 3f, GOLD);
                g.circle(-14f, 6f, 1.4f, 0xFF3A2B10);
                break;
            }
            case FLAMETHROWER: {
                // Fuel torch: dark lance with a red fuel bottle slung under the
                // rear half, a wrap grip below, and a flame that grows straight
                // out of the muzzle. The flame starts inside the nozzle so it
                // reads as attached fire, not a floating triangle.
                g.rrect(-19f, -4.4f, 34f, 5.2f, 2.2f, IRON);
                g.rrect(-19f, -4.4f, 6f, 5.2f, 2.2f, IRON_D);
                g.rrect(-15f, 0.6f, 9.4f, 13f, 3.2f, 0xFFDC2626);
                g.rrect(-14f, 2f, 7.4f, 4.4f, 1.8f, 0xFFFCA5A5);
                g.rrect(-12.6f, 11f, 4.6f, 2.4f, 1f, 0xFFB91C1C);
                g.stroke(-6f, 3f, -1f, 3f, 1.8f, IRON_D);
                g.rrect(1f, 1.4f, 4f, 7f, 1.6f, IRON_D);
                // flared nozzle
                poly(g, IRON_D, 10f, -3.4f, 15.5f, -5f, 15.5f, 5f, 10f, 3.4f);
                // flame: outer, mid, core, all overlapping the muzzle
                poly(g, 0xFFD24A18, 14f, -5.8f, 24f, -2.2f, 26.5f, 0f, 24f, 2.2f,
                        14f, 5.8f);
                poly(g, 0xFFFF7A28, 14f, -4f, 21.5f, -1.4f, 23.5f, 0f, 21.5f, 1.4f,
                        14f, 4f);
                poly(g, 0xFFFFD166, 14f, -2.2f, 19f, -0.8f, 20f, 0f, 19f, 0.8f,
                        14f, 2.2f);
                g.circle(17f, 0f, 1.4f, 0xFFFFF6D6);
                g.circle(-13f, -6.4f, 1.8f, STEEL_D);
                break;
            }
            case LIGHT_WHEELS: {
                // Chakram pair: two flat rings with four sharp blade fins
                // around the rim. Concentric rings plus fins is what makes a
                // chakram; spokes sticking out of a disc looked like a mine.
                for (int k = 0; k < 4; k++) {
                    float a = k * 1.5708f + 0.785f;
                    float c1 = (float) Math.cos(a);
                    float s1 = (float) Math.sin(a);
                    // blade fin, three points
                    poly(g, c, 14f * c1, 14f * s1,
                            19.5f * c1 - 4.4f * s1, 19.5f * s1 + 4.4f * c1,
                            22.5f * c1, 22.5f * s1,
                            19.5f * c1 + 4.4f * s1, 19.5f * s1 - 4.4f * c1);
                }
                ringLine(g, 0f, 0f, 14.5f, 4.6f, lo);
                ringLine(g, 0f, 0f, 14.5f, 3.2f, c);
                ringLine(g, 0f, 0f, 11.6f, 1.4f, hi);
                ringLine(g, 0f, 0f, 5.6f, 2.4f, c);
                g.circle(0f, 0f, 2.2f, 0xFF0F172A);
                // the second chakram, tilted behind the first
                g.c.save();
                g.c.rotate(-28f);
                ringLine(g, 6f, 6f, 11.4f, 3f, lo);
                ringLine(g, 6f, 6f, 11.4f, 1.9f, c);
                g.c.restore();
                break;
            }
            case SCROLL: {
                // Sealed ninja scroll: rolled parchment, two lacquered end
                // rollers, a red seal on a ribbon, and ink strokes.
                g.rrect(-13f, -8f, 26f, 16f, 2.4f, 0xFFEFE2C0);
                g.rrect(-13f, -8f, 26f, 4f, 0.6f, 0xD9FFF9E8);
                g.rrect(-16f, -10f, 5f, 20f, 2.4f, 0xFFCE3B4C);
                g.rrect(11f, -10f, 5f, 20f, 2.4f, 0xFFCE3B4C);
                g.rect(-12f, -10f, 2f, 20f, 0xFF7E1F2B);
                g.rect(12f, -10f, 2f, 20f, 0xFF7E1F2B);
                g.stroke(-7f, -3.4f, 7f, -3.4f, 1.4f, 0xFF3A2C20);
                g.stroke(-7f, 0f, 5f, 0f, 1.4f, 0xFF3A2C20);
                g.stroke(-7f, 3.4f, 8f, 3.4f, 1.4f, 0xFF3A2C20);
                g.circle(3f, 0f, 3.6f, c);
                g.circle(3f, 0f, 1.6f, 0xFFFFE9A8);
                break;
            }
            case GRIMOIRE: {
                // Spellbook seen from the front: cover boards, spine, gilt
                // corners, clasp and a rune stone floating over the pages.
                g.rrect(-11f, -13f, 22f, 26f, 2.6f, 0xFF3B1E63);
                g.rrect(-9f, -11f, 18f, 22f, 2f, 0xFF5B2E8F);
                g.rrect(-11f, -13f, 6f, 26f, 2.4f, GOLD_D);
                g.rrect(-9f, -13f, 2.6f, 26f, 1.2f, GOLD);
                for (int k = 0; k < 4; k++) {
                    g.circle(-5f, -9f + k * 6f, 1.1f, GOLD);
                }
                g.rrect(7f, -11f, 4f, 22f, 1.4f, 0x33FFFFFF);
                g.rrect(7f, -11f, 3.4f, 22f, 1.2f, 0xFFEDE4D2);
                g.rrect(8.6f, -3.4f, 4f, 2.6f, 0.8f, GOLD);
                g.circle(-2f, 0f, 5.4f, 0x66FFFFFF);
                g.circle(-2f, 0f, 3.4f, c);
                g.circle(-2.6f, -0.8f, 1.4f, 0xFFFFFFFF);
                break;
            }
            case TWINBLADE: {
                // Double-ended plasma glaive: central grip, guards both sides,
                // two mirrored blades with glow.
                g.rrect(-5f, -3f, 10f, 6f, 2.2f, IRON);
                g.stroke(-4f, 0f, 4f, 0f, 1f, STEEL_D);
                g.rrect(-7.4f, -5.6f, 2.6f, 11.2f, 1.2f, GOLD);
                g.rrect(4.8f, -5.6f, 2.6f, 11.2f, 1.2f, GOLD);
                glow(g, 12f, 0f, 7f, c, 55);
                glow(g, -12f, 0f, 7f, c, 55);
                poly(g, c, 7.4f, -3.4f, 18.5f, -1.1f, 18.5f, 1.1f, 7.4f, 3.4f);
                poly(g, c, -7.4f, -3.4f, -18.5f, -1.1f, -18.5f, 1.1f, -7.4f, 3.4f);
                poly(g, hi, 8f, -1.4f, 17f, -0.5f, 17f, 0.5f, 8f, 1.4f);
                poly(g, hi, -8f, -1.4f, -17f, -0.5f, -17f, 0.5f, -8f, 1.4f);
                break;
            }
            case TONFA: {
                // Tonfa pair: the main nightstick with its 90-degree side handle
                // near the butt (the defining detail), plus the off-hand baton.
                g.rrect(-17f, -3f, 30f, 6f, 2.6f, 0xFF2E3644);
                g.rrect(-16f, -1.6f, 27f, 3.2f, 1.4f, c);
                g.rrect(-9f, 2.6f, 4.6f, 12f, 2.2f, IRON_D);
                g.rrect(-8.4f, 3.4f, 3.4f, 10.4f, 1.6f, c);
                g.circle(13f, 0f, 2.6f, STEEL_HI);
                g.circle(-16.6f, 0f, 2.2f, STEEL_D);
                g.c.save();
                g.c.rotate(24f);
                g.rrect(-13f, 11f, 19f, 4.6f, 1.9f, 0xFF2E3644);
                g.rrect(-12f, 12.2f, 17f, 2.2f, 1f, c);
                g.c.restore();
                break;
            }
            case POTION: {
                // Alchemist flask: bulging glass body, corked neck, liquid with
                // a bubble, and a drip. The silhouette is the round-bottom boil.
                g.circle(0f, 4f, 10f, 0xCCEAF4FF);
                g.circle(0f, 4f, 8.6f, c);
                g.circle(0f, 4f, 6.2f, mixKeep(c, 0xFFFFFFFF, 0.25f));
                g.rrect(-3.2f, -9f, 6.4f, 7f, 1.4f, 0xCCEAF4FF);
                g.rrect(-4.4f, -11.6f, 8.8f, 3f, 1.2f, WOOD_D);
                g.stroke(-5.2f, 1.2f, -3.4f, -5f, 1.2f, 0x99FFFFFF);
                g.circle(2.4f, 6.4f, 1.6f, 0x99FFFFFF);
                g.circle(-2f, 2f, 1f, 0x66FFFFFF);
                g.circle(9f, -10.5f, 1.8f, c);
                g.circle(-9.5f, 12f, 1.3f, c);
                break;
            }
            case BELL: {
                // Bronze bell: crown loop, flared skirt with a thick rim and the
                // clapper swinging under the mouth.
                ringLine(g, 0f, -12.5f, 2.8f, 1.6f, GOLD_D);
                poly(g, c, -2.6f, -11f, 2.6f, -11f, 4.6f, 2f, 11f, 7.4f, 13f, 10.6f,
                        -13f, 10.6f, -11f, 7.4f, -4.6f, 2f);
                poly(g, hi, -2.2f, -10f, -0.4f, -10f, -1.4f, 9.4f, -4.4f, 9.4f);
                g.rrect(-13.4f, 9.4f, 26.8f, 3.4f, 1.4f, GOLD_D);
                g.stroke(-11f, 9.6f, 11f, 9.6f, 1f, GOLD);
                g.stroke(-3.4f, -6f, -3.4f, 6f, 1.1f, lo);
                g.circle(0f, 14.5f, 2.6f, GOLD);
                g.stroke(-9f, 5f, -6f, 5f, 1.1f, lo);
                break;
            }
            case ROCKET: {
                // Rocket launcher with a live rocket in the tube: venturi at the
                // back, warhead cone and fins out front, grip and sight under.
                g.rrect(-17f, -5f, 33f, 10f, 3f, 0xFF3B4657);
                g.rrect(-17f, -5f, 10f, 10f, 3f, 0xFF25303D);
                g.rrect(-11f, -3.4f, 12f, 1.6f, 0.8f, c);
                g.rrect(-16f, 4.6f, 6f, 3.2f, 1.4f, IRON);
                poly(g, c, 16f, -5f, 22.5f, 0f, 16f, 5f);
                poly(g, hi, 16f, -2.4f, 20f, 0f, 16f, 2.4f);
                g.rrect(13f, -6.2f, 3.4f, 1.8f, 0.7f, STEEL_D);
                g.rrect(13f, 4.4f, 3.4f, 1.8f, 0.7f, STEEL_D);
                g.circle(-13f, 0f, 3.4f, IRON_D);
                g.circle(-13f, 0f, 1.6f, 0xFF1A1F26);
                g.rrect(-8f, 5f, 6f, 7f, 1.8f, IRON_D);
                g.rrect(1f, -9.4f, 9f, 4f, 1.6f, IRON);
                g.stroke(3f, -8.6f, 8f, -8.6f, 1f, c);
                break;
            }
            case WHIP: {
                // Plasma whip: wrapped handle with a wrist strap and a lash that
                // arcs in a real curve, tapering as it goes, with a hot core and
                // a bright tip. A zigzag reads as lightning, not a whip.
                g.rrect(-19f, -3.2f, 13f, 6.4f, 2.6f, 0xFF7C4D2B);
                g.stroke(-17f, -2.6f, -8f, 2.6f, 1.1f, 0xFF3E2C18);
                g.stroke(-17f, 2.6f, -8f, -2.6f, 1.1f, 0xFF3E2C18);
                g.rrect(-7.2f, -2.4f, 3.4f, 4.8f, 1.4f, GOLD_D);
                g.stroke(-18f, 3f, -21f, 8f, 1.6f, 0xFF3E2C18);
                // the lash: a quarter-sine arc, drawn thick to thin
                float px = -4f;
                float py = 0f;
                for (int k = 1; k <= 8; k++) {
                    float t = k / 8f;
                    float lashX = -4f + 24f * t;
                    float lashY = -12f * (float) Math.sin(t * 2.5f) + 7f * t;
                    g.stroke(px, py, lashX, lashY, 3.6f - 2.6f * t, c);
                    g.stroke(px, py, lashX, lashY, 1.4f - 0.9f * t, hi);
                    px = lashX;
                    py = lashY;
                }
                g.circle(px, py, 2.4f, 0xFFFFE9A8);
                g.circle(px, py, 1.2f, 0xFFFFFFFF);
                break;
            }
            case METEOR_STAFF: {
                // Solar staff: dark ironwood haft under a sun medallion with a
                // dark rim, alternating long and short rays, and a molten core.
                // The rim is what keeps the disc from vanishing against a
                // light card.
                g.c.save();
                g.c.rotate(-30f);
                g.stroke(-21f, 0f, 6f, 0f, 4.2f, 0xFF4A2A16);
                g.rrect(-14f, -3f, 4.4f, 6f, 1.4f, 0xFFB45309);
                g.rrect(-7f, -3f, 4.4f, 6f, 1.4f, 0xFFB45309);
                for (int k = 0; k < 8; k++) {
                    float a = k * 0.785f;
                    float c1 = (float) Math.cos(a);
                    float s1 = (float) Math.sin(a);
                    float inner = 8.4f;
                    float outer = (k % 2 == 0) ? 13.4f : 11.2f;
                    g.stroke(14f + inner * c1, inner * s1,
                            14f + outer * c1, outer * s1, 2.2f, 0xFFFACC15);
                }
                g.circle(14f, 0f, 9f, 0xFF7C3A0B);
                g.circle(14f, 0f, 8f, c);
                g.circle(14f, 0f, 5f, 0xFFFFD166);
                g.circle(14f, 0f, 2.4f, 0xFFFFF6D6);
                g.circle(12.4f, -2.2f, 1.4f, 0xFFFFFFFF);
                g.c.restore();
                g.circle(-15f, -9f, 1.5f, 0xFFFFB347);
                g.circle(-18f, 3f, 1.1f, 0xFFFF7A3D);
                break;
            }
            case TESLA_COIL: {
                // Arc cannon: a dark receiver with copper coil windings, a twin
                // prong emitter, and a live arc jumping between the prongs.
                g.rrect(-17f, -4.6f, 16f, 9.2f, 3f, 0xFF2B3441);
                for (int k = 0; k < 3; k++) {
                    g.rrect(-15f + k * 4.4f, -6.4f, 3.4f, 12.8f, 1.4f, 0xFFB87333);
                    g.rrect(-14.4f + k * 4.4f, -6.4f, 1.2f, 12.8f, 0.6f, 0xFFE8A87C);
                }
                g.rrect(-1f, -2.6f, 6f, 5.2f, 1.8f, IRON);
                // two prongs forming a gap
                poly(g, STEEL, 5f, -2.6f, 16f, -8.4f, 18f, -5.6f, 9f, -0.6f);
                poly(g, STEEL, 5f, 2.6f, 16f, 8.4f, 18f, 5.6f, 9f, 0.6f);
                glow(g, 15f, 0f, 6.4f, c, 90);
                g.stroke(13f, -5f, 16.5f, -1.2f, 1.3f, 0xFFFFFFFF);
                g.stroke(16.5f, -1.2f, 13.4f, 1.4f, 1.3f, 0xFFFFFFFF);
                g.stroke(13.4f, 1.4f, 16.5f, 4.6f, 1.3f, 0xFFFFFFFF);
                g.rrect(-12f, 5.4f, 9f, 3.2f, 1.2f, IRON_D);
                g.rrect(-9.4f, -9.4f, 4f, 3f, 1.2f, 0xFFB87333);
                break;
            }
            case VORTEX_BLADE: {
                // Cyclone saber held blade-up: ribbed hilt, a straight plasma
                // blade, and a spinning vortex ring clamped around the blade.
                g.rrect(-3.4f, 6f, 6.8f, 13f, 2.6f, IRON);
                for (int k = 0; k < 3; k++) {
                    g.rrect(-2.2f, 7.4f + k * 3.6f, 4.4f, 1.6f, 0.7f, IRON_D);
                }
                g.rrect(-6f, 3.4f, 12f, 3f, 1.4f, GOLD);
                poly(g, c, -3.4f, 3.4f, -1.4f, -18f, 1.4f, -18f, 3.4f, 3.4f);
                poly(g, hi, -1.4f, 2f, -0.7f, -15f, 0.7f, -15f, 1.4f, 2f);
                glow(g, 0f, -8f, 9f, c, 60);
                ringLine(g, 0f, -8f, 8.4f, 2.6f, c);
                ringLine(g, 0f, -8f, 8.4f, 0.9f, 0xEEFFFFFF);
                g.circle(0f, -8f, 2.8f, 0xFFFFFFFF);
                g.stroke(-7.4f, -1f, -10.4f, 4f, 1.4f, c);
                g.stroke(7.4f, -1f, 10.4f, 4f, 1.4f, c);
                break;
            }
            default: {
                // A weapon added without art still shows its own colours: the
                // old shared "chevrons" glyph made unrelated weapons look alike.
                g.circle(0f, 0f, 9f, c);
                g.circle(0f, 0f, 4.4f, hi);
                g.stroke(-13f, 0f, -9f, 0f, 2.4f, c);
                g.stroke(9f, 0f, 13f, 0f, 2.4f, c);
                break;
            }
        }
        g.c.restore();
        g.reset();
        if (savedAlpha < 255) {
            g.alpha(savedAlpha);
        }
    }

    /** Per-thread scratch path for the icon art; thread-safe and never allocated per frame. */
    private static final ThreadLocal<Path> ICON_PATH = new ThreadLocal<Path>() {
        @Override protected Path initialValue() {
            return new Path();
        }
    };

    private static Path scratch() {
        Path p = ICON_PATH.get();
        p.reset();
        return p;
    }

    /** Filled polygon through flat (x, y) pairs, sharing the scratch path. */
    private static void poly(Painter g, int color, float... xy) {
        Path p = scratch();
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i + 1 < xy.length; i += 2) {
            p.lineTo(xy[i], xy[i + 1]);
        }
        p.close();
        g.path(p, color);
    }

    /**
     * Filled crescent: an outer arc of radius rOuter over [a0, a0 + sweep],
     * closed by an inner arc that meets the outer one in a point at both tips.
     * Built from straight segments because the path helper here is flat.
     */
    private static void crescent(Painter g, int color, float cx, float cy,
                                 float rOuter, float width, float a0, float sweep) {
        final int SEG = 7;
        Path p = scratch();
        for (int i = 0; i <= SEG; i++) {
            float t = i / (float) SEG;
            float a = a0 + sweep * t;
            float x = cx + rOuter * (float) Math.cos(a);
            float y = cy + rOuter * (float) Math.sin(a);
            if (i == 0) {
                p.moveTo(x, y);
            } else {
                p.lineTo(x, y);
            }
        }
        for (int i = SEG; i >= 0; i--) {
            float t = i / (float) SEG;
            float a = a0 + sweep * t;
            float r = rOuter - width * (float) Math.sin(Math.PI * t);
            p.lineTo(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a));
        }
        p.close();
        g.path(p, color);
    }

    /** Soft additive-looking halo; Canvas here has no blend modes. */
    private static void glow(Painter g, float x, float y, float r, int color, int alpha) {
        g.circle(x, y, r, Painter.withAlpha(color, alpha));
        g.circle(x, y, r * 0.62f, Painter.withAlpha(color, Math.min(255, alpha + 45)));
    }

    private static void ringLine(Painter g, float x, float y, float r, float width, int color) {
        g.line.setColor(g.applyAlpha(color));
        g.line.setStrokeWidth(width);
        g.c.drawCircle(x, y, r, g.line);
    }

    private static final ThreadLocal<RectF> OVAL_RECT = new ThreadLocal<RectF>() {
        @Override protected RectF initialValue() {
            return new RectF();
        }
    };

    private static RectF oval(float l, float t, float r, float b) {
        RectF rect = OVAL_RECT.get();
        rect.set(l, t, r, b);
        return rect;
    }

    /** mix() but keeping `a`'s alpha, so a dimmed card stays dim. */
    private static int mixKeep(int a, int b, float t) {
        int rgb = Painter.mix(a | 0xFF000000, b | 0xFF000000, t);
        return (rgb & 0x00FFFFFF) | (a & 0xFF000000);
    }

    /**
     * Draws the zero-text Primary Attack button icon centered at (x, y):
     * - MELEE weapons: a bold clenched striking hand / fist silhouette.
     * - RANGED & THROW weapons: a crisp circular target reticle with crossed horizontal & vertical sightlines.
     */
    public static void drawAttackGlyph(Painter g, int weapon, float x, float y,
                                       float scale, boolean active) {
        int savedAlpha = g.currentAlpha();
        int idx = (weapon >= 0 && weapon < COUNT) ? weapon : FIST;
        boolean melee = DEFS[idx].type == MELEE;
        int wCol = DEFS[idx].color;
        int fg = active ? 0xFFFFF6D6 : 0xFFF4F7FF;
        g.c.save();
        g.c.translate(x, y);
        g.c.scale(scale, scale);
        if (melee) {
            // Bold striking hand / clenched fist (4 curled knuckles + palm + tucked thumb bar)
            g.rrect(-10.5f, -3.5f, 21f, 14.5f, 5f, 0x55000000);
            g.rrect(-9.5f, -2.5f, 19f, 12.5f, 4.5f, fg);
            g.rrect(-6.5f, 8.5f, 13f, 4.2f, 2f, wCol);
            for (int k = 0; k < 4; k++) {
                float kx = -9.2f + k * 4.7f;
                g.rrect(kx - 0.4f, -11.2f, 4.6f, 10.2f, 2.2f, 0x660B1020);
                g.rrect(kx, -10.6f, 3.9f, 9.2f, 1.9f, fg);
            }
            // Tucked thumb locked across the front of the fist
            g.rrect(-10.2f, -2.8f, 12.6f, 5.2f, 2.5f, 0x660B1020);
            g.rrect(-9.6f, -2.2f, 11.4f, 4.1f, 2.0f, 0xFFFFFFFF);
            // Kinetic knuckle impact crest above fist
            int crestCol = active ? 0xFFFFD166 : Painter.withAlpha(wCol, 215);
            g.stroke(-6.5f, -13.8f, 0f, -15.5f, 2.0f, crestCol);
            g.stroke(0f, -15.5f, 6.5f, -13.8f, 2.0f, crestCol);
        } else {
            // Precision Target Reticle: outer circle + inner ring + horizontal & vertical crosshairs
            g.line.setColor(g.applyAlpha(0x55000000));
            g.line.setStrokeWidth(4.0f);
            g.c.drawCircle(0f, 0f, 11.2f, g.line);

            g.line.setColor(g.applyAlpha(fg));
            g.line.setStrokeWidth(2.5f);
            g.c.drawCircle(0f, 0f, 11.2f, g.line);

            g.line.setColor(g.applyAlpha(Painter.withAlpha(wCol, 225)));
            g.line.setStrokeWidth(1.6f);
            g.c.drawCircle(0f, 0f, 5.2f, g.line);

            // Horizontal & vertical crossed target bars through the circle
            g.stroke(-15.5f, 0f, -2.8f, 0f, 2.3f, fg);
            g.stroke(2.8f, 0f, 15.5f, 0f, 2.3f, fg);
            g.stroke(0f, -15.5f, 0f, -2.8f, 2.3f, fg);
            g.stroke(0f, 2.8f, 0f, 15.5f, 2.3f, fg);

            // Glowing bullseye center
            g.circle(0f, 0f, 2.2f, active ? 0xFFFFD166 : wCol);
        }
        g.c.restore();
        g.reset();
        if (savedAlpha < 255) {
            g.alpha(savedAlpha);
        }
    }

    /**
     * Draws a bespoke zero-text Special Skill emblem centered at (x, y) representing
     * what the equipped weapon's Special Move actually unleashes (plasma burst, storm bolt,
     * cyclone discs, frost nova, flame crest, cluster blast, vortex rift, auto-turret, etc.).
     */
    public static void drawSkillGlyph(Painter g, int weapon, float x, float y,
                                      float scale, boolean ready) {
        int savedAlpha = g.currentAlpha();
        int idx = (weapon >= 0 && weapon < COUNT) ? weapon : FIST;
        int baseCol = DEFS[idx].color;
        int c = ready ? baseCol : Painter.withAlpha(baseCol, 150);
        int hi = ready ? 0xFFFFFFFF : 0x99DCE6FF;
        int gold = ready ? 0xFFFFE38A : 0x77CBD5E1;

        g.c.save();
        g.c.translate(x, y);
        g.c.scale(scale, scale);

        switch (idx) {
            case LASER_GUN:
            case ENERGY_BLADE:
            case TWINBLADE: {
                // Plasma Surge: radiant plasma core + orbital ring + tri-beam energy rays
                g.circle(0f, 0f, 9.5f, Painter.withAlpha(c, ready ? 85 : 40));
                g.line.setColor(c);
                g.line.setStrokeWidth(1.9f);
                g.c.drawCircle(0f, 0f, 10.5f, g.line);
                g.stroke(-2f, 0f, 14.5f, -7.5f, 2.3f, c);
                g.stroke(-2f, 0f, 15.5f, 0f, 2.7f, hi);
                g.stroke(-2f, 0f, 14.5f, 7.5f, 2.3f, c);
                g.circle(-2f, 0f, 5.2f, c);
                g.circle(-2f, 0f, 2.5f, hi);
                break;
            }
            case TESLA_COIL:
            case KATANA: {
                // High-Voltage Lightning Bolt + Storm Fork
                g.circle(0f, 0f, 9f, Painter.withAlpha(c, ready ? 70 : 30));
                g.stroke(3f, -13.5f, -5.5f, -1.5f, 3.0f, c);
                g.stroke(-5.5f, -1.5f, 2.5f, -1.5f, 3.0f, hi);
                g.stroke(2.5f, -1.5f, -4.5f, 13.5f, 3.0f, c);
                g.stroke(5.5f, -6f, 11.5f, -10.5f, 1.8f, gold);
                g.stroke(5.5f, 4f, 11.5f, 8.5f, 1.8f, gold);
                break;
            }
            case SNIPER: {
                // High-Caliber Piercing Rail Streak + Recoil Vault Chevrons
                g.stroke(-14.5f, 2f, 14.5f, -2f, 3.0f, c);
                g.stroke(-12f, 1.6f, 13f, -1.8f, 1.4f, hi);
                g.stroke(2f, -8.5f, 9.5f, -1.2f, 2.3f, gold);
                g.stroke(9.5f, -1.2f, 3.5f, 7.2f, 2.3f, gold);
                g.stroke(-7f, -7f, -1f, -0.2f, 2.0f, c);
                g.stroke(-1f, -0.2f, -6f, 6.8f, 2.0f, c);
                break;
            }
            case BOMB:
            case ROCKET: {
                // Explosive Cluster Starburst Detonation
                for (int i = 0; i < 8; i++) {
                    float a = i * 0.7853982f;
                    float len = (i & 1) == 0 ? 13.8f : 9.6f;
                    g.stroke(0f, 0f, (float) Math.cos(a) * len, (float) Math.sin(a) * len,
                            (i & 1) == 0 ? 2.6f : 2.0f, (i & 1) == 0 ? c : gold);
                }
                g.circle(0f, 0f, 5.4f, c);
                g.circle(0f, 0f, 2.6f, hi);
                break;
            }
            case FLAMETHROWER: {
                // Dragon Breath Flame Crest
                g.oval(0f, 2.5f, 9.2f, 11.5f, c);
                g.stroke(-5f, -3f, -1.5f, -13.5f, 3.4f, c);
                g.stroke(5f, -3f, 2.0f, -12.5f, 3.2f, c);
                g.stroke(0f, 4f, 0f, -14.5f, 4.0f, gold);
                g.oval(0f, 4.5f, 4.8f, 6.5f, hi);
                break;
            }
            case ICE_STAFF: {
                // 6-Axis Crystalline Frost Nova
                for (int i = 0; i < 3; i++) {
                    float a = i * 1.0471976f;
                    float dx = (float) Math.cos(a) * 13f;
                    float dy = (float) Math.sin(a) * 13f;
                    g.stroke(-dx, -dy, dx, dy, 2.3f, c);
                }
                g.circle(0f, 0f, 4.2f, hi);
                g.circle(0f, 0f, 2.0f, c);
                break;
            }
            case PORTAL_GUN:
            case SCEPTER:
            case BLINK_DAGGER:
            case SCROLL: {
                // Swirling Dimensional Rift / Phase Blink Vortex
                g.oval(-3.5f, 0f, 6.5f, 11.5f, Painter.withAlpha(c, ready ? 90 : 40));
                g.line.setColor(c);
                g.line.setStrokeWidth(2.4f);
                g.c.drawCircle(-2f, 0f, 8.8f, g.line);
                g.line.setColor(gold);
                g.line.setStrokeWidth(2.0f);
                g.c.drawCircle(3f, 0f, 6.2f, g.line);
                g.circle(0.5f, 0f, 3.0f, hi);
                break;
            }
            case VORTEX_BLADE:
            case DUAL_SABERS:
            case BOOMERANG:
            case SHURIKEN:
            case FLAIL:
            case LIGHT_WHEELS:
            case YOYO:
            case UMBRELLA: {
                // 4-Blade Cyclone Whirlwind Spiral
                g.line.setColor(Painter.withAlpha(c, ready ? 160 : 80));
                g.line.setStrokeWidth(2.0f);
                g.c.drawCircle(0f, 0f, 9.8f, g.line);
                for (int i = 0; i < 4; i++) {
                    float a0 = i * 1.5707963f + 0.35f;
                    float a1 = a0 + 0.85f;
                    g.stroke((float) Math.cos(a0) * 4.2f, (float) Math.sin(a0) * 4.2f,
                            (float) Math.cos(a1) * 13.5f, (float) Math.sin(a1) * 13.5f,
                            2.7f, (i & 1) == 0 ? c : hi);
                }
                g.circle(0f, 0f, 3.2f, gold);
                break;
            }
            case HAMMER:
            case GAUNTLETS:
            case PICKAXE:
            case BATTLE_GUITAR:
            case BELL: {
                // Quake Slam / Sonic Shockwave Rings
                g.stroke(0f, -13.5f, 0f, 2.5f, 3.2f, hi);
                g.stroke(-5.5f, -2.5f, 0f, 3.5f, 2.8f, hi);
                g.stroke(5.5f, -2.5f, 0f, 3.5f, 2.8f, hi);
                g.stroke(-13.5f, 7.5f, 13.5f, 7.5f, 2.8f, c);
                g.stroke(-9.5f, 11.8f, 9.5f, 11.8f, 2.2f, gold);
                break;
            }
            case BOW:
            case CROSSBOW:
            case PISTOL:
            case KUNAI:
            case CARDS: {
                // Multi-Projectile Spread Fan Volley
                for (int i = 0; i < 3; i++) {
                    float a = SPREAD_GLYPH_ANGLES[i];
                    float ca = (float) Math.cos(a);
                    float sa = (float) Math.sin(a);
                    float x0 = -10f + Math.abs(i - 1) * 1.5f;
                    float x1 = 12.5f;
                    float tx = x1 * ca;
                    float ty = x1 * sa;
                    g.stroke(x0 * ca, x0 * sa, tx, ty, i == 1 ? 2.6f : 2.1f, i == 1 ? hi : c);
                    g.circle(tx, ty, 2.1f, gold);
                }
                break;
            }
            case WAND:
            case GRIMOIRE:
            case METEOR_STAFF:
            case TITAN_GAUNTLET: {
                // Astral Starfall / Cosmic Nova Star
                g.stroke(-13.5f, 0f, 13.5f, 0f, 2.6f, c);
                g.stroke(0f, -13.5f, 0f, 13.5f, 2.6f, c);
                g.stroke(-8.5f, -8.5f, 8.5f, 8.5f, 2.0f, gold);
                g.stroke(-8.5f, 8.5f, 8.5f, -8.5f, 2.0f, gold);
                g.circle(0f, 0f, 4.4f, c);
                g.circle(0f, 0f, 2.2f, hi);
                break;
            }
            case POTION: {
                // Alchemist Elixir Flask + 3 Splash Droplets
                g.circle(0f, 4.2f, 7.5f, c);
                g.rrect(-3f, -7.5f, 6f, 5.5f, 1.5f, hi);
                g.circle(-8.5f, -8.5f, 2.3f, gold);
                g.circle(0f, -12f, 2.5f, hi);
                g.circle(8.5f, -8.5f, 2.3f, c);
                break;
            }
            case WRENCH: {
                // Deployable Auto-Turret Sentry
                g.stroke(-8f, 11f, -2f, 2f, 2.5f, c);
                g.stroke(8f, 11f, 2f, 2f, 2.5f, c);
                g.rrect(-8f, -5.5f, 13f, 8.5f, 2.5f, c);
                g.stroke(5f, -2f, 14f, -2f, 3.0f, hi);
                g.circle(14.5f, -2f, 2.3f, gold);
                break;
            }
            case CHAIN_HOOK:
            case WHIP: {
                // Harpoon Yank / Crackling Snare Lash
                g.stroke(-13.5f, 7f, -3f, -3f, 2.5f, c);
                g.stroke(-3f, -3f, 4f, 3f, 2.5f, c);
                g.stroke(4f, 3f, 13f, -7f, 2.8f, hi);
                g.stroke(7f, -7.5f, 13f, -7f, 2.4f, gold);
                g.stroke(12.5f, -1f, 13f, -7f, 2.4f, gold);
                break;
            }
            case SCYTHE: {
                // Crescent Soul-Reap Arc
                g.line.setColor(g.applyAlpha(c));
                g.line.setStrokeWidth(3.4f);
                g.c.drawCircle(1.5f, 0f, 10.5f, g.line);
                g.circle(5.5f, 1.5f, 8.2f, 0xCC0D1322);
                g.circle(-2f, -1f, 3.2f, hi);
                break;
            }
            default: {
                // Blazing Kinetic Dash / Lunge Chevrons (Sword, Spear, Trident, Fists, Boots, Tonfa, etc.)
                g.stroke(-13.5f, 0f, 9.5f, 0f, 2.6f, c);
                g.stroke(-5.5f, -8f, 2.5f, 0f, 2.6f, c);
                g.stroke(2.5f, 0f, -5.5f, 8f, 2.6f, c);
                g.stroke(2.5f, -9.5f, 12.5f, 0f, 3.0f, hi);
                g.stroke(12.5f, 0f, 2.5f, 9.5f, 3.0f, hi);
                if (idx == TRIDENT) {
                    g.circle(13.5f, -5.5f, 1.9f, gold);
                    g.circle(13.5f, 5.5f, 1.9f, gold);
                }
                break;
            }
        }

        g.c.restore();
        g.reset();
        if (savedAlpha < 255) {
            g.alpha(savedAlpha);
        }
    }

    private Weapons() {
    }
}
