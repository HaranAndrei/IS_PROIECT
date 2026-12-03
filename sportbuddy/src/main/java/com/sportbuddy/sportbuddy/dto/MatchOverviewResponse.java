package com.sportbuddy.sportbuddy.dto;

import java.time.LocalDateTime;

public record MatchOverviewResponse(
        Long id,
        String sport,
        Long fieldId,
        String fieldName,
        double fieldLatitude,
        double fieldLongitude,
        Long organizerId,
        LocalDateTime startTime,
        int durationHours,
        String level,
        int maxPlayers,
        int playersNeeded,
        long availableSpots
) {
}
