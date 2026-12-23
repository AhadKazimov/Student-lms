package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.service.SubmissionFileService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** The files students handed in, for the student and the section's teachers. */
@RestController
@RequestMapping("/api/submission-files")
public class SubmissionFileController {

    private final SubmissionFileService files;

    public SubmissionFileController(SubmissionFileService files) {
        this.files = files;
    }

    /** Always a download of plain bytes, whatever the file claims to be, so a browser never runs what is in it. */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> download(@PathVariable Integer id, Authentication authentication) {
        SubmissionFileService.Download file = files.download(authentication.getName(), id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.content());
    }
}
