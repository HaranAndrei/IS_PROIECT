package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.CreateReviewRequest;
import com.sportbuddy.sportbuddy.model.Match;
import com.sportbuddy.sportbuddy.model.Review;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.ReviewRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReviewServiceTest {

    private ReviewRepository reviewRepository;
    private MatchRepository matchRepository;
    private MatchParticipantRepository participantRepository;
    private UserRepository userRepository;
    private ReviewService service;
    private Match match;

    @BeforeEach
    void setUp() {
        reviewRepository = mock(ReviewRepository.class);
        matchRepository = mock(MatchRepository.class);
        participantRepository = mock(MatchParticipantRepository.class);
        userRepository = mock(UserRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("Europe/Bucharest"));
        service = new ReviewService(reviewRepository, matchRepository, participantRepository, userRepository, clock);
        match = mock(Match.class);
        when(match.getId()).thenReturn(9L);
        when(match.getSport()).thenReturn("baschet");
        when(match.getStartTime()).thenReturn(LocalDateTime.of(2026, 6, 1, 8, 0));
        when(match.getDurationHours()).thenReturn(1);
        when(matchRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(match));
    }

    @Test
    void reviewIsRejectedUntilTheMatchHasEnded() {
        when(match.getStartTime()).thenReturn(LocalDateTime.of(2026, 6, 1, 12, 30));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.createReview(9L, 1L, new CreateReviewRequest(2L, 5, "Bun")));

        assertEquals(409, error.getStatusCode().value());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void reviewRequiresBothPeopleToHaveJoinedTheMatch() {
        when(participantRepository.existsByUserIdAndMatchId(1L, 9L)).thenReturn(true);
        when(participantRepository.existsByUserIdAndMatchId(2L, 9L)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.createReview(9L, 1L, new CreateReviewRequest(2L, 5, null)));

        assertEquals(403, error.getStatusCode().value());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void reviewCannotBeSubmittedTwiceForTheSameParticipantAndMatch() {
        when(participantRepository.existsByUserIdAndMatchId(anyLong(), eq(9L))).thenReturn(true);
        when(reviewRepository.existsByMatchIdAndReviewerIdAndRevieweeId(9L, 1L, 2L)).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.createReview(9L, 1L, new CreateReviewRequest(2L, 5, null)));

        assertEquals(409, error.getStatusCode().value());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void savedReviewUpdatesTheUsersAverageAndCount() {
        User reviewer = mock(User.class);
        User reviewee = mock(User.class);
        when(reviewer.getId()).thenReturn(1L);
        when(reviewer.getName()).thenReturn("Ana");
        when(reviewee.getId()).thenReturn(2L);
        when(reviewee.getName()).thenReturn("Mihai");
        when(userRepository.findById(1L)).thenReturn(Optional.of(reviewer));
        when(userRepository.findById(2L)).thenReturn(Optional.of(reviewee));
        when(participantRepository.existsByUserIdAndMatchId(anyLong(), eq(9L))).thenReturn(true);
        when(reviewRepository.existsByMatchIdAndReviewerIdAndRevieweeId(9L, 1L, 2L)).thenReturn(false);
        when(reviewRepository.save(any(Review.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(reviewRepository.countByRevieweeId(2L)).thenReturn(3L);
        when(reviewRepository.averageRatingByRevieweeId(2L)).thenReturn(4.0);

        var response = service.createReview(9L, 1L, new CreateReviewRequest(2L, 4, "  Joc corect  "));

        assertEquals(4, response.rating());
        assertEquals("Joc corect", response.comment());
        assertEquals("Ana", response.reviewerName());
        verify(reviewee).setRating(4.0);
        verify(reviewee).setRatingCount(3);
        verify(userRepository).save(reviewee);
    }

    @Test
    void deletingMatchReviewsResetsReputationWhenNoReviewsRemain() {
        User reviewee = mock(User.class);
        when(reviewRepository.findRevieweeIdsByMatchId(9L)).thenReturn(java.util.List.of(2L));
        when(userRepository.findById(2L)).thenReturn(Optional.of(reviewee));
        when(reviewee.getId()).thenReturn(2L);
        when(reviewRepository.countByRevieweeId(2L)).thenReturn(0L);
        when(reviewRepository.averageRatingByRevieweeId(2L)).thenReturn(null);

        service.deleteReviewsForMatch(9L);

        verify(reviewRepository).deleteByMatchId(9L);
        verify(reviewee).setRatingCount(0);
        verify(reviewee).setRating(5.0);
        verify(userRepository).save(reviewee);
    }
}
