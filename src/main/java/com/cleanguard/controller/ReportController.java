package com.cleanguard.controller;

import com.cleanguard.model.Report;
import com.cleanguard.service.NotificationService;
import com.cleanguard.service.ReportService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.util.List;
import java.util.Optional;

@Controller
public class ReportController {

    @Autowired
    private ReportService reportService;

    @Autowired
    private NotificationService notificationService;

    // Show reports page
    @GetMapping("/reports")
    public String reports(HttpSession session, Model model) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        List<Report> reports = reportService.getAllReports();
        model.addAttribute("reports", reports);
        model.addAttribute("totalReports", reportService.countReports());
        model.addAttribute("userName", session.getAttribute("userName"));
        model.addAttribute("userRole", session.getAttribute("userRole"));

        model.addAttribute("generatedReports", reportService.countByStatus("GENERATED"));
        model.addAttribute("pendingReports", reportService.countByStatus("PENDING"));

        // FIX: was notificationService.countUnread() — a global, unfiltered
        // count. Now uses the existing role-scoped countVisibleUnread(role)
        // method so this badge matches the Notifications page for the same
        // logged-in user instead of leaking a system-wide number.
        String currentRole = (String) session.getAttribute("userRole");
        model.addAttribute("unreadNotificationCount", notificationService.countVisibleUnread(currentRole));

        // Real total downloads, summed from the download_count column.
        model.addAttribute("totalDownloads", reportService.getTotalDownloads());

        return "reports";
    }

    // Generate new report — creates the DB row and a real PDF file on disk
    @PostMapping("/reports/generate")
    public String generateReport(
            @RequestParam String reportName,
            @RequestParam String reportType,
            HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        String generatedBy = (String) session.getAttribute("userName");
        reportService.generateReport(reportName, reportType, generatedBy);

        return "redirect:/reports";
    }

    // Download the real PDF for a report. Only authenticated users may
    // download. Download count increments only after the report row is
    // confirmed to exist AND its PDF file is confirmed present on disk —
    // never before, never on a failed/missing lookup.
    @GetMapping("/reports/download/{id}")
    public ResponseEntity<?> downloadReport(
            @PathVariable Long id,
            HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return ResponseEntity.status(302).header(HttpHeaders.LOCATION, "/login").build();
        }

        Optional<Report> reportOpt = reportService.getReportById(id);
        if (reportOpt.isEmpty()) {
            return ResponseEntity.status(404).body("Report not found.");
        }

        Report report = reportOpt.get();
        File file = reportService.resolveReportFile(report);

        if (file == null) {
            return ResponseEntity.status(404)
                    .body("The PDF for this report is not available. Try regenerating it.");
        }

        reportService.incrementDownloadCount(id);

        Resource resource = new FileSystemResource(file);
        String downloadName = "RPT-" + String.format("%03d", report.getId()) + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadName + "\"")
                .body(resource);
    }

    // Delete report — removes the associated PDF file (if any) and the
    // database record. No orphan files, no orphan tracking rows.
    @PostMapping("/reports/delete/{id}")
    public String deleteReport(
            @PathVariable Long id,
            HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        reportService.deleteReport(id);
        return "redirect:/reports";
    }
}