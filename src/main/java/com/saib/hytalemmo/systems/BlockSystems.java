package com.saib.hytalemmo.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockGathering;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.interaction.BlockHarvestUtils;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.util.Glob;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;

/** Gathering skills: XP for breaking blocks, faster gathering, bonus drops. */
public final class BlockSystems {

    private static final MMOConfig.BlockRule NONE = new MMOConfig.BlockRule("", "", 0);
    private static final Map<String, MMOConfig.BlockRule> RULE_CACHE = new ConcurrentHashMap<>();
    private static volatile MMOConfig cachedFor;

    /** Skills whose gathering speed scales with level. */
    private static final Set<String> SPEED_SKILLS = Set.of(Skills.MINING, Skills.WOODCUTTING, Skills.EXCAVATION);

    private BlockSystems() {}

    /** First matching XP rule for a block id, or null. */
    public static MMOConfig.BlockRule ruleFor(String blockId) {
        SkillService s = HytaleMMO.get().service();
        MMOConfig cfg = s.config();
        if (cachedFor != cfg) {
            RULE_CACHE.clear();
            cachedFor = cfg;
        }
        MMOConfig.BlockRule rule = RULE_CACHE.computeIfAbsent(blockId, id -> {
            for (MMOConfig.BlockRule r : cfg.blockXp) {
                if (Glob.matches(r.match, id)) {
                    return r;
                }
            }
            return NONE;
        });
        return rule == NONE ? null : rule;
    }

    static boolean isCrop(String blockId) {
        return blockId != null && blockId.startsWith("Plant_Crop");
    }

    /** Remembers player-placed blocks. */
    public static final class PlaceTracker extends EntityEventSystem<EntityStore, PlaceBlockEvent> {
        public PlaceTracker() {
            super(PlaceBlockEvent.class);
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull PlaceBlockEvent event) {
            if (event.isCancelled()) {
                return;
            }
            ItemStack item = event.getItemInHand();
            String key = item == null ? null : item.getBlockKey();
            if (key == null || isCrop(key)) {
                return; // crops are planted; they only give XP once fully grown
            }
            if (ruleFor(key) == null) {
                return; // only gatherable blocks matter
            }
            var t = event.getTargetBlock();
            HytaleMMO.get().placedBlocks().markPlaced(store.getExternalData().getWorld().getName(), t.x(), t.y(), t.z());
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }
    }

    /** Grants gathering XP and rolls bonus drops. */
    public static final class BreakXp extends EntityEventSystem<EntityStore, BreakBlockEvent> {
        public BreakXp() {
            super(BreakBlockEvent.class);
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull BreakBlockEvent event) {
            if (event.isCancelled()) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) {
                return;
            }
            BlockType block = event.getBlockType();
            String id = block.getId();
            SkillService s = HytaleMMO.get().service();
            if (s.config().debugBlockIds) {
                HytaleMMO.info("[debug] " + player.getUsername() + " broke " + id);
            }
            var t = event.getTargetBlock();
            String world = store.getExternalData().getWorld().getName();
            if (HytaleMMO.get().placedBlocks().consumePlaced(world, t.x(), t.y(), t.z())) {
                return;
            }
            MMOConfig.BlockRule rule = ruleFor(id);
            if (rule == null || rule.xp <= 0) {
                return;
            }
            UUID uuid = player.getUuid();
            s.grantXp(uuid, rule.skill, rule.xp, XpSource.BLOCK, id);

            // Bonus drops: continuous bonus chance + Double Drops perk ranks.
            int level = s.getLevel(uuid, rule.skill);
            var def = Skills.get(rule.skill);
            if (def == null) {
                return;
            }
            double chance = SPEED_SKILLS.contains(rule.skill) ? 0 : s.bonusAt(rule.skill, level);
            chance += def.perkRank(Skills.PERK_DOUBLE_DROPS, level) * perkValue(rule.skill);
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            if (Rewards.roll(chance)) {
                Rewards.give(ref, cb, drops(block));
            }
            int treasureRank = def.perkRank(Skills.PERK_TREASURE, level);
            double treasureChance = treasureRank * (rule.skill.equals(Skills.FARMING) ? 4.0 : 1.0);
            if (Rewards.roll(treasureChance)) {
                if (rule.skill.equals(Skills.FARMING)) {
                    Rewards.give(ref, cb, drops(block)); // Seed Saver: one more set of drops (includes seeds)
                } else {
                    Rewards.give(ref, cb, Rewards.randomTreasure(s.config().treasure.get(rule.skill)));
                }
            }
        }

        private static double perkValue(String skill) {
            return switch (skill) {
                case Skills.FARMING, Skills.FORAGING -> 6.0;
                default -> 5.0;
            };
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }
    }

    /** Computes what the block would drop, for bonus drops. */
    static List<ItemStack> drops(BlockType block) {
        try {
            BlockGathering g = block.getGathering();
            if (g == null) {
                return BlockHarvestUtils.getDrops(block, 1, null, null);
            }
            if (g.isHarvestable() && g.getHarvest() != null) {
                return BlockHarvestUtils.getDrops(block, 1, g.getHarvest().getItemId(), g.getHarvest().getDropListId());
            }
            if (g.getBreaking() != null) {
                int q = Math.max(1, g.getBreaking().getQuantity());
                return BlockHarvestUtils.getDrops(block, q, g.getBreaking().getItemId(), g.getBreaking().getDropListId());
            }
            if (g.getSoft() != null) {
                return BlockHarvestUtils.getDrops(block, 1, g.getSoft().getItemId(), g.getSoft().getDropListId());
            }
            return BlockHarvestUtils.getDrops(block, 1, null, null);
        } catch (Throwable t) {
            HytaleMMO.warn("Could not compute drops for " + block.getId() + ": " + t);
            return List.of();
        }
    }

    /** Mining, woodcutting and digging get faster with level. */
    public static final class GatherSpeed extends EntityEventSystem<EntityStore, DamageBlockEvent> {
        public GatherSpeed() {
            super(DamageBlockEvent.class);
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull DamageBlockEvent event) {
            if (event.isCancelled()) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) {
                return;
            }
            MMOConfig.BlockRule rule = ruleFor(event.getBlockType().getId());
            if (rule == null || !SPEED_SKILLS.contains(rule.skill)) {
                return;
            }
            double bonus = HytaleMMO.get().service().bonus(player.getUuid(), rule.skill);
            if (bonus > 0) {
                event.setDamage((float) (event.getDamage() * (1.0 + bonus / 100.0)));
            }
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }
    }
}
