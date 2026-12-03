package com.saib.hytalemmo.compat;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.systems.Rewards;
import dev.rm20.anglersalmanac.IEvents.LootCaughtEvent;
import dev.rm20.anglersalmanac.Models.FishLoot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Fishing XP and perks from Anglers Almanac catches. */
final class AnglersAlmanacBridge {

    private AnglersAlmanacBridge() {}

    static void register(HytaleMMO plugin) {
        plugin.getEventRegistry().registerGlobal(LootCaughtEvent.class, AnglersAlmanacBridge::onCatch);
    }

    private static void onCatch(LootCaughtEvent e) {
        Player player = e.getPlayer();
        PlayerRef pr = player == null ? null : player.getPlayerRef();
        if (pr == null) {
            return;
        }
        SkillService s = HytaleMMO.get().service();
        MMOConfig c = s.config();
        UUID uuid = pr.getUuid();
        FishLoot loot = e.getLoot();

        String rarity = loot == null || loot.getRarity() == null ? "common" : loot.getRarity().toLowerCase(Locale.ROOT);
        double mult = c.fishingRarityMultiplier.getOrDefault(rarity, 1.0);
        if (e.isLegendary()) {
            mult = Math.max(mult, c.fishingRarityMultiplier.getOrDefault("legendary", 6.0));
        }
        float perf = e.getPerformance();
        double perfMult = perf >= 0 && perf <= 1 ? 0.75 + perf * 0.5 : 1.0;
        double xp = c.fishingBaseXp * mult * perfMult;
        if (e.isNewDiscovery()) {
            xp += c.fishingNewDiscoveryXp;
        }
        s.grantXp(uuid, Skills.FISHING, xp, XpSource.FISHING, loot == null ? "fish" : loot.getItemID());

        // Perks: bonus catch and treasure.
        List<ItemStack> extra = new ArrayList<>();
        String itemId = loot == null ? null : loot.getItemID();
        if (itemId != null && !itemId.isEmpty()) {
            double chance = s.bonus(uuid, Skills.FISHING)
                + s.perkRank(uuid, Skills.FISHING, Skills.PERK_DOUBLE_CATCH) * 4.0;
            if (Rewards.roll(chance)) {
                extra.add(new ItemStack(itemId, 1));
            }
        }
        if (Rewards.roll(s.perkRank(uuid, Skills.FISHING, Skills.PERK_TREASURE) * 1.0)) {
            ItemStack t = Rewards.randomTreasure(c.treasure.get(Skills.FISHING));
            if (t != null) {
                extra.add(t);
            }
        }
        if (!extra.isEmpty()) {
            Compat.giveLater(uuid, extra);
        }
    }
}
