package com.scott.tech.mud.mud_game.command.registry;

import com.scott.tech.mud.mud_game.command.core.CommandResult;
import com.scott.tech.mud.mud_game.command.quest.AcceptCommand;
import com.scott.tech.mud.mud_game.command.quest.BoardCommand;
import com.scott.tech.mud.mud_game.command.quest.GiveCommand;
import com.scott.tech.mud.mud_game.command.quest.QuestCommand;
import com.scott.tech.mud.mud_game.config.Messages;
import com.scott.tech.mud.mud_game.dto.GameResponse;

import java.util.List;

import static com.scott.tech.mud.mud_game.command.registry.CommandCategory.INTERACTION;

final class QuestCommandDefinitions {

    private QuestCommandDefinitions() {
    }

    static void addTo(List<CommandDefinition> commands) {
        commands.add(CommandDefinition.builder(CommandRegistry.QUEST)
                .aliases("quest", "quests", "journal", "log", "questlog")
                .category(INTERACTION)
                .usage("quest")
                .description("View your active quests")
                .creator(ctx -> new QuestCommand(ctx.deps().questService()))
                .build());

        commands.add(CommandDefinition.builder(CommandRegistry.EVENT)
                .aliases("event", "events")
                .category(INTERACTION)
                .usage("event [join|leave|status]")
                .description("Check the next world event or join an active defense")
                .creator(ctx -> session -> ctx.deps().worldEventService().command(session, ctx.joinedArgs()))
                .build());

        commands.add(CommandDefinition.builder(CommandRegistry.REPUTATION)
                .aliases("reputation", "rep")
                .category(INTERACTION)
                .usage("reputation")
                .description("Check reputation and merchant discounts")
                .creator(ctx -> session -> {
                    var rules = session.reputationRules();
                    return CommandResult.of(GameResponse.narrative(rules == null
                            ? Messages.get("reputation.disabled")
                            : rules.summary(session.getPlayer().getReputation())));
                })
                .build());

        commands.add(CommandDefinition.builder(CommandRegistry.BOARD)
                .aliases("board", "noticeboard")
                .category(INTERACTION)
                .usage("board [read|accept number]")
                .description("Browse, read or accept jobs on a nearby notice board")
                .creator(ctx -> new BoardCommand(ctx.args(), ctx.deps().questService(),
                        ctx.deps().defendObjectiveRuntimeService()))
                .build());

        commands.add(CommandDefinition.builder(CommandRegistry.ACCEPT)
                .aliases("accept", "start")
                .category(INTERACTION)
                .usage("accept [quest/npc]")
                .description("Accept a quest from an NPC")
                .creator(ctx -> new AcceptCommand(
                        ctx.hasNoArgs() ? null : ctx.joinedArgs(),
                        ctx.deps().questService(),
                        ctx.deps().defendObjectiveRuntimeService()
                ))
                .build());

        commands.add(CommandDefinition.builder(CommandRegistry.GIVE)
                .aliases("give", "hand", "offer", "present")
                .category(INTERACTION)
                .usage("give <item> to <npc>")
                .description("Give an item to an NPC")
                .creator(ctx -> new GiveCommand(
                        ctx.hasNoArgs() ? null : ctx.joinedArgs(),
                        ctx.deps().questService(),
                        ctx.deps().levelingService(),
                        ctx.deps().worldService()
                ))
                .build());
    }
}
