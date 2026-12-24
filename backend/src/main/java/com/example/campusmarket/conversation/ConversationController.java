package com.example.campusmarket.conversation;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.conversation.ConversationDtos.ConversationResponse;
import com.example.campusmarket.conversation.ConversationDtos.MessagePage;
import com.example.campusmarket.conversation.ConversationDtos.MessageResponse;
import com.example.campusmarket.conversation.ConversationDtos.SendMessageRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ConversationController {
    private final ConversationService conversations;

    ConversationController(ConversationService conversations) {
        this.conversations = conversations;
    }

    @PostMapping("/listings/{listingId}/conversation")
    ResponseEntity<ConversationResponse> open(@PathVariable UUID listingId, CurrentUser me) {
        ConversationService.Opened opened = conversations.open(listingId, me);
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK).body(opened.conversation());
    }

    @GetMapping("/conversations")
    PageResponse<ConversationResponse> mine(CurrentUser me,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(50) int size) {
        return conversations.mine(me, page, size);
    }

    @GetMapping("/conversations/{id}")
    ConversationResponse get(@PathVariable UUID id, CurrentUser me) {
        return conversations.get(id, me);
    }

    @GetMapping("/conversations/{id}/messages")
    MessagePage history(@PathVariable UUID id, CurrentUser me,
            @RequestParam(required = false) @Min(0) Long after,
            @RequestParam(required = false) @Min(1) Long before,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        return conversations.history(id, after, before, limit, me);
    }

    @PostMapping("/conversations/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    MessageResponse send(@PathVariable UUID id, @Valid @RequestBody SendMessageRequest body, CurrentUser me) {
        return conversations.send(id, body.body(), me);
    }
}
