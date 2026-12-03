package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.CreateMatchMessageRequest;
import com.sportbuddy.sportbuddy.model.Match;
import com.sportbuddy.sportbuddy.model.MatchMessage;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchMessageRepository;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MatchMessageServiceTest {

    private MatchMessageRepository messageRepository;
    private MatchRepository matchRepository;
    private MatchParticipantRepository participantRepository;
    private UserRepository userRepository;
    private MatchMessageService service;

    @BeforeEach
    void setUp() {
        messageRepository = mock(MatchMessageRepository.class);
        matchRepository = mock(MatchRepository.class);
        participantRepository = mock(MatchParticipantRepository.class);
        userRepository = mock(UserRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("Europe/Bucharest"));
        service = new MatchMessageService(messageRepository, matchRepository, participantRepository, userRepository, clock);
    }

    @Test
    void onlyMatchParticipantsCanReadOrSendMessages() {
        when(matchRepository.existsById(9L)).thenReturn(true);
        when(participantRepository.existsByUserIdAndMatchId(4L, 9L)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getMessages(9L, 4L));

        assertEquals(403, error.getStatusCode().value());
        verify(messageRepository, never()).findTop200ByMatchIdOrderBySentAtDescIdDesc(any());
    }

    @Test
    void sendMessageTrimsContentAndReturnsSenderDetails() {
        Match match = mock(Match.class);
        User sender = mock(User.class);
        when(matchRepository.findById(9L)).thenReturn(Optional.of(match));
        when(participantRepository.existsByUserIdAndMatchId(4L, 9L)).thenReturn(true);
        when(userRepository.findById(4L)).thenReturn(Optional.of(sender));
        when(sender.getId()).thenReturn(4L);
        when(sender.getName()).thenReturn("Ana");
        when(messageRepository.save(any(MatchMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.sendMessage(9L, 4L, new CreateMatchMessageRequest("  Salut tuturor  "));

        assertEquals("Salut tuturor", response.content());
        assertEquals(4L, response.senderId());
        assertEquals("Ana", response.senderName());
    }
}
