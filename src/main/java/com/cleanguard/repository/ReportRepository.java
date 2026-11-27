package com.cleanguard.repository;

import com.cleanguard.model.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findByReportType(String reportType);

    long countByStatus(String status);

    // Atomic, single-statement increment (COALESCE guards legacy NULL rows
    // at the DB level too) — safe under concurrent downloads of the same
    // report, unlike a read-then-save pattern which could lose updates
    // under simultaneous requests.
    @Modifying
    @Transactional
    @Query("UPDATE Report r SET r.downloadCount = COALESCE(r.downloadCount, 0) + 1 WHERE r.id = :id")
    int incrementDownloadCount(@Param("id") Long id);

    // Sums downloads across all reports directly in the database instead
    // of loading every row into memory — same purpose as before, computed
    // more efficiently. COALESCE handles any legacy NULL rows.
    @Query("SELECT COALESCE(SUM(COALESCE(r.downloadCount, 0)), 0) FROM Report r")
    long sumAllDownloadCounts();
}