package com.saib.hytalemmo.commands;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.saib.hytalemmo.HytaleMMO;
import com.saib.hytalemmo.api.XpSource;
import com.saib.hytalemmo.core.SkillService;
import com.saib.hytalemmo.data.PlayerSkills;
import com.saib.hytalemmo.skill.SkillDef;

import java.util.Comparator;
import java.util.List;
import javax.annotation.Nonnull;

/** /mmo - admin commands (needs permission), plus /mmo top for everyone. */
public class MMOAdminCommand extends AbstractCommandCollection {

    public MMOAdminCommand() {
        super("mmo", "HytaleMMO admin commands");
        addSubCommand(new AddXp());
        addSubCommand(new SetLevel());
        addSubCommand(new Reset());
        addSubCommand(new XpEvent());
        addSubCommand(new Reload());
        addSubCommand(new Top());
        addSubCommand(new Show());
    }

    static SkillDef skillOrError(CommandContext ctx, String name) {
        SkillDef def = SkillsCommand.find(name);
        if (def == null) {
            ctx.sendMessage(Message.raw("Unknown skill '" + name + "'.").color("#ff8080"));
        }
        return def;
    }

    static class AddXp extends CommandBase {
        private final RequiredArg<PlayerRef> player = withRequiredArg("player", "Player", ArgTypes.PLAYER_REF);
        private final RequiredArg<String> skill = withRequiredArg("skill", "Skill", ArgTypes.STRING);
        private final RequiredArg<Double> amount = withRequiredArg("amount", "XP", ArgTypes.DOUBLE);

        AddXp() {
            super("addxp", "Give a player skill XP");
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            SkillDef def = skillOrError(ctx, ctx.get(skill));
            PlayerRef p = ctx.get(player);
            if (def == null || p == null) {
                return;
            }
            double added = HytaleMMO.get().service().addXpRaw(p.getUuid(), def.id(), ctx.get(amount), XpSource.COMMAND, "command");
            ctx.sendMessage(Message.raw("Gave " + Math.round(added) + " " + def.name() + " XP to " + p.getUsername() + "."));
        }
    }

    static class SetLevel extends CommandBase {
        private final RequiredArg<PlayerRef> player = withRequiredArg("player", "Player", ArgTypes.PLAYER_REF);
        private final RequiredArg<String> skill = withRequiredArg("skill", "Skill", ArgTypes.STRING);
        private final RequiredArg<Integer> level = withRequiredArg("level", "Level", ArgTypes.INTEGER);

        SetLevel() {
            super("setlevel", "Set a player's skill level");
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            SkillDef def = skillOrError(ctx, ctx.get(skill));
            PlayerRef p = ctx.get(player);
            if (def == null || p == null) {
                return;
            }
            HytaleMMO.get().service().setLevel(p.getUuid(), def.id(), ctx.get(level));
            ctx.sendMessage(Message.raw("Set " + p.getUsername() + "'s " + def.name() + " to level "
                + HytaleMMO.get().service().getLevel(p.getUuid(), def.id()) + "."));
        }
    }

    static class Reset extends CommandBase {
        private final RequiredArg<PlayerRef> player = withRequiredArg("player", "Player", ArgTypes.PLAYER_REF);
        private final RequiredArg<String> skill = withRequiredArg("skill", "Skill", ArgTypes.STRING);

        Reset() {
            super("reset", "Reset a player's skill to level 1");
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            SkillDef def = skillOrError(ctx, ctx.get(skill));
            PlayerRef p = ctx.get(player);
            if (def == null || p == null) {
                return;
            }
            HytaleMMO.get().service().resetSkill(p.getUuid(), def.id());
            ctx.sendMessage(Message.raw("Reset " + p.getUsername() + "'s " + def.name() + "."));
        }
    }

    static class XpEvent extends CommandBase {
        private final RequiredArg<Double> mult = withRequiredArg("multiplier", "XP multiplier, e.g. 2", ArgTypes.DOUBLE);
        private final RequiredArg<Integer> minutes = withRequiredArg("minutes", "How long", ArgTypes.INTEGER);

        XpEvent() {
            super("xpevent", "Start a server-wide XP multiplier event");
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            SkillService s = HytaleMMO.get().service();
            s.startXpEvent(ctx.get(mult), ctx.get(minutes));
            Message msg = Message.raw("[Skills] ").color("#f5c542").insert(Message.raw(
                "x" + SkillService.fmt(ctx.get(mult)) + " XP for the next " + ctx.get(minutes) + " minutes!").color("#ffffff"));
            for (PlayerRef p : s.onlinePlayers().values()) {
                p.sendMessage(msg);
            }
            ctx.sendMessage(Message.raw("XP event started."));
        }
    }

    static class Reload extends CommandBase {
        Reload() {
            super("reload", "Reload config.json");
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            HytaleMMO.get().reloadConfig();
            ctx.sendMessage(Message.raw("HytaleMMO config reloaded."));
        }
    }

    static class Show extends CommandBase {
        private final RequiredArg<PlayerRef> player = withRequiredArg("player", "Player", ArgTypes.PLAYER_REF);

        Show() {
            super("show", "Show another player's skills");
            requireNoPermission();
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            PlayerRef p = ctx.get(player);
            if (p != null) {
                ctx.sendMessage(Message.raw(p.getUsername() + ":").color("#f5c542"));
                SkillsCommand.showAll(ctx, HytaleMMO.get().service(), p.getUuid());
            }
        }
    }

    static class Top extends CommandBase {
        private final RequiredArg<String> skill = withRequiredArg("skill", "Skill or 'total'", ArgTypes.STRING);

        Top() {
            super("top", "Leaderboard for a skill");
            requireNoPermission();
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            SkillService s = HytaleMMO.get().service();
            String name = ctx.get(skill);
            boolean total = name.equalsIgnoreCase("total");
            SkillDef def = total ? null : skillOrError(ctx, name);
            if (!total && def == null) {
                return;
            }
            List<PlayerSkills> all = s.storage().allKnown();
            Comparator<PlayerSkills> cmp = total
                ? Comparator.comparingInt(d -> s.getTotalLevel(d.uuid))
                : Comparator.comparingDouble(d -> d.getXp(def.id()));
            all.sort(cmp.reversed());
            ctx.sendMessage(Message.raw("=== Top " + (total ? "total level" : def.name()) + " ===").color("#f5c542"));
            for (int i = 0; i < Math.min(10, all.size()); i++) {
                PlayerSkills d = all.get(i);
                String value = total ? Integer.toString(s.getTotalLevel(d.uuid))
                    : s.curve().levelForXp(d.getXp(def.id())) + " (" + Math.round(d.getXp(def.id())) + " XP)";
                String nm = d.lastName == null || d.lastName.isEmpty() ? d.uuid.toString().substring(0, 8) : d.lastName;
                ctx.sendMessage(Message.raw((i + 1) + ". " + nm + " - " + value));
            }
        }
    }
}
