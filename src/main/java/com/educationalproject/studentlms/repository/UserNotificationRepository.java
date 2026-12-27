package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.UserNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Integer> {

    @Query("select n from UserNotification n where n.userId = :userId order by n.id desc")
    Page<UserNotification> findNewest(@Param("userId") Integer userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(Integer userId);

    @Query("""
            select count(n) > 0 from UserNotification n
            where n.userId = :userId and n.threadKey = :threadKey and n.createdAt >= :since""")
    boolean existsInThreadSince(@Param("userId") Integer userId, @Param("threadKey") String threadKey,
                                @Param("since") LocalDateTime since);

    @Modifying
    @Query("update UserNotification n set n.readAt = :now where n.userId = :userId and n.id = :id and n.readAt is null")
    int markRead(@Param("userId") Integer userId, @Param("id") Integer id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("update UserNotification n set n.readAt = :now where n.userId = :userId and n.id <= :upTo and n.readAt is null")
    int markAllRead(@Param("userId") Integer userId, @Param("upTo") Integer upTo, @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from UserNotification n where n.createdAt < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
