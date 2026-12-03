package com.sportbuddy.sportbuddy.repository;

import com.sportbuddy.sportbuddy.model.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByMatchIdAndReviewerIdAndRevieweeId(Long matchId, Long reviewerId, Long revieweeId);

    List<Review> findByMatchIdOrderByCreatedAtAscIdAsc(Long matchId);

    @Query("select distinct review.reviewee.id from Review review where review.match.id = :matchId")
    List<Long> findRevieweeIdsByMatchId(@Param("matchId") Long matchId);

    List<Review> findTop50ByRevieweeIdOrderByCreatedAtDescIdDesc(Long revieweeId);

    long countByRevieweeId(Long revieweeId);

    @Query("select avg(review.rating) from Review review where review.reviewee.id = :revieweeId")
    Double averageRatingByRevieweeId(@Param("revieweeId") Long revieweeId);

    @Modifying
    @Query("delete from Review review where review.match.id = :matchId")
    void deleteByMatchId(@Param("matchId") Long matchId);
}
