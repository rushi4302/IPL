package com.ipl.analytics.dto;

public record WinPredictionRequest(
        String battingTeam,
        String bowlingTeam,
        String city,
        int target,
        int score,
        double overs,
        int wickets
) {
}
