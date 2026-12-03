package com.saib.hytalemmo.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.core.XpCurve;
import com.saib.hytalemmo.skill.Perk;
import com.saib.hytalemmo.skill.SkillCategory;
import com.saib.hytalemmo.skill.SkillDef;
import com.saib.hytalemmo.skill.Skills;

import java.util.UUID;
import javax.annotation.Nonnull;

/** /skills [skill] - shows your skills, or one skill in detail with its perks. */
public class SkillsCommand extends AbstractPlayerCommand {

    private final OptionalArg<String> skillArg;

    public SkillsCommand() {
        super("skills", "Show your skill levels, or details for one skill");
        this.addAliases("skill", "stats");
        this.requireNoPermission();
        this.skillArg = this.withOptionalArg("skill", "Skill to show in detail", ArgTypes.STRING);
    }

    @Override
    protected void execute(@Nonnull CommandContext ctx, @Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref,
                           @Nonnull PlayerRef playerRef, @Nonnull World world) {
        SkillService s = HytaleMMO.get().service();
        UUID uuid = playerRef.getUuid();
        if (ctx.provided(skillArg)) {
            String name = ctx.get(skillArg);
            SkillDef def = find(name);
            if (def == null) {
                ctx.sendMessage(Message.raw("Unknown skill '" + name + "'. Try /skills to see them all.").color("#ff8080"));
                return;
            }
            showDetail(ctx, s, uuid, def);
            return;
        }
        showAll(ctx, s, uuid);
    }

    static SkillDef find(String name) {
        SkillDef def = Skills.get(name);
        if (def != null) {
            return def;
        }
        for (SkillDef d : Skills.all()) {
            if (d.name().equalsIgnoreCase(name) || d.id().startsWith(name.toLowerCase(java.util.Locale.ROOT))) {
                return d;
            }
        }
        return null;
    }

    static void showAll(CommandContext ctx, SkillService s, UUID uuid) {
        XpCurve c = s.curve();
        ctx.sendMessage(Message.raw("=== Skills ===  Total level " + s.getTotalLevel(uuid)
            + "  |  Combat level " + s.getCombatLevel(uuid)).color("#f5c542").bold(true));
        if (s.eventMultiplier() != 1.0) {
            ctx.sendMessage(Message.raw("XP event active: x" + SkillService.fmt(s.eventMultiplier())
                + " for " + s.eventMinutesLeft() + " more minutes").color("#7be37b"));
        }
        for (SkillCategory cat : SkillCategory.values()) {
            var list = Skills.byCategory(cat);
            if (list.isEmpty()) {
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (SkillDef d : list) {
                double xp = s.getXp(uuid, d.id());
                int lvl = c.levelForXp(xp);
                if (line.length() > 0) {
                    line.append("   ");
                }
                line.append(d.name()).append(' ').append(lvl);
            }
            ctx.sendMessage(Message.raw(cat.displayName() + ": ").color("#9fd3ff").insert(Message.raw(line.toString()).color("#ffffff")));
        }
        ctx.sendMessage(Message.raw("Use /skills <name> for bonuses and perks.").color("#aaaaaa"));
    }

    static void showDetail(CommandContext ctx, SkillService s, UUID uuid, SkillDef def) {
        XpCurve c = s.curve();
        double xp = s.getXp(uuid, def.id());
        int lvl = c.levelForXp(xp);
        String progress = lvl >= c.maxLevel()
            ? "max level"
            : Math.round(xp - c.xpForLevel(lvl)) + " / " + Math.round(c.xpForLevel(lvl + 1) - c.xpForLevel(lvl))
                + " XP to level " + (lvl + 1);
        ctx.sendMessage(Message.raw("=== " + def.name() + " " + lvl + " ===").color("#f5c542").bold(true));
        ctx.sendMessage(Message.raw(def.description()).color("#cccccc"));
        ctx.sendMessage(Message.raw("Progress: " + progress + "  (total " + Math.round(xp) + " XP)").color("#9fd3ff"));
        ctx.sendMessage(Message.raw("Bonus: " + s.bonusText(def, lvl)).color("#ffffff"));
        for (Perk p : def.perks()) {
            boolean have = lvl >= p.unlockLevel();
            String label = (have ? "[x] " : "[ ] ") + "Lv " + p.unlockLevel() + " " + p.name()
                + (p.rank() > 1 ? " " + roman(p.rank()) : "") + ": " + p.description();
            ctx.sendMessage(Message.raw(label).color(have ? "#7be37b" : "#888888"));
        }
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(n);
        };
    }
}
