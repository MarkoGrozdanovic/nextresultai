package com.nextresultai.ingestion.adapter.simulator;

import com.nextresultai.events.LeagueRef;
import com.nextresultai.events.Sport;
import com.nextresultai.events.TeamRef;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** A league of the simulator: its teams and how its matches are played. */
record SimulatedLeague(Sport sport, LeagueRef league, List<TeamRef> teams,
        Function<RandomGenerator, MatchTimeline> matchPlan) {

    /** Both sports alternate, because the simulator picks the leagues in this order. */
    static final List<SimulatedLeague> ALL = List.of(
            football("Premier League", "England",
                    "Arsenal", "Aston Villa", "Chelsea", "Everton", "Liverpool",
                    "Manchester City", "Manchester United", "Newcastle United",
                    "Tottenham Hotspur", "West Ham United"),
            basketball("NBA", "USA", 12,
                    "Boston Celtics", "Chicago Bulls", "Dallas Mavericks", "Denver Nuggets",
                    "Golden State Warriors", "Los Angeles Lakers", "Miami Heat",
                    "Milwaukee Bucks", "New York Knicks", "Phoenix Suns"),
            football("La Liga", "Spain",
                    "Athletic Club", "Atletico Madrid", "Barcelona", "Real Betis",
                    "Real Madrid", "Real Sociedad", "Sevilla", "Valencia", "Villarreal"),
            basketball("Liga ACB", "Spain", 10,
                    "Barcelona", "Baskonia", "Gran Canaria", "Joventut Badalona", "Murcia",
                    "Real Madrid", "Tenerife", "Unicaja", "Valencia Basket"),
            football("Bundesliga", "Germany",
                    "Bayer Leverkusen", "Bayern Munich", "Borussia Dortmund",
                    "Eintracht Frankfurt", "Freiburg", "RB Leipzig", "Stuttgart",
                    "Werder Bremen"),
            basketball("Lega Basket Serie A", "Italy", 10,
                    "Brescia", "Dinamo Sassari", "Olimpia Milano", "Reggiana", "Reyer Venezia",
                    "Tortona", "Trento", "Virtus Bologna"),
            football("Super Liga", "Serbia",
                    "Cukaricki", "Crvena Zvezda", "Partizan", "Radnicki 1923", "TSC",
                    "Vojvodina"),
            basketball("Super Lig", "Turkey", 10,
                    "Anadolu Efes", "Bahcesehir", "Besiktas", "Fenerbahce", "Galatasaray",
                    "Turk Telekom"));

    private static SimulatedLeague football(String name, String country, String... teams) {
        return create(Sport.FOOTBALL, name, country, FootballTimeline::new, teams);
    }

    private static SimulatedLeague basketball(
            String name, String country, int quarterMinutes, String... teams) {
        return create(Sport.BASKETBALL, name, country,
                random -> new BasketballTimeline(random, quarterMinutes), teams);
    }

    private static SimulatedLeague create(Sport sport, String name, String country,
            Function<RandomGenerator, MatchTimeline> matchPlan, String... teams) {
        String leagueId = slug(name);
        // The league is part of the team id, because some clubs play both sports.
        List<TeamRef> teamRefs = Stream.of(teams)
                .map(team -> new TeamRef(leagueId + "-" + slug(team), team))
                .toList();
        return new SimulatedLeague(
                sport, new LeagueRef(leagueId, name, country), teamRefs, matchPlan);
    }

    private static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).replace(' ', '-');
    }
}
