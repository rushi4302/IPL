package com.ipl.analytics.controller;

import com.ipl.analytics.dto.ScorePredictionRequest;
import com.ipl.analytics.dto.WinPredictionRequest;
import com.ipl.analytics.service.IplDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class IplController {

    private final IplDataService dataService;

    public IplController(IplDataService dataService) {
        this.dataService = dataService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/dashboard/summary")
    public Map<String, Object> dashboardSummary() {
        return dataService.getDashboardSummary();
    }

    @GetMapping("/meta/options")
    public Map<String, Object> metaOptions() {
        return dataService.getMetaOptions();
    }

    @GetMapping("/matches")
    public Object matches() {
        return dataService.getMatchList();
    }

    @GetMapping("/matches/{matchId}/scorecard")
    public Map<String, Object> matchScorecard(@PathVariable int matchId) {
        return dataService.getMatchScorecard(matchId);
    }

    @GetMapping("/players/{playerName}/analysis")
    public Map<String, Object> playerAnalysis(@PathVariable String playerName) {
        return dataService.getPlayerAnalysis(playerName);
    }

    @GetMapping("/teams/{teamName}/analysis")
    public Map<String, Object> teamAnalysis(@PathVariable String teamName) {
        return dataService.getTeamAnalysis(teamName);
    }

    @GetMapping("/league/overview")
    public Map<String, Object> leagueOverview() {
        return dataService.getLeagueOverview();
    }

    @PostMapping("/predict/win")
    public Map<String, Object> predictWin(@RequestBody WinPredictionRequest req) {
        return dataService.predictWin(req);
    }

    @PostMapping("/predict/score")
    public Map<String, Object> predictScore(@RequestBody ScorePredictionRequest req) {
        return dataService.predictScore(req);
    }
}
