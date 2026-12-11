package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ConversationParticipant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConversationParticipantRepository extends JpaRepository<ConversationParticipant, Integer> {
    List<ConversationParticipant> findByUserId(Integer userId);

    List<ConversationParticipant> findByConversationId(Integer conversationId);

    boolean existsByConversationIdAndUserId(Integer conversationId, Integer userId);
}
