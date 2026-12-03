package com.saib.hytalemmo.util;

import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.saib.hytalemmo.config.MMOConfig;
import com.saib.hytalemmo.skill.Skills;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Works out which weapon skill an item trains: config overrides first, then the item's
 * "Family" tag, then its parent templates, then keywords in its id.
 */
public final class WeaponClassifier {

    private static final String NONE = "";
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
    private static volatile MMOConfig cachedFor;

    private WeaponClassifier() {}

    /** Skill id for an item id, {@link Skills#UNARMED} for an empty hand, or null for non-weapons. */
    public static String skillFor(String itemId, MMOConfig cfg) {
        if (itemId == null || itemId.isEmpty()) {
            return Skills.UNARMED;
        }
        if (cachedFor != cfg) {
            CACHE.clear();
            cachedFor = cfg;
        }
        String result = CACHE.computeIfAbsent(itemId, id -> {
            String r = classify(id, cfg);
            return r == null ? NONE : r;
        });
        return result.isEmpty() ? null : result;
    }

    private static String classify(String itemId, MMOConfig cfg) {
        for (var e : cfg.weaponOverrides.entrySet()) {
            if (Glob.matches(e.getKey(), itemId)) {
                return e.getValue();
            }
        }
        List<String> names = new ArrayList<>();
        Item item = Item.getAssetMap().getAsset(itemId);
        boolean isWeapon = false;
        Item cur = item;
        for (int depth = 0; cur != null && depth < 8; depth++) {
            if (cur.getWeapon() != null) {
                isWeapon = true;
            }
            try {
                var data = cur.getData();
                if (data != null) {
                    Map<String, String[]> tags = data.getRawTags();
                    if (tags != null) {
                        String[] fam = tags.get("Family");
                        if (fam != null) {
                            for (String f : fam) {
                                names.add(f);
                            }
                        }
                        String[] type = tags.get("Type");
                        if (type != null) {
                            for (String t : type) {
                                if ("Weapon".equalsIgnoreCase(t)) {
                                    isWeapon = true;
                                }
                            }
                        }
                    }
                    Object parentKey = data.getParentKey();
                    names.add(cur.getId());
                    cur = parentKey == null ? null : Item.getAssetMap().getAsset(parentKey.toString());
                } else {
                    names.add(cur.getId());
                    cur = null;
                }
            } catch (Throwable t) {
                cur = null;
            }
        }
        if (item == null) {
            names.add(itemId);
        }
        // Exact family names first, then keyword search through ids.
        for (String n : names) {
            for (var e : cfg.weaponFamilies.entrySet()) {
                if (e.getKey().equalsIgnoreCase(n)) {
                    return e.getValue();
                }
            }
        }
        boolean looksLikeWeapon = isWeapon || itemId.startsWith("Weapon_");
        if (!looksLikeWeapon) {
            for (String n : names) {
                if (n.contains("Weapon")) {
                    looksLikeWeapon = true;
                    break;
                }
            }
        }
        if (!looksLikeWeapon) {
            return null;
        }
        for (String n : names) {
            String lower = n.toLowerCase(java.util.Locale.ROOT);
            for (var e : cfg.weaponFamilies.entrySet()) {
                if (lower.contains(e.getKey().toLowerCase(java.util.Locale.ROOT))) {
                    return e.getValue();
                }
            }
        }
        return null;
    }
}
