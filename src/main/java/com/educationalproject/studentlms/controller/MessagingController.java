package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.ConversationResponse;
import com.educationalproject.studentlms.dto.MessageResponse;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.dto.UserSummaryResponse;
import com.educationalproject.studentlms.service.MessagingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import com.educationalproject.studentlms.dto.TaskLinkView;
import com.educationalproject.studentlms.dto.MessageTextRequest;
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

    /** How many messages you have not read yet, for the menu. */
    @GetMapping("/unread")
    public MessagingService.Unread unread(Authentication authentication) {
        return messagingService.unread(authentication.getName());
    }

    /** Your conversations, most recent activity first. */
    @GetMapping("/conversations")
    public ResponseEntity<PageView<ConversationResponse>> getMyConversations(@RequestParam(required = false) Integer page,
                                                                             @RequestParam(required = false) Integer size,
                                                                             Authentication authentication) {
        return ResponseEntity.ok(messagingService.getMyConversations(authentication.getName(), page, size));
    }

    /** The newest messages (50 unless size says otherwise); before=&lt;message id&gt; goes further back. */
    @GetMapping("/conversations/{conversationId}")
    public ResponseEntity<MessagingService.MessageSlice> getMessages(@PathVariable Integer conversationId,
                                                                     @RequestParam(required = false) Integer before,
                                                                     @RequestParam(required = false) Integer size,
                                                                     Authentication authentication) {
        return ResponseEntity.ok(messagingService.getMessages(authentication.getName(), conversationId, before, size));
    }

    @PostMapping("/conversations/{conversationId}")
    public ResponseEntity<MessageResponse> sendMessage(@PathVariable Integer conversationId,
                                                       @RequestBody SendMessageRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(messagingService.sendMessage(authentication.getName(), conversationId, request));
    }

    /** The tasks you can link in this conversation (see MessagingService.linkableTasks). */
    @GetMapping("/conversations/{conversationId}/tasks")
    public ResponseEntity<List<TaskLinkView>> linkableTasks(@PathVariable Integer conversationId, Authentication authentication) {
        return ResponseEntity.ok(messagingService.linkableTasks(authentication.getName(), conversationId));
    }

    /** Edits your own message; only within 15 minutes of sending it. */
    @PutMapping("/{messageId}")
    public ResponseEntity<MessageResponse> edit(@PathVariable Integer messageId, @RequestBody MessageTextRequest request,
                                                Authentication authentication) {
        return ResponseEntity.ok(messagingService.editMessage(authentication.getName(), messageId, request.text()));
    }

    /** Deletes your own message; only within 15 minutes of sending it. */
    @DeleteMapping("/{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable Integer messageId, Authentication authentication) {
        return ResponseEntity.ok(messagingService.deleteMessage(authentication.getName(), messageId));
    }

    /** Reports someone else's message to the admins; text is the optional reason. */
    @PostMapping("/{messageId}/report")
    public ResponseEntity<MessageResponse> report(@PathVariable Integer messageId,
                                                  @RequestBody(required = false) MessageTextRequest request,
                                                  Authentication authentication) {
        return ResponseEntity.ok(messagingService.reportMessage(authentication.getName(), messageId,
                request == null ? null : request.text()));
    }
}
