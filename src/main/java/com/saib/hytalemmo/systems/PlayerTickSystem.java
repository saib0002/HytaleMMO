package com.saib.hytalemmo.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.packets.entities.ChangeVelocity;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.entitystats.modifier.Modifier;
import com.hypixel.hytale.server.core.modules.entitystats.modifier.StaticModifier;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.data.PlayerSkills;
import com.saib.hytalemmo.skill.Skills;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;

/**
 * Per-player tick: movement XP, double jump, and keeping movement / stat bonuses applied.
 */
public final class PlayerTickSystem extends EntityTickingSystem<EntityStore> {

    private static final String MOD_HEALTH = "hytalemmo_vitality";
    private static final String MOD_STAMINA = "hytalemmo_endurance";
    private static final String MOD_OXYGEN = "hytalemmo_swimming";

    private static final Query<EntityStore> QUERY = Query.and(
        PlayerRef.getComponentType(),
        TransformComponent.getComponentType(),
        MovementStatesComponent.getComponentType()
    );

    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    private static final class State {
        double lastX, lastY, lastZ;
        boolean hasLast;
        double sprintDist, runDist, swimDist;
        float flushTimer;
        float checkTimer;
        float regenTimer;
        float airTime;
        boolean wasCrouching;
        boolean wasJumping;
        int jumpsUsed;
        float lastHealthBonus = -1, lastStaminaMult = -1, lastOxygenMult = -1;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return QUERY;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {
        HytaleMMO mod = HytaleMMO.get();
        if (mod == null || mod.service() == null) {
            return;
        }
        SkillService s = mod.service();
        PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        MovementStatesComponent msc = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        if (player == null || transform == null || msc == null) {
            return;
        }
        UUID uuid = player.getUuid();
        State st = states.computeIfAbsent(uuid, k -> new State());
        MovementStates ms = msc.getMovementStates();
        if (ms == null) {
            return;
        }

        try {
            trackMovement(dt, s, uuid, st, transform, ms);
            doubleJump(dt, s, uuid, st, ms, player, chunk, index);
        } catch (Throwable t) {
            HytaleMMO.warn("Movement tick failed for " + player.getUsername() + ": " + t);
        }

        st.checkTimer -= dt;
        PlayerSkills data = s.data(uuid);
        if (data.bonusesDirty || st.checkTimer <= 0) {
            st.checkTimer = 5f;
            boolean force = data.bonusesDirty;
            data.bonusesDirty = false;
            try {
                applyBonuses(s, uuid, st, player, chunk, index, force);
            } catch (Throwable t) {
                HytaleMMO.warn("Could not apply bonuses for " + player.getUsername() + ": " + t);
            }
        }

        // Regeneration perk
        st.regenTimer -= dt;
        if (st.regenTimer <= 0) {
            st.regenTimer = 5f;
            int regen = s.perkRank(uuid, Skills.VITALITY, Skills.PERK_REGENERATION);
            if (regen > 0) {
                EntityStatMap stats = chunk.getComponent(index, EntityStatMap.getComponentType());
                if (stats != null) {
                    var hp = stats.get(DefaultEntityStatTypes.getHealth());
                    if (hp != null && hp.get() > 0 && hp.get() < hp.getMax()) {
                        stats.addStatValue(DefaultEntityStatTypes.getHealth(), regen);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ movement XP

    private void trackMovement(float dt, SkillService s, UUID uuid, State st, TransformComponent t, MovementStates ms) {
        var pos = t.getPosition();
        double x = pos.x;
        double y = pos.y;
        double z = pos.z;
        if (st.hasLast) {
            double dx = x - st.lastX;
            double dz = z - st.lastZ;
            double dy = y - st.lastY;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            // Ignore teleports, mounts and flying.
            if (horiz < 3.0 && !ms.mounting && !ms.flying && !ms.sitting) {
                if (ms.swimming || (ms.inFluid && !ms.onGround)) {
                    st.swimDist += Math.sqrt(horiz * horiz + dy * dy);
                } else if (ms.sprinting) {
                    st.sprintDist += horiz;
                } else if (ms.running || ms.walking) {
                    st.runDist += horiz;
                }
            }
        }
        st.lastX = x;
        st.lastY = y;
        st.lastZ = z;
        st.hasLast = true;

        st.flushTimer -= dt;
        if (st.flushTimer <= 0) {
            st.flushTimer = 1f;
            var cfg = s.config();
            double agility = st.sprintDist * cfg.agilityXpPerSprintBlock + st.runDist * cfg.agilityXpPerRunBlock;
            if (agility > 0) {
                s.grantXp(uuid, Skills.AGILITY, agility, XpSource.MOVEMENT, "run");
            }
            if (st.swimDist > 0) {
                s.grantXp(uuid, Skills.SWIMMING, st.swimDist * cfg.swimmingXpPerBlock, XpSource.MOVEMENT, "swim");
            }
            st.sprintDist = 0;
            st.runDist = 0;
            st.swimDist = 0;
        }
    }

    // ------------------------------------------------------------ double jump

    private void doubleJump(float dt, SkillService s, UUID uuid, State st, MovementStates ms, PlayerRef player,
                            ArchetypeChunk<EntityStore> chunk, int index) {
        boolean airborne = !ms.onGround && !ms.inFluid && !ms.swimming && !ms.climbing && !ms.flying
            && !ms.gliding && !ms.mounting && !ms.mantling;
        if (!airborne) {
            st.airTime = 0;
            st.jumpsUsed = 0;
        } else {
            st.airTime += dt;
        }
        boolean crouchPressed = ms.crouching && !st.wasCrouching;
        boolean jumpPressed = ms.jumping && !st.wasJumping;
        st.wasCrouching = ms.crouching;
        st.wasJumping = ms.jumping;
        if (!airborne || st.airTime < 0.15f) {
            return;
        }
        if (!crouchPressed && !(jumpPressed && st.airTime > 0.25f)) {
            return;
        }
        int rank = s.perkRank(uuid, Skills.ACROBATICS, Skills.PERK_DOUBLE_JUMP);
        if (st.jumpsUsed >= rank) {
            return;
        }
        st.jumpsUsed++;
        Velocity v = chunk.getComponent(index, Velocity.getComponentType());
        double vx = 0;
        double vz = 0;
        if (v != null && v.getClientVelocity() != null) {
            vx = v.getClientVelocity().x;
            vz = v.getClientVelocity().z;
        }
        float up = (float) s.config().doubleJumpVelocity;
        player.getPacketHandler().writeNoCache(new ChangeVelocity((float) vx, up, (float) vz, ChangeVelocityType.Set, null));
        st.airTime = 0.01f;
        s.grantXp(uuid, Skills.ACROBATICS, 1.0, XpSource.MOVEMENT, "double_jump");
    }

    // ---------------------------------------------------------------- bonuses

    private void applyBonuses(SkillService s, UUID uuid, State st, PlayerRef player,
                              ArchetypeChunk<EntityStore> chunk, int index, boolean force) {
        // Movement settings
        MovementManager mm = chunk.getComponent(index, MovementManager.getComponentType());
        if (mm != null && mm.getSettings() != null && mm.getDefaultSettings() != null) {
            MovementSettings def = mm.getDefaultSettings();
            MovementSettings cur = mm.getSettings();
            float speed = (float) (1.0 + s.bonus(uuid, Skills.AGILITY) / 100.0);
            float jump = (float) (1.0 + s.perkRank(uuid, Skills.AGILITY, Skills.PERK_SURE_FOOTED) * 0.04);
            float swimJump = (float) (1.0 + s.perkRank(uuid, Skills.SWIMMING, Skills.PERK_DOLPHIN) * 0.15);
            float wantBase = def.baseSpeed * speed;
            float wantMax = def.maxSpeedMultiplier * speed;
            float wantJump = def.jumpForce * jump;
            float wantSwimJump = def.swimJumpForce * swimJump;
            if (force || Math.abs(cur.baseSpeed - wantBase) > 0.001f || Math.abs(cur.jumpForce - wantJump) > 0.001f
                || Math.abs(cur.swimJumpForce - wantSwimJump) > 0.001f || Math.abs(cur.maxSpeedMultiplier - wantMax) > 0.001f) {
                cur.baseSpeed = wantBase;
                cur.maxSpeedMultiplier = wantMax;
                cur.jumpForce = wantJump;
                cur.swimJumpForce = wantSwimJump;
                mm.update(player.getPacketHandler());
            }
        }

        // Stat modifiers
        EntityStatMap stats = chunk.getComponent(index, EntityStatMap.getComponentType());
        if (stats == null) {
            return;
        }
        float health = (float) s.bonus(uuid, Skills.VITALITY);
        if (force || health != st.lastHealthBonus) {
            st.lastHealthBonus = health;
            putModifier(stats, DefaultEntityStatTypes.getHealth(), MOD_HEALTH, StaticModifier.CalculationType.ADDITIVE, health, 0f);
        }
        float stamina = (float) (1.0 + s.perkRank(uuid, Skills.AGILITY, Skills.PERK_ENDURANCE) * 0.10);
        if (force || stamina != st.lastStaminaMult) {
            st.lastStaminaMult = stamina;
            putModifier(stats, DefaultEntityStatTypes.getStamina(), MOD_STAMINA, StaticModifier.CalculationType.MULTIPLICATIVE, stamina, 1f);
        }
        float oxygen = (float) (1.0 + (s.bonus(uuid, Skills.SWIMMING) + s.perkRank(uuid, Skills.SWIMMING, Skills.PERK_GILLS) * 20.0) / 100.0);
        if (force || oxygen != st.lastOxygenMult) {
            st.lastOxygenMult = oxygen;
            putModifier(stats, DefaultEntityStatTypes.getOxygen(), MOD_OXYGEN, StaticModifier.CalculationType.MULTIPLICATIVE, oxygen, 1f);
        }
    }

    private static void putModifier(EntityStatMap stats, int statIndex, String key, StaticModifier.CalculationType type,
                                    float amount, float neutral) {
        if (statIndex < 0) {
            return;
        }
        if (amount == neutral) {
            stats.removeModifier(statIndex, key);
        } else {
            stats.putModifier(statIndex, key, new StaticModifier(Modifier.ModifierTarget.MAX, type, amount));
        }
    }

    public void forget(UUID uuid) {
        states.remove(uuid);
    }
}
