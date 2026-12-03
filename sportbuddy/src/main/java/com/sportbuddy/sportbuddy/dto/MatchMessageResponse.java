package com.sportbuddy.sportbuddy.dto;

import java.time.LocalDateTime;

public record MatchMessageResponse(
        Long id,
        Long senderId,
        String senderName,
        String content,
        LocalDateTime sentAt
) {
}
