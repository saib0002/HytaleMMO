package com.saib.hytalemmo.skill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Registry of all skills, built-in and registered by other mods. */
public final class Skills {

    // Built-in skill ids, usable as constants by other mods.
    public static final String SWORDS = "swords";
    public static final String LONGSWORDS = "longswords";
    public static final String AXES = "axes";
    public static final String MACES = "maces";
    public static final String DAGGERS = "daggers";
    public static final String POLEARMS = "polearms";
    public static final String ARCHERY = "archery";
    public static final String MAGIC = "magic";
    public static final String UNARMED = "unarmed";
    public static final String DEFENCE = "defence";
    public static final String VITALITY = "vitality";
    public static final String MINING = "mining";
    public static final String WOODCUTTING = "woodcutting";
    public static final String EXCAVATION = "excavation";
    public static final String FARMING = "farming";
    public static final String FORAGING = "foraging";
    public static final String FISHING = "fishing";
    public static final String SMITHING = "smithing";
    public static final String CARPENTRY = "carpentry";
    public static final String COOKING = "cooking";
    public static final String ALCHEMY = "alchemy";
    public static final String TAILORING = "tailoring";
    public static final String ARCANA = "arcana";
    public static final String AGILITY = "agility";
    public static final String SWIMMING = "swimming";
    public static final String ACROBATICS = "acrobatics";
    public static final String TAMING = "taming";
    public static final String HUSBANDRY = "husbandry";

    // Perk ids
    public static final String PERK_CRITICAL = "critical_strike";
    public static final String PERK_LIFESTEAL = "lifesteal";
    public static final String PERK_EXECUTE = "execute";
    public static final String PERK_BERSERK = "berserk";
    public static final String PERK_CRUSHING = "crushing_blow";
    public static final String PERK_FLURRY = "flurry";
    public static final String PERK_MOMENTUM = "momentum";
    public static final String PERK_EAGLE_EYE = "eagle_eye";
    public static final String PERK_MANA_LEECH = "mana_leech";
    public static final String PERK_IRON_FIST = "iron_fist";
    public static final String PERK_THORNS = "thorns";
    public static final String PERK_BULWARK = "bulwark";
    public static final String PERK_SECOND_WIND = "second_wind";
    public static final String PERK_REGENERATION = "regeneration";
    public static final String PERK_DOUBLE_DROPS = "double_drops";
    public static final String PERK_TREASURE = "treasure_hunter";
    public static final String PERK_DOUBLE_CRAFT = "double_craft";
    public static final String PERK_THRIFTY = "thrifty";
    public static final String PERK_ENDURANCE = "endurance";
    public static final String PERK_SURE_FOOTED = "sure_footed";
    public static final String PERK_GILLS = "gills";
    public static final String PERK_DOLPHIN = "dolphin_kick";
    public static final String PERK_DOUBLE_JUMP = "double_jump";
    public static final String PERK_GRACEFUL = "graceful_landing";
    public static final String PERK_DOUBLE_CATCH = "double_catch";
    public static final String PERK_BEAST_FRIEND = "beast_friend";
    public static final String PERK_GOOD_STOCK = "good_stock";

    private static final Map<String, SkillDef> SKILLS = Collections.synchronizedMap(new LinkedHashMap<>());

    private Skills() {}

    public static void register(SkillDef def) {
        SKILLS.put(def.id(), def);
    }

    public static SkillDef get(String id) {
        return id == null ? null : SKILLS.get(id.toLowerCase(Locale.ROOT));
    }

    public static Collection<SkillDef> all() {
        synchronized (SKILLS) {
            return List.copyOf(SKILLS.values());
        }
    }

