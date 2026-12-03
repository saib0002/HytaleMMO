package com.saib.hytalemmo;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.saib.hytalemmo.commands.MMOAdminCommand;
import com.saib.hytalemmo.commands.SkillsCommand;
import com.saib.hytalemmo.compat.Compat;
import com.saib.hytalemmo.config.ConfigLoader;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.data.SkillStorage;
import com.saib.hytalemmo.systems.BlockSystems;
import com.saib.hytalemmo.systems.CombatSystems;
import com.saib.hytalemmo.systems.CraftSystems;
import com.saib.hytalemmo.systems.PlacedBlockTracker;
import com.saib.hytalemmo.systems.PlayerTickSystem;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nonnull;

/** HytaleMMO: RuneScape-style "earn by doing" skills, levels 1-999. */
public class HytaleMMO extends JavaPlugin {

    public static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private static HytaleMMO instance;

    private SkillService service;
    private PlacedBlockTracker placedBlocks;

    public HytaleMMO(@Nonnull JavaPluginInit init) {
        super(init);
        instance = this;
    }

    public static HytaleMMO get() {
        return instance;
    }

    public SkillService service() {
        return service;
    }

    public PlacedBlockTracker placedBlocks() {
        return placedBlocks;
    }

    public static void warn(String msg) {
        LOGGER.atWarning().log("%s", msg);
    }

    public static void info(String msg) {
        LOGGER.atInfo().log("%s", msg);
    }

    @Override
    protected void setup() {
        instance = this;
        var dataDir = getDataDirectory();
        MMOConfig config = ConfigLoader.load(dataDir, HytaleMMO::warn);
        SkillStorage storage = new SkillStorage(dataDir, HytaleMMO::warn);
        service = new SkillService(config, storage, HytaleMMO::warn);
        placedBlocks = new PlacedBlockTracker(dataDir, HytaleMMO::warn);

        // Systems
        var reg = getEntityStoreRegistry();
        reg.registerSystem(new BlockSystems.PlaceTracker());
        reg.registerSystem(new BlockSystems.BreakXp());
        reg.registerSystem(new BlockSystems.GatherSpeed());
        reg.registerSystem(new CraftSystems.CraftXp());
        reg.registerSystem(new CombatSystems.ModifyDamage());
        reg.registerSystem(new CombatSystems.DamageXp());
        reg.registerSystem(new PlayerTickSystem());

        getEventRegistry().registerGlobal(PlayerReadyEvent.class, event -> {
            var ref = event.getPlayerRef();
            if (ref == null || !ref.isValid()) {
                return;
            }
            PlayerRef playerRef = ref.getStore().getComponent(ref, PlayerRef.getComponentType());
            if (playerRef != null) {
                service.playerOnline(playerRef);
            }
        });
        getEventRegistry().registerGlobal(PlayerDisconnectEvent.class,
            event -> service.playerOffline(event.getPlayerRef().getUuid()));
        CraftSystems.registerGlobalListeners(this);

        // Commands
        getCommandRegistry().registerCommand(new SkillsCommand());
        getCommandRegistry().registerCommand(new MMOAdminCommand());

        // Background tasks: XP popups every 2s, autosave.
        schedule(service::flushNotifications, 2, 2, TimeUnit.SECONDS);
        int save = Math.max(30, config.autosaveSeconds);
        schedule(() -> {
            service.storage().saveDirty();
            placedBlocks.save();
        }, save, save, TimeUnit.SECONDS);

        Compat.setup(this);
        info("HytaleMMO ready with " + com.saib.hytalemmo.skill.Skills.all().size() + " skills.");
    }

    @Override
    protected void start() {
        Compat.start(this);
    }

    @Override
    protected void shutdown() {
        Compat.shutdown();
        if (service != null) {
            service.storage().saveAll();
        }
        if (placedBlocks != null) {
            placedBlocks.save();
        }
        super.shutdown();
    }

    /** Reloads config.json. */
    public void reloadConfig() {
        MMOConfig config = ConfigLoader.load(getDataDirectory(), HytaleMMO::warn);
        service.applyConfig(config);
    }

    private void schedule(Runnable task, long initial, long period, TimeUnit unit) {
        ScheduledFuture<?> f = HytaleServer.SCHEDULED_EXECUTOR.scheduleWithFixedDelay(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                warn("Scheduled task failed: " + t);
            }
        }, initial, period, unit);
        getTaskRegistry().registerTask(new CompletableFuture<Void>() {
            @Override
            public boolean cancel(boolean mayInterrupt) {
                f.cancel(mayInterrupt);
                return super.cancel(mayInterrupt);
            }
        });
    }
}
