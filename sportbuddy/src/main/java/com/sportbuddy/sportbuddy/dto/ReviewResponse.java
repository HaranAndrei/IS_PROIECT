package com.sportbuddy.sportbuddy.dto;

import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        Long matchId,
        String sport,
        Long reviewerId,
        String reviewerName,
        Long revieweeId,
        String revieweeName,
        int rating,
        String comment,
        LocalDateTime createdAt
) {
}
