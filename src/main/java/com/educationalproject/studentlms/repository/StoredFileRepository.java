package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface StoredFileRepository extends JpaRepository<StoredFile, Integer> {

    List<StoredFile> findBySubmissionIdInOrderById(Collection<Integer> submissionIds);

    List<StoredFile> findByMaterialIdInOrderById(Collection<Integer> materialIds);

    List<StoredFile> findByExamIdInOrderById(Collection<Integer> examIds);
}
