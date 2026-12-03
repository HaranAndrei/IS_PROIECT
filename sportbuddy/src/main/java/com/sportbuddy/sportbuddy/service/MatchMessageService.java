package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.CreateMatchMessageRequest;
import com.sportbuddy.sportbuddy.dto.MatchMessageResponse;
import com.sportbuddy.sportbuddy.model.MatchMessage;
import com.sportbuddy.sportbuddy.repository.MatchMessageRepository;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class MatchMessageService {

    private final MatchMessageRepository messageRepository;
    private final MatchRepository matchRepository;
    private final MatchParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public MatchMessageService(MatchMessageRepository messageRepository,
                               MatchRepository matchRepository,
                               MatchParticipantRepository participantRepository,
                               UserRepository userRepository,
                               Clock clock) {
        this.messageRepository = messageRepository;
        this.matchRepository = matchRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MatchMessageResponse> getMessages(Long matchId, Long userId) {
        requireParticipant(matchId, userId);
        List<MatchMessage> messages = new ArrayList<>(
                messageRepository.findTop200ByMatchIdOrderBySentAtDescIdDesc(matchId));
        Collections.reverse(messages);
        return messages.stream().map(MatchMessageService::toResponse).toList();
    }

    @Transactional
    public MatchMessageResponse sendMessage(Long matchId, Long senderId, CreateMatchMessageRequest request) {
        var match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista"));
        if (!participantRepository.existsByUserIdAndMatchId(senderId, matchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Doar participantii pot folosi chatul meciului");
        }
        var sender = userRepository.findById(senderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilizatorul nu exista"));
        String content = request.content().strip();
        if (content.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mesajul nu poate fi gol");
        }
        MatchMessage saved = messageRepository.save(new MatchMessage(match, sender, content, LocalDateTime.now(clock)));
        return toResponse(saved);
    }

    private void requireParticipant(Long matchId, Long userId) {
        if (!matchRepository.existsById(matchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista");
        }
        if (!participantRepository.existsByUserIdAndMatchId(userId, matchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Doar participantii pot folosi chatul meciului");
        }
    }

    private static MatchMessageResponse toResponse(MatchMessage message) {
        return new MatchMessageResponse(message.getId(), message.getSender().getId(),
                message.getSender().getName(), message.getContent(), message.getSentAt());
    }
}
