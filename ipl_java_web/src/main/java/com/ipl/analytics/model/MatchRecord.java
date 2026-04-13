package com.ipl.analytics.model;

import java.time.LocalDate;

public record MatchRecord(
        int id,
        String season,
        LocalDate date,
        String team1,
        String team2,
        String winner,
        String tossWinner,
        String tossDecision,
        String city,
        String venue,
        int winByRuns,
        int winByWickets
) {
}
