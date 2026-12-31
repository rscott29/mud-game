package com.scott.tech.mud.mud_game.command.quest;

import com.scott.tech.mud.mud_game.command.core.CommandResult;
import com.scott.tech.mud.mud_game.command.core.GameCommand;
import com.scott.tech.mud.mud_game.config.Messages;
import com.scott.tech.mud.mud_game.dto.GameResponse;
import com.scott.tech.mud.mud_game.model.Item;
import com.scott.tech.mud.mud_game.model.Player;
import com.scott.tech.mud.mud_game.model.Room;
import com.scott.tech.mud.mud_game.quest.DefendObjectiveRuntimeService;
import com.scott.tech.mud.mud_game.quest.Quest;
import com.scott.tech.mud.mud_game.quest.QuestPresentation;
import com.scott.tech.mud.mud_game.quest.QuestService;
import com.scott.tech.mud.mud_game.session.GameSession;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public record BoardCommand(List<String> args, QuestService quests,
                           DefendObjectiveRuntimeService defense) implements GameCommand {
    /** Any item referenced as a quest giver is a board. Multiple boards share the room's numbering. */
    public static boolean isPresent(Room room, QuestService quests) {
        return room != null && room.getItems().stream()
                .anyMatch(item -> !quests.getQuestsForGiver(item.getId()).isEmpty());
    }

    @Override
    public CommandResult execute(GameSession session) {
        Room room = session.getCurrentRoom();
        if (room == null) return error("quest.board.away");
        List<Item> boards = room.getItems().stream()
                .filter(item -> !quests.getQuestsForGiver(item.getId()).isEmpty()).toList();
        if (boards.isEmpty()) return error("quest.board.away");

        // Number all postings, including locked and completed ones, so accepting a job
        // never changes the meaning of a link in the player's terminal history.
        List<Quest> notices = boards.stream().map(item -> item.getId()).distinct()
                .flatMap(id -> quests.getQuestsForGiver(id).stream())
                .sorted(Comparator.comparingInt((Quest quest) -> quest.recommendedLevel()).thenComparing(quest -> quest.id()))
                .toList();
        if (notices.isEmpty()) return error("quest.board.empty");

        String action = args.isEmpty() ? "list" : args.getFirst().toLowerCase(Locale.ROOT);
        if (action.equals("list") && args.size() <= 1) {
            String names = boards.stream().map(item -> item.getName()).distinct().collect(Collectors.joining(", "));
            StringBuilder html = new StringBuilder("<div class='quest-list-header'>")
                    .append(Messages.fmt("quest.board.header", "room", room.getName(), "boards", names))
                    .append("</div>");
            for (int i = 0; i < notices.size(); i++) {
                html.append(renderNotice(session.getPlayer(), notices.get(i), i + 1, false));
            }
            if (notices.stream().anyMatch(quest -> quest.daily())) {
                html.append("<div class='quest-hint'>").append(Messages.get("quest.board.daily")).append("</div>");
            }
            return CommandResult.of(GameResponse.narrative(html.toString()));
        }
        if (args.size() != 2 || !(action.equals("read") || action.equals("accept"))) {
            return error("quest.board.usage");
        }

        int number;
        try {
            number = Integer.parseInt(args.get(1));
        } catch (NumberFormatException e) {
            return error("quest.board.usage");
        }
        if (number < 1 || number > notices.size()) return error("quest.board.missing");
        Quest quest = notices.get(number - 1);
        if (action.equals("accept")) {
            return AcceptCommand.startQuest(session, quest, quests, defense);
        }
        return CommandResult.of(GameResponse.narrative(renderNotice(session.getPlayer(), quest, number, true)));
    }

    private String renderNotice(Player player, Quest quest, int number, boolean details) {
        QuestService.Availability status = quests.availability(player, quest);
        String label = switch (status) {
            case AVAILABLE -> "Available";
            case ACTIVE -> "Active";
            case COMPLETED -> quest.daily() ? "Completed today" : "Completed";
            case LOCKED -> "Locked";
        };
        StringBuilder html = new StringBuilder("<div class='quest-offer'><strong>[")
                .append(number).append("] ").append(quest.name()).append("</strong>")
                .append("<small>").append(quest.daily() ? "Daily · " : "").append(label)
                .append(" · ").append(quest.rewards().xp()).append(" XP · ")
                .append(quest.rewards().gold()).append(" gold</small>")
                .append(QuestPresentation.buildMetaBadges(quest, player.getLevel()));

        if (details) {
            html.append("<div class='quest-entry-description'>").append(quest.description()).append("</div>");
            if (status == QuestService.Availability.ACTIVE) {
                quests.getActiveQuestInfo(player).stream()
                        .filter(info -> info.id().equals(quest.id()))
                        .findFirst()
                        .ifPresent(info -> html.append("<div class='quest-entry-objective'><strong>Next step</strong> ")
                                .append(info.currentObjective()).append("</div>"));
            } else {
                html.append("<ol>");
                quest.objectives().forEach(obj -> html.append("<li>").append(obj.description()).append("</li>"));
                html.append("</ol>");
            }
        }
        if (status == QuestService.Availability.LOCKED) {
            html.append("<small>").append(quests.getPrerequisiteMessage(player, quest)).append("</small>");
        }
        html.append("<div class='quest-meta'>");
        if (!details) html.append("<code>board read ").append(number).append("</code>");
        if (status == QuestService.Availability.AVAILABLE) {
            html.append("<code>board accept ").append(number).append("</code>");
        }
        if (details) html.append("<code>board</code>");
        return html.append("</div></div>").toString();
    }

    private static CommandResult error(String key) {
        return CommandResult.of(GameResponse.error(Messages.get(key)));
    }
}
