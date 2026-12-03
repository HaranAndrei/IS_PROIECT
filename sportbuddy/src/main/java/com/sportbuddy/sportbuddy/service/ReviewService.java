package com.sportbuddy.sportbuddy.service;

import com.sportbuddy.sportbuddy.dto.CreateReviewRequest;
import com.sportbuddy.sportbuddy.dto.ReviewResponse;
import com.sportbuddy.sportbuddy.model.Review;
import com.sportbuddy.sportbuddy.model.User;
import com.sportbuddy.sportbuddy.repository.MatchParticipantRepository;
import com.sportbuddy.sportbuddy.repository.MatchRepository;
import com.sportbuddy.sportbuddy.repository.ReviewRepository;
import com.sportbuddy.sportbuddy.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final MatchRepository matchRepository;
    private final MatchParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public ReviewService(ReviewRepository reviewRepository,
                         MatchRepository matchRepository,
                         MatchParticipantRepository participantRepository,
                         UserRepository userRepository,
                         Clock clock) {
        this.reviewRepository = reviewRepository;
        this.matchRepository = matchRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public ReviewResponse createReview(Long matchId, Long reviewerId, CreateReviewRequest request) {
        var match = matchRepository.findByIdForUpdate(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista"));
        if (match.getStartTime().plusHours(match.getDurationHours()).isAfter(LocalDateTime.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Poti evalua participantii doar dupa terminarea meciului");
        }
        if (reviewerId.equals(request.revieweeId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nu te poti evalua pe tine insuti");
        }
        if (!participantRepository.existsByUserIdAndMatchId(reviewerId, matchId)
                || !participantRepository.existsByUserIdAndMatchId(request.revieweeId(), matchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Doar participantii la meci se pot evalua intre ei");
        }
        if (reviewRepository.existsByMatchIdAndReviewerIdAndRevieweeId(matchId, reviewerId, request.revieweeId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ai evaluat deja acest participant pentru meci");
        }

        var reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluatorul nu exista"));
        var reviewee = userRepository.findById(request.revieweeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Participantul evaluat nu exista"));
        String comment = request.comment() == null ? null : request.comment().strip();
        if (comment != null && comment.isEmpty()) comment = null;

        Review saved = reviewRepository.save(new Review(match, reviewer, reviewee,
                request.rating(), comment, LocalDateTime.now(clock)));
        refreshReputation(reviewee);
        return toResponse(saved);
    }

    @Transactional
    public void deleteReviewsForMatch(Long matchId) {
        List<Long> revieweeIds = reviewRepository.findRevieweeIdsByMatchId(matchId);
        reviewRepository.deleteByMatchId(matchId);
        for (Long revieweeId : revieweeIds) {
            userRepository.findById(revieweeId).ifPresent(this::refreshReputation);
        }
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getReviewsForMatch(Long matchId, Long userId) {
        if (!matchRepository.existsById(matchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Meciul nu exista");
        }
        if (!participantRepository.existsByUserIdAndMatchId(userId, matchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Doar participantii pot vedea recenziile meciului");
        }
        return reviewRepository.findByMatchIdOrderByCreatedAtAscIdAsc(matchId)
                .stream().map(ReviewService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getReviewsForUser(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilizatorul nu exista");
        }
        return reviewRepository.findTop50ByRevieweeIdOrderByCreatedAtDescIdDesc(userId)
                .stream().map(ReviewService::toResponse).toList();
    }

    private static ReviewResponse toResponse(Review review) {
        return new ReviewResponse(review.getId(), review.getMatch().getId(), review.getMatch().getSport(),
                review.getReviewer().getId(), review.getReviewer().getName(),
                review.getReviewee().getId(), review.getReviewee().getName(), review.getRating(),
                review.getComment(), review.getCreatedAt());
    }

    private void refreshReputation(User user) {
        long count = reviewRepository.countByRevieweeId(user.getId());
        Double average = reviewRepository.averageRatingByRevieweeId(user.getId());
        user.setRatingCount(Math.toIntExact(count));
        user.setRating(average == null ? 5.0 : average);
        userRepository.save(user);
    }
}
