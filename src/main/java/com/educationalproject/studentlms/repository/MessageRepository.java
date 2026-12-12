package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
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

    /** The newest messages of a conversation, newest first; with beforeId, only those older than it. */
    @Query("""
            select m from Message m join fetch m.sender
            where m.conversation.id = :conversationId and (:beforeId is null or m.id < :beforeId)
            order by m.id desc
            """)
    List<Message> findNewest(@Param("conversationId") Integer conversationId, @Param("beforeId") Integer beforeId,
                             Pageable pageable);

    long countByConversationIdAndSenderIdNotAndIsReadFalse(Integer conversationId, Integer userId);

    @Modifying
    @Query("""
            update Message m set m.isRead = true
            where m.conversation.id = :conversationId and m.sender.id <> :userId and m.isRead = false
            """)
    int markReadForRecipient(@Param("conversationId") Integer conversationId, @Param("userId") Integer userId);
}
