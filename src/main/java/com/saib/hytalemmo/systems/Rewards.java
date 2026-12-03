package com.saib.hytalemmo.systems;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Small helpers for giving bonus items and rolling chances. */
public final class Rewards {

    private Rewards() {}

    public static boolean roll(double percent) {
        return percent > 0 && ThreadLocalRandom.current().nextDouble(100.0) < percent;
    }

    public static void give(Ref<EntityStore> player, CommandBuffer<EntityStore> cb, List<ItemStack> stacks) {
        for (ItemStack s : stacks) {
            give(player, cb, s);
        }
    }

    public static void give(Ref<EntityStore> player, CommandBuffer<EntityStore> cb, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        try {
            Player.giveItem(stack, player, cb);
        } catch (Throwable t) {
            HytaleMMO.warn("Could not give bonus item " + stack.getItemId() + ": " + t);
        }
    }

    /** Picks a random valid item id from the list, or null. */
    public static ItemStack randomTreasure(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        for (int tries = 0; tries < 5; tries++) {
            String id = ids.get(ThreadLocalRandom.current().nextInt(ids.size()));
            if (Item.getAssetMap().getAsset(id) != null) {
                return new ItemStack(id, 1);
            }
        }
        return null;
    }
}