    public static List<SkillDef> byCategory(SkillCategory category) {
        List<SkillDef> out = new ArrayList<>();
        for (SkillDef d : all()) {
            if (d.category() == category) {
                out.add(d);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- built-ins

    private static List<Perk> ranks(String id, String name, int[] levels, String descFormat, double perRank) {
        List<Perk> list = new ArrayList<>();
        for (int i = 0; i < levels.length; i++) {
            int rank = i + 1;
            String value = trim(perRank * rank);
            list.add(new Perk(id, name, levels[i], rank, descFormat.replace("{v}", value)));
        }
        return list;
    }

    private static String trim(double v) {
        if (v == Math.rint(v)) {
            return Long.toString((long) v);
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static final int[] ODD = {100, 300, 500, 700, 900};
    private static final int[] EVEN = {200, 400, 600, 800, 999};

    private static List<Perk> join(List<Perk> a, List<Perk> b) {
        List<Perk> out = new ArrayList<>(a);
        out.addAll(b);
        out.sort((x, y) -> Integer.compare(x.unlockLevel(), y.unlockLevel()));
        return out;
    }

    private static List<Perk> crit() {
        return ranks(PERK_CRITICAL, "Critical Strike", ODD, "{v}% chance to deal 150% damage", 3);
    }

    private static void weapon(String id, String name, String weapons, String uniqueId, String uniqueName, String uniqueDesc, double uniquePerRank) {
        register(new SkillDef(
            id, name, SkillCategory.COMBAT,
            "Deal damage with " + weapons + ".",
            "+{value}% damage with " + weapons,
            join(crit(), ranks(uniqueId, uniqueName, EVEN, uniqueDesc, uniquePerRank))
        ));
    }

    private static void registerBuiltins() {
        weapon(SWORDS, "Swords", "swords", PERK_LIFESTEAL, "Lifesteal", "Heal {v}% of the damage you deal", 2);
        weapon(LONGSWORDS, "Longswords", "longswords", PERK_EXECUTE, "Execute", "+{v}% damage to targets below 30% health", 10);
        weapon(AXES, "Axes", "axes and battleaxes", PERK_BERSERK, "Berserk", "+{v}% damage while you are below 50% health", 8);
        weapon(MACES, "Maces", "maces and clubs", PERK_CRUSHING, "Crushing Blow", "{v}% chance to deal double damage", 3);
        weapon(DAGGERS, "Daggers", "daggers, claws and kunai", PERK_FLURRY, "Flurry", "{v}% chance to strike twice", 4);
        weapon(POLEARMS, "Polearms", "spears", PERK_MOMENTUM, "Momentum", "+{v}% damage while sprinting", 8);
        weapon(ARCHERY, "Archery", "bows, crossbows, blowguns and darts", PERK_EAGLE_EYE, "Eagle Eye", "+{v}% damage against targets more than 15 blocks away", 8);
        weapon(MAGIC, "Magic", "staffs, wands and spellbooks", PERK_MANA_LEECH, "Mana Leech", "Restore {v}% of spell damage as mana", 2);
        weapon(UNARMED, "Unarmed", "your fists", PERK_IRON_FIST, "Iron Fist", "+{v} flat damage on punches", 2);

        register(new SkillDef(DEFENCE, "Defence", SkillCategory.COMBAT,
            "Block attacks with a shield or weapon.",
            "-{value}% damage taken while blocking",
            join(ranks(PERK_BULWARK, "Bulwark", ODD, "-{v}% damage taken from all attacks", 2),
                ranks(PERK_THORNS, "Thorns", EVEN, "Reflect {v}% of blocked damage to the attacker", 6))));
        register(new SkillDef(VITALITY, "Vitality", SkillCategory.COMBAT,
            "Take damage and survive.",
            "+{value} max health",
            join(ranks(PERK_REGENERATION, "Regeneration", ODD, "Regenerate {v} health every 5 seconds", 1),
                ranks(PERK_SECOND_WIND, "Second Wind", EVEN, "When dropping below 25% health, heal {v}% (2 min cooldown)", 6))));

        register(new SkillDef(MINING, "Mining", SkillCategory.GATHERING,
            "Mine stone and ore. Rarer ore gives more XP.",
            "+{value}% mining speed",
            join(ranks(PERK_DOUBLE_DROPS, "Double Ore", ODD, "{v}% chance for double drops", 5),
                ranks(PERK_TREASURE, "Gem Finder", EVEN, "{v}% chance to find a bonus gem or ore", 1))));
        register(new SkillDef(WOODCUTTING, "Woodcutting", SkillCategory.GATHERING,
            "Chop tree trunks.",
            "+{value}% chopping speed",
            join(ranks(PERK_DOUBLE_DROPS, "Double Logs", ODD, "{v}% chance for double drops", 5),
                ranks(PERK_TREASURE, "Nest Finder", EVEN, "{v}% chance to find a bonus sapling or resin", 1))));
        register(new SkillDef(EXCAVATION, "Excavation", SkillCategory.GATHERING,
            "Dig dirt, sand, gravel, clay and snow.",
            "+{value}% digging speed",
            join(ranks(PERK_DOUBLE_DROPS, "Double Dig", ODD, "{v}% chance for double drops", 5),
                ranks(PERK_TREASURE, "Treasure Hunter", EVEN, "{v}% chance to dig up treasure", 1))));
        register(new SkillDef(FARMING, "Farming", SkillCategory.GATHERING,
            "Harvest fully grown crops.",
            "+{value}% chance for bonus crops",
            join(ranks(PERK_DOUBLE_DROPS, "Bountiful Harvest", ODD, "{v}% chance for double crops", 6),
                ranks(PERK_TREASURE, "Seed Saver", EVEN, "{v}% chance to get a bonus seed", 4))));
        register(new SkillDef(FORAGING, "Foraging", SkillCategory.GATHERING,
            "Pick plants, flowers, mushrooms and berries.",
            "+{value}% chance for bonus plant drops",
            join(ranks(PERK_DOUBLE_DROPS, "Green Thumb", ODD, "{v}% chance for double plant drops", 6),
                ranks(PERK_TREASURE, "Rare Herbs", EVEN, "{v}% chance to find a rare plant", 1))));
        register(new SkillDef(FISHING, "Fishing", SkillCategory.GATHERING,
            "Catch fish (Anglers Almanac).",
            "+{value}% chance for a bonus catch",
            join(ranks(PERK_DOUBLE_CATCH, "Double Catch", ODD, "{v}% chance to catch two", 4),
                ranks(PERK_TREASURE, "Treasure Angler", EVEN, "{v}% chance for a bonus treasure", 1))));

        artisan(SMITHING, "Smithing", "Craft at the anvil, forge, weapon and armor benches.");
        artisan(CARPENTRY, "Carpentry", "Craft at the workbench, lumbermill, sawmill and furniture bench.");
        artisan(COOKING, "Cooking", "Cook food at the campfire and cooking bench.");
        artisan(ALCHEMY, "Alchemy", "Brew at the alchemy bench.");
        artisan(TAILORING, "Tailoring", "Craft at the loom and tannery.");
        artisan(ARCANA, "Arcana", "Craft at arcane benches and enchant gear.");

        register(new SkillDef(AGILITY, "Agility", SkillCategory.MOVEMENT,
            "Sprint and run long distances.",
            "+{value}% movement speed (double speed at 999)",
            join(ranks(PERK_ENDURANCE, "Endurance", ODD, "+{v}% max stamina", 10),
                ranks(PERK_SURE_FOOTED, "Sure Footed", EVEN, "+{v}% jump height", 4))));
        register(new SkillDef(SWIMMING, "Swimming", SkillCategory.MOVEMENT,
            "Swim through water.",
            "+{value}% breath",
            join(ranks(PERK_GILLS, "Gills", ODD, "+{v}% breath", 20),
                ranks(PERK_DOLPHIN, "Dolphin Kick", EVEN, "+{v}% swim jump strength", 15))));

        List<Perk> acro = new ArrayList<>();
        acro.add(new Perk(PERK_DOUBLE_JUMP, "Double Jump", 50, 1, "Jump once more in mid-air (press crouch while airborne)"));
        acro.add(new Perk(PERK_DOUBLE_JUMP, "Triple Jump", 400, 2, "Jump twice in mid-air"));
        acro.add(new Perk(PERK_DOUBLE_JUMP, "Quadruple Jump", 800, 3, "Jump three times in mid-air"));
        acro.addAll(ranks(PERK_GRACEFUL, "Graceful Landing", ODD, "{v}% chance to take no fall damage", 10));
        acro.sort((x, y) -> Integer.compare(x.unlockLevel(), y.unlockLevel()));
        register(new SkillDef(ACROBATICS, "Acrobatics", SkillCategory.MOVEMENT,
            "Take fall damage and land rolls.",
            "-{value}% fall damage",
            acro));

        register(new SkillDef(TAMING, "Taming", SkillCategory.COMPANION,
            "Tame animals (Alec's Tamework).",
            "+{value}% damage dealt by your companions",
            ranks(PERK_BEAST_FRIEND, "Beast Friend", ODD, "+{v}% damage dealt by your companions", 5)));
        register(new SkillDef(HUSBANDRY, "Husbandry", SkillCategory.COMPANION,
            "Breed, feed and collect produce from animals (Animal Husbandry).",
            "+{value}% chance for bonus animal produce",
            ranks(PERK_GOOD_STOCK, "Good Stock", ODD, "{v}% chance for double animal produce", 5)));
    }

    private static void artisan(String id, String name, String desc) {
        register(new SkillDef(id, name, SkillCategory.ARTISAN, desc,
            "+{value}% chance for bonus output",
            join(ranks(PERK_DOUBLE_CRAFT, "Mass Production", ODD, "{v}% chance to craft double output", 4),
                ranks(PERK_THRIFTY, "Thrifty", EVEN, "{v}% chance to refund one ingredient", 4))));
    }

    // Must stay last: runs after the level arrays above are initialised.
    static {
        registerBuiltins();
    }
}
