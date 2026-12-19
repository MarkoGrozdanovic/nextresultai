package com.nextresultai.match.adapter.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/** A league with its matches that are in play. */
record LiveLeagueResponse(MatchResponse.League league, List<MatchResponse> matches) {

    /** Groups the matches by league and keeps their order. */
    static List<LiveLeagueResponse> groupByLeague(List<MatchResponse> matches) {
        return matches.stream()
                .collect(Collectors.groupingBy(
                        MatchResponse::league, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(entry -> new LiveLeagueResponse(entry.getKey(), entry.getValue()))
                .toList();
    }
}
