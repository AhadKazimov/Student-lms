package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.SubmissionFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, Integer> {

    List<SubmissionFile> findBySubmissionIdInOrderById(Collection<Integer> submissionIds);
}
