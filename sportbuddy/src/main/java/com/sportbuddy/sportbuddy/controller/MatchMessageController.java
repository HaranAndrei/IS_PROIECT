package com.sportbuddy.sportbuddy.controller;

import com.sportbuddy.sportbuddy.dto.CreateMatchMessageRequest;
import com.sportbuddy.sportbuddy.dto.MatchMessageResponse;
import com.sportbuddy.sportbuddy.service.MatchMessageService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/matches/{matchId}/messages")
public class MatchMessageController {

    private final MatchMessageService messageService;

    public MatchMessageController(MatchMessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping
    public List<MatchMessageResponse> getMessages(@PathVariable Long matchId,
                                                   @AuthenticationPrincipal Jwt principal) {
        return messageService.getMessages(matchId, Long.valueOf(principal.getSubject()));
    }

    @PostMapping
    public MatchMessageResponse sendMessage(@PathVariable Long matchId,
                                             @AuthenticationPrincipal Jwt principal,
                                             @Valid @RequestBody CreateMatchMessageRequest request) {
        return messageService.sendMessage(matchId, Long.valueOf(principal.getSubject()), request);
    }
}
