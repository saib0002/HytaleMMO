package com.saib.hytalemmo.api;

import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.skill.SkillDef;
import com.saib.hytalemmo.skill.Skills;

import java.util.Collection;
import java.util.UUID;

/**
 * Public API for other mods. Add HytaleMMO as an optional dependency
 * ({@code "saib0002:HytaleMMO": "*"} in your manifest) and check it is loaded before calling.
 *
 * <pre>{@code
 * if (HytaleMMOApi.isAvailable()) {
 *     HytaleMMOApi.grantXp(player.getUuid(), "fishing", 25, "MyFishingMod");
 * }
 * }</pre>
 *
 * Built-in skill ids are constants on {@link Skills}. Events: {@link XpGainEvent},
 * {@link LevelUpEvent}, {@link PerkUnlockEvent}.
 */
public final class HytaleMMOApi {

    private HytaleMMOApi() {}

    public static boolean isAvailable() {
        return HytaleMMO.get() != null;
    }

    /**
     * Grants XP. Multipliers from the config apply, and {@link XpGainEvent} listeners can change it.
     *
     * @param player  player UUID (online or offline)
     * @param skillId skill id, e.g. "husbandry"
     * @param amount  base XP
     * @param modName who is granting it, shown in logs and passed as the event detail
     * @return XP actually added (0 if cancelled or unknown skill)
     */
    public static double grantXp(UUID player, String skillId, double amount, String modName) {
        return HytaleMMO.get().service().grantXp(player, skillId, amount, XpSource.EXTERNAL, modName);
    }

    /** Same as {@link #grantXp(UUID, String, double, String)} without config multipliers. */
    public static double grantRawXp(UUID player, String skillId, double amount, String modName) {
        return HytaleMMO.get().service().addXpRaw(player, skillId, amount, XpSource.EXTERNAL, modName);
    }

    public static int getLevel(UUID player, String skillId) {
        return HytaleMMO.get().service().getLevel(player, skillId);
    }

    public static double getXp(UUID player, String skillId) {
        return HytaleMMO.get().service().getXp(player, skillId);
    }

    public static int getTotalLevel(UUID player) {
        return HytaleMMO.get().service().getTotalLevel(player);
    }

    public static int getCombatLevel(UUID player) {
        return HytaleMMO.get().service().getCombatLevel(player);
    }

    /** Continuous bonus of the skill at the player's level, in the units of its description. */
    public static double getBonus(UUID player, String skillId) {
        return HytaleMMO.get().service().bonus(player, skillId);
    }

    /** Rank (0 = locked) of a perk for this player. */
    public static int getPerkRank(UUID player, String skillId, String perkId) {
        return HytaleMMO.get().service().perkRank(player, skillId, perkId);
    }

    /** Registers a new skill. Call during your plugin's setup. */
    public static void registerSkill(SkillDef def) {
        Skills.register(def);
    }

    public static Collection<SkillDef> getSkills() {
        return Skills.all();
    }

    public static int getMaxLevel() {
        return HytaleMMO.get().service().curve().maxLevel();
    }
}
