package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ConversationResponse;
import com.educationalproject.studentlms.dto.MessageResponse;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.dto.UserSummaryResponse;
import com.educationalproject.studentlms.service.MessagingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** One-to-one messaging between any two logged-in users (admin, teacher or student). */
@RestController
@RequestMapping("/api/messages")
public class MessagingController {

    private final MessagingService messagingService;

    public MessagingController(MessagingService messagingService) {
        this.messagingService = messagingService;
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserSummaryResponse>> searchUsers(@RequestParam(defaultValue = "") String query,
                                                                 Authentication authentication) {
        return ResponseEntity.ok(messagingService.searchUsers(authentication.getName(), query));
    }

    @PostMapping("/conversations")
    public ResponseEntity<ConversationResponse> startConversation(@RequestBody StartConversationRequest request,
                                                                  Authentication authentication) {
        return ResponseEntity.ok(messagingService.startConversation(authentication.getName(), request));
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<ConversationResponse>> getMyConversations(Authentication authentication) {
        return ResponseEntity.ok(messagingService.getMyConversations(authentication.getName()));
    }

    @GetMapping("/conversations/{conversationId}")
    public ResponseEntity<List<MessageResponse>> getMessages(@PathVariable Integer conversationId,
                                                             Authentication authentication) {
        return ResponseEntity.ok(messagingService.getMessages(authentication.getName(), conversationId));
    }

    @PostMapping("/conversations/{conversationId}")
    public ResponseEntity<MessageResponse> sendMessage(@PathVariable Integer conversationId,
                                                       @RequestBody SendMessageRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(messagingService.sendMessage(authentication.getName(), conversationId, request));
    }
}
