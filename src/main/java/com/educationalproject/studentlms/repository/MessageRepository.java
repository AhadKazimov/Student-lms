package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Integer> {
    List<Message> findByConversationIdOrderByIdAsc(Integer conversationId);

    Optional<Message> findFirstByConversationIdOrderByIdDesc(Integer conversationId);

    long countByConversationIdAndSenderIdNotAndIsReadFalse(Integer conversationId, Integer userId);

    @Modifying
    @Query("""
            update Message m set m.isRead = true
            where m.conversation.id = :conversationId and m.sender.id <> :userId and m.isRead = false
            """)
    int markReadForRecipient(@Param("conversationId") Integer conversationId, @Param("userId") Integer userId);
}
