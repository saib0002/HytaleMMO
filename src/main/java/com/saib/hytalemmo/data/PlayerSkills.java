package com.saib.hytalemmo.data;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One player's skill XP. Serialized with Gson. Access through {@link SkillStorage}. */
public class PlayerSkills {

    public UUID uuid;
    public String lastName = "";
    public Map<String, Double> xp = new HashMap<>();

    /** Not saved: set when levels change so bonuses get re-applied on the world thread. */
    public transient volatile boolean bonusesDirty = true;
    public transient volatile boolean dirty;

    public PlayerSkills() {}

    public PlayerSkills(UUID uuid) {
        this.uuid = uuid;
    }

    public synchronized double getXp(String skill) {
        Double v = xp.get(skill);
        return v == null ? 0.0 : v;
    }

    public synchronized void setXp(String skill, double value) {
        xp.put(skill, Math.max(0.0, value));
        dirty = true;
    }

    public synchronized Map<String, Double> snapshot() {
        return new HashMap<>(xp);
    }
}
