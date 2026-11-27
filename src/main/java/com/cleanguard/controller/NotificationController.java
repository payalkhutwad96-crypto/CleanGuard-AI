package com.cleanguard.controller;

import com.cleanguard.model.Notification;
import com.cleanguard.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    // Spring Boot auto-configures this bean from messages.properties /
    // messages_hi.properties / messages_mr.properties on the classpath —
    // the same bean already injected in SettingsController/UserController.
    // Reused here, not recreated, so the day-grouping labels ("Today",
    // "Yesterday") and relative-time strings ("5 min ago") can finally be
    // localized like the rest of the app already is.
    @Autowired
    private MessageSource messageSource;

    @GetMapping("/notifications")
    public String notifications(HttpSession session, Model model) {
        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        String currentRole = (String) session.getAttribute("userRole");
        Locale locale = LocaleContextHolder.getLocale();

        List<Notification> all = notificationService.getVisibleNotifications(currentRole);
        List<Notification> unread = notificationService.getVisibleUnreadNotifications(currentRole);
        long unreadCount = notificationService.countVisibleUnread(currentRole);

        model.addAttribute("notifications", all);
        model.addAttribute("unreadNotifications", unread);
        model.addAttribute("unreadCount", unreadCount);
        model.addAttribute("totalCount", all.size());
        model.addAttribute("userName", session.getAttribute("userName"));

        List<Notification> sorted = all.stream()
                .sorted(Comparator.comparing(Notification::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        List<Map<String, Object>> notificationsView = new ArrayList<>();
        LocalDate today = LocalDate.now();

        // FIX (confirmed audit bug — Section 5): day-label grouping used to
        // be computed in the template via
        // "nStat.first or n.dayLabel != notificationsView[nStat.index - 1].dayLabel",
        // which only avoids an out-of-range index on the first row because
        // SpEL's "or" happens to short-circuit. That's real but fragile —
        // it depends on expression-engine evaluation order rather than on
        // anything the template can guarantee. Computing "showDayLabel"
        // here, with a plain previous-value comparison during the same
        // loop that already builds the sorted list, removes the negative
        // list-index expression from the template entirely. Same visual
        // result, no reliance on engine internals.
        String previousDayLabel = null;

        for (Notification n : sorted) {
            String dayLabel = formatDayLabel(n.getCreatedAt(), today, locale);
            boolean showDayLabel = (previousDayLabel == null) || !dayLabel.equals(previousDayLabel);
            previousDayLabel = dayLabel;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", n.getId());
            row.put("title", n.getTitle());
            row.put("message", n.getMessage());
            row.put("type", n.getType());
            row.put("isRead", n.isRead());
            row.put("incidentId", n.getIncidentId());
            row.put("timeDisplay", formatRelativeTime(n.getCreatedAt(), locale));
            row.put("dayLabel", dayLabel);
            row.put("showDayLabel", showDayLabel);

            String[] style = styleForType(n.getType());
            row.put("iconEmoji", style[0]);
            row.put("iconClass", style[1]);
            row.put("tagClass", style[2]);
            row.put("tagLabel", style[3]);

            notificationsView.add(row);
        }
        model.addAttribute("notificationsView", notificationsView);

        Map<String, Long> typeCounts = all.stream()
                .filter(n -> n.getType() != null && !n.getType().isBlank())
                .collect(Collectors.groupingBy(Notification::getType, Collectors.counting()));

        List<Map<String, Object>> typeTabs = new ArrayList<>();
        for (Map.Entry<String, Long> entry : new TreeMap<>(typeCounts).entrySet()) {
            String[] style = styleForType(entry.getKey());
            Map<String, Object> tab = new LinkedHashMap<>();
            tab.put("type", entry.getKey());
            tab.put("label", style[3]);
            tab.put("icon", style[0]);
            tab.put("count", entry.getValue());
            typeTabs.add(tab);
        }
        model.addAttribute("typeTabs", typeTabs);

        // FIX (confirmed audit bug — Section 6): the Notification Summary
        // card previously recomputed these four numbers in the template
        // with a nested SpEL selection over typeTabs
        // ("typeTabs.?[#this.get('type') == 'CRITICAL']" etc.), evaluated
        // four separate times per page load. The counts already exist in
        // typeCounts above — exposing them as plain named attributes
        // removes the fragile template-side selection logic without
        // adding any new backend field beyond what was already computed.
        long criticalCount = typeCounts.getOrDefault("CRITICAL", 0L);
        long warningCount = typeCounts.getOrDefault("WARNING", 0L);
        long successCount = typeCounts.getOrDefault("SUCCESS", 0L);
        long infoCount = typeCounts.getOrDefault("INFO", 0L);
        long systemCount = all.size() - criticalCount - warningCount - successCount - infoCount;

        model.addAttribute("criticalCount", criticalCount);
        model.addAttribute("warningCount", warningCount);
        model.addAttribute("successCount", successCount);
        model.addAttribute("infoCount", infoCount);
        model.addAttribute("systemCount", systemCount);

        return "notifications";
    }

    @PostMapping("/notifications/mark-read/{id}")
    public String markAsRead(@PathVariable Long id, HttpSession session) {
        if (session.getAttribute("loggedInUser") == null) return "redirect:/login";
        String currentRole = (String) session.getAttribute("userRole");
        notificationService.markAsReadForRole(id, currentRole);
        return "redirect:/notifications";
    }

    @PostMapping("/notifications/mark-all-read")
    public String markAllAsRead(HttpSession session) {
        if (session.getAttribute("loggedInUser") == null) return "redirect:/login";
        String currentRole = (String) session.getAttribute("userRole");
        notificationService.markAllAsReadForRole(currentRole);
        return "redirect:/notifications";
    }

    // FIX (confirmed audit bug — Section 2, IDOR/authorization gap): this
    // endpoint previously had a login check but NO role check at all, and
    // called the unscoped notificationService.deleteNotification(id) —
    // any authenticated user (Officer/Viewer), not just Admin, could
    // delete any notification belonging to any role by POSTing directly
    // to this URL, even though no button in notifications.html currently
    // exposes it. Notifications in this schema are role-scoped rather
    // than owned by an individual user, so — mirroring the exact
    // admin-only pattern already used for every destructive action in
    // UserController (add/edit/delete) — deletion is now restricted to
    // ADMIN via the same existing "userRole" session attribute. No new
    // security architecture introduced.
    @PostMapping("/notifications/delete/{id}")
    public String deleteNotification(@PathVariable Long id, HttpSession session,
                                      RedirectAttributes redirectAttributes) {
        if (session.getAttribute("loggedInUser") == null) return "redirect:/login";

        boolean isAdmin = "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
        if (!isAdmin) {
            redirectAttributes.addFlashAttribute("notificationError", msg("notifications.msg.deleteForbidden"));
            return "redirect:/notifications";
        }

        notificationService.deleteNotification(id);
        return "redirect:/notifications";
    }

    private String formatRelativeTime(LocalDateTime createdAt, Locale locale) {
        if (createdAt == null) return "";
        LocalDateTime now = LocalDateTime.now();
        Duration diff = Duration.between(createdAt, now);
        long minutes = diff.toMinutes();

        if (minutes < 1) return msg("notifications.time.justNow", locale);
        if (minutes < 60) return msg("notifications.time.minAgo", locale, minutes);
        if (createdAt.toLocalDate().equals(now.toLocalDate())) {
            long hours = diff.toHours();
            return hours == 1
                    ? msg("notifications.time.hourAgo", locale, hours)
                    : msg("notifications.time.hoursAgo", locale, hours);
        }
        if (createdAt.toLocalDate().equals(now.toLocalDate().minusDays(1))) {
            String time = createdAt.format(DateTimeFormatter.ofPattern("h:mm a", locale));
            return msg("notifications.time.yesterdayAt", locale, time);
        }
        return createdAt.format(DateTimeFormatter.ofPattern("dd MMM, h:mm a", locale));
    }

    private String formatDayLabel(LocalDateTime createdAt, LocalDate today, Locale locale) {
        if (createdAt == null) return msg("notifications.day.earlier", locale);
        LocalDate date = createdAt.toLocalDate();
        if (date.equals(today)) return msg("notifications.day.today", locale);
        if (date.equals(today.minusDays(1))) return msg("notifications.day.yesterday", locale);
        return date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", locale));
    }

    private String[] styleForType(String type) {
        if (type == null) {
            return new String[]{"⚙️", "ni-system", "tag-system", "Other"};
        }
        switch (type.toUpperCase(Locale.ROOT)) {
            case "CRITICAL":
                return new String[]{"🚨", "ni-critical", "tag-critical", "Critical"};
            case "WARNING":
                return new String[]{"⚠️", "ni-warning", "tag-warning", "Warning"};
            case "SUCCESS":
                return new String[]{"✅", "ni-success", "tag-success", "Success"};
            case "INFO":
                return new String[]{"ℹ️", "ni-info", "tag-info", "Info"};
            default:
                return new String[]{"⚙️", "ni-system", "tag-system", type};
        }
    }

    // Resolves a message key against whichever locale LocalizationConfig's
    // LocaleResolver determined for THIS request — same helper pattern
    // already used by SettingsController/UserController's msg().
    private String msg(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }

    private String msg(String key, Locale locale) {
        return messageSource.getMessage(key, null, locale);
    }

    private String msg(String key, Locale locale, Object arg) {
        return messageSource.getMessage(key, new Object[]{arg}, locale);
    }
}