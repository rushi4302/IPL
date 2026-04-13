const state = {
  teams: [],
  cities: [],
  players: [],
  matches: []
};

const charts = {};
const ALL_TEAM_PLAYERS_IMAGE = "/assets/team-stars/ipl-all-team-captains-2025.png";

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { "Content-Type": "application/json" },
    ...options
  });

  if (!res.ok) {
    throw new Error(`API failed: ${res.status}`);
  }
  return res.json();
}

async function ensureAuthenticated() {
  try {
    const me = await api("/api/auth/me");
    if (!me.authenticated) {
      window.location.href = "/";
      return null;
    }
    return me;
  } catch (err) {
    window.location.href = "/";
    return null;
  }
}

function bindSessionControls(user) {
  const userChip = document.getElementById("logged-in-user");
  if (userChip) {
    userChip.textContent = `Signed in as ${user.username}`;
  }

  const logoutBtn = document.getElementById("logout-btn");
  if (!logoutBtn) return;

  logoutBtn.addEventListener("click", async () => {
    try {
      await fetch("/api/auth/logout", {
        method: "POST",
        headers: { "Content-Type": "application/json" }
      });
    } finally {
      window.location.href = "/";
    }
  });
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function toOptions(selectId, values) {
  const select = document.getElementById(selectId);
  select.innerHTML = values.map(v => `<option value="${escapeHtml(v)}">${escapeHtml(v)}</option>`).join("");
}

function showResult(elId, html) {
  const el = document.getElementById(elId);
  el.innerHTML = html;
  el.classList.remove("hidden");
}

function renderTable(columns, rows) {
  if (!rows?.length) {
    return `<p class="muted">No rows available.</p>`;
  }

  const header = columns.map(c => `<th>${escapeHtml(c.label)}</th>`).join("");
  const body = rows.map(row => {
    const cells = columns.map(c => `<td>${escapeHtml(row[c.key])}</td>`).join("");
    return `<tr>${cells}</tr>`;
  }).join("");

  return `<div class="table-wrap"><table><thead><tr>${header}</tr></thead><tbody>${body}</tbody></table></div>`;
}

function renderList(containerId, rows, metricKey) {
  const container = document.getElementById(containerId);
  if (!rows?.length) {
    container.innerHTML = `<p class="muted">No data available.</p>`;
    return;
  }

  container.innerHTML = rows.slice(0, 10).map((row, idx) => `
    <div class="rank-row">
      <span>${idx + 1}. ${escapeHtml(row.team)}</span>
      <strong class="mono">${escapeHtml(row[metricKey])}</strong>
    </div>
  `).join("");
}

function renderMetrics(summary) {
  const metrics = [
    { label: "Total Matches", value: summary.totalMatches ?? 0 },
    { label: "Total Teams", value: summary.totalTeams ?? 0 },
    { label: "Total Players", value: summary.totalPlayers ?? 0 },
    { label: "Total Seasons", value: summary.totalSeasons ?? 0 }
  ];

  document.getElementById("dashboard-metrics").innerHTML = metrics.map(m => `
    <div class="metric-card">
      <div class="value">${escapeHtml(m.value)}</div>
      <div class="label">${escapeHtml(m.label)}</div>
    </div>
  `).join("");
}

function bindTopNavigation() {
  const navButtons = document.querySelectorAll(".nav-btn");
  navButtons.forEach(btn => {
    btn.addEventListener("click", () => {
      navButtons.forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.dataset.target;
      document.querySelectorAll(".page-section").forEach(section => {
        section.classList.toggle("active", section.id === target);
      });
    });
  });
}

function bindAnalysisSwitch() {
  const buttons = document.querySelectorAll(".mini-btn");
  buttons.forEach(btn => {
    btn.addEventListener("click", () => {
      buttons.forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.dataset.analysis;
      document.querySelectorAll(".analysis-pane").forEach(p => {
        p.classList.toggle("active", p.id === `analysis-${target}`);
      });
    });
  });
}

function setChart(name, canvasId, config) {
  const canvas = document.getElementById(canvasId);
  if (!canvas) return;
  if (charts[name]) {
    charts[name].destroy();
  }
  charts[name] = new Chart(canvas.getContext("2d"), config);
}

function renderLeagueCharts(league) {
  const trophies = (league.trophies || []).slice(0, 10);
  const wins = (league.totalWins || []).slice(0, 10);

  setChart("trophy", "trophy-chart", {
    type: "bar",
    data: {
      labels: trophies.map(r => r.team),
      datasets: [{ label: "Trophies", data: trophies.map(r => r.trophies), backgroundColor: "rgba(56, 189, 248, 0.7)" }]
    },
    options: { plugins: { legend: { display: false } }, responsive: true, maintainAspectRatio: true }
  });

  setChart("wins", "wins-chart", {
    type: "bar",
    data: {
      labels: wins.map(r => r.team),
      datasets: [{ label: "Wins", data: wins.map(r => r.wins), backgroundColor: "rgba(251, 146, 60, 0.7)" }]
    },
    options: { indexAxis: "y", plugins: { legend: { display: false } }, responsive: true, maintainAspectRatio: true }
  });
}

function bindWinPredictor() {
  document.getElementById("win-form").addEventListener("submit", async (event) => {
    event.preventDefault();

    const payload = {
      battingTeam: document.getElementById("win-batting-team").value,
      bowlingTeam: document.getElementById("win-bowling-team").value,
      city: document.getElementById("win-city").value,
      target: Number(document.getElementById("win-target").value),
      score: Number(document.getElementById("win-score").value),
      overs: Number(document.getElementById("win-overs").value),
      wickets: Number(document.getElementById("win-wickets").value)
    };

    try {
      const res = await api("/api/predict/win", {
        method: "POST",
        body: JSON.stringify(payload)
      });

      if (res.error) {
        showResult("win-result", `<p>${escapeHtml(res.error)}</p>`);
        return;
      }

      const battingPct = Number(res.battingWinProbability * 100).toFixed(1);
      const bowlingPct = Number(res.bowlingWinProbability * 100).toFixed(1);

      showResult("win-result", `
        <div class="kpi-grid">
          <div class="kpi"><div class="num">${battingPct}%</div><div class="txt">${escapeHtml(res.battingTeam)} Win</div></div>
          <div class="kpi"><div class="num">${bowlingPct}%</div><div class="txt">${escapeHtml(res.bowlingTeam)} Win</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.runsLeft)}</div><div class="txt">Runs Left</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.ballsLeft)}</div><div class="txt">Balls Left</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.crr)}</div><div class="txt">CRR</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.rrr)}</div><div class="txt">RRR</div></div>
        </div>
        <p><strong>${escapeHtml(res.summary)}</strong></p>
      `);

      setChart("winProb", "win-prob-chart", {
        type: "doughnut",
        data: {
          labels: [res.battingTeam, res.bowlingTeam],
          datasets: [{ data: [Number(battingPct), Number(bowlingPct)], backgroundColor: ["rgba(56, 189, 248, 0.8)", "rgba(239, 68, 68, 0.8)"] }]
        },
        options: { plugins: { legend: { position: "bottom" } }, cutout: "64%" }
      });
    } catch (err) {
      showResult("win-result", `<p>Failed to predict win probability.</p>`);
    }
  });
}

function bindScorePredictor() {
  document.getElementById("score-form").addEventListener("submit", async (event) => {
    event.preventDefault();

    const payload = {
      battingTeam: document.getElementById("score-batting-team").value,
      bowlingTeam: document.getElementById("score-bowling-team").value,
      city: document.getElementById("score-city").value,
      currentScore: Number(document.getElementById("score-current").value),
      overs: Number(document.getElementById("score-overs").value),
      wickets: Number(document.getElementById("score-wickets").value)
    };

    try {
      const res = await api("/api/predict/score", {
        method: "POST",
        body: JSON.stringify(payload)
      });

      if (res.error) {
        showResult("score-result", `<p>${escapeHtml(res.error)}</p>`);
        return;
      }

      showResult("score-result", `
        <div class="kpi-grid">
          <div class="kpi"><div class="num">${escapeHtml(res.predictedScore)}</div><div class="txt">Predicted Score</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.lowerBound)} - ${escapeHtml(res.upperBound)}</div><div class="txt">Likely Range</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.currentRunRate)}</div><div class="txt">Current RR</div></div>
          <div class="kpi"><div class="num">${escapeHtml(res.ballsLeft)}</div><div class="txt">Balls Left</div></div>
        </div>
      `);

      setChart("scoreProj", "score-proj-chart", {
        type: "bar",
        data: {
          labels: ["Lower", "Predicted", "Upper"],
          datasets: [{
            data: [res.lowerBound, res.predictedScore, res.upperBound],
            backgroundColor: ["rgba(148, 163, 184, 0.7)", "rgba(56, 189, 248, 0.75)", "rgba(251, 146, 60, 0.75)"]
          }]
        },
        options: { plugins: { legend: { display: false } } }
      });
    } catch (err) {
      showResult("score-result", `<p>Failed to predict score.</p>`);
    }
  });
}

function bindMatchAnalysis() {
  document.getElementById("load-match").addEventListener("click", async () => {
    const matchId = document.getElementById("match-select").value;
    try {
      const res = await api(`/api/matches/${matchId}/scorecard`);
      if (res.error) {
        showResult("match-result", `<p>${escapeHtml(res.error)}</p>`);
        return;
      }

      const innings = [res.innings1, res.innings2].map((inn, idx) => `
        <h4>Innings ${idx + 1} - ${escapeHtml(inn.team)}</h4>
        <p><strong>Total:</strong> ${inn.totalRuns}/${inn.wickets} (Extras: ${inn.extrasTotal})</p>
        ${renderTable([
          { key: "batter", label: "Batter" },
          { key: "dismissal", label: "Dismissal" },
          { key: "runs", label: "R" },
          { key: "balls", label: "B" },
          { key: "fours", label: "4s" },
          { key: "sixes", label: "6s" },
          { key: "strikeRate", label: "S/R" }
        ], inn.batting)}
        ${renderTable([
          { key: "bowler", label: "Bowler" },
          { key: "overs", label: "O" },
          { key: "runs", label: "R" },
          { key: "wickets", label: "W" },
          { key: "economy", label: "Econ" }
        ], inn.bowling)}
      `).join("<hr>");

      showResult("match-result", `
        <h3>${escapeHtml(res.team1)} vs ${escapeHtml(res.team2)}</h3>
        <p><strong>Winner:</strong> ${escapeHtml(res.winner)} | <strong>Margin:</strong> ${escapeHtml(res.margin)} | <strong>City:</strong> ${escapeHtml(res.city)}</p>
        ${innings}
      `);
    } catch (err) {
      showResult("match-result", "<p>Failed to load match scorecard.</p>");
    }
  });
}

function bindPlayerAnalysis() {
  document.getElementById("load-player").addEventListener("click", async () => {
    const player = document.getElementById("player-select").value;
    try {
      const res = await api(`/api/players/${encodeURIComponent(player)}/analysis`);
      if (res.error) {
        showResult("player-result", `<p>${escapeHtml(res.error)}</p>`);
        return;
      }

      showResult("player-result", `
        <h3>${escapeHtml(res.player)}</h3>
        <div class="kpi-grid">
          <div class="kpi"><div class="num">${res.runs}</div><div class="txt">Runs</div></div>
          <div class="kpi"><div class="num">${res.strikeRate}</div><div class="txt">Strike Rate</div></div>
          <div class="kpi"><div class="num">${res.centuries}</div><div class="txt">Centuries</div></div>
          <div class="kpi"><div class="num">${res.wickets}</div><div class="txt">Wickets</div></div>
          <div class="kpi"><div class="num">${res.economy}</div><div class="txt">Economy</div></div>
        </div>
      `);

      setChart("playerPhase", "player-phase-chart", {
        type: "bar",
        data: {
          labels: (res.phaseStats || []).map(r => r.phase),
          datasets: [
            { label: "Runs", data: (res.phaseStats || []).map(r => r.runs), backgroundColor: "rgba(56, 189, 248, 0.75)" },
            { label: "Strike Rate", data: (res.phaseStats || []).map(r => r.strikeRate), backgroundColor: "rgba(251, 146, 60, 0.65)" }
          ]
        },
        options: { responsive: true }
      });

      setChart("playerDismiss", "player-dismissal-chart", {
        type: "doughnut",
        data: {
          labels: (res.dismissalDistribution || []).map(r => r.type),
          datasets: [{ data: (res.dismissalDistribution || []).map(r => r.count) }]
        },
        options: { plugins: { legend: { position: "bottom" } } }
      });

      setChart("playerOpp", "player-opp-chart", {
        type: "bar",
        data: {
          labels: (res.runsVsTeam || []).map(r => r.team),
          datasets: [{ label: "Runs", data: (res.runsVsTeam || []).map(r => r.runs), backgroundColor: "rgba(99, 102, 241, 0.72)" }]
        },
        options: { indexAxis: "y", plugins: { legend: { display: false } } }
      });
    } catch (err) {
      showResult("player-result", "<p>Failed to load player analysis.</p>");
    }
  });
}

function bindTeamAnalysis() {
  document.getElementById("load-team").addEventListener("click", async () => {
    const team = document.getElementById("team-select").value;
    try {
      const res = await api(`/api/teams/${encodeURIComponent(team)}/analysis`);
      if (res.error) {
        showResult("team-result", `<p>${escapeHtml(res.error)}</p>`);
        return;
      }

      showResult("team-result", `
        <h3>${escapeHtml(res.team)}</h3>
        <div class="kpi-grid">
          <div class="kpi"><div class="num">${res.titles}</div><div class="txt">Titles Won</div></div>
          <div class="kpi"><div class="num">${res.matchesPlayed}</div><div class="txt">Matches Played</div></div>
          <div class="kpi"><div class="num">${res.matchesWon}</div><div class="txt">Matches Won</div></div>
          <div class="kpi"><div class="num">${res.winPercentage}%</div><div class="txt">Win Percentage</div></div>
          <div class="kpi"><div class="num">${res.allTimeWinRate}%</div><div class="txt">All-time Win Rate</div></div>
        </div>
      `);
      showAllPlayersGroupPhoto(res.team);
    } catch (err) {
      showResult("team-result", "<p>Failed to load team analysis.</p>");
      showAllPlayersGroupPhoto(team);
    }
  });
}

function showAllPlayersGroupPhoto(teamName) {
  const banner = document.getElementById("team-all-players-banner");
  if (!banner) return;

  const image = banner.querySelector("img");
  const caption = banner.querySelector(".all-players-caption");
  if (image) {
    image.src = ALL_TEAM_PLAYERS_IMAGE;
  }
  if (caption) {
    caption.textContent = `${teamName} profile loaded. Group photo of IPL team captains from all teams.`;
  }
  banner.classList.remove("hidden");
}

async function boot() {
  const me = await ensureAuthenticated();
  if (!me) return;

  bindSessionControls(me);
  bindTopNavigation();
  bindAnalysisSwitch();
  bindWinPredictor();
  bindScorePredictor();
  bindMatchAnalysis();
  bindPlayerAnalysis();
  bindTeamAnalysis();

  try {
    const [summary, meta, matches, league] = await Promise.all([
      api("/api/dashboard/summary"),
      api("/api/meta/options"),
      api("/api/matches"),
      api("/api/league/overview")
    ]);

    state.teams = meta.teams || [];
    state.cities = meta.cities || [];
    state.players = meta.players || [];
    state.matches = matches || [];

    renderMetrics(summary);
    renderList("trophy-list", league.trophies, "trophies");
    renderList("wins-list", league.totalWins, "wins");
    renderLeagueCharts(league);

    toOptions("win-batting-team", state.teams);
    toOptions("win-bowling-team", state.teams);
    toOptions("score-batting-team", state.teams);
    toOptions("score-bowling-team", state.teams);
    toOptions("team-select", state.teams);

    toOptions("win-city", state.cities);
    toOptions("score-city", state.cities);
    toOptions("player-select", state.players);

    const matchSelect = document.getElementById("match-select");
    matchSelect.innerHTML = state.matches.map(m => `<option value="${m.id}">${escapeHtml(m.label)}</option>`).join("");

    if (state.teams.length > 1) {
      document.getElementById("win-bowling-team").selectedIndex = 1;
      document.getElementById("score-bowling-team").selectedIndex = 1;
    }

  } catch (err) {
    showResult("win-result", "<p>Failed to initialize app. Check backend logs.</p>");
    showResult("score-result", "<p>Failed to initialize app. Check backend logs.</p>");
    showResult("match-result", "<p>Failed to initialize app. Check backend logs.</p>");
  }
}

boot();
