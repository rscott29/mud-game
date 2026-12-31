---
sidebar_position: 5
title: World Loading And Runtime State
---

# World loading and runtime state

The engine owns reusable rules and runtime state. The selected world owns its locations, NPCs, quests, dialogue, event definitions and balance. A world author should be able to replace the setting using the [world files](../content/world-data.md) with the same server and browser build.

```mermaid
flowchart TD
	A[world/*.json] --> B[WorldLoader]
	B --> C[Load rooms]
	B --> D[Load NPCs]
	B --> E[Load items]
	C --> F[Validate world graph]
	D --> F
	E --> F
	F --> G{Valid?}
	G -->|No| H[Fail startup]
	G -->|Yes| I[Build WorldLoadResult]
	I --> J[WorldService]
	J --> K[In-memory world state]
	K --> L[Runtime overlays]
	L --> M[NPC positions and scene changes]
```

## Main entry points

- `WorldFiles` resolves resources from the external folder selected by `MUD_WORLD_DIR` or the bundled `src/main/resources/world/` directory.
- `WorldLoader` resolves rooms, NPCs and items, then checks optional activity definitions against those registries.
- `WorldService` exposes the loaded definitions and manages runtime state.
- `WorldEventService` creates temporary enemies, tracks participation and grants the rewards in the active definition.
- `Messages` overlays the selected world's wording on shared engine strings.

## Load pipeline

At startup, `WorldService` calls `WorldLoader.load()` and receives a `WorldLoadResult` containing:

- rooms
- NPC registry
- item registry
- NPC give-interaction definitions
- NPC room index
- start room id
- default recall room id

That load is fail-fast. Invalid references should stop the server rather than allowing a partially valid world.

## What gets validated

The loader currently checks more than just JSON syntax.

Examples include:

- duplicate room or NPC ids
- exits and hidden exits pointing to missing rooms
- missing start room or invalid recall configuration
- room references to unknown NPC or item ids
- invalid NPC combat configuration
- item and NPC give-interaction references that do not resolve

This is an important design choice: world data is treated as structured runtime configuration, not as loose content.

## Static data vs mutable runtime overlays

The loaded world is not perfectly static after startup.

`WorldService` also owns mutable runtime structures such as:

- live NPC registry state
- NPC room index
- scene overrides and scheduled scene resets
- persisted NPC positions

So there are really two layers:

- resource-backed definitions loaded from JSON
- runtime overlays that reflect the current live world

That distinction matters whenever a feature changes room content, NPC placement, or quest-driven world presentation.

## Documentation rule of thumb

If a behavior is meant to be authored by designers or changed without Java edits, it should be documented as part of the world-data contract.

If a behavior depends on runtime overlays, scheduled resets, or live service coordination, it should be documented as a backend runtime rule and not described as if it were purely static JSON.