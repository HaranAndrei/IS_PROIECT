package com.sportbuddy.sportbuddy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateMatchMessageRequest(
        @NotBlank @Size(max = 1000) String content
) {
}
