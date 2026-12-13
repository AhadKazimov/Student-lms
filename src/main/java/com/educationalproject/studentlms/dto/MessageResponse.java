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
    /** When the sender last edited the text, or null. */
    private java.time.LocalDateTime editedAt;
    /** The text was deleted by its sender (deletedAt set, removedByAdmin false) or removed by an admin. */
    private boolean deleted;
    private boolean removedByAdmin;
    /** For your own messages: until when you can still edit or delete it; null when you no longer can. */
    private java.time.LocalDateTime editableUntil;
    /** You reported this message to the admins. */
    private boolean reportedByMe;
    /** The assessment the message links to, as you see it; null if none. */
    private TaskLinkView task;
}
