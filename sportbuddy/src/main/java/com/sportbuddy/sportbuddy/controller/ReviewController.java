package com.sportbuddy.sportbuddy.controller;

import com.sportbuddy.sportbuddy.dto.CreateReviewRequest;
import com.sportbuddy.sportbuddy.dto.ReviewResponse;
import com.sportbuddy.sportbuddy.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/api/matches/{matchId}/reviews")
    public ReviewResponse createReview(@PathVariable Long matchId,
                                       @AuthenticationPrincipal Jwt principal,
                                       @Valid @RequestBody CreateReviewRequest request) {
        return reviewService.createReview(matchId, Long.valueOf(principal.getSubject()), request);
    }

    @GetMapping("/api/matches/{matchId}/reviews")
    public List<ReviewResponse> getMatchReviews(@PathVariable Long matchId,
                                                 @AuthenticationPrincipal Jwt principal) {
        return reviewService.getReviewsForMatch(matchId, Long.valueOf(principal.getSubject()));
    }

    @GetMapping("/api/users/{userId}/reviews")
    public List<ReviewResponse> getUserReviews(@PathVariable Long userId) {
        return reviewService.getReviewsForUser(userId);
    }
}
