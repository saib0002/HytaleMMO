package com.saib.hytalemmo.skill;

/**
 * A perk that unlocks at a given level of a skill. Perks with the same {@code id} but higher
 * levels are treated as higher ranks of the same perk.
 *
 * @param id          stable id, e.g. "double_jump"
 * @param name        display name
 * @param unlockLevel level at which this rank unlocks
 * @param rank        rank number (1 = first)
 * @param description what it does at this rank
 */
public record Perk(String id, String name, int unlockLevel, int rank, String description) {
}
