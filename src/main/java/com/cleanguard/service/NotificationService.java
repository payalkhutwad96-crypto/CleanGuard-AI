package com.cleanguard.service;

import com.cleanguard.model.Notification;
import com.cleanguard.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class NotificationService {

    @Autowired
    private NotificationRepository notificationRepository;

    // ===== Existing global methods — still used by generic listing paths. =====

    public List<Notification> getAllNotifications() {
        return notificationRepository.findAll();
    }

    public List<Notification> getUnreadNotifications() {
        return notificationRepository.findByIsRead(false);
    }

    public List<Notification> getNotificationsByType(String type) {
        return notificationRepository.findByType(type);
    }

    public Notification saveNotification(Notification notification) {
        return notificationRepository.save(notification);
    }

    public Notification markAsRead(Long id) {
        Optional<Notification> existing = notificationRepository.findById(id);
        if (existing.isPresent()) {
            Notification notification = existing.get();
            notification.setRead(true);
            return notificationRepository.save(notification);
        }
        return null;
    }

    public void markAllAsRead() {
        List<Notification> unread = notificationRepository.findByIsRead(false);
        for (Notification n : unread) {
            n.setRead(true);
            notificationRepository.save(n);
        }
    }

    public void deleteNotification(Long id) {
        notificationRepository.deleteById(id);
    }

    public long countUnread() {
        return notificationRepository.countByIsRead(false);
    }

    // ===== Role-scoped methods — used by the Notifications page AND every
    // page's topbar badge (Dashboard/Reports/Incidents/Analytics/Settings),
    // so all badges show the identical, correctly-scoped number. =====

    /** Normalizes a role string for comparison: trims, uppercases, null-safe. */
    private String normalizeRole(String role) {
        return role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
    }

    /** All notifications visible to the given role (role, ALL, or untagged). */
    public List<Notification> getVisibleNotifications(String role) {
        return notificationRepository.findVisibleByRole(normalizeRole(role));
    }

    /** Unread notifications visible to the given role. */
    public List<Notification> getVisibleUnreadNotifications(String role) {
        return notificationRepository.findVisibleUnreadByRole(normalizeRole(role));
    }

    /** Unread count visible to the given role — the method the compile errors are missing. */
    public long countVisibleUnread(String role) {
        return notificationRepository.countVisibleUnreadByRole(normalizeRole(role));
    }

    /**
     * True if the given notification is within the given role's visible scope
     * (recipientRole matches the role, is 'ALL', or is null/blank).
     */
    private boolean isVisibleToRole(Notification notification, String role) {
        if (notification == null) {
            return false;
        }
        String recipientRole = notification.getRecipientRole();
        if (recipientRole == null || recipientRole.isBlank()) {
            return true;
        }
        String normalizedRecipient = recipientRole.trim().toUpperCase(Locale.ROOT);
        if ("ALL".equals(normalizedRecipient)) {
            return true;
        }
        return normalizedRecipient.equals(normalizeRole(role));
    }

    /**
     * Marks a notification as read ONLY if it is within the given role's
     * visible scope. No-op (returns null) if the notification does not
     * exist or belongs to another role — this is the actual security
     * boundary: a user can never mark another role's notification as read.
     */
    public Notification markAsReadForRole(Long id, String role) {
        Optional<Notification> existing = notificationRepository.findById(id);
        if (existing.isEmpty()) {
            return null;
        }
        Notification notification = existing.get();
        if (!isVisibleToRole(notification, role)) {
            return null;
        }
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    /**
     * Marks all unread notifications visible to the given role as read.
     * Notifications belonging to other roles are never touched.
     */
    public void markAllAsReadForRole(String role) {
        List<Notification> visibleUnread = notificationRepository.findVisibleUnreadByRole(normalizeRole(role));
        for (Notification n : visibleUnread) {
            n.setRead(true);
            notificationRepository.save(n);
        }
    }
}