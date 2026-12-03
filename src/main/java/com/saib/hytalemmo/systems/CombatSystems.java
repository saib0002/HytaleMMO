package com.saib.hytalemmo.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageSystems;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.SkillDef;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.util.WeaponClassifier;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/** Combat skills: damage bonuses and perks (filter stage), XP and on-hit effects (inspect stage). */
public final class CombatSystems {

    /** Second Wind cooldowns. */
    private static final Map<UUID, Long> SECOND_WIND = new ConcurrentHashMap<>();
    private static final long SECOND_WIND_COOLDOWN_MS = 120_000L;

    private CombatSystems() {}

    static boolean isFall(Damage damage) {
        DamageCause cause = damage.getCause();
        return cause != null && cause.getId() != null && cause.getId().toLowerCase(java.util.Locale.ROOT).contains("fall");
    }

    static boolean isBlocked(Damage damage) {
        Boolean b = damage.getMetaObject(Damage.BLOCKED);
        return b != null && b;
    }

    /** Attacker ref if the damage came from an entity (melee or projectile). */
    @Nullable
    static Ref<EntityStore> attacker(Damage damage) {
        if (damage.getSource() instanceof Damage.EntitySource es) {
            Ref<EntityStore> r = es.getRef();
            return r != null && r.isValid() ? r : null;
        }
        return null;
    }

    @Nullable
    static String weaponSkill(Ref<EntityStore> attacker, CommandBuffer<EntityStore> cb, SkillService s) {
        ItemStack inHand;
        try {
            inHand = InventoryComponent.getItemInHand(cb, attacker);
        } catch (Throwable t) {
            inHand = null;
        }
        String id = inHand == null || inHand.isEmpty() ? null : inHand.getItemId();
        return WeaponClassifier.skillFor(id, s.config());
    }

    static float healthPct(@Nullable EntityStatMap stats) {
        if (stats == null) {
            return 1f;
        }
        EntityStatValue hp = stats.get(DefaultEntityStatTypes.getHealth());
        if (hp == null || hp.getMax() <= 0) {
            return 1f;
        }
        return hp.get() / hp.getMax();
    }

    /** Changes damage amounts. Runs in the filter group, before damage is applied. */
    public static final class ModifyDamage extends DamageEventSystem {

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull Damage damage) {
            if (damage.isCancelled() || damage.getAmount() <= 0) {
                return;
            }
            SkillService s = HytaleMMO.get().service();
            Ref<EntityStore> victimRef = chunk.getReferenceTo(index);
            float amount = damage.getAmount();

            // ---- outgoing: attacker is a player
            Ref<EntityStore> attackerRef = attacker(damage);
            if (attackerRef != null && !attackerRef.equals(victimRef)) {
                PlayerRef attacker = cb.getComponent(attackerRef, PlayerRef.getComponentType());
                if (attacker != null) {
                    String skill = weaponSkill(attackerRef, cb, s);
                    if (skill != null) {
                        amount = applyOffense(amount, skill, attacker.getUuid(), attackerRef, victimRef, chunk, index, cb, s);
                    }
                } else {
                    // a tamed companion attacking: Taming level + Beast Friend boost its damage
                    UUID owner = com.saib.hytalemmo.compat.Compat.companionOwner(attackerRef, cb);
                    if (owner != null) {
                        double pct = s.bonus(owner, Skills.TAMING)
                            + s.perkRank(owner, Skills.TAMING, Skills.PERK_BEAST_FRIEND) * 5.0;
                        amount *= (float) (1.0 + pct / 100.0);
                    }
                }
            }

            // ---- incoming: victim is a player
            PlayerRef victim = chunk.getComponent(index, PlayerRef.getComponentType());
            if (victim != null) {
                UUID uuid = victim.getUuid();
                if (isFall(damage)) {
                    int lvl = s.getLevel(uuid, Skills.ACROBATICS);
                    SkillDef acro = Skills.get(Skills.ACROBATICS);
                    int graceful = acro == null ? 0 : acro.perkRank(Skills.PERK_GRACEFUL, lvl);
                    if (Rewards.roll(graceful * 10.0)) {
                        s.grantXp(uuid, Skills.ACROBATICS, Math.max(5, amount) * s.config().acrobaticsXpPerDamage * 0.5, XpSource.DAMAGE_TAKEN, "graceful");
                        victim.sendMessage(com.hypixel.hytale.server.core.Message.raw("Graceful landing!").color("#7be37b"));
                        damage.setAmount(0f);
                        damage.setCancelled(true);
                        return;
                    }
                    amount *= (float) (1.0 - s.bonusAt(Skills.ACROBATICS, lvl) / 100.0);
                } else {
                    if (isBlocked(damage)) {
                        amount *= (float) (1.0 - s.bonus(uuid, Skills.DEFENCE) / 100.0);
                    }
                    if (attackerRef != null) {
                        int bulwark = s.perkRank(uuid, Skills.DEFENCE, Skills.PERK_BULWARK);
                        amount *= (float) (1.0 - bulwark * 0.02);
                    }
                }
            }
            damage.setAmount(Math.max(0f, amount));
        }

