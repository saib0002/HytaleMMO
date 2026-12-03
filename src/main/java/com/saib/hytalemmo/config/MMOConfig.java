package com.saib.hytalemmo.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything tunable lives here. Saved as {@code config.json} in the mod's data folder and
 * re-read with {@code /mmo reload}. Missing fields fall back to these defaults.
 */
public class MMOConfig {

    /** XP needed to go from level L to L+1 is {@code a * L^exponent + b}. */
    public Curve curve = new Curve();

    /** Multiplies every XP gain. */
    public double globalXpMultiplier = 1.0;

    /** Per-skill XP multipliers, e.g. {"mining": 1.5}. */
    public Map<String, Double> skillXpMultipliers = new LinkedHashMap<>();

    /** Show a small notification for every XP gain (batched per skill every 2 seconds). */
    public boolean showXpNotifications = true;

    /** Show a big title on level-up. */
    public boolean showLevelUpTitle = true;

    /** Broadcast to everyone when someone reaches a multiple of this level (0 = never). */
    public int broadcastEvery = 100;

    /** How strong each skill's continuous bonus is at level 999 (in percent, or flat for health). */
    public Map<String, Double> maxBonus = defaultMaxBonus();

    /** Block XP rules. First matching rule wins. Patterns are globs on the block id (* and ?). */
    public List<BlockRule> blockXp = defaultBlockRules();

    /** Crafting bench id glob -> skill. First match wins. */
    public List<BenchRule> benchSkills = defaultBenchRules();

    /** Base XP for one crafted item, plus this much per second of recipe time. */
    public double craftBaseXp = 8.0;
    public double craftXpPerRecipeSecond = 4.0;

    /** Weapon family (item tag Family, template name or id keyword) -> skill. */
    public Map<String, String> weaponFamilies = defaultWeaponFamilies();

    /** Item id glob -> skill overrides for weapons that classify wrong. */
    public Map<String, String> weaponOverrides = new LinkedHashMap<>();

    /** Combat XP per point of damage dealt. */
    public double combatXpPerDamage = 1.0;

    /** Defence XP per point of damage blocked, Vitality XP per point of damage taken. */
    public double defenceXpPerDamage = 1.5;
    public double vitalityXpPerDamage = 0.6;

    /** Acrobatics XP per point of fall damage taken, and per safe landing from a big fall. */
    public double acrobaticsXpPerDamage = 3.0;

    /** Movement XP per block travelled. */
    public double agilityXpPerSprintBlock = 0.6;
    public double agilityXpPerRunBlock = 0.15;
    public double swimmingXpPerBlock = 1.2;

    /** Double jump upward speed (blocks per second). */
    public double doubleJumpVelocity = 9.0;

    /** Treasure tables for the Treasure / Gem Finder perks, by skill. */
    public Map<String, List<String>> treasure = defaultTreasure();

    /** Log every block a player breaks (to find ids for blockXp rules). */
    public boolean debugBlockIds = false;

    /** Seconds between autosaves of player data. */
    public int autosaveSeconds = 300;

    // ------------------------------------------------------------------ mod integrations

    /** Anglers Almanac: base XP per catch, multiplied by rarity. */
    public double fishingBaseXp = 30;
    public Map<String, Double> fishingRarityMultiplier = defaultRarity();
    public double fishingNewDiscoveryXp = 60;

    /** Alec's Tamework / Animal Husbandry: XP per activity id. */
    public Map<String, Double> tameworkXp = defaultTameworkXp();
    /** Taming XP per point of damage your companions deal. */
    public double tamingXpPerCompanionDamage = 0.5;

    /** RpgStations: station id glob -> skill, and XP per completed work cycle. */
    public List<BenchRule> stationSkills = defaultStationRules();
    public double stationXpPerCycle = 12;

