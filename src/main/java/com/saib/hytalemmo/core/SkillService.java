package com.saib.hytalemmo.core;

import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.hypixel.hytale.server.core.util.NotificationUtil;
import com.saib.hytalemmo.api.LevelUpEvent;
import com.saib.hytalemmo.api.PerkUnlockEvent;
import com.saib.hytalemmo.api.XpGainEvent;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.data.PlayerSkills;
import com.saib.hytalemmo.data.SkillStorage;
import com.saib.hytalemmo.skill.Perk;
import com.saib.hytalemmo.skill.SkillCategory;
import com.saib.hytalemmo.skill.SkillDef;
import com.saib.hytalemmo.skill.Skills;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** All skill logic: XP, levels, bonuses, notifications and events. Thread-safe. */
public final class SkillService {

    private volatile MMOConfig config;
    private volatile XpCurve curve;
    private final SkillStorage storage;
    private final Consumer<String> log;

    /** Online players. */
    private final Map<UUID, PlayerRef> online = new ConcurrentHashMap<>();

    /** Pending XP notifications: player -> skill -> amount. */
    private final Map<UUID, Map<String, Double>> pendingXp = new ConcurrentHashMap<>();

    private volatile double eventMultiplier = 1.0;
    private volatile long eventEndsAt = 0;

    public SkillService(MMOConfig config, SkillStorage storage, Consumer<String> log) {
        this.storage = storage;
        this.log = log;
        applyConfig(config);
    }

    public void applyConfig(MMOConfig config) {
        this.config = config;
        this.curve = new XpCurve(config.curve);
        for (PlayerSkills d : storage.loaded()) {
            d.bonusesDirty = true;
        }
    }

    public MMOConfig config() {
        return config;
    }

    public XpCurve curve() {
        return curve;
    }

    public SkillStorage storage() {
        return storage;
    }

    // ------------------------------------------------------------- players

    public void playerOnline(PlayerRef ref) {
        online.put(ref.getUuid(), ref);
        PlayerSkills d = storage.get(ref.getUuid());
        d.lastName = ref.getUsername();
        d.bonusesDirty = true;
    }

    public void playerOffline(UUID uuid) {
        online.remove(uuid);
        pendingXp.remove(uuid);
        storage.unload(uuid);
    }

    public PlayerRef onlinePlayer(UUID uuid) {
        return online.get(uuid);
    }

    public Map<UUID, PlayerRef> onlinePlayers() {
        return online;
    }

    public PlayerSkills data(UUID uuid) {
        return storage.get(uuid);
    }

    // ---------------------------------------------------------------- queries

    public double getXp(UUID uuid, String skill) {
        return data(uuid).getXp(norm(skill));
    }

    public int getLevel(UUID uuid, String skill) {
        return curve.levelForXp(getXp(uuid, skill));
    }

    public int getTotalLevel(UUID uuid) {
        int total = 0;
        for (SkillDef def : Skills.all()) {
            total += getLevel(uuid, def.id());
        }
        return total;
    }

    /** Average of the three best combat skills plus a quarter of Defence and Vitality. */
    public int getCombatLevel(UUID uuid) {
        List<Integer> attack = new ArrayList<>();
        for (SkillDef def : Skills.byCategory(SkillCategory.COMBAT)) {
            if (!def.id().equals(Skills.DEFENCE) && !def.id().equals(Skills.VITALITY)) {
                attack.add(getLevel(uuid, def.id()));
            }
        }
        attack.sort((a, b) -> Integer.compare(b, a));
        double best = 0;
        int n = Math.min(3, attack.size());
        for (int i = 0; i < n; i++) {
            best += attack.get(i);
        }
        best = n == 0 ? 1 : best / n;
        double def = (getLevel(uuid, Skills.DEFENCE) + getLevel(uuid, Skills.VITALITY)) / 2.0;
        return (int) Math.max(1, Math.round(best * 0.75 + def * 0.25));
    }

    /** Fraction 0..1 of the way from level 1 to max. */
    public double fraction(int level) {
        int max = curve.maxLevel();
        return Math.max(0.0, Math.min(1.0, (level - 1) / (double) (max - 1)));
    }

