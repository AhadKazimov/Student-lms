package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.service.StoredFileService;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The "files" parts of a form, as StoredFileService takes them. */
final class Uploads {

    private Uploads() {
    }

    static List<StoredFileService.Upload> of(List<MultipartFile> files) throws IOException {
        List<StoredFileService.Upload> uploads = new ArrayList<>();
        for (MultipartFile f : files == null ? List.<MultipartFile>of() : files) {
            uploads.add(new StoredFileService.Upload(f.getOriginalFilename(), f.getBytes()));
        }
        return uploads;
    }
}
