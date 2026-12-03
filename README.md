# HytaleMMO

RuneScape-style "earn by doing" skills for Hytale servers. Every skill levels from 1 to 999 by doing the thing, and every level makes you a little better at it. No gear is locked behind levels.

Built for Hytale server 0.7.x (Java 25).

## Skills

| Category | Skills | Level bonus (at 999) |
|---|---|---|
| Combat | Swords, Longswords, Axes, Maces, Daggers, Polearms, Archery, Magic, Unarmed | +75% damage with that weapon type (daggers 65%, unarmed 150%) |
| | Defence | -40% damage while blocking |
| | Vitality | +100 max health |
| Gathering | Mining, Woodcutting, Excavation | +75% gathering speed |
| | Farming, Foraging, Fishing | +10% chance for bonus drops |
| Artisan | Smithing, Carpentry, Cooking, Alchemy, Tailoring, Arcana | +10% chance for double output |
| Movement | Agility | +100% movement speed (double speed at 999) |
| | Swimming | +100% breath |
| | Acrobatics | -60% fall damage |
| Companion | Taming | +50% companion damage |
| | Husbandry | +10% chance for bonus animal produce |

Every skill also has perks that unlock at set levels. Weapon skills share Critical Strike and each has its own perk (lifesteal, execute, berserk, flurry and so on). Acrobatics gives a double jump at level 50 (press crouch in mid-air), a triple jump at 400 and a quadruple jump at 800. Use `/skills <name>` in game to see them all.

Pacing is relaxed: roughly 300 hours of play per skill to reach 999. The curve is set in `config.json`.

## How XP is earned

- **Combat:** dealing damage with a weapon trains its skill. Taking hits trains Vitality, and blocking trains Defence.
- **Gathering:** breaking ores, logs, soil, ripe crops and wild plants. Blocks you placed yourself give no XP.
- **Crafting:** any crafting bench. The bench decides the skill, for example the anvil trains Smithing.
- **Movement:** sprinting and running (Agility), swimming, and fall damage (Acrobatics).
- **Fishing:** catches from Anglers Almanac. Rarer fish give more XP.
- **Taming and Husbandry:** taming, feeding, breeding, harvesting and companion fights from Alec's Tamework and Animal Husbandry.
- **Stations:** RpgStations work cycles, for example the sawmill trains Carpentry and the disenchanting table trains Arcana.

## Commands

| Command | Who | What |
|---|---|---|
| `/skills [skill]` | everyone | Your levels, or one skill's bonus and perks |
| `/mmo top <skill\|total>` | everyone | Leaderboard |
| `/mmo show <player>` | everyone | Another player's levels |
| `/mmo addxp <player> <skill> <xp>` | admins | Give XP |
| `/mmo setlevel <player> <skill> <level>` | admins | Set a level |
| `/mmo reset <player> <skill>` | admins | Reset a skill |
| `/mmo xpevent <multiplier> <minutes>` | admins | Server-wide XP boost |
| `/mmo reload` | admins | Reload `config.json` |

## Configuration

`mods/saib0002_HytaleMMO/config.json` is written on first start. You can change the following:

- the XP curve and global or per-skill XP multipliers;
- the bonus each skill reaches at 999;
- block XP rules (glob patterns like `Ore_Iron*`);
- which crafting bench trains which skill;
- weapon classification overrides;
- XP for fishing, taming and stations.

Set `debugBlockIds` to `true` to log the id of every block players break. This helps when writing rules for modded blocks.

## For other mods

Add HytaleMMO as an optional dependency (`"saib0002:HytaleMMO": "*"`) and call the static API:

```java
import com.saib.hytalemmo.api.HytaleMMOApi;

if (HytaleMMOApi.isAvailable()) {
    HytaleMMOApi.grantXp(playerUuid, "fishing", 25, "MyMod");
    int level = HytaleMMOApi.getLevel(playerUuid, "mining");
    double bonusPct = HytaleMMOApi.getBonus(playerUuid, "swords");
}
```

You can also register your own skills with `HytaleMMOApi.registerSkill(...)`.

HytaleMMO posts these events on the server event bus:

- `XpGainEvent`: cancellable, and you can change the amount;
- `LevelUpEvent`;
- `PerkUnlockEvent`.

## Building

You need JDK 25 and Maven. The build compiles against your local `HytaleServer.jar`, and the optional mod jars (Anglers Almanac, Alec's Tamework, RpgStations) must be in your mods folder.

```
mvn package -Dhytale.server.jar=<path to HytaleServer.jar> -Dhytale.mods.dir=<path to Mods>
mvn package -Pdeploy   # also copies the jar into the mods folder
```

## Known limits

- **Attack speed can't be changed by a server mod yet.** Swing timing is predicted by the client from the weapon's assets. Weapon skills give more damage and perks instead.
- The double jump is server-driven, so with high ping it can feel slightly delayed.
