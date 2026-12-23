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
    private final StoredFileService files;

    public MaterialService(MaterialRepository materialRepository,
                           UserRepository userRepository,
                           TeacherRepository teacherRepository,
                           CourseSectionRepository courseSectionRepository,
                           TeacherCourseSectionRepository teacherCourseSectionRepository,
                           TeacherAccess teacherAccess,
                           StoredFileService files) {
        this.files = files;
        this.materialRepository = materialRepository;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.teacherAccess = teacherAccess;
    }

    @Transactional
    public MaterialResponse postMaterial(String teacherEmail, MaterialRequest request) {
        return postMaterial(teacherEmail, request, List.of());
    }

    /** Posts a material with its files: all of it is saved, or none. */
    @Transactional
    public MaterialResponse postMaterial(String teacherEmail, MaterialRequest request, List<StoredFileService.Upload> uploads) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));

        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");
        String title = InputValidation.requireText(request.getTitle(), "title", 200);
        String fileUrl = InputValidation.optionalLink(request.getFileUrl(), "fileUrl");
        String materialType = InputValidation.optionalText(request.getMaterialType(), "materialType", 50);

        CourseSection courseSection = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSection.getId());

        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        List<StoredFileService.Upload> checked = StoredFileService.check(uploads);
        Material material = new Material();
        material.setCourseSection(courseSection);
        material.setTeacher(teacher);
        material.setTitle(title);
        material.setDescription(InputValidation.optionalText(request.getDescription(), "description", InputValidation.MAX_COMMENT));
        material.setFileUrl(fileUrl);
        material.setMaterialType(materialType);
        Material saved = materialRepository.save(material);
        files.store(checked, f -> f.setMaterial(saved));
        return withFiles(List.of(saved)).get(0);
    }

    /** Replaces a material's details. Any teacher of the section may edit it. */
    @Transactional
    public MaterialResponse updateMaterial(String teacherEmail, Integer materialId, UpdateMaterialRequest request) {
        return updateMaterial(teacherEmail, materialId, request, List.of(), List.of());
    }

    /** The same, also taking away the files with these ids and adding others. The other files stay. */
    @Transactional
    public MaterialResponse updateMaterial(String teacherEmail, Integer materialId, UpdateMaterialRequest request,
                                           List<Integer> removeFiles, List<StoredFileService.Upload> uploads) {
        Material material = findOwn(teacherEmail, materialId);
        com.educationalproject.studentlms.util.Versions.check(material.getVersion(), request.getVersion());
        material.setTitle(InputValidation.requireText(request.getTitle(), "title", 200));
        material.setDescription(InputValidation.optionalText(request.getDescription(), "description", InputValidation.MAX_COMMENT));
        material.setFileUrl(InputValidation.optionalLink(request.getFileUrl(), "fileUrl"));
        material.setMaterialType(InputValidation.optionalText(request.getMaterialType(), "materialType", 50));
        materialRepository.save(material);
        files.change(material, removeFiles, uploads);
        return withFiles(List.of(material)).get(0);
    }

    @Transactional
    public void deleteMaterial(String teacherEmail, Integer materialId) {
        materialRepository.delete(findOwn(teacherEmail, materialId));
    }

    /** The section's materials, newest first, for a teacher of the section. */
    @Transactional(readOnly = true)
    public List<MaterialResponse> sectionMaterials(String teacherEmail, Integer courseSectionId) {
        teacherAccess.requireTeaches(teacherEmail, courseSectionId);
        return withFiles(materialRepository.findByCourseSectionId(courseSectionId).stream()
                .sorted(Comparator.comparing(Material::getId).reversed())
                .toList());
    }

    private Material findOwn(String teacherEmail, Integer materialId) {
        Material material = materialRepository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Material not found: " + materialId));
        teacherAccess.requireTeaches(teacherEmail, material.getCourseSection().getId());
        return material;
    }

    private List<MaterialResponse> withFiles(List<Material> materials) {
        var byMaterial = files.ofMaterials(materials.stream().map(Material::getId).toList());
        return materials.stream().map(m -> {
            MaterialResponse response = toResponse(m);
            response.setFiles(byMaterial.getOrDefault(m.getId(), List.of()));
            return response;
        }).toList();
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
