package com.saib.hytalemmo.api;

import com.hypixel.hytale.event.IEvent;

import java.util.UUID;

/** Fired on the Hytale event bus after a player's skill level goes up. */
public class LevelUpEvent implements IEvent<Void> {

    private final UUID player;
    private final String skill;
    private final int oldLevel;
    private final int newLevel;

    public LevelUpEvent(UUID player, String skill, int oldLevel, int newLevel) {
        this.player = player;
        this.skill = skill;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
    }

    public UUID getPlayer() {
        return player;
    }

    public String getSkill() {
        return skill;
    }

    public int getOldLevel() {
        return oldLevel;
    }

    public int getNewLevel() {
        return newLevel;
    }
}
