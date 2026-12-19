package com.whrm.reports;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.whrm.audit.AuditLog;
import com.whrm.audit.AuditLogRepository;
import com.whrm.emergency.EmergencyAccessEvent;
import com.whrm.emergency.EmergencyAccessEventRepository;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.Allergy;
import com.whrm.records.AllergyRepository;
import com.whrm.records.Condition;
import com.whrm.records.ConditionRepository;
import com.whrm.records.HealthRecord;
import com.whrm.records.HealthRecordRepository;
import com.whrm.records.Medication;
import com.whrm.records.MedicationRepository;
import com.whrm.reports.PatientPdfReportService.GeneratedFile;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Generates CSV and PDF exports for patients and administrators. */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final Font TITLE_FONT = FontFactory.getFont(
            FontFactory.HELVETICA_BOLD, 14, new Color(15, 23, 42));
    private static final Font HEADER_FONT = FontFactory.getFont(
            FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
    private static final Font BODY_FONT = FontFactory.getFont(
            FontFactory.HELVETICA, 8, Color.BLACK);

    private final PatientProfileService patientService;
    private final ConditionRepository conditionRepo;
    private final AllergyRepository allergyRepo;
    private final MedicationRepository medicationRepo;
    private final HealthRecordRepository recordRepo;
    private final EmergencyAccessEventRepository emergencyRepo;
    private final AuditLogRepository auditRepo;

    /** Constructor injection. */
    public ReportService(
            PatientProfileService patientService,
            ConditionRepository conditionRepo,
            AllergyRepository allergyRepo,
            MedicationRepository medicationRepo,
            HealthRecordRepository recordRepo,
            EmergencyAccessEventRepository emergencyRepo,
            AuditLogRepository auditRepo) {
        this.patientService = patientService;
        this.conditionRepo = conditionRepo;
        this.allergyRepo = allergyRepo;
        this.medicationRepo = medicationRepo;
        this.recordRepo = recordRepo;
        this.emergencyRepo = emergencyRepo;
        this.auditRepo = auditRepo;
    }

    /** Generate multi-section patient CSV export. */
    public GeneratedFile generatePatientCsv(UUID userId) {
        PatientProfile p = patientService.requireProfileByUserId(userId);
        UUID pid = p.getId();

        StringBuilder sb = new StringBuilder();
        sb.append("SECTION,WHRM_ID,FULL_NAME,DOB,GENDER,BLOOD_GROUP,EMERGENCY_CONTACT,EMERGENCY_PHONE,INSURER\n");
        sb.append(csvRow("PROFILE", p.getWhrmId(), p.getFullName(),
                str(p.getDateOfBirth()), p.getGender(), p.getBloodGroup(),
                p.getEmergencyContactName(), p.getEmergencyContactPhone(), p.getInsurerName()));

        sb.append("\nCONDITION_NAME,ICD_CODE,DIAGNOSED_AT,NOTES\n");
        for (Condition c : conditionRepo.findByPatientIdOrderByCreatedAtDesc(pid)) {
            sb.append(csvRow(c.getName(), c.getIcdCode(), str(c.getDiagnosedAt()), c.getNotes()));
        }

        sb.append("\nALLERGY_SUBSTANCE,REACTION,SEVERITY\n");
        for (Allergy a : allergyRepo.findByPatientIdOrderByCreatedAtDesc(pid)) {
            sb.append(csvRow(a.getSubstance(), a.getReaction(),
                    a.getSeverity() != null ? a.getSeverity().name() : ""));
        }

        sb.append("\nMEDICATION_NAME,DOSAGE,FREQUENCY,START_DATE,END_DATE,PRESCRIBING_DOCTOR\n");
        for (Medication m : medicationRepo.findByPatientIdOrderByCreatedAtDesc(pid)) {
            sb.append(csvRow(m.getName(), m.getDosage(), m.getFrequency(),
                    str(m.getStartDate()), str(m.getEndDate()), m.getPrescribingDoctor()));
        }

        sb.append("\nRECORD_ID,TYPE,TITLE,RECORD_DATE,NOTES,FILE_NAME\n");
        for (HealthRecord r : recordRepo.findByPatientIdOrderByRecordDateDescCreatedAtDesc(pid)) {
            sb.append(csvRow(r.getId().toString(), r.getType().name(), r.getTitle(),
                    str(r.getRecordDate()), r.getNotes(), r.getFileOriginalName()));
        }

        return new GeneratedFile(sb.toString().getBytes(StandardCharsets.UTF_8), p.getWhrmId());
    }

    /** Generate admin emergency-access-events report (CSV or PDF). */
    public byte[] generateAdminEmergencyReport(
            OffsetDateTime from, OffsetDateTime to, String format) {
        List<EmergencyAccessEvent> events = emergencyRepo.findForReport(from, to);
        if ("pdf".equalsIgnoreCase(format)) {
            return renderEmergencyPdf(events);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("ID,PATIENT_ID,PATIENT_WHRM_ID,ACCESS_TYPE,ACTOR_USER_ID,REASON,IP_ADDRESS,REVIEWED,CREATED_AT\n");
        for (EmergencyAccessEvent e : events) {
            sb.append(csvRow(
                    e.getId().toString(),
                    e.getPatient().getId().toString(),
                    e.getPatient().getWhrmId(),
                    e.getAccessType().name(),
                    e.getActorUser() != null ? e.getActorUser().getId().toString() : "",
                    e.getBreakGlassReason(),
                    e.getIpAddress(),
                    Boolean.toString(e.isReviewed()),
                    e.getCreatedAt().toString()));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Generate admin audit-log report (CSV or PDF). */
    public byte[] generateAdminAuditReport(
            OffsetDateTime from, OffsetDateTime to, String format) {
        List<AuditLog> entries = auditRepo.findForReport(from, to);
        if ("pdf".equalsIgnoreCase(format)) {
            return renderAuditPdf(entries);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("ID,EVENT_TYPE,ACTOR_USER_ID,RESOURCE_TYPE,RESOURCE_ID,OUTCOME,IP_ADDRESS,CORRELATION_ID,CREATED_AT\n");
        for (AuditLog a : entries) {
            sb.append(csvRow(
                    a.getId().toString(),
                    a.getEventType(),
                    str(a.getActorUserId()),
                    a.getTargetResourceType(),
                    str(a.getTargetResourceId()),
                    a.getOutcome().name(),
                    a.getIpAddress(),
                    a.getCorrelationId(),
                    a.getCreatedAt().toString()));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] renderEmergencyPdf(List<EmergencyAccessEvent> events) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 28, 28, 32, 28);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();
            doc.add(new Paragraph("WHRM — Emergency Access Events Report", TITLE_FONT));
            doc.add(new Paragraph("Total events: " + events.size(), BODY_FONT));

            PdfPTable table = tableWithHeaders(
                    new String[]{"Timestamp", "WHRM ID", "Type", "IP", "Reviewed", "Reason"});
            for (EmergencyAccessEvent e : events) {
                addCell(table, e.getCreatedAt().toString());
                addCell(table, e.getPatient().getWhrmId());
                addCell(table, e.getAccessType().name());
                addCell(table, safe(e.getIpAddress()));
                addCell(table, e.isReviewed() ? "Yes" : "No");
                addCell(table, safe(e.getBreakGlassReason()));
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Failed to build emergency PDF report", ex);
        }
    }

    private byte[] renderAuditPdf(List<AuditLog> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 28, 28, 32, 28);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();
            doc.add(new Paragraph("WHRM — Audit Log Report", TITLE_FONT));
            doc.add(new Paragraph("Total entries: " + entries.size(), BODY_FONT));

            PdfPTable table = tableWithHeaders(
                    new String[]{"Timestamp", "Event", "Outcome", "Actor", "Resource", "IP"});
            for (AuditLog a : entries) {
                addCell(table, a.getCreatedAt().toString());
                addCell(table, a.getEventType());
                addCell(table, a.getOutcome().name());
                addCell(table, str(a.getActorUserId()));
                addCell(table, safe(a.getTargetResourceType()));
                addCell(table, safe(a.getIpAddress()));
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Failed to build audit PDF report", ex);
        }
    }

    private PdfPTable tableWithHeaders(String[] headers) {
        PdfPTable table = new PdfPTable(headers.length);
        table.setWidthPercentage(100);
        table.setSpacingBefore(8f);
        for (String h : headers) {
            PdfPCell c = new PdfPCell(new Phrase(h, HEADER_FONT));
            c.setBackgroundColor(new Color(30, 64, 175));
            c.setPadding(4f);
            table.addCell(c);
        }
        return table;
    }

    private void addCell(PdfPTable table, String val) {
        PdfPCell c = new PdfPCell(new Phrase(val, BODY_FONT));
        c.setPadding(4f);
        table.addCell(c);
    }

    private String csvRow(String... cols) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) {
                row.append(',');
            }
            row.append(escapeCsv(cols[i]));
        }
        row.append('\n');
        return row.toString();
    }

    private String escapeCsv(String val) {
        if (val == null) {
            return "";
        }
        String clean = val.replace("\"", "\"\"");
        if (clean.contains(",") || clean.contains("\"")
                || clean.contains("\n") || clean.contains("\r")) {
            return "\"" + clean + "\"";
        }
        return clean;
    }

    private String str(Object obj) {
        return obj != null ? obj.toString() : "";
    }

    private String safe(String val) {
        return val != null && !val.isBlank() ? val : "-";
    }
}
