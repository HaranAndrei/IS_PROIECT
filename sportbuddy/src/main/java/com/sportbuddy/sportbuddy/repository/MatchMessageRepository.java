package com.sportbuddy.sportbuddy.repository;

import com.sportbuddy.sportbuddy.model.MatchMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MatchMessageRepository extends JpaRepository<MatchMessage, Long> {

    List<MatchMessage> findTop200ByMatchIdOrderBySentAtDescIdDesc(Long matchId);

    @Modifying
    @Query("delete from MatchMessage message where message.match.id = :matchId")
    void deleteByMatchId(@Param("matchId") Long matchId);
}
