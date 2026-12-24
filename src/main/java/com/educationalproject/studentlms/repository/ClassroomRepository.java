package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Classroom;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ClassroomRepository extends JpaRepository<Classroom, Integer> {

    /** Loads the classroom with a row lock, so two schedules cannot be booked into it at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Classroom c where c.id = :id")
    Optional<Classroom> findByIdForUpdate(@Param("id") Integer id);

    boolean existsByBuildingId(Integer buildingId);

    boolean existsByBuildingIdAndRoomNumberIgnoreCase(Integer buildingId, String roomNumber);
}
