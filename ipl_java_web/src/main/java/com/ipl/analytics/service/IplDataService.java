package com.ipl.analytics.service;

import com.ipl.analytics.dto.ScorePredictionRequest;
import com.ipl.analytics.dto.WinPredictionRequest;
import com.ipl.analytics.model.DeliveryRecord;
import com.ipl.analytics.model.MatchRecord;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class IplDataService {

    private static final Map<String, String> TEAM_NAME_MAP = Map.ofEntries(
            Map.entry("Delhi Daredevils", "Delhi Capitals"),
            Map.entry("Rising Pune Supergiant", "Rising Pune Supergiants"),
            Map.entry("Royal Challengers Bangalore", "Royal Challengers Bengaluru"),
            Map.entry("Kings XI Punjab", "Punjab Kings"),
            Map.entry("Deccan Chargers", "Sunrisers Hyderabad"),
            Map.entry("Pune Warriors", "Rising Pune Supergiants"),
            Map.entry("Gujarat Lions", "Gujarat Titans"),
            Map.entry("RCB", "Royal Challengers Bengaluru"),
            Map.entry("CSK", "Chennai Super Kings"),
            Map.entry("MI", "Mumbai Indians"),
            Map.entry("KKR", "Kolkata Knight Riders"),
            Map.entry("SRH", "Sunrisers Hyderabad"),
            Map.entry("RR", "Rajasthan Royals"),
            Map.entry("DC", "Delhi Capitals"),
            Map.entry("GT", "Gujarat Titans"),
            Map.entry("PBKS", "Punjab Kings"),
            Map.entry("LSG", "Lucknow Super Giants")
    );

    private final List<MatchRecord> matches = new ArrayList<>();
    private final List<DeliveryRecord> deliveries = new ArrayList<>();

    private final Map<Integer, MatchRecord> matchById = new HashMap<>();
    private final Map<Integer, List<DeliveryRecord>> deliveriesByMatch = new HashMap<>();

    private final Set<String> teams = new LinkedHashSet<>();
    private final Set<String> cities = new LinkedHashSet<>();
    private final Set<String> players = new LinkedHashSet<>();

    private final Map<String, Double> teamWinRate = new HashMap<>();
    private final Map<String, Long> centuryCountByPlayer = new HashMap<>();
    private final Map<String, Double> cityFirstInningsAvg = new HashMap<>();
    private final Map<String, Double> teamFirstInningsAvg = new HashMap<>();

    public IplDataService(
            @Value("${ipl.data.matches-path:../ipl_analysis_code/matches.csv}") String matchesPathConfig,
            @Value("${ipl.data.deliveries-path:../ipl_analysis_code/deliveries.csv}") String deliveriesPathConfig,
            @Value("${ipl.data.matches-2025-path:../ipl_analysis_code/matches2025.csv}") String matches2025PathConfig,
            @Value("${ipl.data.deliveries-2025-path:../ipl_analysis_code/deliveries2025.csv}") String deliveries2025PathConfig
    ) {
        Path matchesPath = resolveDataPath(matchesPathConfig, "ipl_analysis_code/matches.csv");
        Path deliveriesPath = resolveDataPath(deliveriesPathConfig, "ipl_analysis_code/deliveries.csv");
        Path matches2025Path = resolveOptionalDataPath(matches2025PathConfig, "ipl_analysis_code/matches2025.csv");
        Path deliveries2025Path = resolveOptionalDataPath(deliveries2025PathConfig, "ipl_analysis_code/deliveries2025.csv");

        try {
            loadMatches(matchesPath);
            loadDeliveries(deliveriesPath);
            if (matches2025Path != null) {
                loadMatches(matches2025Path);
            }
            if (deliveries2025Path != null) {
                loadDeliveries(deliveries2025Path);
            }
            buildIndexesAndStats();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load IPL data from CSV files", ex);
        }
    }

    public Map<String, Object> getDashboardSummary() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalMatches", matches.size());
        payload.put("totalTeams", teams.size());
        payload.put("totalPlayers", players.size());
        payload.put("totalSeasons", matches.stream().map(MatchRecord::season).filter(this::notBlank).collect(Collectors.toSet()).size());
        return payload;
    }

    public Map<String, Object> getMetaOptions() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("teams", teams.stream().sorted().toList());
        payload.put("cities", cities.stream().sorted().toList());
        payload.put("players", players.stream().sorted().toList());
        return payload;
    }

    public List<Map<String, Object>> getMatchList() {
        return matches.stream()
                .sorted(Comparator.comparing(MatchRecord::date, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(match -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    String dateLabel = match.date() == null ? "Unknown Date" : match.date().format(DateTimeFormatter.ISO_LOCAL_DATE);
                    item.put("id", match.id());
                    item.put("label", String.format("%s: %s vs %s (Winner: %s)", dateLabel, match.team1(), match.team2(), match.winner()));
                    return item;
                })
                .toList();
    }

    public Map<String, Object> getMatchScorecard(int matchId) {
        MatchRecord match = matchById.get(matchId);
        if (match == null) {
            return Map.of("error", "Match not found");
        }

        String team1 = defaultString(match.team1(), "Team 1");
        String team2 = defaultString(match.team2(), "Team 2");
        String tossWinner = defaultString(match.tossWinner(), team1);
        String tossDecision = defaultString(match.tossDecision(), "bat").toLowerCase(Locale.ROOT);

        String firstInningsTeam;
        String secondInningsTeam;
        if ("bat".equals(tossDecision)) {
            firstInningsTeam = tossWinner;
            secondInningsTeam = tossWinner.equals(team1) ? team2 : team1;
        } else {
            secondInningsTeam = tossWinner;
            firstInningsTeam = tossWinner.equals(team1) ? team2 : team1;
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", match.id());
        response.put("date", match.date());
        response.put("team1", team1);
        response.put("team2", team2);
        response.put("winner", match.winner());
        response.put("city", notBlank(match.city()) ? match.city() : match.venue());
        response.put("margin", getMatchMargin(match));
        response.put("innings1", buildInningsScorecard(matchId, 1, firstInningsTeam));
        response.put("innings2", buildInningsScorecard(matchId, 2, secondInningsTeam));

        return response;
    }

    public Map<String, Object> getPlayerAnalysis(String playerName) {
        if (!notBlank(playerName)) {
            return Map.of("error", "Player name is required");
        }

        List<DeliveryRecord> battingBalls = deliveries.stream()
                .filter(d -> playerName.equals(d.batter()))
                .toList();

        List<DeliveryRecord> bowlingBalls = deliveries.stream()
                .filter(d -> playerName.equals(d.bowler()))
                .toList();

        int runs = battingBalls.stream().mapToInt(DeliveryRecord::batsmanRuns).sum();
        int balls = battingBalls.size();
        double strikeRate = balls > 0 ? round2((runs * 100.0) / balls) : 0.0;

        int wickets = (int) bowlingBalls.stream().filter(d -> d.isWicket() == 1).count();
        int runsConceded = bowlingBalls.stream().mapToInt(DeliveryRecord::totalRuns).sum();
        double oversBowled = bowlingBalls.size() / 6.0;
        double economy = oversBowled > 0 ? round2(runsConceded / oversBowled) : 0.0;

        Map<String, long[]> phaseMap = new LinkedHashMap<>();
        phaseMap.put("Powerplay (1-6)", new long[]{0, 0});
        phaseMap.put("Middle (7-15)", new long[]{0, 0});
        phaseMap.put("Death (16-20)", new long[]{0, 0});

        for (DeliveryRecord d : battingBalls) {
            String phase = getPhase(d.over());
            long[] acc = phaseMap.get(phase);
            acc[0] += d.batsmanRuns();
            acc[1] += 1;
        }

        List<Map<String, Object>> phaseStats = phaseMap.entrySet().stream().map(entry -> {
            long runsInPhase = entry.getValue()[0];
            long ballsInPhase = entry.getValue()[1];
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("phase", entry.getKey());
            row.put("runs", runsInPhase);
            row.put("balls", ballsInPhase);
            row.put("strikeRate", ballsInPhase == 0 ? 0.0 : round2((runsInPhase * 100.0) / ballsInPhase));
            return row;
        }).toList();

        Map<String, Long> dismissals = battingBalls.stream()
                .filter(d -> playerName.equals(d.playerDismissed()))
                .collect(Collectors.groupingBy(DeliveryRecord::dismissalKind, Collectors.counting()));

        List<Map<String, Object>> dismissalDistribution = dismissals.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("type", entry.getKey());
                    row.put("count", entry.getValue());
                    return row;
                })
                .toList();

        Map<String, Integer> runsVsTeam = new HashMap<>();
        for (DeliveryRecord d : battingBalls) {
            runsVsTeam.merge(d.bowlingTeam(), d.batsmanRuns(), Integer::sum);
        }

        List<Map<String, Object>> topOpponents = runsVsTeam.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(10)
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("team", entry.getKey());
                    row.put("runs", entry.getValue());
                    return row;
                })
                .toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("player", playerName);
        response.put("runs", runs);
        response.put("balls", balls);
        response.put("strikeRate", strikeRate);
        response.put("centuries", centuryCountByPlayer.getOrDefault(playerName, 0L));
        response.put("wickets", wickets);
        response.put("economy", economy);
        response.put("phaseStats", phaseStats);
        response.put("dismissalDistribution", dismissalDistribution);
        response.put("runsVsTeam", topOpponents);

        return response;
    }

    public Map<String, Object> getTeamAnalysis(String teamName) {
        if (!notBlank(teamName)) {
            return Map.of("error", "Team name is required");
        }

        String normalizedTeam = normalizeTeam(teamName);

        long played = matches.stream().filter(m -> normalizedTeam.equals(m.team1()) || normalizedTeam.equals(m.team2())).count();
        long won = matches.stream().filter(m -> normalizedTeam.equals(m.winner())).count();
        double winPercentage = played > 0 ? round2((won * 100.0) / played) : 0.0;

        Map<String, Long> trophies = computeSeasonWinners().stream()
                .collect(Collectors.groupingBy(MatchRecord::winner, Collectors.counting()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("team", normalizedTeam);
        response.put("titles", trophies.getOrDefault(normalizedTeam, 0L));
        response.put("matchesPlayed", played);
        response.put("matchesWon", won);
        response.put("winPercentage", winPercentage);
        response.put("allTimeWinRate", round2(teamWinRate.getOrDefault(normalizedTeam, 0.0) * 100.0));
        return response;
    }

    public Map<String, Object> getLeagueOverview() {
        Map<String, Long> trophyCounts = computeSeasonWinners().stream()
                .collect(Collectors.groupingBy(MatchRecord::winner, Collectors.counting()));

        List<Map<String, Object>> trophies = trophyCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("team", entry.getKey());
                    row.put("trophies", entry.getValue());
                    return row;
                })
                .toList();

        Map<String, Long> wins = matches.stream()
                .filter(m -> notBlank(m.winner()) && !"No Result".equalsIgnoreCase(m.winner()))
                .collect(Collectors.groupingBy(MatchRecord::winner, Collectors.counting()));

        List<Map<String, Object>> totalWins = wins.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("team", entry.getKey());
                    row.put("wins", entry.getValue());
                    return row;
                })
                .toList();

        return Map.of(
                "trophies", trophies,
                "totalWins", totalWins
        );
    }

    public Map<String, Object> predictWin(WinPredictionRequest req) {
        if (req == null || !notBlank(req.battingTeam()) || !notBlank(req.bowlingTeam())) {
            return Map.of("error", "battingTeam and bowlingTeam are required");
        }

        int target = Math.max(req.target(), 1);
        int score = Math.max(req.score(), 0);
        int wickets = Math.min(Math.max(req.wickets(), 0), 10);
        double overs = clamp(req.overs(), 0.0, 20.0);

        int runsLeft = target - score;
        int ballsLeft = Math.max(0, 120 - (int) Math.floor(overs * 6));
        int wicketsRemaining = 10 - wickets;

        if (score >= target) {
            return Map.of(
                    "battingTeam", req.battingTeam(),
                    "bowlingTeam", req.bowlingTeam(),
                    "battingWinProbability", 1.0,
                    "bowlingWinProbability", 0.0,
                    "runsLeft", 0,
                    "ballsLeft", ballsLeft,
                    "crr", overs > 0 ? round2(score / overs) : 0.0,
                    "rrr", 0.0,
                    "summary", req.battingTeam() + " has already chased the target"
            );
        }

        if (wickets >= 10 || ballsLeft <= 0) {
            return Map.of(
                    "battingTeam", req.battingTeam(),
                    "bowlingTeam", req.bowlingTeam(),
                    "battingWinProbability", 0.0,
                    "bowlingWinProbability", 1.0,
                    "runsLeft", Math.max(runsLeft, 0),
                    "ballsLeft", ballsLeft,
                    "crr", overs > 0 ? round2(score / overs) : 0.0,
                    "rrr", 0.0,
                    "summary", req.bowlingTeam() + " is in winning position"
            );
        }

        double crr = overs > 0 ? score / overs : 0.0;
        double rrr = ballsLeft > 0 ? (runsLeft * 6.0) / ballsLeft : 0.0;

        double base = sigmoid(2.2
                - (rrr - crr) * 0.14
                - runsLeft * 0.018
                + wicketsRemaining * 0.09
                + ballsLeft * 0.009);

        double battingRate = teamWinRate.getOrDefault(normalizeTeam(req.battingTeam()), 0.5);
        double bowlingRate = teamWinRate.getOrDefault(normalizeTeam(req.bowlingTeam()), 0.5);
        double teamAdjustment = (battingRate - bowlingRate) * 0.18;

        double winProb = clamp(base + teamAdjustment, 0.02, 0.98);
        double loseProb = 1 - winProb;

        String likelyWinner = winProb >= loseProb ? req.battingTeam() : req.bowlingTeam();

        return Map.of(
                "battingTeam", req.battingTeam(),
                "bowlingTeam", req.bowlingTeam(),
                "battingWinProbability", round4(winProb),
                "bowlingWinProbability", round4(loseProb),
                "runsLeft", runsLeft,
                "ballsLeft", ballsLeft,
                "crr", round2(crr),
                "rrr", round2(rrr),
                "summary", "Likely winner: " + likelyWinner
        );
    }

    public Map<String, Object> predictScore(ScorePredictionRequest req) {
        if (req == null || !notBlank(req.battingTeam()) || !notBlank(req.bowlingTeam())) {
            return Map.of("error", "battingTeam and bowlingTeam are required");
        }

        int currentScore = Math.max(req.currentScore(), 0);
        double overs = clamp(req.overs(), 5.0, 19.9);
        int wickets = Math.min(Math.max(req.wickets(), 0), 9);
        int ballsLeft = Math.max(0, 120 - (int) Math.floor(overs * 6));

        double currentRate = currentScore / overs;
        double teamAvg = teamFirstInningsAvg.getOrDefault(normalizeTeam(req.battingTeam()), 170.0);
        double cityAvg = cityFirstInningsAvg.getOrDefault(req.city(), 170.0);

        double wicketFactor = Math.max(0.55, 1 - (wickets * 0.05));
        double projectionFromCurrent = currentScore + (ballsLeft / 6.0) * (currentRate * 1.1 + 7.0) * wicketFactor;
        double blendedProjection = projectionFromCurrent * 0.55 + cityAvg * 0.25 + teamAvg * 0.20;

        int predicted = (int) Math.round(clamp(blendedProjection, currentScore, 300.0));
        int lower = Math.max(currentScore, predicted - 12);
        int upper = Math.min(300, predicted + 12);

        return Map.of(
                "battingTeam", req.battingTeam(),
                "bowlingTeam", req.bowlingTeam(),
                "predictedScore", predicted,
                "lowerBound", lower,
                "upperBound", upper,
                "ballsLeft", ballsLeft,
                "currentRunRate", round2(currentRate)
        );
    }

    private Map<String, Object> buildInningsScorecard(int matchId, int inning, String inningsTeam) {
        List<DeliveryRecord> inningBalls = deliveriesByMatch.getOrDefault(matchId, List.of()).stream()
                .filter(d -> d.inning() == inning)
                .toList();

        if (inningBalls.isEmpty()) {
            return Map.of(
                    "team", inningsTeam,
                    "batting", List.of(),
                    "bowling", List.of(),
                    "totalRuns", 0,
                    "wickets", 0,
                    "extrasTotal", 0,
                    "extrasBreakdown", Map.of(),
                    "fallOfWickets", List.of()
            );
        }

        Map<String, BattingAccumulator> battingMap = new LinkedHashMap<>();
        Map<String, String> dismissalByBatter = new HashMap<>();

        Map<String, BowlingAccumulator> bowlingMap = new LinkedHashMap<>();

        int score = 0;
        int wickets = 0;

        int wides = 0;
        int noBalls = 0;
        int byes = 0;
        int legByes = 0;
        int penalty = 0;

        List<String> fow = new ArrayList<>();

        for (DeliveryRecord ball : inningBalls) {
            score += ball.totalRuns();
            wides += ball.wideRuns();
            noBalls += ball.noBallRuns();
            byes += ball.byeRuns();
            legByes += ball.legByeRuns();
            penalty += ball.penaltyRuns();

            BattingAccumulator bat = battingMap.computeIfAbsent(ball.batter(), ignored -> new BattingAccumulator());
            bat.runs += ball.batsmanRuns();
            bat.balls += 1;
            if (ball.batsmanRuns() == 4) {
                bat.fours += 1;
            }
            if (ball.batsmanRuns() == 6) {
                bat.sixes += 1;
            }

            BowlingAccumulator bowl = bowlingMap.computeIfAbsent(ball.bowler(), ignored -> new BowlingAccumulator());
            bowl.runs += ball.totalRuns();
            bowl.balls += 1;
            bowl.wickets += ball.isWicket();

            if (notBlank(ball.playerDismissed()) && !"None".equalsIgnoreCase(ball.playerDismissed())) {
                wickets += 1;
                dismissalByBatter.putIfAbsent(ball.playerDismissed(), buildDismissalText(ball));
                fow.add(score + "-" + wickets + " (" + ball.playerDismissed() + ")");
            }
        }

        List<Map<String, Object>> battingCard = battingMap.entrySet().stream().map(entry -> {
            String batter = entry.getKey();
            BattingAccumulator stat = entry.getValue();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("batter", batter);
            row.put("dismissal", dismissalByBatter.getOrDefault(batter, "not out"));
            row.put("runs", stat.runs);
            row.put("balls", stat.balls);
            row.put("fours", stat.fours);
            row.put("sixes", stat.sixes);
            row.put("strikeRate", stat.balls == 0 ? 0.0 : round2((stat.runs * 100.0) / stat.balls));
            return row;
        }).toList();

        List<Map<String, Object>> bowlingCard = bowlingMap.entrySet().stream().map(entry -> {
            String bowler = entry.getKey();
            BowlingAccumulator stat = entry.getValue();
            double oversBowled = stat.balls / 6.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bowler", bowler);
            row.put("overs", formatCricketOvers(stat.balls));
            row.put("runs", stat.runs);
            row.put("wickets", stat.wickets);
            row.put("economy", oversBowled == 0 ? 0.0 : round2(stat.runs / oversBowled));
            return row;
        }).toList();

        int extrasTotal = wides + noBalls + byes + legByes + penalty;

        Map<String, Object> extrasBreakdown = new LinkedHashMap<>();
        extrasBreakdown.put("wides", wides);
        extrasBreakdown.put("noBalls", noBalls);
        extrasBreakdown.put("byes", byes);
        extrasBreakdown.put("legByes", legByes);
        extrasBreakdown.put("penalty", penalty);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("team", inningsTeam);
        response.put("batting", battingCard);
        response.put("bowling", bowlingCard);
        response.put("totalRuns", score);
        response.put("wickets", wickets);
        response.put("extrasTotal", extrasTotal);
        response.put("extrasBreakdown", extrasBreakdown);
        response.put("fallOfWickets", fow);
        return response;
    }

    private List<MatchRecord> computeSeasonWinners() {
        Map<String, MatchRecord> seasonWinnerMap = new TreeMap<>();
        for (MatchRecord match : matches) {
            if (!notBlank(match.season()) || !notBlank(match.winner()) || "No Result".equalsIgnoreCase(match.winner())) {
                continue;
            }

            MatchRecord existing = seasonWinnerMap.get(match.season());
            if (existing == null) {
                seasonWinnerMap.put(match.season(), match);
                continue;
            }

            LocalDate existingDate = existing.date();
            LocalDate candidateDate = match.date();
            if (existingDate == null || (candidateDate != null && candidateDate.isAfter(existingDate))) {
                seasonWinnerMap.put(match.season(), match);
            }
        }

        return new ArrayList<>(seasonWinnerMap.values());
    }

    private void loadMatches(Path path) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();

        try (Reader reader = Files.newBufferedReader(path); CSVParser parser = format.parse(reader)) {
            for (CSVRecord row : parser) {
                int id = parseInt(row.isMapped("id") ? row.get("id") : getIfMapped(row, "match_id"), -1);
                if (id < 0) {
                    continue;
                }

                boolean isLegacySchema = row.isMapped("id");
                MatchRecord match = new MatchRecord(
                        id,
                        isLegacySchema ? safe(getIfMapped(row, "season")) : "2025",
                        parseDate(getIfMapped(row, "date")),
                        normalizeTeam(getIfMapped(row, "team1")),
                        normalizeTeam(getIfMapped(row, "team2")),
                        normalizeWinner(isLegacySchema ? getIfMapped(row, "winner") : getIfMapped(row, "match_winner")),
                        normalizeTeam(getIfMapped(row, "toss_winner")),
                        safe(getIfMapped(row, "toss_decision")),
                        resolveCity(row),
                        safe(getIfMapped(row, "venue")),
                        parseWinByRuns(row),
                        parseWinByWickets(row)
                );
                matches.add(match);
            }
        }
    }

    private void loadDeliveries(Path path) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();

        try (Reader reader = Files.newBufferedReader(path); CSVParser parser = format.parse(reader)) {
            for (CSVRecord row : parser) {
                int matchId = parseInt(
                        row.isMapped("match_id") ? row.get("match_id") : getIfMapped(row, "match_no"),
                        -1
                );
                if (matchId < 0) {
                    continue;
                }

                int inning = parseInt(row.isMapped("inning") ? row.get("inning") : getIfMapped(row, "innings"), 0);
                int[] overBall = parseOverAndBall(row);
                int batsmanRuns = parseInt(row.isMapped("batsman_runs") ? row.get("batsman_runs") : getIfMapped(row, "runs_of_bat"), 0);
                int totalRuns = parseInt(getIfMapped(row, "total_runs"), Integer.MIN_VALUE);
                int extraRuns = parseInt(getIfMapped(row, "extras"), 0);
                if (totalRuns == Integer.MIN_VALUE) {
                    totalRuns = batsmanRuns + extraRuns;
                }

                DeliveryRecord delivery = new DeliveryRecord(
                        matchId,
                        inning,
                        overBall[0],
                        overBall[1],
                        safe(row.isMapped("batter") ? row.get("batter") : getIfMapped(row, "striker")),
                        safe(getIfMapped(row, "bowler")),
                        normalizeTeam(getIfMapped(row, "batting_team")),
                        normalizeTeam(getIfMapped(row, "bowling_team")),
                        batsmanRuns,
                        totalRuns,
                        parseExtraRuns(row, "wide_runs", "wides"),
                        parseExtraRuns(row, "noball_runs", "noballs"),
                        parseExtraRuns(row, "bye_runs", "byes"),
                        parseExtraRuns(row, "legbye_runs", "legbyes"),
                        parseExtraRuns(row, "penalty_runs", "penalty"),
                        parseWicket(row),
                        normalizeNullable(getIfMapped(row, "player_dismissed")),
                        normalizeNullable(row.isMapped("dismissal_kind") ? row.get("dismissal_kind") : getIfMapped(row, "wicket_type")),
                        normalizeNullable(getIfMapped(row, "fielder"))
                );
                deliveries.add(delivery);
            }
        }
    }

    private void buildIndexesAndStats() {
        for (MatchRecord match : matches) {
            matchById.put(match.id(), match);
            if (notBlank(match.team1())) {
                teams.add(match.team1());
            }
            if (notBlank(match.team2())) {
                teams.add(match.team2());
            }
            if (notBlank(match.city())) {
                cities.add(match.city());
            }
        }

        for (DeliveryRecord delivery : deliveries) {
            deliveriesByMatch.computeIfAbsent(delivery.matchId(), ignored -> new ArrayList<>()).add(delivery);
            if (notBlank(delivery.batter()) && !"None".equalsIgnoreCase(delivery.batter())) {
                players.add(delivery.batter());
            }
            if (notBlank(delivery.bowler()) && !"None".equalsIgnoreCase(delivery.bowler())) {
                players.add(delivery.bowler());
            }
            if (notBlank(delivery.battingTeam())) {
                teams.add(delivery.battingTeam());
            }
            if (notBlank(delivery.bowlingTeam())) {
                teams.add(delivery.bowlingTeam());
            }
        }

        for (List<DeliveryRecord> matchDeliveries : deliveriesByMatch.values()) {
            matchDeliveries.sort(Comparator
                    .comparingInt(DeliveryRecord::inning)
                    .thenComparingInt(DeliveryRecord::over)
                    .thenComparingInt(DeliveryRecord::ball));
        }

        computeTeamWinRates();
        computeCenturies();
        computeFirstInningsAverages();
    }

    private void computeTeamWinRates() {
        Map<String, int[]> teamStats = new HashMap<>();

        for (MatchRecord match : matches) {
            if (notBlank(match.team1())) {
                teamStats.computeIfAbsent(match.team1(), ignored -> new int[]{0, 0})[0] += 1;
            }
            if (notBlank(match.team2())) {
                teamStats.computeIfAbsent(match.team2(), ignored -> new int[]{0, 0})[0] += 1;
            }
            if (notBlank(match.winner()) && !"No Result".equalsIgnoreCase(match.winner())) {
                teamStats.computeIfAbsent(match.winner(), ignored -> new int[]{0, 0})[1] += 1;
            }
        }

        teamStats.forEach((team, stat) -> {
            int played = stat[0];
            int wins = stat[1];
            teamWinRate.put(team, played > 0 ? (wins / (double) played) : 0.5);
        });
    }

    private void computeCenturies() {
        Map<String, Integer> runsByMatchPlayer = new HashMap<>();
        for (DeliveryRecord d : deliveries) {
            String key = d.matchId() + "||" + d.batter();
            runsByMatchPlayer.merge(key, d.batsmanRuns(), Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : runsByMatchPlayer.entrySet()) {
            if (entry.getValue() >= 100) {
                String batter = entry.getKey().split("\\|\\|", 2)[1];
                centuryCountByPlayer.merge(batter, 1L, Long::sum);
            }
        }
    }

    private void computeFirstInningsAverages() {
        Map<String, List<Integer>> cityTotals = new HashMap<>();
        Map<String, List<Integer>> teamTotals = new HashMap<>();

        for (Map.Entry<Integer, List<DeliveryRecord>> entry : deliveriesByMatch.entrySet()) {
            int matchId = entry.getKey();
            List<DeliveryRecord> inningsOne = entry.getValue().stream().filter(d -> d.inning() == 1).toList();
            if (inningsOne.isEmpty()) {
                continue;
            }

            int total = inningsOne.stream().mapToInt(DeliveryRecord::totalRuns).sum();
            String battingTeam = inningsOne.get(0).battingTeam();

            MatchRecord match = matchById.get(matchId);
            if (match != null && notBlank(match.city())) {
                cityTotals.computeIfAbsent(match.city(), ignored -> new ArrayList<>()).add(total);
            }
            if (notBlank(battingTeam)) {
                teamTotals.computeIfAbsent(battingTeam, ignored -> new ArrayList<>()).add(total);
            }
        }

        cityTotals.forEach((city, totals) -> cityFirstInningsAvg.put(city, round2(avg(totals))));
        teamTotals.forEach((team, totals) -> teamFirstInningsAvg.put(team, round2(avg(totals))));
    }

    private String buildDismissalText(DeliveryRecord row) {
        String kind = defaultString(row.dismissalKind(), "None");
        String bowler = defaultString(row.bowler(), "Unknown");
        String fielder = defaultString(row.fielder(), "Unknown");

        return switch (kind.toLowerCase(Locale.ROOT)) {
            case "caught" -> "c " + fielder + " b " + bowler;
            case "bowled" -> "b " + bowler;
            case "lbw" -> "lbw b " + bowler;
            case "run out", "stumped" -> kind + " (" + fielder + ")";
            case "caught and bowled" -> "c&b " + bowler;
            default -> kind;
        };
    }

    private String getPhase(int over) {
        if (over <= 6) {
            return "Powerplay (1-6)";
        }
        if (over <= 15) {
            return "Middle (7-15)";
        }
        return "Death (16-20)";
    }

    private String getMatchMargin(MatchRecord match) {
        if (match.winByRuns() > 0) {
            return match.winByRuns() + " runs";
        }
        if (match.winByWickets() > 0) {
            return match.winByWickets() + " wickets";
        }
        return "No Result";
    }

    private String formatCricketOvers(int balls) {
        int overs = balls / 6;
        int remBalls = balls % 6;
        return overs + "." + remBalls;
    }

    private Path resolveDataPath(String configuredPath, String fallbackPath) {
        Path configured = Paths.get(configuredPath).normalize();
        if (Files.exists(configured)) {
            return configured;
        }

        Path fallback = Paths.get(fallbackPath).normalize();
        if (Files.exists(fallback)) {
            return fallback;
        }

        Path alternative = Paths.get("../" + fallbackPath).normalize();
        if (Files.exists(alternative)) {
            return alternative;
        }

        throw new IllegalStateException("Could not locate data file. Tried: " + configured + ", " + fallback + ", " + alternative);
    }

    private Path resolveOptionalDataPath(String configuredPath, String fallbackPath) {
        if (notBlank(configuredPath)) {
            Path configured = Paths.get(configuredPath).normalize();
            if (Files.exists(configured)) {
                return configured;
            }
        }

        Path fallback = Paths.get(fallbackPath).normalize();
        if (Files.exists(fallback)) {
            return fallback;
        }

        Path alternative = Paths.get("../" + fallbackPath).normalize();
        if (Files.exists(alternative)) {
            return alternative;
        }

        return null;
    }

    private String normalizeTeam(String teamName) {
        String safe = safe(teamName);
        return TEAM_NAME_MAP.getOrDefault(safe, safe);
    }

    private String normalizeWinner(String winner) {
        String mapped = normalizeTeam(winner);
        return notBlank(mapped) ? mapped : "No Result";
    }

    private String normalizeNullable(String value) {
        String safe = safe(value);
        return notBlank(safe) ? safe : "None";
    }

    private LocalDate parseDate(String rawDate) {
        String value = safe(rawDate);
        if (!notBlank(value)) {
            return null;
        }

        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ofPattern("M/d/yyyy"),
                DateTimeFormatter.ofPattern("d-M-yyyy"),
                DateTimeFormatter.ofPattern("MMMM d,yyyy", Locale.ENGLISH),
                DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH),
                DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
        );

        for (DateTimeFormatter formatter : formatters) {
            try {
                return LocalDate.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }

        return null;
    }

    private int parseInt(String value, int fallback) {
        if (!notBlank(value)) {
            return fallback;
        }
        try {
            return (int) Math.round(Double.parseDouble(value.trim()));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private int parseWinByRuns(CSVRecord row) {
        int legacy = parseInt(getIfMapped(row, "win_by_runs"), 0);
        if (legacy > 0) {
            return legacy;
        }

        int modern = parseInt(getIfMapped(row, "wb_runs"), 0);
        if (modern > 0) {
            return modern;
        }

        String resultType = safe(getIfMapped(row, "result"));
        if ("runs".equalsIgnoreCase(resultType)) {
            return parseInt(getIfMapped(row, "result_margin"), 0);
        }
        return 0;
    }

    private int parseWinByWickets(CSVRecord row) {
        int legacy = parseInt(getIfMapped(row, "win_by_wickets"), 0);
        if (legacy > 0) {
            return legacy;
        }

        int modern = parseInt(getIfMapped(row, "wb_wickets"), 0);
        if (modern > 0) {
            return modern;
        }

        String resultType = safe(getIfMapped(row, "result"));
        if ("wickets".equalsIgnoreCase(resultType)) {
            return parseInt(getIfMapped(row, "result_margin"), 0);
        }
        return 0;
    }

    private int parseExtraRuns(CSVRecord row, String legacyColumn, String extrasTypeValue) {
        if (row.isMapped(legacyColumn)) {
            return parseInt(row.get(legacyColumn), 0);
        }

        String columnBased = switch (extrasTypeValue) {
            case "wides" -> getIfMapped(row, "wide");
            case "noballs" -> getIfMapped(row, "noballs");
            case "byes" -> getIfMapped(row, "byes");
            case "legbyes" -> getIfMapped(row, "legbyes");
            default -> "";
        };
        if (notBlank(columnBased)) {
            return parseInt(columnBased, 0);
        }

        String extrasType = safe(getIfMapped(row, "extras_type"));
        if (extrasTypeValue.equalsIgnoreCase(extrasType)) {
            return parseInt(getIfMapped(row, "extra_runs"), 0);
        }
        return 0;
    }

    private int parseWicket(CSVRecord row) {
        if (row.isMapped("is_wicket")) {
            return parseInt(row.get("is_wicket"), 0);
        }
        return notBlank(getIfMapped(row, "wicket_type")) ? 1 : 0;
    }

    private int[] parseOverAndBall(CSVRecord row) {
        if (row.isMapped("over") && row.isMapped("ball")) {
            return new int[]{parseInt(row.get("over"), 0), parseInt(row.get("ball"), 0)};
        }
        String overText = safe(getIfMapped(row, "over"));
        if (!notBlank(overText)) {
            return new int[]{0, 0};
        }
        try {
            double overValue = Double.parseDouble(overText);
            int over = (int) Math.floor(overValue);
            int ball = (int) Math.round((overValue - over) * 10);
            return new int[]{over, ball};
        } catch (NumberFormatException ex) {
            return new int[]{0, 0};
        }
    }

    private String resolveCity(CSVRecord row) {
        String city = safe(getIfMapped(row, "city"));
        if (notBlank(city)) {
            return city;
        }
        String venue = safe(getIfMapped(row, "venue"));
        if (!notBlank(venue)) {
            return "";
        }
        int comma = venue.lastIndexOf(",");
        if (comma >= 0 && comma < venue.length() - 1) {
            return venue.substring(comma + 1).trim();
        }
        return venue;
    }

    private String getIfMapped(CSVRecord row, String key) {
        if (row == null || !row.isMapped(key)) {
            return "";
        }
        return row.get(key);
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String defaultString(String value, String fallback) {
        return notBlank(value) ? value : fallback;
    }

    private double avg(Collection<Integer> values) {
        if (values.isEmpty()) {
            return 0.0;
        }
        return values.stream().filter(Objects::nonNull).mapToInt(Integer::intValue).average().orElse(0.0);
    }

    private double sigmoid(double value) {
        return 1.0 / (1.0 + Math.exp(-value));
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private static final class BattingAccumulator {
        int runs;
        int balls;
        int fours;
        int sixes;
    }

    private static final class BowlingAccumulator {
        int runs;
        int balls;
        int wickets;
    }
}
