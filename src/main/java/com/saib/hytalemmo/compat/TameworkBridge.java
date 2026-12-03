package com.saib.hytalemmo.compat;

import com.alechilles.alecstamework.Tamework;
import com.alechilles.alecstamework.api.ActivityFeedSubscription;
import com.alechilles.alecstamework.api.ActivityFilter;
import com.alechilles.alecstamework.api.ActivityView;
import com.alechilles.alecstamework.api.CombatDamageActivityView;
import com.alechilles.alecstamework.api.CombatDefeatActivityView;
import com.alechilles.alecstamework.api.CompanionCaptureActivityView;
import com.alechilles.alecstamework.api.ManagedActivityView;
import com.alechilles.alecstamework.api.NeedSatisfiedActivityView;
import com.alechilles.alecstamework.api.OwnershipPolicyView;
import com.alechilles.alecstamework.api.RevivalActivityView;
import com.alechilles.alecstamework.api.SummoningActivityView;
import com.alechilles.alecstamework.api.TameActivityView;
import com.alechilles.alecstamework.api.TameworkApi;
import com.alechilles.alecstamework.api.TroughFillActivityView;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.skill.Skills;
import com.saib.hytalemmo.systems.Rewards;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Taming and Husbandry XP from Alec's Tamework activity feed (also covers Animal Husbandry). */
final class TameworkBridge {

    private static ActivityFeedSubscription subscription;

    private TameworkBridge() {}

    static void register(HytaleMMO plugin) {
        Tamework tw = Tamework.getInstance();
        if (tw == null || tw.getApi() == null) {
            throw new IllegalStateException("Tamework API not ready (instance " + (tw == null ? "missing" : "present, api missing") + ")");
        }
        TameworkApi api = tw.getApi();
        subscription = api.activities().subscribe("hytalemmo:skills", ActivityFilter.all(), TameworkBridge::onActivity);
        Compat.setCompanionOwners(npc -> {
            try {
                Optional<OwnershipPolicyView> o = api.policies().getOwnershipByNpcUuid(npc);
                return o.filter(OwnershipPolicyView::tamed).map(OwnershipPolicyView::ownerUuid).orElse(null);
            } catch (Throwable t) {
                return null;
            }
        });
    }

    static void unregister() {
        Compat.setCompanionOwners(null);
        if (subscription != null) {
            try {
                subscription.close();
            } catch (Throwable ignored) {
            }
            subscription = null;
        }
    }

    private static double xpFor(String actionId) {
        return actionId == null ? 0 : HytaleMMO.get().service().config().tameworkXp.getOrDefault(actionId, 0.0);
    }

    private static void onActivity(ActivityView view) {
        try {
            handle(view);
        } catch (Throwable t) {
            HytaleMMO.warn("Tamework activity failed: " + t);
        }
    }

    private static void handle(ActivityView view) {
        SkillService s = HytaleMMO.get().service();
        String action = view.header() == null ? null : view.header().actionId();
        double xp = xpFor(action);

        if (view instanceof TameActivityView v) {
            s.grantXp(v.ownerId(), Skills.TAMING, xp, XpSource.TAMING, v.profileId());
        } else if (view instanceof CompanionCaptureActivityView || view instanceof RevivalActivityView
            || view instanceof SummoningActivityView) {
            UUID owner = ownerOf(view);
            s.grantXp(owner, Skills.TAMING, xp, XpSource.TAMING, action);
        } else if (view instanceof NeedSatisfiedActivityView v) {
            s.grantXp(v.ownerId(), Skills.TAMING, xp, XpSource.TAMING, v.needType());
        } else if (view instanceof CombatDamageActivityView v) {
            UUID owner = v.source() == null ? null : v.source().ownerId();
            s.grantXp(owner, Skills.TAMING, v.finalDamage() * s.config().tamingXpPerCompanionDamage, XpSource.TAMING, "companion_damage");
        } else if (view instanceof CombatDefeatActivityView v) {
            UUID owner = v.ownerCredit() != null ? v.ownerCredit()
                : v.finalBlowCredit() == null ? null : v.finalBlowCredit().ownerId();
            s.grantXp(owner, Skills.TAMING, xp, XpSource.TAMING, "companion_kill");
        } else if (view instanceof TroughFillActivityView v) {
            s.grantXp(v.playerId(), Skills.HUSBANDRY, xp, XpSource.HUSBANDRY, v.resource());
        } else if (view instanceof ManagedActivityView v) {
            UUID actor = v.actorId();
            if (actor == null && v.participants() != null && !v.participants().isEmpty()) {
                actor = v.participants().get(0).ownerId();
            }
            if (actor == null) {
                return;
            }
            int items = 0;
            if (v.itemQuantities() != null) {
                for (Integer q : v.itemQuantities().values()) {
                    items += q == null ? 0 : q;
                }
            }
            s.grantXp(actor, Skills.HUSBANDRY, xp + items * 2.0, XpSource.HUSBANDRY, action);
            if ("tamework:harvest".equals(action) && v.itemQuantities() != null && !v.itemQuantities().isEmpty()) {
                double chance = s.bonus(actor, Skills.HUSBANDRY)
                    + s.perkRank(actor, Skills.HUSBANDRY, Skills.PERK_GOOD_STOCK) * 5.0;
                if (Rewards.roll(chance)) {
                    List<ItemStack> extra = new ArrayList<>();
                    for (Map.Entry<String, Integer> en : v.itemQuantities().entrySet()) {
                        if (en.getKey() != null && en.getValue() != null && en.getValue() > 0) {
                            extra.add(new ItemStack(en.getKey(), en.getValue()));
                        }
                    }
                    Compat.giveLater(actor, extra);
                }
            }
        }
    }

    private static UUID ownerOf(ActivityView view) {
        if (view instanceof CompanionCaptureActivityView v) {
            return v.playerId();
        }
        if (view instanceof RevivalActivityView v) {
            return v.actorId() != null ? v.actorId() : v.ownerId();
        }
        if (view instanceof SummoningActivityView v) {
            return v.ownerId();
        }
        return null;
    }
}
