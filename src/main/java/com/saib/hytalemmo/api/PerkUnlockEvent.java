package com.saib.hytalemmo.api;

import com.hypixel.hytale.event.IEvent;
import com.saib.hytalemmo.skill.Perk;

import java.util.UUID;

/** Fired on the Hytale event bus when a level-up unlocks a perk (or a new rank of one). */
public class PerkUnlockEvent implements IEvent<Void> {

    private final UUID player;
    private final String skill;
    private final Perk perk;

    public PerkUnlockEvent(UUID player, String skill, Perk perk) {
        this.player = player;
        this.skill = skill;
        this.perk = perk;
    }

    public UUID getPlayer() {
        return player;
    }

    public String getSkill() {
        return skill;
    }

    public Perk getPerk() {
        return perk;
    }
}
