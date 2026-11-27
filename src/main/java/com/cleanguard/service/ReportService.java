package com.cleanguard.service;

import com.cleanguard.model.Report;
import com.cleanguard.repository.ReportRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class ReportService {

    @Autowired
    private ReportRepository reportRepository;

    // Configurable storage location for generated PDF files. Defaults to a
    // "report-storage" folder relative to the app's working directory.
    // Overridable via cleanguard.report.storage.dir in application.properties.
    @Value("${cleanguard.report.storage.dir:report-storage}")
    private String storageDirPath;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    // ---------- Existing read/list operations ----------

    public List<Report> getAllReports() {
        return reportRepository.findAll();
    }

    public Optional<Report> getReportById(Long id) {
        return reportRepository.findById(id);
    }

    public List<Report> getReportsByType(String reportType) {
        return reportRepository.findByReportType(reportType);
    }

    public Report saveReport(Report report) {
        return reportRepository.save(report);
    }

    public Report updateReportStatus(Long id, String status) {
        Optional<Report> existing = reportRepository.findById(id);
        if (existing.isPresent()) {
            Report report = existing.get();
            report.setStatus(status);
            return reportRepository.save(report);
        }
        return null;
    }

    public long countReports() {
        return reportRepository.count();
    }

    public long countByStatus(String status) {
        return reportRepository.countByStatus(status);
    }

    // Real total downloads across all reports, computed in the database.
    public long getTotalDownloads() {
        return reportRepository.sumAllDownloadCounts();
    }

    // ---------- Storage path resolution ----------

    private Path resolveStorageDir() throws IOException {
        Path dir = Paths.get(storageDirPath).toAbsolutePath().normalize();
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
        }
        return dir;
    }

    // ---------- Report generation (creates the DB row AND the real PDF) ----------

    public Report generateReport(String reportName, String reportType, String generatedBy) {
        Report report = new Report();
        report.setReportName(reportName);
        report.setReportType(reportType);
        report.setGeneratedBy(generatedBy);
        report.setStatus("PENDING");
        report.setDownloadCount(0); // new reports always start at 0

        // Save first to obtain a DB-generated id, used to build a
        // collision-free file name — never derived from user input.
        report = reportRepository.save(report);

        try {
            Path dir = resolveStorageDir();
            String storedFileName = "report_" + report.getId() + ".pdf";
            Path filePath = dir.resolve(storedFileName);

            writePdf(filePath, report);

            long bytes = Files.size(filePath);
            report.setFileName(storedFileName);
            report.setFileSize(formatSize(bytes));
            report.setStatus("GENERATED");
        } catch (IOException e) {
            // Genuine failure path: no crash, no fake success, no fake file reference.
            report.setStatus("FAILED");
        }

        return reportRepository.save(report);
    }

    private void writePdf(Path filePath, Report report) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                float margin = 50;
                float y = page.getMediaBox().getHeight() - margin;
                float leading = 20;

                content.beginText();
                content.setFont(PDType1Font.HELVETICA_BOLD, 18);
                content.newLineAtOffset(margin, y);
                content.showText("CleanGuard AI - System Report");
                content.endText();
                y -= leading * 2;

                content.beginText();
                content.setFont(PDType1Font.HELVETICA, 11);
                content.newLineAtOffset(margin, y);

                String generatedAt = report.getGeneratedAt() != null
                        ? report.getGeneratedAt().format(DATE_FMT)
                        : "-";

                String[] lines = new String[]{
                        "Report ID:       RPT-" + String.format("%03d", report.getId()),
                        "Report Name:     " + safe(report.getReportName()),
                        "Report Type:     " + safe(report.getReportType()),
                        "Generated By:    " + safe(report.getGeneratedBy()),
                        "Generated At:    " + generatedAt,
                        "Status:          GENERATED",
                        " ",
                        "This report was generated automatically by the CleanGuard AI",
                        "Waste Monitoring System based on records available in the",
                        "system database at the time of generation."
                };

                for (String line : lines) {
                    content.showText(line);
                    content.newLineAtOffset(0, -leading);
                }
                content.endText();
            }

            document.save(filePath.toFile());
        }
    }

    private String safe(String value) {
        return value == null ? "-" : value;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        return String.format("%.1f MB", kb / 1024.0);
    }

    // ---------- File resolution for download ----------

    // Resolves the actual PDF file for a report, or null if it does not
    // exist (never generated, generation failed, or file was removed).
    // Also defends against path traversal by confirming the resolved path
    // is still inside the configured storage directory.
    public File resolveReportFile(Report report) {
        if (report.getFileName() == null || report.getFileName().isBlank()) {
            return null;
        }
        try {
            Path dir = resolveStorageDir();
            Path filePath = dir.resolve(report.getFileName()).normalize();
            if (!filePath.startsWith(dir)) {
                return null;
            }
            File file = filePath.toFile();
            return file.exists() ? file : null;
        } catch (IOException e) {
            return null;
        }
    }

    // ---------- Download tracking ----------

    // Atomic single-statement increment via the repository — safe under
    // concurrent downloads of the same report (no read-then-save race).
    // Returns true only if a row was actually updated (i.e. the report
    // still exists at the moment of the update).
    public boolean incrementDownloadCount(Long id) {
        int updated = reportRepository.incrementDownloadCount(id);
        return updated > 0;
    }

    // ---------- Deletion ----------

    // Deletes the report's PDF file (if any) and its database row.
    // No orphan PDF files remain, and no orphan download-count record
    // exists because tracking lives on the Report row itself.
    public void deleteReport(Long id) {
        Optional<Report> existing = reportRepository.findById(id);
        if (existing.isPresent()) {
            File file = resolveReportFile(existing.get());
            if (file != null) {
                file.delete();
            }
        }
        reportRepository.deleteById(id);
    }
}