package com.saib.hytalemmo.skill;

/** Groups used for display and for the combat level calculation. */
public enum SkillCategory {
    COMBAT("Combat"),
    GATHERING("Gathering"),
    ARTISAN("Artisan"),
    MOVEMENT("Movement"),
    COMPANION("Companion"),
    OTHER("Other");

    private final String displayName;

    SkillCategory(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
