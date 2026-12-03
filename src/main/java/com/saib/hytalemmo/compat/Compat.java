package com.saib.hytalemmo.compat;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import javax.annotation.Nullable;

/**
 * Hooks into other installed mods. Each bridge class is only touched after we have checked that
 * its mod's classes can be loaded, so a missing mod never breaks HytaleMMO.
 */
public final class Compat {

    /** Companion entity uuid -> owner player uuid, set by the Tamework bridge. */
    private static volatile Function<UUID, UUID> companionOwners = null;

    private Compat() {}

    public static void setup(HytaleMMO plugin) {
        if (present("dev.rm20.anglersalmanac.IEvents.LootCaughtEvent")) {
            safely("Anglers Almanac", () -> AnglersAlmanacBridge.register(plugin));
        }
        if (present("com.ziggfreed.rpgstations.api.event.StationCycleCompletedEvent")) {
            safely("RpgStations", () -> RpgStationsBridge.register(plugin));
        }
    }

    public static void start(HytaleMMO plugin) {
        if (present("com.alechilles.alecstamework.api.ActivityFeedApi")) {
            hookTamework(plugin, 0);
        }
    }

    /** Tamework builds its API late in its own start-up, so retry for up to a minute. */
    private static void hookTamework(HytaleMMO plugin, int attempt) {
        try {
            TameworkBridge.register(plugin);
            HytaleMMO.info("Hooked into Alec's Tamework.");
        } catch (Throwable t) {
            if (attempt == 0) {
                HytaleMMO.info("Waiting for Alec's Tamework: " + t);
            }
            if (attempt < 30) {
                com.hypixel.hytale.server.core.HytaleServer.SCHEDULED_EXECUTOR.schedule(
                    () -> hookTamework(plugin, attempt + 1), 2, java.util.concurrent.TimeUnit.SECONDS);
            } else {
                HytaleMMO.warn("Could not hook into Alec's Tamework: " + t);
            }
        }
    }

    public static void shutdown() {
        if (companionOwners != null) {
            try {
                TameworkBridge.unregister();
            } catch (Throwable ignored) {
            }
        }
    }

    static void setCompanionOwners(@Nullable Function<UUID, UUID> lookup) {
        companionOwners = lookup;
    }

    /** Owner of a tamed companion entity, or null if it is not one (or Tamework is absent). */
    @Nullable
    public static UUID companionOwner(Ref<EntityStore> entity, ComponentAccessor<EntityStore> accessor) {
        Function<UUID, UUID> lookup = companionOwners;
        if (lookup == null || entity == null) {
            return null;
        }
        try {
            UUIDComponent id = accessor.getComponent(entity, UUIDComponent.getComponentType());
            return id == null ? null : lookup.apply(id.getUuid());
        } catch (Throwable t) {
            return null;
        }
    }

    /** Gives items to an online player on their world thread. */
    public static void giveLater(UUID player, List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty()) {
            return;
        }
        PlayerRef pr = HytaleMMO.get().service().onlinePlayer(player);
        if (pr == null) {
            return;
        }
        World world = pr.getWorldUuid() == null ? null : Universe.get().getWorld(pr.getWorldUuid());
        if (world == null) {
            return;
        }
        world.execute(() -> {
            Ref<EntityStore> ref = pr.getReference();
            if (ref == null || !ref.isValid()) {
                return;
            }
            for (ItemStack s : stacks) {
                if (s == null || s.isEmpty()) {
                    continue;
                }
                try {
                    Player.giveItem(s, ref, ref.getStore());
                } catch (Throwable t) {
                    HytaleMMO.warn("Could not give bonus item " + s.getItemId() + ": " + t);
                }
            }
        });
    }

    private static boolean present(String className) {
        try {
            Class.forName(className, false, Compat.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void safely(String mod, Runnable r) {
        try {
            r.run();
            HytaleMMO.info("Hooked into " + mod + ".");
        } catch (Throwable t) {
            HytaleMMO.warn("Could not hook into " + mod + ": " + t);
        }
    }
}