    /** Continuous bonus for this skill at a level (percent, or flat health for Vitality). */
    public double bonusAt(String skill, int level) {
        Double max = config.maxBonus.get(norm(skill));
        return max == null ? 0.0 : max * fraction(level);
    }

    public double bonus(UUID uuid, String skill) {
        return bonusAt(skill, getLevel(uuid, skill));
    }

    public int perkRank(UUID uuid, String skill, String perkId) {
        SkillDef def = Skills.get(skill);
        return def == null ? 0 : def.perkRank(perkId, getLevel(uuid, skill));
    }

    // ------------------------------------------------------------------- XP

    public void startXpEvent(double multiplier, int minutes) {
        eventMultiplier = multiplier;
        eventEndsAt = System.currentTimeMillis() + minutes * 60_000L;
    }

    public double eventMultiplier() {
        if (eventEndsAt > 0 && System.currentTimeMillis() > eventEndsAt) {
            eventMultiplier = 1.0;
            eventEndsAt = 0;
        }
        return eventMultiplier;
    }

    public long eventMinutesLeft() {
        return eventEndsAt == 0 ? 0 : Math.max(0, (eventEndsAt - System.currentTimeMillis()) / 60_000L);
    }

    /** Grants XP with config multipliers applied. Returns the XP added. */
    public double grantXp(UUID uuid, String skill, double base, XpSource source, String detail) {
        if (uuid == null || base <= 0) {
            return 0;
        }
        String id = norm(skill);
        double mult = config.globalXpMultiplier * eventMultiplier()
            * config.skillXpMultipliers.getOrDefault(id, 1.0);
        return addXpRaw(uuid, id, base * mult, source, detail);
    }

