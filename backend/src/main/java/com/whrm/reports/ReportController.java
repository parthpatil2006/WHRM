package com.whrm.reports;

import com.whrm.reports.PatientPdfReportService.GeneratedFile;
import com.whrm.users.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for patient and admin PDF/CSV report downloads. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Reports", description = "Patient PDF/CSV exports and admin emergency/audit reports")
public class ReportController {

    private final PatientPdfReportService pdfReportService;
    private final ReportService reportService;

    /** Constructor injection. */
    public ReportController(
            PatientPdfReportService pdfReportService,
            ReportService reportService) {
        this.pdfReportService = pdfReportService;
        this.reportService = reportService;
    }

    /** Patient downloads printable PDF health summary. */
    @GetMapping("/patients/me/report/pdf")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<byte[]> getPatientPdf(@AuthenticationPrincipal User user) {
        GeneratedFile report = pdfReportService.generateForUser(user.getId());
        return attachment(report.bytes(), MediaType.APPLICATION_PDF,
                "whrm-report-" + report.whrmId() + ".pdf");
    }

    /** Patient downloads multi-section CSV data export. */
    @GetMapping("/patients/me/export/csv")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<byte[]> getPatientCsv(@AuthenticationPrincipal User user) {
        GeneratedFile export = reportService.generatePatientCsv(user.getId());
        return attachment(export.bytes(), MediaType.parseMediaType("text/csv"),
                "whrm-export-" + export.whrmId() + ".csv");
    }

    /** Admin downloads emergency events report in CSV or PDF format. */
    @GetMapping("/admin/reports/emergency")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> getAdminEmergencyReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "csv") String format) {
        byte[] bytes = reportService.generateAdminEmergencyReport(from, to, format);
        boolean isPdf = "pdf".equalsIgnoreCase(format);
        return attachment(
                bytes,
                isPdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("text/csv"),
                isPdf ? "whrm-emergency-report.pdf" : "whrm-emergency-report.csv");
    }

    /** Admin downloads audit log report in CSV or PDF format. */
    @GetMapping("/admin/reports/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> getAdminAuditReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "csv") String format) {
        byte[] bytes = reportService.generateAdminAuditReport(from, to, format);
        boolean isPdf = "pdf".equalsIgnoreCase(format);
        return attachment(
                bytes,
                isPdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("text/csv"),
                isPdf ? "whrm-audit-report.pdf" : "whrm-audit-report.csv");
    }

    private ResponseEntity<byte[]> attachment(byte[] bytes, MediaType type, String filename) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(type)
                .body(bytes);
    }
}
