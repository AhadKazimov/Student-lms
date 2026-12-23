package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ImportViews.ImportReport;
import com.educationalproject.studentlms.dto.ImportViews.ImportResult;
import com.educationalproject.studentlms.dto.ImportViews.RowProblem;
import com.educationalproject.studentlms.util.ServerMessages;
import jakarta.servlet.http.HttpServletRequest;
import com.educationalproject.studentlms.service.ImportService;
import com.educationalproject.studentlms.service.ImportService.Kind;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * CSV import of students, teachers, courses and sections (admin only, see SecurityConfig). Check first: nothing
 * is saved. Then import: all rows or none.
 */
@RestController
@RequestMapping("/api/admin/import")
public class AdminImportController {

    /** Below the general upload limit, which is for the work students hand in. */
    public static final long MAX_BYTES = 5 * 1024 * 1024;

    private final ImportService imports;

    public AdminImportController(ImportService imports) {
        this.imports = imports;
    }

    /** A CSV with the columns and one example row. */
    @GetMapping("/{kind}/template")
    public ResponseEntity<byte[]> template(@PathVariable String kind) {
        Kind k = kind(kind);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + k.label() + "-template.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(k.template().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(value = "/{kind}/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport check(@PathVariable String kind, @RequestParam("file") MultipartFile file,
                              HttpServletRequest request) throws IOException {
        return translated(imports.check(kind(kind), name(file), bytes(file)), ServerMessages.language(request));
    }

    /** The problems in the language the request asked for. */
    private static ImportReport translated(ImportReport r, String lang) {
        return new ImportReport(r.kind(), r.fileName(), r.rows(), r.okRows(),
                r.fileProblems().stream().map(p -> ServerMessages.translate(p, lang)).toList(),
                r.problems().stream().map(p -> new RowProblem(p.row(), ServerMessages.translate(p.message(), lang))).toList(),
                r.canImport());
    }

    @PostMapping(value = "/{kind}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importAll(@PathVariable String kind, @RequestParam("file") MultipartFile file,
                                  @RequestParam(defaultValue = "false") boolean emailCodes) throws IOException {
        return imports.importAll(kind(kind), name(file), bytes(file), emailCodes);
    }

    private static byte[] bytes(MultipartFile file) throws IOException {
        if (file.getSize() > MAX_BYTES) {
            throw new org.springframework.web.multipart.MaxUploadSizeExceededException(MAX_BYTES);
        }
        return file.getBytes();
    }

    private static Kind kind(String kind) {
        return RequestParsing.parseEnum(Kind.class, kind, "kind");
    }

    private static String name(MultipartFile file) {
        String n = file.getOriginalFilename();
        if (n == null || n.isBlank()) {
            return "upload.csv";
        }
        n = n.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1);
        return n.length() > 200 ? n.substring(0, 200) : n;
    }
}
