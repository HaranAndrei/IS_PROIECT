package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.MatchOverviewResponse;
import com.sportbuddy.sportbuddy.dto.UpdateMatchRequest;
import com.sportbuddy.sportbuddy.model.Match;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchMessageRepository;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class MatchServiceTest {

    private static final long MATCH_ID = 12L;
    private static final long ORGANIZER_ID = 7L;
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("Europe/Bucharest"));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private MatchRepository matchRepository;
    private MatchParticipantRepository participantRepository;
    private MatchMessageRepository messageRepository;
    private ReviewService reviewService;
    private MatchReservationService reservationService;
    private MatchService service;
    private Match match;

    @BeforeEach
    void setUp() {
        matchRepository = mock(MatchRepository.class);
        participantRepository = mock(MatchParticipantRepository.class);
        messageRepository = mock(MatchMessageRepository.class);
        reviewService = mock(ReviewService.class);
        reservationService = mock(MatchReservationService.class);
        service = new MatchService(matchRepository, mock(UserRepository.class), reservationService,
                participantRepository, messageRepository, reviewService, CLOCK);

        User organizer = mock(User.class);
        when(organizer.getId()).thenReturn(ORGANIZER_ID);
        match = new Match("baschet", NOW, 4, 0, organizer, null);
        when(matchRepository.findByIdForUpdate(MATCH_ID)).thenReturn(Optional.of(match));
    }

    @Test
    void organizerCanDeleteBeforeStart() {
        match.setStartTime(NOW.plusSeconds(1));

        service.deleteMatch(MATCH_ID, ORGANIZER_ID);

        verify(messageRepository).deleteByMatchId(MATCH_ID);
        verify(reviewService).deleteReviewsForMatch(MATCH_ID);
        verify(participantRepository).deleteByMatchId(MATCH_ID);
        verify(matchRepository).delete(match);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 7200})
    void organizerCannotDeleteAtOrAfterStart(long secondsSinceStart) {
        match.setStartTime(NOW.minusSeconds(secondsSinceStart));

        var error = assertThrows(ResponseStatusException.class, () -> service.deleteMatch(MATCH_ID, ORGANIZER_ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verifyNoInteractions(messageRepository, reviewService, participantRepository);
        verify(matchRepository, never()).delete(match);
    }

    @Test
    void organizerCannotMoveTheStartOfAnAlreadyStartedMatch() {
        var request = new UpdateMatchRequest("baschet", NOW.plusHours(1), 1, null, 4, 0, 1L);

        var error = assertThrows(ResponseStatusException.class, () -> service.updateMatch(MATCH_ID, ORGANIZER_ID, request));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(NOW, match.getStartTime());
        verifyNoInteractions(reservationService);
    }

    @Test
    void personalMatchesUseRegistrationAndTheActualEndTime() {
        var older = overview(1L, 9L, NOW.minusHours(5), 1);
        var justFinished = overview(2L, ORGANIZER_ID, NOW.minusHours(2), 2);
        var ongoing = overview(3L, 9L, NOW.minusHours(1), 2);
        var startingNow = overview(4L, 9L, NOW, 1);
        var upcoming = overview(5L, ORGANIZER_ID, NOW.plusHours(1), 1);
        var organizedWithoutRegistration = overview(6L, ORGANIZER_ID, NOW.plusHours(2), 1);
        when(matchRepository.findPersonalMatches(ORGANIZER_ID)).thenReturn(List.of(
                new MatchRepository.PersonalMatch(older, true),
                new MatchRepository.PersonalMatch(justFinished, true),
                new MatchRepository.PersonalMatch(ongoing, true),
                new MatchRepository.PersonalMatch(startingNow, true),
                new MatchRepository.PersonalMatch(upcoming, true),
                new MatchRepository.PersonalMatch(organizedWithoutRegistration, false)
        ));

        var result = service.getMyMatches(ORGANIZER_ID);

        assertEquals(List.of(upcoming), result.upcoming());
        assertEquals(List.of(justFinished, upcoming, organizedWithoutRegistration), result.organized());
        assertEquals(List.of(justFinished, older), result.history());
    }

    private static MatchOverviewResponse overview(long id, long organizerId, LocalDateTime start, int duration) {
        return new MatchOverviewResponse(id, "baschet", 1L, "Teren", 46.77, 23.59,
                organizerId, start, duration, "ALL", 4, 0, 3);
    }
}
