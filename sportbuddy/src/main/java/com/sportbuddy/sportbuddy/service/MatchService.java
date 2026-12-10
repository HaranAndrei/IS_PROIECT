package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.CreateMatchRequest;
import com.sportbuddy.sportbuddy.dto.MatchAvailabilityResponse;
import com.sportbuddy.sportbuddy.dto.MatchOverviewResponse;
import com.sportbuddy.sportbuddy.dto.MyMatchesResponse;
import com.sportbuddy.sportbuddy.dto.UpdateMatchRequest;
import com.sportbuddy.sportbuddy.model.Match;
import com.sportbuddy.sportbuddy.model.MatchParticipant;
import com.sportbuddy.sportbuddy.model.SportsField;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchMessageRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class MatchService {

    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final MatchReservationService reservationService;
    private final MatchParticipantRepository participantRepository;
    private final MatchMessageRepository messageRepository;
    private final ReviewService reviewService;
    private final Clock clock;

    public MatchService(MatchRepository matchRepository,
                        UserRepository userRepository,
                        MatchReservationService reservationService,
                        MatchParticipantRepository participantRepository,
                        MatchMessageRepository messageRepository,
                        ReviewService reviewService,
                        Clock clock) {
        this.matchRepository = matchRepository;
        this.userRepository = userRepository;
        this.reservationService = reservationService;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
        this.reviewService = reviewService;
        this.clock = clock;
    }

    @Transactional
    public Match createMatch(Long organizerId, CreateMatchRequest request) {
        User creator = userRepository.findById(organizerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Organizatorul nu exista"));
        int durationHours = Objects.requireNonNullElse(request.durationHours(), Match.DEFAULT_DURATION_HOURS);
        SportsField field = reservationService.reserve(request.field().id(), request.startTime(), durationHours, null);

        int playersNeeded = Objects.requireNonNullElse(request.playersNeeded(), 0);
        Match match = new Match(request.sport(), request.startTime(), request.maxPlayers(),
                playersNeeded, creator, field);
        match.setDurationHours(durationHours);
        match.setLevel(Objects.requireNonNullElse(request.level(), Match.DEFAULT_LEVEL));
        Match savedMatch = matchRepository.save(match);
        participantRepository.save(new MatchParticipant(creator, savedMatch));
        return savedMatch;
    }

    @Transactional
    public Match updateMatch(Long matchId, Long organizerId, UpdateMatchRequest request) {
        Match match = findOwnedMatchForUpdate(matchId, organizerId);
        boolean startChanged = !match.getStartTime().equals(request.startTime());
        if (startChanged && hasStarted(match)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meciul a inceput si nu mai poate fi reprogramat");
        }
        if (participantRepository.countByMatchId(matchId) > request.maxPlayers()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Capacitatea este mai mica decat numarul de jucatori inscrisi");
        }

        int durationHours = Objects.requireNonNullElse(request.durationHours(), match.getDurationHours());
        if (!match.getField().getId().equals(request.fieldId())
                || startChanged
                || match.getDurationHours() != durationHours) {
            SportsField field = reservationService.reserve(request.fieldId(), request.startTime(), durationHours, matchId);
            match.setField(field);
            match.setStartTime(request.startTime());
            match.setDurationHours(durationHours);
        }
        match.setSport(request.sport());
        match.setMaxPlayers(request.maxPlayers());
        match.setPlayersNeeded(request.playersNeeded());
        if (request.level() != null) {
            match.setLevel(request.level());
        }
        return match;
    }

    @Transactional
    public void deleteMatch(Long matchId, Long organizerId) {
        Match match = findOwnedMatchForUpdate(matchId, organizerId);
        if (hasStarted(match)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meciul a inceput si nu mai poate fi sters");
        }
        messageRepository.deleteByMatchId(matchId);
        reviewService.deleteReviewsForMatch(matchId);
        participantRepository.deleteByMatchId(matchId);
        matchRepository.delete(match);
    }

    public List<Match> getAllMatches() {
        return matchRepository.findAll();
    }

    public List<MatchOverviewResponse> getMatchOverview() {
        return matchRepository.findMatchOverview();
    }

    public List<MatchOverviewResponse> getAvailableMatches(Long userId) {
        return matchRepository.findAvailableMatches(userId, LocalDateTime.now(ClujCourtCatalog.ZONE));
    }

    public MyMatchesResponse getMyMatches(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<MatchOverviewResponse> upcoming = new ArrayList<>();
        List<MatchOverviewResponse> organized = new ArrayList<>();
        List<MatchOverviewResponse> history = new ArrayList<>();

        for (var entry : matchRepository.findPersonalMatches(userId)) {
            MatchOverviewResponse match = entry.overview();
            if (userId.equals(match.organizerId())) {
                organized.add(match);
            }
            if (entry.registered()) {
                if (match.startTime().isAfter(now)) {
                    upcoming.add(match);
                } else if (!match.startTime().plusHours(match.durationHours()).isAfter(now)) {
                    history.add(match);
                }
            }
        }

        return new MyMatchesResponse(upcoming, organized, history.reversed());
    }

    public List<LocalTime> getAvailableSlots(Long organizerId, Long fieldId, LocalDate date,
                                             int durationHours, Long editedMatchId) {
        if (editedMatchId != null) {
            requireOrganizer(findMatch(editedMatchId), organizerId);
        }
        return reservationService.availableSlots(fieldId, date, durationHours, editedMatchId);
    }

    public List<Match> getMatchesBySport(String sport) {
        return matchRepository.findBySportIgnoreCase(sport);
    }

    public MatchAvailabilityResponse getMatchAvailability(Long matchId) {
        Match match = findMatch(matchId);

        int maxPlayers = match.getMaxPlayers();
        long registeredPlayers = participantRepository.countByMatchId(matchId);
        long availableSpots = Math.max(0L, maxPlayers - registeredPlayers);
        return new MatchAvailabilityResponse(maxPlayers, registeredPlayers, availableSpots);
    }

    private boolean hasStarted(Match match) {
        return !match.getStartTime().isAfter(LocalDateTime.now(clock));
    }

    private Match findOwnedMatchForUpdate(Long matchId, Long organizerId) {
        Match match = matchRepository.findByIdForUpdate(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista"));
        requireOrganizer(match, organizerId);
        return match;
    }

    private static void requireOrganizer(Match match, Long organizerId) {
        if (!match.getCreator().getId().equals(organizerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Doar organizatorul poate schimba acest meci");
        }
    }

    private Match findMatch(Long matchId) {
        return matchRepository.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista"));
    }
}
