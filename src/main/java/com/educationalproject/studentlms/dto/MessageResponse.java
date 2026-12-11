package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class MessageResponse {
    private Integer messageId;
    private Integer conversationId;
    private Integer senderId;
    private String senderName;
    private String messageText;
    private String fileUrl;
    private LocalDateTime sentAt;
    private Boolean isRead;
}
