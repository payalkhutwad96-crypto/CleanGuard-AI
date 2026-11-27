package com.cleanguard.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reports")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_name", nullable = false)
    private String reportName;

    @Column(name = "report_type")
    private String reportType; // INCIDENT, ANALYTICS, ZONE, OFFICER

    @Column(name = "generated_by")
    private String generatedBy;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_size")
    private String fileSize;

    @Column(name = "status")
    private String status; // GENERATED, PENDING, FAILED

    @Column(name = "generated_at")
    private LocalDateTime generatedAt;

    // Real download tracking. columnDefinition gives existing/legacy rows
    // a DB-level default of 0 when Hibernate (ddl-auto=update) adds this
    // column to the existing "reports" table; getDownloadCount() below is
    // additionally null-safe for any row that still reads back as NULL.
    @Column(name = "download_count", columnDefinition = "INT DEFAULT 0")
    private Integer downloadCount;

    public Report() {
        this.generatedAt = LocalDateTime.now();
        this.status = "PENDING";
        this.downloadCount = 0;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getReportName() { return reportName; }
    public void setReportName(String reportName) { this.reportName = reportName; }

    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }

    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getFileSize() { return fileSize; }
    public void setFileSize(String fileSize) { this.fileSize = fileSize; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(LocalDateTime generatedAt) { this.generatedAt = generatedAt; }

    // Null-safe: existing pre-migration rows may read back as NULL from
    // the DB until they're ever updated. Every caller sees 0, never null.
    public Integer getDownloadCount() {
        return downloadCount == null ? 0 : downloadCount;
    }

    public void setDownloadCount(Integer downloadCount) {
        this.downloadCount = downloadCount == null ? 0 : downloadCount;
    }
}