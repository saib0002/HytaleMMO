package com.saib.hytalemmo.skill;

import java.util.List;

/**
 * Definition of a skill. Built-in skills live in {@link Skills}; other mods can register their own
 * through {@link com.saib.hytalemmo.api.HytaleMMOApi#registerSkill(SkillDef)}.
 *
 * @param id          lower-case id used in commands, storage and the API (e.g. "mining")
 * @param name        display name
 * @param category    group
 * @param description one line on how XP is earned
 * @param bonusText   one line on the per-level bonus, may contain {value} for the current bonus
 * @param perks       perks in unlock order
 */
public record SkillDef(
    String id,
    String name,
    SkillCategory category,
    String description,
    String bonusText,
    List<Perk> perks
) {

    public SkillDef {
        id = id.toLowerCase(java.util.Locale.ROOT);
        perks = List.copyOf(perks);
    }

    /** Highest rank of the given perk the player has at this level, or 0 if none. */
    public int perkRank(String perkId, int level) {
        int best = 0;
        for (Perk p : perks) {
            if (p.id().equals(perkId) && level >= p.unlockLevel() && p.rank() > best) {
                best = p.rank();
            }
        }
        return best;
    }
}
