package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.MaterialRequest;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Material;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.MaterialRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MaterialService {

    private final MaterialRepository materialRepository;
    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;

    public MaterialService(MaterialRepository materialRepository,
                           UserRepository userRepository,
                           TeacherRepository teacherRepository,
                           CourseSectionRepository courseSectionRepository,
                           TeacherCourseSectionRepository teacherCourseSectionRepository) {
        this.materialRepository = materialRepository;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
    }

    @Transactional
    public MaterialResponse postMaterial(String teacherEmail, MaterialRequest request) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));

        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");
        String title = InputValidation.requireText(request.getTitle(), "title", 200);
        String fileUrl = InputValidation.optionalText(request.getFileUrl(), "fileUrl", 500);
        String materialType = InputValidation.optionalText(request.getMaterialType(), "materialType", 50);

        CourseSection courseSection = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSection.getId());

        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        Material material = new Material();
        material.setCourseSection(courseSection);
        material.setTeacher(teacher);
        material.setTitle(title);
        material.setDescription(request.getDescription());
        material.setFileUrl(fileUrl);
        material.setMaterialType(materialType);
        material = materialRepository.save(material);

        MaterialResponse response = new MaterialResponse();
        response.setMaterialId(material.getId());
        response.setTitle(material.getTitle());
        response.setDescription(material.getDescription());
        response.setFileUrl(material.getFileUrl());
        response.setMaterialType(material.getMaterialType());
        response.setCourseSectionCode(courseSection.getSectionCode());
        return response;
    }
}