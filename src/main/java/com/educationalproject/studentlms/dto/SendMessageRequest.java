package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SendMessageRequest {
    private String messageText;
    private String fileUrl;
    /** Optional: an assessment to show as a card that opens it (see GET .../conversations/{id}/tasks). */
    private Integer assessmentId;
}
