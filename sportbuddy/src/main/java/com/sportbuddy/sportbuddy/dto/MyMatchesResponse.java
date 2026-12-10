package com.sportbuddy.sportbuddy.dto;

import java.util.List;

public record MyMatchesResponse(
        List<MatchOverviewResponse> upcoming,
        List<MatchOverviewResponse> organized,
        List<MatchOverviewResponse> history
) {
}
