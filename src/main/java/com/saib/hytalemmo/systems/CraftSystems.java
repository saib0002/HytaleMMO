package com.saib.hytalemmo.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.protocol.BenchRequirement;
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.event.events.ecs.CraftRecipeEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.SkillDef;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.util.Glob;

import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;

/**
 * Artisan skills. Hytale fires CraftRecipeEvent.Post once per finished item for timed crafts, and
 * once (with the full quantity) for instant crafts followed by PlayerCraftEvent. We count one item
 * per Post event and add the remaining quantity from PlayerCraftEvent, so both paths count right.
 */
public final class CraftSystems {

    private CraftSystems() {}

    /** Skill for a recipe based on its bench, or null for hand crafting. */
    public static String skillFor(CraftingRecipe recipe, MMOConfig cfg) {
        BenchRequirement[] benches = recipe.getBenchRequirement();
        if (benches == null) {
            return null;
        }
        for (BenchRequirement b : benches) {
            if (b == null || b.id == null || b.id.isEmpty()) {
                continue;
            }
            for (MMOConfig.BenchRule r : cfg.benchSkills) {
                if (Glob.matches(r.match, b.id)) {
                    return r.skill;
                }
            }
        }
        return null;
    }

    static double xpPerItem(CraftingRecipe recipe, MMOConfig cfg) {
        double inputs = 0;
        MaterialQuantity[] in = recipe.getInput();
        if (in != null) {
            for (MaterialQuantity m : in) {
                if (m != null) {
                    inputs += m.getQuantity();
                }
            }
        }
        return cfg.craftBaseXp + recipe.getTimeSeconds() * cfg.craftXpPerRecipeSecond + inputs;
    }

    static void reward(Ref<EntityStore> ref, CommandBuffer<EntityStore> cb, PlayerRef player, CraftingRecipe recipe, int units) {
        SkillService s = HytaleMMO.get().service();
        String skill = skillFor(recipe, s.config());
        if (skill == null || units <= 0) {
            return;
        }
        s.grantXp(player.getUuid(), skill, xpPerItem(recipe, s.config()) * units, XpSource.CRAFT, recipe.getId());
        if (cb == null) {
            return; // perks need a command buffer
        }
        SkillDef def = Skills.get(skill);
        int level = s.getLevel(player.getUuid(), skill);
        if (def == null) {
            return;
        }
        double doubleChance = s.bonusAt(skill, level) + def.perkRank(Skills.PERK_DOUBLE_CRAFT, level) * 4.0;
        double thriftChance = def.perkRank(Skills.PERK_THRIFTY, level) * 4.0;
        for (int i = 0; i < units; i++) {
            if (Rewards.roll(doubleChance)) {
                MaterialQuantity out = recipe.getPrimaryOutput();
                if (out != null && out.getItemId() != null) {
                    Rewards.give(ref, cb, new ItemStack(out.getItemId(), Math.max(1, out.getQuantity())));
                    player.sendMessage(com.hypixel.hytale.server.core.Message.raw("Mass Production: bonus item!").color("#7be37b"));
                }
            }
            if (Rewards.roll(thriftChance)) {
                MaterialQuantity[] in = recipe.getInput();
                if (in != null && in.length > 0) {
                    MaterialQuantity pick = in[ThreadLocalRandom.current().nextInt(in.length)];
                    if (pick != null && pick.getItemId() != null) {
                        Rewards.give(ref, cb, new ItemStack(pick.getItemId(), 1));
                    }
                }
            }
        }
    }

    /** One item per Post event. */
    public static final class CraftXp extends EntityEventSystem<EntityStore, CraftRecipeEvent.Post> {
        public CraftXp() {
            super(CraftRecipeEvent.Post.class);
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb, @Nonnull CraftRecipeEvent.Post event) {
            if (event.isCancelled()) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) {
                return;
            }
            reward(chunk.getReferenceTo(index), cb, player, event.getCraftedRecipe(), 1);
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }
    }

    /** Instant crafts of more than one item: add XP for the rest. */
    @SuppressWarnings({"deprecation", "removal"})
    public static void registerGlobalListeners(HytaleMMO plugin) {
        plugin.getEventRegistry().registerGlobal(
            com.hypixel.hytale.server.core.event.events.player.PlayerCraftEvent.class,
            event -> {
                int extra = event.getQuantity() - 1;
                if (extra <= 0) {
                    return;
                }
                Ref<EntityStore> ref = event.getPlayerRef();
                if (ref == null || !ref.isValid()) {
                    return;
                }
                PlayerRef player = ref.getStore().getComponent(ref, PlayerRef.getComponentType());
                if (player != null) {
                    // No command buffer here, so XP only (perks roll on the first item).
                    reward(ref, null, player, event.getCraftedRecipe(), extra);
                }
            });
    }

}
