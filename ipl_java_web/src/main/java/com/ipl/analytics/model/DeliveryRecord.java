package com.ipl.analytics.model;

public record DeliveryRecord(
        int matchId,
        int inning,
        int over,
        int ball,
        String batter,
        String bowler,
        String battingTeam,
        String bowlingTeam,
        int batsmanRuns,
        int totalRuns,
        int wideRuns,
        int noBallRuns,
        int byeRuns,
        int legByeRuns,
        int penaltyRuns,
        int isWicket,
        String playerDismissed,
        String dismissalKind,
        String fielder
) {
}
