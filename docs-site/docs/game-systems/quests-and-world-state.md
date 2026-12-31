---
sidebar_position: 2
title: Quests And World State
---

# Quests and world state

The examples below use the bundled fantasy world. The [world authoring guide](../content/world-data.md) explains how to change the locations, quests, enemies and rewards.

## Daily jobs at Town Hall

Go north from Town Square to Town Hall and type `board` or click the board link in the room description. The board lists all jobs, including ones you have already finished or have yet to unlock.

| Command | What it does |
| --- | --- |
| `board` | Show the notices, rewards and your eligibility for each job |
| `board read 1` | Read the first job and see its objectives or your next step |
| `board accept 1` | Take the first job |
| `quest` | Check your progress from any room |

Start with **A Bed for the Night**. Head south to Town Square, west to the inn, then up to the loft. Go back down and use `talk mira` to collect 12 XP and 10 gold.

**A Fresh Lead** pays 15 XP and 20 gold for a coil of Travel Rope. You can buy one for 8 gold at the General Store with `buy rope`. Use `give rope to elsie` at the South Stable to hand it over.

**Forest Patrol** opens at level 2 after you complete Clerk Elin's **Road Report**. Check the Abandoned House, follow the tracks to the Forest Edge and report back to Elin for 25 XP and 20 gold.

Each character can finish each daily job once per UTC day. Unfinished work stays in the journal at midnight. If you take a job on Monday and finish on Tuesday, you can take it again on Wednesday at 00:00 UTC.

### Adding a notice

In `quests.json`, set the giver to the ID of an item placed in the room. The bundled Town Hall uses `"giver": "item_town_notice_board"`. Set `"daily": true` to allow daily repeats. Quests default to one completion. The board orders notices by recommended level and then quest ID, so a player's progress never changes the numbering.

The player profile and reconnect cache store the last UTC completion day for each daily job separately from lifetime completions. This keeps prerequisites satisfied when a quest becomes available again. The admin command `resetquest` clears both records and any active progress.

## Bandit raid at the East Gate

Gatewarden Holt calls for help about a minute after the first player enters the world. Up to five defenders have eight minutes to defeat three bandits. Type `event` from any room to check the timer, open places and remaining raiders.

1. Use `event join` before you attack. From Town Square, go north to Town Hall, west to the Barracks Yard and north to the East Gate.
2. Use `attack raider` to fight. Target the next raider when one falls. A damaging spell also counts toward your contribution.
3. Land at least one hit and stay alive at the gate until Holt announces victory. Each qualifying defender earns **50 XP, 30 gold and 25 Town reputation**. Anyone can land the final blow.

Use `event leave` to give up your place and reward. If time runs out, the surviving bandits flee and nobody earns the reward. The next raid can start 20 minutes after the last one ends, while players are online. A god can use `event start` to call a raid early.

### Town reputation

After your first successful defense, use `talk holt` at the gate. Holt remembers your help. Use `reputation` or `rep` anywhere to check your standing.

Four successful defenses bring you to **Friendly** at 100 points. Merchants then give you a 5% discount. Prices round down to whole gold, with a minimum of one gold for paid items. For example, Travel Rope drops from 8 gold to 7. The shop shows the price you'll pay.

Reputation survives reconnects and server restarts. An active raid ends if the server restarts.

## Common quest-side effects

The current quest flow can trigger changes such as:

- completing objectives on room entry
- revealing hidden exits
- updating NPC descriptions or dialogue
- starting or stopping NPC following behavior
- granting items, XP, or gold rewards

## Why room entry matters

Movement is not just navigation. Moving into a room can also:

- advance a visit-based objective
- change which exits are visible
- append quest narrative to the room output
- update player inventory or follower state

This is one reason the move path has grown into a meaningful integration point.

## Runtime vs data

Quest definitions should remain data-driven where possible, but runtime services still coordinate:

- objective progression
- encounter state
- follower changes
- world mutations that cannot be represented as static room data alone

## Documentation goal

This section should eventually expand into a more complete quest-authoring reference. For now, it exists to capture the fact that room movement, objective runtime services, and world-state changes are all linked and should be changed together when quest behavior evolves.
