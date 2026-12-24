package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Building;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuildingRepository extends JpaRepository<Building, Integer> {

    boolean existsByNameIgnoreCase(String name);
}