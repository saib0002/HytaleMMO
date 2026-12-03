package com.saib.hytalemmo.api;

/** Where an XP gain came from. Other mods should use {@link #EXTERNAL} or their own string tag. */
public enum XpSource {
    BLOCK,
    CRAFT,
    COMBAT,
    DEFENCE,
    DAMAGE_TAKEN,
    MOVEMENT,
    FISHING,
    TAMING,
    HUSBANDRY,
    COMMAND,
    EXTERNAL
}
