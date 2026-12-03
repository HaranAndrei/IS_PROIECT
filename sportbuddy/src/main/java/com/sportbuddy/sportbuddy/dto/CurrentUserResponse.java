package com.sportbuddy.sportbuddy.dto;

public record CurrentUserResponse(Long id, String name, String email, double rating, int ratingCount) {
}