        private static float applyOffense(float amount, String skill, UUID uuid, Ref<EntityStore> attackerRef,
                                          Ref<EntityStore> victimRef, ArchetypeChunk<EntityStore> chunk, int index,
                                          CommandBuffer<EntityStore> cb, SkillService s) {
            SkillDef def = Skills.get(skill);
            if (def == null) {
                return amount;
            }
            int level = s.getLevel(uuid, skill);
            double mult = 1.0 + s.bonusAt(skill, level) / 100.0;

            int crit = def.perkRank(Skills.PERK_CRITICAL, level);
            if (Rewards.roll(crit * 3.0)) {
                mult *= 1.5;
            }
            switch (skill) {
                case Skills.LONGSWORDS -> {
                    int r = def.perkRank(Skills.PERK_EXECUTE, level);
                    if (r > 0 && healthPct(chunk.getComponent(index, EntityStatMap.getComponentType())) < 0.30f) {
                        mult *= 1.0 + r * 0.10;
                    }
                }
                case Skills.AXES -> {
                    int r = def.perkRank(Skills.PERK_BERSERK, level);
                    if (r > 0 && healthPct(cb.getComponent(attackerRef, EntityStatMap.getComponentType())) < 0.50f) {
                        mult *= 1.0 + r * 0.08;
                    }
                }
                case Skills.MACES -> {
                    if (Rewards.roll(def.perkRank(Skills.PERK_CRUSHING, level) * 3.0)) {
                        mult *= 2.0;
                    }
                }
                case Skills.DAGGERS -> {
                    if (Rewards.roll(def.perkRank(Skills.PERK_FLURRY, level) * 4.0)) {
                        mult *= 2.0;
                    }
                }
                case Skills.POLEARMS -> {
                    int r = def.perkRank(Skills.PERK_MOMENTUM, level);
                    if (r > 0) {
                        MovementStatesComponent m = cb.getComponent(attackerRef, MovementStatesComponent.getComponentType());
                        if (m != null && m.getMovementStates() != null && m.getMovementStates().sprinting) {
                            mult *= 1.0 + r * 0.08;
                        }
                    }
                }
                case Skills.ARCHERY -> {
                    int r = def.perkRank(Skills.PERK_EAGLE_EYE, level);
                    if (r > 0) {
                        TransformComponent a = cb.getComponent(attackerRef, TransformComponent.getComponentType());
                        TransformComponent v = chunk.getComponent(index, TransformComponent.getComponentType());
                        if (a != null && v != null && a.getPosition().distance(v.getPosition()) > 15.0) {
                            mult *= 1.0 + r * 0.08;
                        }
                    }
                }
                case Skills.UNARMED -> {
                    amount += def.perkRank(Skills.PERK_IRON_FIST, level) * 2.0f;
                }
                default -> {
                }
            }
            return (float) (amount * mult);
        }

