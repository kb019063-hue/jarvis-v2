package com.arena.duelist;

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
                    "HE warhead tube. Release: salvo rocket-jump. 3 ammo."),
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
     * @param tint the colour to draw in (already dimmed by the caller)
     */
    public static void icon(Painter g, int w, float x, float y, float s, int tint) {
        if (w < 0 || w >= COUNT) {
            return;
        }
        int c = tint;
        g.c.save();
        g.c.translate(x, y);
        g.c.scale(s, s);
        switch (w) {
            case FIST: {
                g.circle(0f, 0f, 9f, c);
                g.circle(-4f, -5f, 3.2f, Painter.withAlpha(0xFFFFFFFF, (c >>> 24) & 0xFF));
                g.circle(2f, -6f, 3.2f, Painter.withAlpha(0xFFFFFFFF, (c >>> 24) & 0xFF));
                g.circle(7f, -3f, 3f, Painter.withAlpha(0xFFFFFFFF, (c >>> 24) & 0xFF));
                break;
            }
            case SWORD: {
                g.stroke(-13f, 0f, -6f, 0f, 4f, 0xFF8A6B3A);
                g.stroke(-6f, -8f, -6f, 8f, 3f, 0xFFB38A4A);
                g.rect(-4f, -2.2f, 20f, 4.4f, c);
                g.rect(14f, -1.2f, 6f, 2.4f, c);
                break;
            }
            case SPEAR: {
                g.stroke(-18f, 0f, 8f, 0f, 3.4f, 0xFF8A6B3A);
                g.rect(6f, -3.4f, 8f, 6.8f, c);
                g.rect(13f, -1.6f, 8f, 3.2f, c);
                break;
            }
            case DUAL_SABERS: {
                g.stroke(-12f, 7f, 10f, -9f, 4f, c);
                g.stroke(-12f, -9f, 10f, 7f, 4f, Painter.withAlpha(c, 190));
                g.rrect(-15f, 4f, 6f, 5f, 2f, 0xFF76552D);
                g.rrect(-15f, -11f, 6f, 5f, 2f, 0xFF76552D);
                break;
            }
            case KUNAI: {
                g.rect(-2f, -11f, 5f, 15f, c);
                g.rect(-1f, -14f, 3f, 4f, c);
                g.circle(-9f, 5f, 4f, 0xFFB38A4A);
                g.stroke(-4f, 4f, -6f, 4.6f, 2.4f, 0xFFB38A4A);
                break;
            }
            case HAMMER: {
                g.stroke(-16f, 0f, 6f, 0f, 3.6f, 0xFF8A6B3A);
                g.rrect(3f, -10f, 13f, 20f, 3f, c);
                g.rrect(3f, -10f, 4f, 20f, 2f, Painter.withAlpha(c, 150));
                break;
            }
            case BOW: {
                g.stroke(-8f, -14f, 2f, 0f, 3f, c);
                g.stroke(2f, 0f, -8f, 14f, 3f, c);
                g.stroke(-10f, -14f, -10f, 14f, 1.4f, 0xFFE8E8E8);
                g.stroke(-14f, 0f, 12f, 0f, 1.8f, 0xFFE8E8E8);
                g.rect(10f, -1.6f, 6f, 3.2f, c);
                break;
            }
            case WAND: {
                g.stroke(-14f, 8f, 4f, -6f, 3.2f, 0xFF8A6B3A);
                g.circle(8f, -9f, 6f, c);
                g.circle(8f, -9f, 2.4f, 0xFFFFFFFF);
                g.circle(15f, -15f, 1.8f, c);
                break;
            }
            case BOMB: {
                g.circle(0f, 2f, 10f, 0xFF303039);
                g.circle(-3f, -1f, 3f, Painter.withAlpha(0xFFFFFFFF, 70));
                g.rrect(2f, -12f, 5f, 6f, 2f, c);
                g.circle(9f, -13f, 3f, 0xFFFFE38A);
                break;
            }
            case BOOMERANG: {
                g.stroke(-12f, 8f, 0f, -10f, 4f, c);
                g.stroke(0f, -10f, 12f, 8f, 4f, Painter.withAlpha(c, 190));
                g.stroke(-12f, 8f, 12f, 8f, 4f, c);
                break;
            }
            case PISTOL: {
                g.rrect(-12f, -6f, 24f, 9f, 2.5f, 0xFF4A4A55);
                g.rrect(-8f, 2f, 8f, 9f, 2f, 0xFF2A2A32);
                g.rect(10f, -4f, 6f, 4f, c);
                break;
            }
            case ENERGY_BLADE: {
                g.rrect(-16f, -4f, 10f, 8f, 2.5f, 0xFF384650);
                g.rect(-6f, -3.2f, 22f, 6.4f, c);
                g.rect(6f, -1.2f, 14f, 2.4f, Painter.withAlpha(0xFFFFFFFF, 210));
                break;
            }
            case KATANA: {
                g.stroke(-16f, 2f, -7f, 1f, 3.6f, 0xFF2B2430);
                g.circle(-6.5f, 1f, 3.8f, 0xFFD9A648);
                g.stroke(-5f, 1f, 8f, -1.5f, 3.4f, c);
                g.stroke(8f, -1.5f, 18f, -5.5f, 2.8f, Painter.withAlpha(0xFFFFFFFF, 220));
                break;
            }
            case GAUNTLETS: {
                g.rrect(-13f, -6f, 12f, 11f, 3.5f, c);
                g.rrect(1f, -9f, 13f, 12f, 4f, c);
                g.stroke(-11f, -3f, -3f, -3f, 2f, 0xFFFFFFFF);
                g.stroke(3f, -5f, 12f, -5f, 2f, 0xFFFFFFFF);
                break;
            }
            case BLINK_DAGGER: {
                g.stroke(-13f, 5f, -5f, 1f, 3.4f, 0xFF283442);
                g.stroke(-6f, -4f, -3f, 5f, 2.4f, 0xFF8AA2B4);
                g.stroke(-4f, 0.5f, 14f, -6f, 4.2f, c);
                g.circle(2f, -2f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case CHAIN_HOOK: {
                g.circle(-12f, 3f, 2.8f, 0xFF8A96A8);
                g.circle(-6f, 1.5f, 2.8f, 0xFF8A96A8);
                g.circle(0f, 0f, 2.8f, 0xFF8A96A8);
                g.stroke(3f, -1f, 14f, -4f, 3.6f, c);
                g.stroke(14f, -4f, 9f, -11f, 3.2f, c);
                g.stroke(14f, -4f, 11f, 5f, 3.2f, c);
                break;
            }
            case ICE_STAFF: {
                g.stroke(-15f, 8f, 5f, -4f, 3.4f, 0xFF536B88);
                g.circle(10f, -7f, 6.2f, c);
                g.stroke(10f, -14f, 10f, 0f, 2.2f, 0xFFFFFFFF);
                g.stroke(3f, -7f, 17f, -7f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case SCYTHE: {
                g.stroke(-15f, 8f, 10f, -8f, 3.4f, 0xFF443750);
                g.stroke(8f, -9f, 16f, 4f, 4.2f, c);
                g.stroke(16f, 4f, 10f, 12f, 3.0f, Painter.withAlpha(0xFFFFFFFF, 210));
                break;
            }
            case HOVER_BOOTS: {
                g.rrect(-13f, -10f, 9f, 13f, 2.5f, c);
                g.rrect(-13f, 0f, 15f, 7f, 2.5f, c);
                g.rrect(2f, -8f, 9f, 13f, 2.5f, Painter.withAlpha(c, 210));
                g.rrect(2f, 2f, 15f, 7f, 2.5f, Painter.withAlpha(c, 210));
                g.circle(-7f, 10f, 3.2f, 0xFFFFD166);
                g.circle(8f, 12f, 3.2f, 0xFFFFD166);
                break;
            }
            case SHURIKEN: {
                g.stroke(-13f, 0f, 13f, 0f, 4.2f, c);
                g.stroke(0f, -13f, 0f, 13f, 4.2f, c);
                g.stroke(-9f, -9f, 9f, 9f, 2.6f, Painter.withAlpha(c, 190));
                g.stroke(-9f, 9f, 9f, -9f, 2.6f, Painter.withAlpha(c, 190));
                g.circle(0f, 0f, 3.5f, 0xFF1E293B);
                break;
            }
            case CROSSBOW: {
                g.stroke(-14f, 0f, 12f, 0f, 3.6f, 0xFF6B4F35);
                g.stroke(4f, -12f, 10f, 0f, 3.0f, c);
                g.stroke(4f, 12f, 10f, 0f, 3.0f, c);
                g.stroke(4f, -12f, -2f, 0f, 1.3f, 0xFFE8E8E8);
                g.stroke(4f, 12f, -2f, 0f, 1.3f, 0xFFE8E8E8);
                g.rect(10f, -1.6f, 7f, 3.2f, 0xFFFFFFFF);
                break;
            }
            case BATTLE_GUITAR: {
                g.stroke(-4f, 2f, 15f, -11f, 3.0f, 0xFF282032);
                g.circle(15f, -11f, 2.8f, c);
                g.stroke(-15f, 4f, -2f, 1f, 5.2f, c);
                g.stroke(-9f, 14f, -2f, 1f, 5.2f, c);
                g.circle(-5f, 4f, 2.5f, 0xFFFFFFFF);
                break;
            }
            case TRIDENT: {
                g.stroke(-17f, 0f, 8f, 0f, 3.4f, 0xFF1E4E68);
                g.stroke(6f, -7f, 6f, 7f, 2.8f, c);
                g.stroke(6f, -7f, 16f, -7f, 2.6f, c);
                g.stroke(6f, 0f, 18f, 0f, 3.0f, 0xFFFFFFFF);
                g.stroke(6f, 7f, 16f, 7f, 2.6f, c);
                break;
            }
            case PORTAL_GUN: {
                g.rrect(-13f, -6f, 22f, 10f, 4.5f, 0xFFEFF6FF);
                g.rrect(-8f, 2f, 7f, 8f, 2f, 0xFF334155);
                g.circle(11f, -1f, 4.4f, 0xFF38BDF8);
                g.circle(11f, -1f, 2.2f, c);
                break;
            }
            case LASER_GUN: {
                g.rrect(-14f, -5.5f, 23f, 8.5f, 2.8f, 0xFF283044);
                g.rrect(-9f, 2f, 7f, 8f, 2f, 0xFF1A202C);
                g.rect(-4f, -3.2f, 14f, 3.0f, c);
                g.rect(9f, -2.6f, 8f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case FLAIL: {
                g.stroke(-15f, 7f, -2f, -2f, 3.6f, 0xFF5C4738);
                g.circle(2f, -4f, 2.3f, 0xFF94A3B8);
                g.circle(7f, -5f, 2.3f, 0xFF94A3B8);
                g.circle(12f, 2f, 6.8f, c);
                g.stroke(12f, -8f, 12f, 12f, 2.2f, 0xFFFFFFFF);
                g.stroke(2f, 2f, 22f, 2f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case CARDS: {
                g.rrect(-12f, -8f, 12f, 16f, 2.2f, Painter.withAlpha(c, 185));
                g.rrect(-4f, -10f, 12f, 16f, 2.2f, 0xFFF8FAFC);
                g.rrect(-2f, -8f, 8f, 12f, 1.5f, c);
                g.circle(2f, -2f, 2.4f, 0xFFFFFFFF);
                break;
            }
            case PICKAXE: {
                g.stroke(-15f, 9f, 9f, -7f, 3.6f, 0xFF6B4F35);
                g.stroke(1f, -14f, 15f, 2f, 4.2f, c);
                g.stroke(1f, -14f, -4f, -10f, 2.8f, 0xFFFFFFFF);
                g.stroke(15f, 2f, 12f, 7f, 2.8f, 0xFFFFFFFF);
                break;
            }
            case UMBRELLA: {
                g.stroke(-15f, 8f, 11f, -6f, 2.8f, 0xFF475569);
                g.stroke(-15f, 8f, -12f, 12f, 2.6f, 0xFFFFD166);
                g.stroke(1f, -14f, 13f, -7f, 5.2f, c);
                g.stroke(13f, -7f, 10f, 7f, 5.2f, c);
                g.stroke(4f, -8f, 10f, 1f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case SCEPTER: {
                g.stroke(-16f, 8f, 6f, -4f, 3.4f, 0xFF4A2545);
                g.circle(11f, -7f, 6.8f, Painter.withAlpha(c, 190));
                g.circle(11f, -7f, 3.8f, 0xFF48CAE4);
                g.circle(11f, -7f, 1.8f, 0xFFFFFFFF);
                break;
            }
            case NUNCHUCKS: {
                g.stroke(-14f, 9f, -3f, -5f, 4.4f, 0xFF7C4D2B);
                g.stroke(14f, 7f, 4f, -6f, 4.4f, 0xFF7C4D2B);
                g.stroke(-4.5f, -3.5f, -3f, -5f, 4.4f, c);
                g.stroke(5.5f, -4f, 4f, -6f, 4.4f, c);
                g.circle(0.5f, -7.5f, 2.2f, 0xFFE2E8F0);
                break;
            }
            case YOYO: {
                g.stroke(-14f, 7f, 3f, -1f, 1.8f, 0xFFE2E8F0);
                g.circle(6f, -2f, 8.5f, c);
                g.circle(6f, -2f, 5.2f, 0xFF1E293B);
                g.circle(6f, -2f, 2.3f, 0xFFFFFFFF);
                break;
            }
            case PAINT_BRUSH: {
                g.stroke(-15f, 8f, 4f, -3f, 3.8f, 0xFF8B5E34);
                g.rrect(2f, -6.5f, 5f, 7f, 1.4f, 0xFFCBD5E1);
                g.rrect(6f, -8.5f, 10f, 10f, 3.5f, c);
                g.circle(14f, -6f, 2.8f, 0xFFFF2E63);
                g.circle(15f, 0f, 2.4f, 0xFFFFD166);
                break;
            }
            case CHAINSAW: {
                g.rrect(-15f, -6f, 12f, 11f, 2.8f, c);
                g.rrect(-4f, -4f, 21f, 7.5f, 3.5f, 0xFFCBD5E1);
                g.stroke(-2f, -4.8f, 15f, -4.8f, 2.0f, 0xFFFFFFFF);
                g.stroke(-2f, 4.2f, 15f, 4.2f, 2.0f, 0xFFFFFFFF);
                break;
            }
            case SNIPER: {
                g.rrect(-16f, -4f, 15f, 7f, 2f, 0xFF334155);
                g.stroke(-2f, -1.5f, 18f, -1.5f, 2.8f, 0xFF94A3B8);
                g.rrect(-6f, -8.5f, 11f, 3.6f, 1.6f, c);
                g.rrect(-9f, 2f, 5.5f, 7f, 1.6f, 0xFF1E293B);
                break;
            }
            case TITAN_GAUNTLET: {
                g.rrect(-11f, -8f, 22f, 16f, 4.8f, c);
                g.rrect(-8f, -5.5f, 16f, 11f, 3.2f, 0xFFB45309);
                g.circle(-3f, -3f, 2.1f, 0xFFEF4444);
                g.circle(2f, -3.5f, 2.1f, 0xFF3B82F6);
                g.circle(7f, -2.5f, 2.1f, 0xFFA855F7);
                g.circle(0f, 2.5f, 2.4f, 0xFF10B981);
                break;
            }
            case WRENCH: {
                g.stroke(-13f, 5f, 8f, -4f, 4.2f, c);
                g.rrect(-15f, 3f, 7f, 5f, 2f, 0xFFEF4444);
                g.circle(10f, -5f, 6.2f, c);
                g.circle(12.5f, -6.5f, 3.2f, 0xFF0F172A);
                break;
            }
            case FLAMETHROWER: {
                g.rrect(-15f, -5f, 11f, 10f, 3f, 0xFFDC2626);
                g.rrect(-4f, -3.5f, 15f, 6.5f, 2f, 0xFF475569);
                g.circle(14f, -0.5f, 4.8f, c);
                g.circle(16.5f, -0.5f, 2.6f, 0xFFFFEA70);
                break;
            }
            case LIGHT_WHEELS: {
                g.circle(0f, 0f, 11f, c);
                g.circle(0f, 0f, 7.2f, 0xFF0F172A);
                g.stroke(-6f, 0f, 6f, 0f, 2f, 0xFFFFFFFF);
                g.stroke(0f, -6f, 0f, 6f, 2f, 0xFFFFFFFF);
                break;
            }
            case SCROLL: {
                g.rrect(-11f, -7f, 22f, 14f, 3f, c);
                g.rrect(-13f, -8.5f, 4f, 17f, 2f, 0xFFDC2626);
                g.rrect(9f, -8.5f, 4f, 17f, 2f, 0xFFDC2626);
                g.stroke(-5f, 0f, 5f, 0f, 2f, 0xFF1E293B);
                break;
            }
            case GRIMOIRE: {
                g.rrect(-10f, -12f, 20f, 24f, 3f, 0xFF4C1D95);
                g.rrectStroke(-10f, -12f, 20f, 24f, 3f, 1.8f, 0xFFFACC15);
                g.circle(0f, 0f, 4.5f, c);
                g.circle(0f, 0f, 2.0f, 0xFFFFFFFF);
                break;
            }
            case TWINBLADE: {
                g.stroke(-18f, 7f, -5f, 2f, 3.8f, c);
                g.stroke(5f, -2f, 18f, -7f, 3.8f, c);
                g.stroke(-5f, 2f, 5f, -2f, 3.8f, 0xFFE2E8F0);
                g.stroke(-17f, 6.5f, -6f, 2.3f, 1.5f, 0xFFFFFFFF);
                g.stroke(6f, -2.3f, 17f, -6.5f, 1.5f, 0xFFFFFFFF);
                break;
            }
            case TONFA: {
                g.stroke(-13f, -2f, 13f, -2f, 4.2f, 0xFF334155);
                g.stroke(-12f, -2f, 12f, -2f, 2.2f, c);
                g.stroke(-4f, -2f, -4f, 6f, 3.6f, 0xFF1E293B);
                g.stroke(-10f, 5f, 12f, 5f, 3.8f, c);
                break;
            }
            case POTION: {
                g.circle(0f, 3f, 8.8f, 0xCCF8FAFC);
                g.circle(0f, 3.5f, 6.8f, c);
                g.rrect(-3.5f, -10.5f, 7f, 6f, 1.5f, 0xFFE2E8F0);
                g.rrect(-2.5f, -13f, 5f, 3f, 1f, 0xFFB45309);
                g.circle(-2.2f, 1.5f, 2.0f, 0xFFFFFFFF);
                break;
            }
            case BELL: {
                g.stroke(-14f, 6f, 0f, -2f, 3.4f, 0xFF78350F);
                g.rrect(0f, -8f, 14f, 15f, 5.5f, c);
                g.rect(10f, -9f, 4.5f, 17f, 0xFFFDE68A);
                g.circle(14.5f, 0f, 2.8f, 0xFFFFFFFF);
                break;
            }
            case ROCKET: {
                g.rrect(-16f, -4.5f, 26f, 9f, 2.5f, 0xFF334155);
                g.rrect(-6f, 4f, 5f, 6f, 1.5f, 0xFF1E293B);
                g.rrect(10f, -3.5f, 7f, 7f, 3f, c);
                g.circle(16f, 0f, 2.2f, 0xFFFFEA70);
                break;
            }
            case WHIP: {
                g.rrect(-16f, 3f, 8f, 4.5f, 2f, 0xFF334155);
                g.stroke(-9f, 5f, 1f, -6f, 3.2f, c);
                g.stroke(1f, -6f, 11f, 3f, 2.6f, c);
                g.stroke(11f, 3f, 17f, -5f, 2.0f, 0xFFFFFFFF);
                break;
            }
            case METEOR_STAFF: {
                g.stroke(-16f, 8f, 6f, -4f, 3.4f, 0xFF7C2D12);
                g.circle(10f, -6f, 7.2f, 0x55FB923C);
                g.circle(10f, -6f, 4.6f, c);
                g.circle(10f, -6f, 2.2f, 0xFFFFFFFF);
                break;
            }
            case TESLA_COIL: {
                g.rrect(-15f, -5f, 20f, 10f, 2.5f, 0xFF1E293B);
                g.stroke(-8f, -6.5f, -8f, 6.5f, 2.2f, 0xFFFACC15);
                g.stroke(-2f, -6.5f, -2f, 6.5f, 2.2f, 0xFFFACC15);
                g.stroke(5f, -3.5f, 15f, -3.5f, 2.4f, c);
                g.stroke(5f, 3.5f, 15f, 3.5f, 2.4f, c);
                g.circle(15.5f, 0f, 4.2f, c);
                g.circle(15.5f, 0f, 1.9f, 0xFFFFFFFF);
                break;
            }
            case VORTEX_BLADE: {
                g.stroke(-16f, 7f, 16f, -7f, 4.2f, c);
                g.stroke(-14f, 6f, 14f, -6f, 1.6f, 0xFFFFFFFF);
                g.circle(0f, 0f, 7.5f, 0x5522D3EE);
                g.circle(0f, 0f, 4.2f, 0xFF22D3EE);
                g.circle(0f, 0f, 1.8f, 0xFFFFFFFF);
                break;
            }
            default: {
                g.circle(0f, 0f, 8f, c);
                break;
            }
        }
        g.c.restore();
        g.reset();
    }

    /**
     * Draws the zero-text Primary Attack button icon centered at (x, y):
     * - MELEE weapons: a bold clenched striking hand / fist silhouette.
     * - RANGED & THROW weapons: a crisp circular target reticle with crossed horizontal & vertical sightlines.
     */
    public static void drawAttackGlyph(Painter g, int weapon, float x, float y,
                                       float scale, boolean active) {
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
            g.line.setColor(0x55000000);
            g.line.setStrokeWidth(4.0f);
            g.c.drawCircle(0f, 0f, 11.2f, g.line);

            g.line.setColor(fg);
            g.line.setStrokeWidth(2.5f);
            g.c.drawCircle(0f, 0f, 11.2f, g.line);

            g.line.setColor(Painter.withAlpha(wCol, 225));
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
    }

    /**
     * Draws a bespoke zero-text Special Skill emblem centered at (x, y) representing
     * what the equipped weapon's Special Move actually unleashes (plasma burst, storm bolt,
     * cyclone discs, frost nova, flame crest, cluster blast, vortex rift, auto-turret, etc.).
     */
    public static void drawSkillGlyph(Painter g, int weapon, float x, float y,
                                      float scale, boolean ready) {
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
                float[] angs = { -0.46f, 0f, 0.46f };
                for (int i = 0; i < 3; i++) {
                    float a = angs[i];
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
                g.line.setColor(c);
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
    }

    private Weapons() {
    }
}
