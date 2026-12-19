package com.whrm.reports;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.whrm.patients.PatientProfile;
import com.whrm.patients.PatientProfileRepository;
import com.whrm.patients.PatientProfileService;
import com.whrm.records.Allergy;
import com.whrm.records.AllergyRepository;
import com.whrm.records.Condition;
import com.whrm.records.ConditionRepository;
import com.whrm.records.HealthRecord;
import com.whrm.records.HealthRecordRepository;
import com.whrm.records.Medication;
import com.whrm.records.MedicationRepository;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Generates printable OpenPDF health summary reports for patients. */
@Service
@Transactional(readOnly = true)
public class PatientPdfReportService {

    private static final Font TITLE_FONT = FontFactory.getFont(
            FontFactory.HELVETICA_BOLD, 16, new Color(15, 23, 42));
    private static final Font SECTION_FONT = FontFactory.getFont(
            FontFactory.HELVETICA_BOLD, 12, new Color(30, 64, 175));
    private static final Font HEADER_FONT = FontFactory.getFont(
            FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
    private static final Font BODY_FONT = FontFactory.getFont(
            FontFactory.HELVETICA, 9, Color.BLACK);

    private final PatientProfileRepository patientRepo;
    private final PatientProfileService patientService;
    private final ConditionRepository conditionRepo;
    private final AllergyRepository allergyRepo;
    private final MedicationRepository medicationRepo;
    private final HealthRecordRepository recordRepo;

    /** Constructor injection. */
    public PatientPdfReportService(
            PatientProfileRepository patientRepo,
            PatientProfileService patientService,
            ConditionRepository conditionRepo,
            AllergyRepository allergyRepo,
            MedicationRepository medicationRepo,
            HealthRecordRepository recordRepo) {
        this.patientRepo = patientRepo;
        this.patientService = patientService;
        this.conditionRepo = conditionRepo;
        this.allergyRepo = allergyRepo;
        this.medicationRepo = medicationRepo;
        this.recordRepo = recordRepo;
    }

    /** Generate PDF bytes for a patient user. */
    public GeneratedFile generateForUser(UUID userId) {
        PatientProfile profile = patientService.requireProfileByUserId(userId);
        return new GeneratedFile(generateHealthSummary(profile.getId()), profile.getWhrmId());
    }

    /** Generate printable PDF health summary for the given patientId. */
    public byte[] generateHealthSummary(UUID patientId) {
        PatientProfile p = patientRepo.findById(patientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patient profile not found"));

        List<Condition> conditions = conditionRepo.findByPatientIdOrderByCreatedAtDesc(patientId);
        List<Allergy> allergies = allergyRepo.findByPatientIdOrderByCreatedAtDesc(patientId);
        List<Medication> medications = medicationRepo.findByPatientIdOrderByCreatedAtDesc(patientId);
        List<HealthRecord> records = recordRepo
                .findTop10ByPatientIdOrderByRecordDateDescCreatedAtDesc(patientId);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 40, 36);
        try {
            PdfWriter.getInstance(doc, out);
            doc.open();

            Paragraph title = new Paragraph("WHRM — Patient Health Summary", TITLE_FONT);
            title.setSpacingAfter(8f);
            doc.add(title);

            addProfileSection(doc, p);
            addConditionsTable(doc, conditions);
            addAllergiesTable(doc, allergies);
            addMedicationsTable(doc, medications);
            addRecordsTable(doc, records);

            doc.close();
            return out.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Failed to generate patient PDF report", ex);
        }
    }

    private void addProfileSection(Document doc, PatientProfile p) throws DocumentException {
        addSectionHeading(doc, "Patient Profile");
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        table.setSpacingAfter(10f);
        addKeyValueRow(table, "Full Name", safe(p.getFullName()));
        addKeyValueRow(table, "WHRM ID", safe(p.getWhrmId()));
        addKeyValueRow(table, "Date of Birth", String.valueOf(p.getDateOfBirth()));
        addKeyValueRow(table, "Blood Group", safe(p.getBloodGroup()));
        addKeyValueRow(table, "Emergency Contact",
                safe(p.getEmergencyContactName()) + " (" + safe(p.getEmergencyContactPhone()) + ")");
        doc.add(table);
    }

    private void addConditionsTable(Document doc, List<Condition> conditions)
            throws DocumentException {
        addSectionHeading(doc, "Active Conditions");
        if (conditions.isEmpty()) {
            doc.add(new Paragraph("No conditions recorded.", BODY_FONT));
            return;
        }
        PdfPTable table = styledTable(new String[]{"Condition", "ICD Code", "Diagnosed", "Notes"});
        for (Condition c : conditions) {
            addCell(table, safe(c.getName()));
            addCell(table, safe(c.getIcdCode()));
            addCell(table, c.getDiagnosedAt() != null ? c.getDiagnosedAt().toString() : "-");
            addCell(table, safe(c.getNotes()));
        }
        doc.add(table);
    }

    private void addAllergiesTable(Document doc, List<Allergy> allergies) throws DocumentException {
        addSectionHeading(doc, "Allergies");
        if (allergies.isEmpty()) {
            doc.add(new Paragraph("No allergies recorded.", BODY_FONT));
            return;
        }
        PdfPTable table = styledTable(new String[]{"Substance", "Reaction", "Severity"});
        for (Allergy a : allergies) {
            addCell(table, safe(a.getSubstance()));
            addCell(table, safe(a.getReaction()));
            addCell(table, a.getSeverity() != null ? a.getSeverity().name() : "-");
        }
        doc.add(table);
    }

    private void addMedicationsTable(Document doc, List<Medication> medications)
            throws DocumentException {
        addSectionHeading(doc, "Medications");
        if (medications.isEmpty()) {
            doc.add(new Paragraph("No medications recorded.", BODY_FONT));
            return;
        }
        PdfPTable table = styledTable(new String[]{"Medication", "Dosage", "Frequency", "End Date"});
        for (Medication m : medications) {
            addCell(table, safe(m.getName()));
            addCell(table, safe(m.getDosage()));
            addCell(table, safe(m.getFrequency()));
            addCell(table, m.getEndDate() != null ? m.getEndDate().toString() : "Ongoing");
        }
        doc.add(table);
    }

    private void addRecordsTable(Document doc, List<HealthRecord> records) throws DocumentException {
        addSectionHeading(doc, "Recent Health Records (Last 10)");
        if (records.isEmpty()) {
            doc.add(new Paragraph("No health records uploaded.", BODY_FONT));
            return;
        }
        PdfPTable table = styledTable(new String[]{"Title", "Type", "Date", "Notes"});
        for (HealthRecord r : records) {
            addCell(table, safe(r.getTitle()));
            addCell(table, r.getType().name());
            addCell(table, r.getRecordDate().toString());
            addCell(table, safe(r.getNotes()));
        }
        doc.add(table);
    }

    private void addSectionHeading(Document doc, String text) throws DocumentException {
        Paragraph p = new Paragraph(text, SECTION_FONT);
        p.setSpacingBefore(10f);
        p.setSpacingAfter(4f);
        doc.add(p);
    }

    private PdfPTable styledTable(String[] headers) {
        PdfPTable table = new PdfPTable(headers.length);
        table.setWidthPercentage(100);
        table.setSpacingAfter(8f);
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, HEADER_FONT));
            cell.setBackgroundColor(new Color(30, 64, 175));
            cell.setPadding(5f);
            cell.setHorizontalAlignment(Element.ALIGN_LEFT);
            table.addCell(cell);
        }
        return table;
    }

    private void addKeyValueRow(PdfPTable table, String key, String value) {
        PdfPCell k = new PdfPCell(new Phrase(key, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9)));
        k.setBackgroundColor(new Color(241, 245, 249));
        k.setPadding(4f);
        table.addCell(k);
        addCell(table, value);
    }

    private void addCell(PdfPTable table, String text) {
        PdfPCell c = new PdfPCell(new Phrase(text, BODY_FONT));
        c.setPadding(4f);
        table.addCell(c);
    }

    private String safe(String val) {
        return val != null && !val.isBlank() ? val : "-";
    }

    /** Generated report bytes and associated WHRM ID. */
    public record GeneratedFile(byte[] bytes, String whrmId) {
    }
}