    private static Map<String, Double> defaultRarity() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("common", 1.0);
        m.put("uncommon", 1.5);
        m.put("rare", 2.5);
        m.put("epic", 4.0);
        m.put("legendary", 6.0);
        m.put("mythic", 8.0);
        return m;
    }

    private static Map<String, Double> defaultTameworkXp() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("tamework:tame_success", 150.0);
        m.put("tamework:companion_capture", 40.0);
        m.put("tamework:revive_success", 40.0);
        m.put("tamework:summon_success", 5.0);
        m.put("tamework:combat_defeat", 25.0);
        m.put("tamework:need_satisfied", 4.0);
        m.put("tamework:feed", 8.0);
        m.put("tamework:harvest", 20.0);
        m.put("tamework:breed_success", 60.0);
        m.put("tamework:cull_success", 15.0);
        m.put("tamework:trough_fill", 8.0);
        return m;
    }

    private static List<BenchRule> defaultStationRules() {
        List<BenchRule> r = new ArrayList<>();
        r.add(new BenchRule("*Sawmill*", "carpentry"));
        r.add(new BenchRule("*Disenchant*", "arcana"));
        r.add(new BenchRule("*Enchant*", "arcana"));
        r.add(new BenchRule("*Forge*", "smithing"));
        r.add(new BenchRule("*Smelt*", "smithing"));
        r.add(new BenchRule("*Anvil*", "smithing"));
        r.add(new BenchRule("*Cook*", "cooking"));
        r.add(new BenchRule("*Kitchen*", "cooking"));
        r.add(new BenchRule("*Alchem*", "alchemy"));
        r.add(new BenchRule("*Loom*", "tailoring"));
        r.add(new BenchRule("*Tann*", "tailoring"));
        return r;
    }

    // ------------------------------------------------------------------ types

    public static class Curve {
        public double a = 0.25;
        public double exponent = 1.7;
        public double b = 50.0;
        public int maxLevel = 999;
    }

    public static class BlockRule {
        public String match;
        public String skill;
        public double xp;

        public BlockRule() {}

        public BlockRule(String match, String skill, double xp) {
            this.match = match;
            this.skill = skill;
            this.xp = xp;
        }
    }

    public static class BenchRule {
        public String match;
        public String skill;

        public BenchRule() {}

        public BenchRule(String match, String skill) {
            this.match = match;
            this.skill = skill;
        }
    }

    // --------------------------------------------------------------- defaults

    private static Map<String, Double> defaultMaxBonus() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("swords", 75.0);
        m.put("longswords", 75.0);
        m.put("axes", 75.0);
        m.put("maces", 75.0);
        m.put("daggers", 65.0);
        m.put("polearms", 75.0);
        m.put("archery", 75.0);
        m.put("magic", 75.0);
        m.put("unarmed", 150.0);
        m.put("defence", 40.0);
        m.put("vitality", 100.0);
        m.put("mining", 75.0);
        m.put("woodcutting", 75.0);
        m.put("excavation", 75.0);
        m.put("farming", 10.0);
        m.put("foraging", 10.0);
        m.put("fishing", 10.0);
        m.put("smithing", 10.0);
        m.put("carpentry", 10.0);
        m.put("cooking", 10.0);
        m.put("alchemy", 10.0);
        m.put("tailoring", 10.0);
        m.put("arcana", 10.0);
        m.put("agility", 100.0);
        m.put("swimming", 100.0);
        m.put("acrobatics", 60.0);
        m.put("taming", 50.0);
        m.put("husbandry", 10.0);
        return m;
    }

    private static List<BlockRule> defaultBlockRules() {
        List<BlockRule> r = new ArrayList<>();
        // Mining: ores by tier
        r.add(new BlockRule("Ore_Copper*", "mining", 12));
        r.add(new BlockRule("Ore_Iron*", "mining", 18));
        r.add(new BlockRule("Ore_Silver*", "mining", 24));
        r.add(new BlockRule("Ore_Gold*", "mining", 28));
        r.add(new BlockRule("Ore_Cobalt*", "mining", 35));
        r.add(new BlockRule("Ore_Thorium*", "mining", 45));
        r.add(new BlockRule("Ore_Mithril*", "mining", 60));
        r.add(new BlockRule("Ore_Adamantite*", "mining", 75));
        r.add(new BlockRule("Ore_Onyxium*", "mining", 90));
        r.add(new BlockRule("Ore_*", "mining", 20));
        r.add(new BlockRule("*Crystal*", "mining", 15));
        r.add(new BlockRule("Rock_Volcanic*", "mining", 4));
        r.add(new BlockRule("Rock_*", "mining", 2.5));
        // Woodcutting: trunks only (not planks or furniture)
        r.add(new BlockRule("Wood_*_Trunk*", "woodcutting", 8));
        r.add(new BlockRule("Wood_*_Roots*", "woodcutting", 4));
        r.add(new BlockRule("Wood_*_Branch*", "woodcutting", 3));
        // Excavation
        r.add(new BlockRule("Soil_Clay*", "excavation", 4));
        r.add(new BlockRule("Soil_*Gravel*", "excavation", 3));
        r.add(new BlockRule("Soil_Sand*", "excavation", 2.5));
        r.add(new BlockRule("Soil_Snow*", "excavation", 2));
        r.add(new BlockRule("Soil_Mud*", "excavation", 3));
        r.add(new BlockRule("Soil_*", "excavation", 2));
        // Farming: only fully grown crops (the final growth stage)
        r.add(new BlockRule("Plant_Crop_*StageFinal*", "farming", 15));
        r.add(new BlockRule("*Plant_Crop_*Final*", "farming", 15));
        // Foraging
        r.add(new BlockRule("Plant_Crop_Berry*", "foraging", 6));
        r.add(new BlockRule("Plant_Crop_Mushroom*", "foraging", 6));
        r.add(new BlockRule("Plant_Flower*", "foraging", 4));
        r.add(new BlockRule("Plant_Mushroom*", "foraging", 5));
        r.add(new BlockRule("Plant_Fruit*", "foraging", 6));
        r.add(new BlockRule("Plant_Bush*", "foraging", 2));
        r.add(new BlockRule("Plant_Fern*", "foraging", 2));
        r.add(new BlockRule("Plant_Reeds*", "foraging", 2));
        r.add(new BlockRule("Plant_Cactus*", "foraging", 3));
        return r;
    }

    private static List<BenchRule> defaultBenchRules() {
        List<BenchRule> r = new ArrayList<>();
        r.add(new BenchRule("*Furnace*", "smithing"));
        r.add(new BenchRule("*Anvil*", "smithing"));
        r.add(new BenchRule("*Forge*", "smithing"));
        r.add(new BenchRule("*Weapon*", "smithing"));
        r.add(new BenchRule("*Armory*", "smithing"));
        r.add(new BenchRule("*Armour*", "smithing"));
        r.add(new BenchRule("*Armor*", "smithing"));
        r.add(new BenchRule("*Smith*", "smithing"));
        r.add(new BenchRule("*Repair*", "smithing"));
        r.add(new BenchRule("*Salvage*", "smithing"));
        r.add(new BenchRule("*Cooking*", "cooking"));
        r.add(new BenchRule("*Campfire*", "cooking"));
        r.add(new BenchRule("*Kitchen*", "cooking"));
        r.add(new BenchRule("*Oven*", "cooking"));
        r.add(new BenchRule("*Tavern*", "cooking"));
        r.add(new BenchRule("*Alchemy*", "alchemy"));
        r.add(new BenchRule("*Cauldron*", "alchemy"));
        r.add(new BenchRule("*Brew*", "alchemy"));
        r.add(new BenchRule("*Loom*", "tailoring"));
        r.add(new BenchRule("*Tannery*", "tailoring"));
        r.add(new BenchRule("*Tailor*", "tailoring"));
        r.add(new BenchRule("*Arcane*", "arcana"));
        r.add(new BenchRule("*Enchant*", "arcana"));
        r.add(new BenchRule("*Magic*", "arcana"));
        r.add(new BenchRule("*Rune*", "arcana"));
        r.add(new BenchRule("*Lumber*", "carpentry"));
        r.add(new BenchRule("*Sawmill*", "carpentry"));
        r.add(new BenchRule("*Furniture*", "carpentry"));
        r.add(new BenchRule("*Builder*", "carpentry"));
        r.add(new BenchRule("*WorkBench*", "carpentry"));
        r.add(new BenchRule("*Workbench*", "carpentry"));
        r.add(new BenchRule("*Carpent*", "carpentry"));
        return r;
    }

    private static Map<String, String> defaultWeaponFamilies() {
        Map<String, String> m = new LinkedHashMap<>();
        // Order matters: longer / more specific names first.
        m.put("Longsword", "longswords");
        m.put("Long_Sword", "longswords");
        m.put("Flamberge", "longswords");
        m.put("Greatsword", "longswords");
        m.put("Claymore", "longswords");
        m.put("Battleaxe", "axes");
        m.put("Axe", "axes");
        m.put("Mace", "maces");
        m.put("Club", "maces");
        m.put("Hammer", "maces");
        m.put("Arcspur", "maces");
        m.put("Daggers", "daggers");
        m.put("Dagger", "daggers");
        m.put("Dualswords", "daggers");
        m.put("Claws", "daggers");
        m.put("Kunai", "daggers");
        m.put("Spear", "polearms");
        m.put("Halberd", "polearms");
        m.put("Glaive", "polearms");
        m.put("Polearm", "polearms");
        m.put("Lance", "polearms");
        m.put("Trident", "polearms");
        m.put("Shortbow", "archery");
        m.put("Longbow", "archery");
        m.put("Bow", "archery");
        m.put("Crossbow", "archery");
        m.put("Blowgun", "archery");
        m.put("Dart", "archery");
        m.put("Sling", "archery");
        m.put("Staff", "magic");
        m.put("Wand", "magic");
        m.put("Spellbook", "magic");
        m.put("Tome", "magic");
        m.put("Grimoire", "magic");
        m.put("Scepter", "magic");
        m.put("Orb", "magic");
        m.put("Falchion", "swords");
        m.put("Sabre", "swords");
        m.put("Saber", "swords");
        m.put("Katana", "swords");
        m.put("Sword", "swords");
        return m;
    }

    private static Map<String, List<String>> defaultTreasure() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("mining", List.of("Ingredient_Crystal_Blue", "Ingredient_Crystal_Green", "Ingredient_Crystal_Cyan", "Ore_Iron", "Ore_Gold", "Ore_Silver"));
        m.put("woodcutting", List.of("Ingredient_Sap", "Ingredient_Stick", "Food_Egg"));
        m.put("excavation", List.of("Ingredient_Bone_Fragment", "Ore_Copper", "Ore_Iron", "Ingredient_Crystal_Blue"));
        m.put("farming", List.of());
        m.put("foraging", List.of("Plant_Crop_Health1_Item"));
        m.put("fishing", List.of());
        return m;
    }
}