        @Nullable
        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return EntityStatMap.getComponentType();
        }
    }

    /** Grants XP and runs on-hit perks. Runs in the inspect group, after damage is applied. */
    public static final class DamageXp extends DamageEventSystem {

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull Damage damage) {
            if (damage.isCancelled()) {
                return;
            }
            SkillService s = HytaleMMO.get().service();
            float amount = damage.getAmount();
            Ref<EntityStore> victimRef = chunk.getReferenceTo(index);
            Ref<EntityStore> attackerRef = attacker(damage);
            EntityStatMap victimStats = chunk.getComponent(index, EntityStatMap.getComponentType());

            // ---- attacker is a player: weapon XP, lifesteal, mana leech
            if (attackerRef != null && !attackerRef.equals(victimRef) && amount > 0) {
                PlayerRef attacker = cb.getComponent(attackerRef, PlayerRef.getComponentType());
                if (attacker != null) {
                    String skill = weaponSkill(attackerRef, cb, s);
                    if (skill != null) {
                        UUID uuid = attacker.getUuid();
                        // Cap XP at the victim's health before the hit, so overkill does not count.
                        float xpDamage = amount;
                        if (victimStats != null) {
                            EntityStatValue hp = victimStats.get(DefaultEntityStatTypes.getHealth());
                            if (hp != null) {
                                xpDamage = Math.min(amount, hp.get() + amount);
                            }
                        }
                        s.grantXp(uuid, skill, xpDamage * s.config().combatXpPerDamage, XpSource.COMBAT, skill);
                        int level = s.getLevel(uuid, skill);
                        SkillDef def = Skills.get(skill);
                        if (def != null) {
                            EntityStatMap attackerStats = cb.getComponent(attackerRef, EntityStatMap.getComponentType());
                            if (attackerStats != null) {
                                if (skill.equals(Skills.SWORDS)) {
                                    int r = def.perkRank(Skills.PERK_LIFESTEAL, level);
                                    if (r > 0) {
                                        attackerStats.addStatValue(DefaultEntityStatTypes.getHealth(), amount * r * 0.02f);
                                    }
                                } else if (skill.equals(Skills.MAGIC)) {
                                    int r = def.perkRank(Skills.PERK_MANA_LEECH, level);
                                    if (r > 0) {
                                        attackerStats.addStatValue(DefaultEntityStatTypes.getMana(), amount * r * 0.02f);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---- victim is a player: defence, vitality, acrobatics XP; thorns; second wind
            PlayerRef victim = chunk.getComponent(index, PlayerRef.getComponentType());
            if (victim == null) {
                return;
            }
            UUID uuid = victim.getUuid();
            if (isFall(damage)) {
                if (amount > 0) {
                    s.grantXp(uuid, Skills.ACROBATICS, amount * s.config().acrobaticsXpPerDamage, XpSource.DAMAGE_TAKEN, "fall");
                }
            } else {
                if (isBlocked(damage)) {
                    float blocked = Math.max(damage.getInitialAmount(), amount);
                    s.grantXp(uuid, Skills.DEFENCE, blocked * s.config().defenceXpPerDamage, XpSource.DEFENCE, "block");
                    int thorns = s.perkRank(uuid, Skills.DEFENCE, Skills.PERK_THORNS);
                    if (thorns > 0 && attackerRef != null && !attackerRef.equals(victimRef)
                        && cb.getComponent(attackerRef, PlayerRef.getComponentType()) == null) {
                        float reflect = blocked * thorns * 0.06f;
                        if (reflect > 0.5f && damage.getCause() != null) {
                            DamageSystems.executeDamage(attackerRef, cb,
                                new Damage(new Damage.EntitySource(victimRef), damage.getCause(), reflect));
                        }
                    }
                }
                if (amount > 0) {
                    s.grantXp(uuid, Skills.VITALITY, amount * s.config().vitalityXpPerDamage, XpSource.DAMAGE_TAKEN, "hit");
                }
            }
            // Second Wind
            int sw = s.perkRank(uuid, Skills.VITALITY, Skills.PERK_SECOND_WIND);
            if (sw > 0 && victimStats != null && healthPct(victimStats) < 0.25f && healthPct(victimStats) > 0f) {
                long now = System.currentTimeMillis();
                Long last = SECOND_WIND.get(uuid);
                if (last == null || now - last > SECOND_WIND_COOLDOWN_MS) {
                    SECOND_WIND.put(uuid, now);
                    EntityStatValue hp = victimStats.get(DefaultEntityStatTypes.getHealth());
                    if (hp != null) {
                        victimStats.addStatValue(DefaultEntityStatTypes.getHealth(), hp.getMax() * sw * 0.06f);
                        victim.sendMessage(com.hypixel.hytale.server.core.Message.raw("Second Wind!").color("#7be37b"));
                    }
                }
            }
        }

        @Nullable
        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getInspectDamageGroup();
        }

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return EntityStatMap.getComponentType();
        }
    }
}
