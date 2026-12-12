package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Replies of the CSV import (admin). */
public final class ImportViews {

    private ImportViews() {
    }

    /** One problem; row is the spreadsheet row number (the header is row 1). */
    public record RowProblem(long row, String message) {
    }

    /**
     * The check of a file: nothing is saved. fileProblems are about the file as a whole (encoding, columns,
     * size); when there are any, no row was checked. canImport is true only when the file and every row are OK.
     */
    public record ImportReport(String kind, String fileName, int rows, int okRows, List<String> fileProblems,
                               List<RowProblem> problems, boolean canImport) {
    }

    /** A new account and its one-time login code, to hand out. */
    public record ImportedAccount(String firstName, String lastName, String email, String universityNumber,
                                  String code, LocalDateTime expiresAt) {
    }

    public record ImportResult(String kind, String fileName, int imported, List<ImportedAccount> accounts, int emailed) {
    }
}