    /** Adds XP without config multipliers (event listeners still apply). */
    public double addXpRaw(UUID uuid, String skill, double amount, XpSource source, String detail) {
        String id = norm(skill);
        SkillDef def = Skills.get(id);
        if (def == null || amount <= 0 || uuid == null) {
            return 0;
        }
        XpGainEvent event = new XpGainEvent(uuid, id, amount, source, detail);
        try {
            HytaleServer.get().getEventBus().<Void, XpGainEvent>dispatchFor(XpGainEvent.class).dispatch(event);
        } catch (Throwable t) {
            log.accept("XpGainEvent listener failed: " + t);
        }
        if (event.isCancelled() || event.getAmount() <= 0) {
            return 0;
        }
        double added = event.getAmount();
        PlayerSkills d = data(uuid);
        int before;
        int after;
        synchronized (d) {
            double old = d.getXp(id);
            double cap = curve.xpForLevel(curve.maxLevel());
            double now = Math.min(old + added, Math.max(cap, old));
            added = now - old;
            if (added <= 0) {
                return 0;
            }
            before = curve.levelForXp(old);
            d.setXp(id, now);
            after = curve.levelForXp(now);
        }
        if (config.showXpNotifications) {
            pendingXp.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).merge(id, added, Double::sum);
        }
        if (after > before) {
            onLevelUp(uuid, def, before, after);
        }
        return added;
    }

    /** Sets a skill to an exact level (admin). */
    public void setLevel(UUID uuid, String skill, int level) {
        String id = norm(skill);
        PlayerSkills d = data(uuid);
        int clamped = Math.max(1, Math.min(level, curve.maxLevel()));
        int before = curve.levelForXp(d.getXp(id));
        d.setXp(id, curve.xpForLevel(clamped));
        d.bonusesDirty = true;
        SkillDef def = Skills.get(id);
        if (def != null && clamped > before) {
            onLevelUp(uuid, def, before, clamped);
        }
    }

    public void resetSkill(UUID uuid, String skill) {
        PlayerSkills d = data(uuid);
        d.setXp(norm(skill), 0);
        d.bonusesDirty = true;
    }

    private void onLevelUp(UUID uuid, SkillDef def, int before, int after) {
        PlayerSkills d = data(uuid);
        d.bonusesDirty = true;
        try {
            HytaleServer.get().getEventBus().<Void, LevelUpEvent>dispatchFor(LevelUpEvent.class)
                .dispatch(new LevelUpEvent(uuid, def.id(), before, after));
        } catch (Throwable t) {
            log.accept("LevelUpEvent listener failed: " + t);
        }
        List<Perk> unlocked = new ArrayList<>();
        for (Perk p : def.perks()) {
            if (p.unlockLevel() > before && p.unlockLevel() <= after) {
                unlocked.add(p);
                try {
                    HytaleServer.get().getEventBus().<Void, PerkUnlockEvent>dispatchFor(PerkUnlockEvent.class)
                        .dispatch(new PerkUnlockEvent(uuid, def.id(), p));
                } catch (Throwable t) {
                    log.accept("PerkUnlockEvent listener failed: " + t);
                }
            }
        }
        PlayerRef ref = online.get(uuid);
        if (ref == null) {
            return;
        }
        String bonusLine = bonusText(def, after);
        try {
            if (config.showLevelUpTitle) {
                EventTitleUtil.showEventTitleToPlayer(
                    ref,
                    Message.raw(def.name() + " level " + after + "!").color("#f5c542"),
                    Message.raw(bonusLine),
                    false,
                    null,
                    3.0F,
                    0.4F,
                    1.0F
                );
            }
            ref.sendMessage(Message.raw("[Skills] ").color("#f5c542")
                .insert(Message.raw(def.name() + " is now level " + after + ". " + bonusLine).color("#ffffff")));
            for (Perk p : unlocked) {
                ref.sendMessage(Message.raw("[Perk unlocked] ").color("#7be37b")
                    .insert(Message.raw(p.name() + (p.rank() > 1 ? " (rank " + p.rank() + ")" : "") + ": " + p.description()).color("#ffffff")));
            }
        } catch (Throwable t) {
            log.accept("Could not show level-up to " + ref.getUsername() + ": " + t);
        }
        int every = config.broadcastEvery;
        if (every > 0 && after / every > before / every) {
            int milestone = (after / every) * every;
            for (PlayerRef other : online.values()) {
                if (!other.getUuid().equals(uuid)) {
                    other.sendMessage(Message.raw("[Skills] ").color("#f5c542").insert(
                        Message.raw(ref.getUsername() + " reached " + def.name() + " level " + milestone + "!").color("#ffffff")));
                }
            }
        }
    }

    public String bonusText(SkillDef def, int level) {
        String value = fmt(bonusAt(def.id(), level));
        return def.bonusText().replace("{value}", value);
    }

    /** Sends batched XP notifications. Called every couple of seconds. */
    public void flushNotifications() {
        for (Map.Entry<UUID, Map<String, Double>> e : pendingXp.entrySet()) {
            PlayerRef ref = online.get(e.getKey());
            Map<String, Double> map = e.getValue();
            if (ref == null || map.isEmpty()) {
                continue;
            }
            for (String skill : new ArrayList<>(map.keySet())) {
                Double amount = map.remove(skill);
                if (amount == null || amount < 0.5) {
                    if (amount != null && amount > 0) {
                        map.merge(skill, amount, Double::sum);
                    }
                    continue;
                }
                SkillDef def = Skills.get(skill);
                if (def == null) {
                    continue;
                }
                double xp = getXp(e.getKey(), skill);
                int level = curve.levelForXp(xp);
                int pct = (int) Math.floor(curve.progress(xp) * 100);
                try {
                    NotificationUtil.sendNotification(
                        ref.getPacketHandler(),
                        Message.raw("+" + Math.round(amount) + " " + def.name() + " XP").color("#9fd3ff"),
                        Message.raw("Level " + level + (level >= curve.maxLevel() ? " (max)" : " - " + pct + "%")),
                        null,
                        null,
                        NotificationStyle.Default
                    );
                } catch (Throwable t) {
                    // player may have just left
                }
            }
        }
    }

    public static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.05) {
            return Long.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static String norm(String skill) {
        return skill == null ? "" : skill.toLowerCase(Locale.ROOT);
    }
}
