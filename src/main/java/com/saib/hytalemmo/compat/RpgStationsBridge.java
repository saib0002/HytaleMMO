package com.saib.hytalemmo.compat;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.systems.Rewards;
import com.saib.hytalemmo.util.Glob;
import com.ziggfreed.rpgstations.api.event.StationCycleCompletedEvent;
import com.ziggfreed.rpgstations.api.event.StationOutputProducedEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Artisan XP from RpgStations work stations (sawmill, disenchanting table, ...). */
final class RpgStationsBridge {

    private RpgStationsBridge() {}

    static void register(HytaleMMO plugin) {
        plugin.getEventRegistry().registerGlobal(StationCycleCompletedEvent.class, RpgStationsBridge::onCycle);
        plugin.getEventRegistry().registerGlobal(StationOutputProducedEvent.class, RpgStationsBridge::onOutput);
    }

    static String skillFor(String stationId) {
        if (stationId == null) {
            return null;
        }
        for (MMOConfig.BenchRule r : HytaleMMO.get().service().config().stationSkills) {
            if (r != null && r.match != null && Glob.matches(r.match, stationId)) {
                return r.skill;
            }
        }
        return null;
    }

    private static void onCycle(StationCycleCompletedEvent e) {
        if (e.idle() || e.playerId() == null) {
            return;
        }
        String skill = skillFor(e.stationId());
        if (skill == null) {
            return;
        }
        SkillService s = HytaleMMO.get().service();
        s.grantXp(e.playerId(), skill, s.config().stationXpPerCycle, XpSource.CRAFT, e.stationId());
    }

    /** Mass Production: a chance to duplicate what a player-worked station produced. */
    private static void onOutput(StationOutputProducedEvent e) {
        PlayerRef pr = e.playerRef();
        if (pr == null || e.outputs() == null || e.outputs().isEmpty()) {
            return;
        }
        String skill = skillFor(e.stationId());
        if (skill == null) {
            return;
        }
        SkillService s = HytaleMMO.get().service();
        UUID uuid = pr.getUuid();
        double chance = s.bonus(uuid, skill) + s.perkRank(uuid, skill, Skills.PERK_DOUBLE_CRAFT) * 4.0;
        if (!Rewards.roll(chance)) {
            return;
        }
        List<ItemStack> copy = new ArrayList<>();
        for (ItemStack st : e.outputs()) {
            if (st != null && !st.isEmpty()) {
                copy.add(new ItemStack(st.getItemId(), st.getQuantity()));
            }
        }
        Compat.giveLater(uuid, copy);
    }
}
