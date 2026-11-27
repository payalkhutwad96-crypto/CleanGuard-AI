package com.cleanguard.repository;

import com.cleanguard.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // ===== Existing global methods — used elsewhere (e.g. mark-all-read
    // fallback paths) — kept unchanged. =====
    List<Notification> findByIsRead(boolean isRead);
    List<Notification> findByType(String type);
    long countByIsRead(boolean isRead);

    // ===== Role-scoped queries for the Notifications page and every
    // page's topbar badge. A notification is visible to :role if
    // recipientRole equals that role (case-insensitive), equals 'ALL', or
    // is NULL/blank — untagged notifications are treated as
    // visible-to-everyone rather than silently hidden. =====

    @Query("SELECT n FROM Notification n WHERE n.recipientRole IS NULL OR n.recipientRole = '' " +
           "OR UPPER(n.recipientRole) = 'ALL' OR UPPER(n.recipientRole) = :role")
    List<Notification> findVisibleByRole(@Param("role") String role);

    @Query("SELECT n FROM Notification n WHERE (n.recipientRole IS NULL OR n.recipientRole = '' " +
           "OR UPPER(n.recipientRole) = 'ALL' OR UPPER(n.recipientRole) = :role) AND n.isRead = false")
    List<Notification> findVisibleUnreadByRole(@Param("role") String role);

    @Query("SELECT COUNT(n) FROM Notification n WHERE (n.recipientRole IS NULL OR n.recipientRole = '' " +
           "OR UPPER(n.recipientRole) = 'ALL' OR UPPER(n.recipientRole) = :role) AND n.isRead = false")
    long countVisibleUnreadByRole(@Param("role") String role);
}