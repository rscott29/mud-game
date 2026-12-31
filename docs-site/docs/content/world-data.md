---
sidebar_position: 1
title: Build a world
---

# Build a world

The engine runs the rules. A world supplies the places, characters, encounters, dialogue and rewards. You can change those files and restart the same server without compiling Java or rebuilding the browser client.

## Start with a working world

Copy one of these folders and edit the copy.

| Folder | What you get |
| --- | --- |
| `examples/relay-station/` | Two rooms, a dispatch terminal, a merchant, a pilot class and two drone emergencies |
| `src/main/resources/world/` | The bundled fantasy world, including its quests, combat tables and town defense |

Set **`MUD_WORLD_DIR`** to the folder containing `rooms.json`. Leave it unset to play the bundled world. The Java option `-Dmud.world.dir=/path/to/world` takes precedence over the environment variable.

Each running server hosts one world. **Use a separate database and working directory for each independent world.** Selecting a folder changes the content loaded by the server. It leaves the database connection and the local player cache at `target/player-state-cache.json` unchanged. Reusing those saves can import characters, items or NPC positions from a different world.

With the database configured for the example and a built server JAR, run this from the example server's working directory. Replace both paths with yours.

```sh
MUD_WORLD_DIR=/path/to/examples/relay-station java -jar /path/to/mud-game.jar
```

In Relay Station, create a pilot and type `board` at Dock Seven. When the emergency starts, type `event join`, `go east` and `attack drone`. Return west and try `talk pax` and `shop`. Change the first defense's gold reward in `activities.json`, restart the server and repeat the encounter to see the change.

## Choose the right file

| To change | Edit |
| --- | --- |
| Starting location, exits, shops and item placement | `rooms.json` |
| Characters, dialogue, combat targets and patrols | `npcs.json` |
| Objects, keywords, equipment and consumables | `items.json` |
| Missions, prerequisites, rewards and notice boards | `quests.json` |
| Shared defenses, reputation, greetings and discounts | `activities.json` |
| Atmospheric events and social commands | `ambient-events.json` and `social-actions.json` |
| Character creation and advancement | `character-options.json`, `class-stats.json`, `experience-tables.json` and `skills.json` |
| Browser title, icon, login banner and death settings | `global-settings.json` and `auth-ui.json` |
| World-specific wording and the writing style for optional AI text polishing | `messages.json` |

Keep file names as shown. Asset paths like `world/beacon.svg` refer to `beacon.svg` inside the selected folder. Keep IDs stable once players have saves. Display names and descriptions can change independently. Start with a complete folder and use `[]` for an empty quest list.

The engine supplies common text in `src/main/resources/messages.json`. A world's optional `messages.json` overrides just the keys it needs. Keep placeholders such as `{player}` intact. The `world.style` key sets the tone for optional text polishing.

## Post a job

Create an item in `items.json`, place its ID in the room's `itemIds` and use the same ID as a quest's `giver`. The `board` command combines jobs from all such items in the room. The heading uses the room and item names. Set `daily` to `true` for repeatable work.

In a give objective's `onComplete.relocateItem`, an optional `description` changes the relocated object's appearance. The original item template stays unchanged.

## Schedule defenses

The optional `activities.json` file contains a `defenses` list and an optional `reputation` scale. Omit the file to disable both. The server starts the first defense after `initialDelaySeconds` with players online. It runs one encounter at a time in list order and loops back to the beginning. An empty list disables scheduling.

| Defense fields | Meaning |
| --- | --- |
| `name`, `call`, `directions` | Event title, invitation and optional travel hint |
| `roomId`, `enemyId`, `attackKeyword` | Existing room, combat-enabled NPC template and one of its keywords. Use a single word with letters, digits, underscores or hyphens for the clickable attack. |
| `enemyCount`, `capacity` | Number of enemies and maximum enrolled defenders. Both must be positive. |
| `durationSeconds`, `cooldownSeconds` | Time to win and delay before the next encounter |
| `warningSeconds`, `warning` | Remaining time at which to send a reminder and the text to display. Omit both to skip the reminder. |
| `victory`, `failure` | Announcements for either outcome |
| `rewards` | Nonnegative `xp`, `gold` and `reputation` amounts for each qualifying defender |

Players must join, damage an event enemy and be alive in the event room at victory. Set the enemy's own XP and gold rewards to zero if all rewards should come from the event. Event enemies disappear after victory, timeout or restart.

## Define reputation

Each world currently has one reputation score per character. Its `name` appears in the event rewards and the `rep` command. Define `ranks` in increasing order, beginning at zero points. Each rank has `points`, a `name` and an optional `discountPercent` from 0 to 99. Prices round down to whole gold, with a minimum of one for paid items.

Use `merchantIds` to restrict discounts to certain NPCs. An omitted or empty list includes all merchants. A greeting names an `npcId`, a minimum number of `points` and the `text` to show. The highest qualifying greeting for that NPC wins. Normal dialogue applies when none qualifies.

If startup reports an invalid activity, check the reported field against the IDs in the same folder. For example, `defenses[0].roomId` refers to the first defense's room.

## Extending the engine

New worlds can reuse the mechanics the engine exposes. A new kind of objective or combat effect still needs engine support. Some older special attacks are still tied to the original combat classes. When adding a mechanic, put its reusable behavior in the engine and its examples, names, references, wording and balance in world files. Test it in a second world with different IDs and with the optional feature absent.
