package com.educationalproject.studentlms.service;

import java.util.List;
import java.util.Comparator;
import com.educationalproject.studentlms.dto.UpdateMaterialRequest;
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
    private final TeacherAccess teacherAccess;

    public MaterialService(MaterialRepository materialRepository,
                           UserRepository userRepository,
                           TeacherRepository teacherRepository,
                           CourseSectionRepository courseSectionRepository,
                           TeacherCourseSectionRepository teacherCourseSectionRepository,
                           TeacherAccess teacherAccess) {
        this.materialRepository = materialRepository;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.teacherAccess = teacherAccess;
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
        response.setVersion(material.getVersion());
        return response;
    }

    /** Replaces a material's details. Any teacher of the section may edit it. */
    @Transactional
    public MaterialResponse updateMaterial(String teacherEmail, Integer materialId, UpdateMaterialRequest request) {
        Material material = findOwn(teacherEmail, materialId);
        com.educationalproject.studentlms.util.Versions.check(material.getVersion(), request.getVersion());
        material.setTitle(InputValidation.requireText(request.getTitle(), "title", 200));
        material.setDescription(request.getDescription());
        material.setFileUrl(InputValidation.optionalText(request.getFileUrl(), "fileUrl", 500));
        material.setMaterialType(InputValidation.optionalText(request.getMaterialType(), "materialType", 50));
        materialRepository.save(material);
        return toResponse(material);
    }

    @Transactional
    public void deleteMaterial(String teacherEmail, Integer materialId) {
        materialRepository.delete(findOwn(teacherEmail, materialId));
    }

    /** The section's materials, newest first, for a teacher of the section. */
    @Transactional(readOnly = true)
    public List<MaterialResponse> sectionMaterials(String teacherEmail, Integer courseSectionId) {
        teacherAccess.requireTeaches(teacherEmail, courseSectionId);
        return materialRepository.findByCourseSectionId(courseSectionId).stream()
                .sorted(Comparator.comparing(Material::getId).reversed())
                .map(MaterialService::toResponse)
                .toList();
    }

    private Material findOwn(String teacherEmail, Integer materialId) {
        Material material = materialRepository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Material not found: " + materialId));
        teacherAccess.requireTeaches(teacherEmail, material.getCourseSection().getId());
        return material;
    }

    private static MaterialResponse toResponse(Material material) {
        MaterialResponse response = new MaterialResponse();
        response.setMaterialId(material.getId());
        response.setTitle(material.getTitle());
        response.setDescription(material.getDescription());
        response.setFileUrl(material.getFileUrl());
        response.setMaterialType(material.getMaterialType());
        response.setCourseSectionCode(material.getCourseSection().getSectionCode());
        response.setVersion(material.getVersion());
        return response;
    }
}
