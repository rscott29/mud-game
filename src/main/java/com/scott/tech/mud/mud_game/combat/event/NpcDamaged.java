package com.scott.tech.mud.mud_game.combat.event;

import com.scott.tech.mud.mud_game.session.GameSession;

/** A player dealt positive damage to a spawned NPC through any combat action. */
public record NpcDamaged(GameSession attacker, String npcId, boolean defeated) {}
