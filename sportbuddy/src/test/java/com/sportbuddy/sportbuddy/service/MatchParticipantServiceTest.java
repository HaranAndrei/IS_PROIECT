package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.model.Match;
import com.sportbuddy.sportbuddy.model.MatchParticipant;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MatchParticipantServiceTest {

    private MatchParticipantRepository participantRepository;
    private UserRepository userRepository;
    private MatchRepository matchRepository;
    private MatchParticipantService service;

    @BeforeEach
    void setUp() {
        participantRepository = mock(MatchParticipantRepository.class);
        userRepository = mock(UserRepository.class);
        matchRepository = mock(MatchRepository.class);
        service = new MatchParticipantService(participantRepository, userRepository, matchRepository);
    }

    @Test
    void joinMatchAddsUserToAnUpcomingMatch() {
        User user = mock(User.class);
        Match match = mock(Match.class);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(matchRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(match));
        when(match.getStartTime()).thenReturn(LocalDateTime.now(ZoneId.of("Europe/Bucharest")).plusHours(2));
        when(match.getMaxPlayers()).thenReturn(8);
        when(participantRepository.existsByUserIdAndMatchId(7L, 12L)).thenReturn(false);
        when(participantRepository.countByMatchId(12L)).thenReturn(3L);
        when(participantRepository.save(any(MatchParticipant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MatchParticipant participant = service.joinMatch(7L, 12L);

        assertSame(user, participant.getUser());
        assertSame(match, participant.getMatch());
        verify(participantRepository).save(any(MatchParticipant.class));
    }

    @Test
    void joinMatchRejectsAnAlreadyStartedMatch() {
        User user = mock(User.class);
        Match match = mock(Match.class);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(matchRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(match));
        when(match.getStartTime()).thenReturn(LocalDateTime.now(ZoneId.of("Europe/Bucharest")).minusMinutes(1));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.joinMatch(7L, 12L));

        assertEquals(409, error.getStatusCode().value());
        verify(participantRepository, never()).save(any());
    }

    @Test
    void joinMatchRejectsAFullMatch() {
        User user = mock(User.class);
        Match match = mock(Match.class);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(matchRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(match));
        when(match.getStartTime()).thenReturn(LocalDateTime.now(ZoneId.of("Europe/Bucharest")).plusHours(2));
        when(match.getMaxPlayers()).thenReturn(2);
        when(participantRepository.existsByUserIdAndMatchId(7L, 12L)).thenReturn(false);
        when(participantRepository.countByMatchId(12L)).thenReturn(2L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.joinMatch(7L, 12L));

        assertEquals(409, error.getStatusCode().value());
        verify(participantRepository, never()).save(any());
    }
}
