package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConversationRepository extends JpaRepository<Conversation, Integer> {

    @Query("""
            select p1.conversation from ConversationParticipant p1, ConversationParticipant p2
            where p1.conversation = p2.conversation
              and p1.user.id = :userId and p2.user.id = :otherUserId
            """)
    List<Conversation> findSharedConversations(@Param("userId") Integer userId,
                                               @Param("otherUserId") Integer otherUserId);
}
