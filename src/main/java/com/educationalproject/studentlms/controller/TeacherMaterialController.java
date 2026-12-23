package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.MaterialRequest;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.dto.UpdateMaterialRequest;
import com.educationalproject.studentlms.service.MaterialService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/teacher")
public class TeacherMaterialController {

    private final MaterialService materialService;

    public TeacherMaterialController(MaterialService materialService) {
        this.materialService = materialService;
    }

    @PostMapping("/materials")
    public ResponseEntity<MaterialResponse> postMaterial(@RequestBody MaterialRequest request, Authentication authentication) {
        String teacherEmail = authentication.getName();
        MaterialResponse response = materialService.postMaterial(teacherEmail, request);
        return ResponseEntity.ok(response);
    }

    /** The same with files: a form with the same fields and one "files" part per file. */
    @PostMapping(value = "/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MaterialResponse postWithFiles(@RequestParam Integer courseSectionId, @RequestParam String title,
                                          @RequestParam(required = false) String description,
                                          @RequestParam(required = false) String fileUrl,
                                          @RequestParam(required = false) String materialType,
                                          @RequestParam(required = false) List<MultipartFile> files,
                                          Authentication authentication) throws IOException {
        MaterialRequest request = new MaterialRequest();
        request.setCourseSectionId(courseSectionId);
        request.setTitle(title);
        request.setDescription(description);
        request.setFileUrl(fileUrl);
        request.setMaterialType(materialType);
        return materialService.postMaterial(authentication.getName(), request, Uploads.of(files));
    }

    /** An edit with files: "files" are added, and those whose ids are in "removeFiles" are deleted. */
    @PutMapping(value = "/materials/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MaterialResponse updateWithFiles(@PathVariable Integer id, @RequestParam String title,
                                            @RequestParam(required = false) String description,
                                            @RequestParam(required = false) String fileUrl,
                                            @RequestParam(required = false) String materialType,
                                            @RequestParam(required = false) Integer version,
                                            @RequestParam(required = false) List<Integer> removeFiles,
                                            @RequestParam(required = false) List<MultipartFile> files,
                                            Authentication authentication) throws IOException {
        UpdateMaterialRequest request = new UpdateMaterialRequest();
        request.setTitle(title);
        request.setDescription(description);
        request.setFileUrl(fileUrl);
        request.setMaterialType(materialType);
        request.setVersion(version);
        return materialService.updateMaterial(authentication.getName(), id, request,
                removeFiles == null ? List.of() : removeFiles, Uploads.of(files));
    }
}