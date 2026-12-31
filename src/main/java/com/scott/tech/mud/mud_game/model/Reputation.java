package com.scott.tech.mud.mud_game.model;

import com.scott.tech.mud.mud_game.config.Messages;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** A world's reputation scale, including optional dialogue and merchant benefits. */
public record Reputation(String name, List<Rank> ranks, List<Greeting> greetings, List<String> merchantIds) {
    public record Rank(int points, String name, int discountPercent) {}
    public record Greeting(String npcId, int points, String text) {}

    public Reputation {
        ranks = ranks == null ? List.of() : List.copyOf(ranks);
        greetings = greetings == null ? List.of() : List.copyOf(greetings);
        merchantIds = merchantIds == null ? List.of() : List.copyOf(merchantIds);
    }

    public Rank rank(int points) {
        return ranks.stream().filter(rank -> rank.points() <= points)
                .max(Comparator.comparingInt(rank -> rank.points())).orElseThrow();
    }

    public int discount(int points, String merchantId) {
        if (!merchantIds.isEmpty() && !merchantIds.contains(merchantId)) return 0;
        return rank(points).discountPercent();
    }

    public Optional<String> greeting(String npcId, int points) {
        return greetings.stream().filter(g -> g.npcId().equals(npcId) && points >= g.points())
                .max(Comparator.comparingInt(greeting -> greeting.points())).map(greeting -> greeting.text());
    }

    public String summary(int points) {
        Rank current = rank(points);
        String text = Messages.fmt("reputation.standing", "name", name, "rank", current.name(),
                "points", Integer.toString(points));
        if (current.discountPercent() > 0) {
            text += "<br>" + Messages.fmt("reputation.discount", "percent", Integer.toString(current.discountPercent()));
        }
        for (Rank next : ranks) {
            if (next.points() > points) {
                text += "<br>" + Messages.fmt("reputation.next", "remaining", Integer.toString(next.points() - points),
                        "rank", next.name());
                if (next.discountPercent() > current.discountPercent()) {
                    text += " " + Messages.fmt("reputation.discount", "percent", Integer.toString(next.discountPercent()));
                }
                break;
            }
        }
        return text;
    }
}
