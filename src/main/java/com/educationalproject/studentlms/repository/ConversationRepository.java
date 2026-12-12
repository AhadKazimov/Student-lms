package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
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

    /** One page of a user's conversations, most recent activity (last message, or creation) first. */
    @Query(value = """
            select c from ConversationParticipant p join p.conversation c
            where p.user.id = :userId
            order by coalesce((select max(m.sentAt) from Message m where m.conversation = c), c.createdAt) desc, c.id desc
            """, countQuery = "select count(p) from ConversationParticipant p where p.user.id = :userId")
    Page<Conversation> findPageForUser(@Param("userId") Integer userId, Pageable pageable);
}
