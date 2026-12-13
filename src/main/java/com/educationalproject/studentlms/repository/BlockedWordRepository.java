package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.BlockedWord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BlockedWordRepository extends JpaRepository<BlockedWord, Integer> {
    List<BlockedWord> findAllByOrderByWordAsc();

    boolean existsByWord(String word);
}
