package com.ipl.analytics.dto;

public record ScorePredictionRequest(
        String battingTeam,
        String bowlingTeam,
        String city,
        int currentScore,
        double overs,
        int wickets
) {
}
