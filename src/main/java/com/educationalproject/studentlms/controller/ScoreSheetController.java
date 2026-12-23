package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.service.ScoreSheetService;
import com.educationalproject.studentlms.service.ScoreSheetService.SaveScores;
import com.educationalproject.studentlms.service.ScoreSheetService.Saved;
import com.educationalproject.studentlms.service.ScoreSheetService.SheetCheck;
import com.educationalproject.studentlms.service.ScoreSheetService.SheetRow;
import com.educationalproject.studentlms.util.ServerMessages;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Scores of an assessment from a CSV file: checked first, then saved as the teacher saw them. */
@RestController
@RequestMapping("/api/teacher/assessments/{id}/scores")
public class ScoreSheetController {

    private final ScoreSheetService sheets;

    public ScoreSheetController(ScoreSheetService sheets) {
        this.sheets = sheets;
    }

    /** What each row would do; nothing is saved. */
    @PostMapping(value = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SheetCheck check(@PathVariable Integer id, @RequestParam("file") MultipartFile file, Authentication auth,
                            HttpServletRequest request) throws IOException {
        if (file.getSize() > AdminImportController.MAX_BYTES) {
            throw new MaxUploadSizeExceededException(AdminImportController.MAX_BYTES);
        }
        String lang = ServerMessages.language(request);
        return new SheetCheck(sheets.check(auth.getName(), id, file.getBytes()).rows().stream()
                .map(r -> r.message() == null ? r : new SheetRow(r.row(), r.universityNumber(), r.studentName(), r.outcome(),
                        ServerMessages.translate(r.message(), lang), r.studentId(), r.submissionId(), r.version(), r.oldScore(), r.score(), r.feedback()))
                .toList());
    }

    @PostMapping
    public Saved save(@PathVariable Integer id, @RequestBody SaveScores request, Authentication auth) {
        return sheets.save(auth.getName(), id, request);
    }
}
