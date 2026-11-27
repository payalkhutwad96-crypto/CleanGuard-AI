package com.cleanguard.controller;

import com.cleanguard.model.AuditLog;
import com.cleanguard.model.Incident;
import com.cleanguard.model.Report;
import com.cleanguard.model.User;
import com.cleanguard.service.AuditLogService;
import com.cleanguard.service.IncidentService;
import com.cleanguard.service.NotificationService;
import com.cleanguard.service.ReportService;
import com.cleanguard.service.SMSService;
import com.cleanguard.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class ProfileController {

    private static final Logger logger = LoggerFactory.getLogger(ProfileController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private ReportService reportService;

    // Reused, existing services — no duplicates created.
    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private SMSService smsService;

    // Reused, existing service — needed for the topbar unread-notification
    // badge, which was previously hardcoded ("5"/"3") in profile.html.
    @Autowired
    private NotificationService notificationService;

    // Reused, existing bean — used to fully localize the Profile page's
    // dynamic server-side text (activity log titles, achievement titles,
    // relative timestamps, and flash messages).
    @Autowired
    private MessageSource messageSource;

    // Show profile page
    @GetMapping("/profile")
    public String profile(HttpSession session, Model model) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId())
                .orElse(loggedInUser);

        Locale locale = LocaleContextHolder.getLocale();

        model.addAttribute("user", user);
        model.addAttribute("userName", session.getAttribute("userName"));
        Object roleAttr = session.getAttribute("userRole");
        model.addAttribute("userRole", roleAttr);

        // FIX: topbar badge was previously hardcoded ("5") instead of
        // reflecting real unread notifications. Reuses the same
        // NotificationService.countVisibleUnread(role) already used by
        // NotificationController and UserController.
        // Defensive: roleAttr can be null for a stale/legacy session, in
        // which case we must not pass the literal string "null" through.
        String roleForCount = roleAttr != null ? String.valueOf(roleAttr) : "";
        model.addAttribute("unreadNotificationCount",
                notificationService.countVisibleUnread(roleForCount));

        // ===== Hero statistics — REAL, system-level data via existing IncidentService =====
        List<Incident> allIncidents = incidentService.getAllIncidents();
        long totalIncidents = incidentService.countTotal();
        long resolvedIncidents = incidentService.countByStatus("RESOLVED");

        List<Double> confidences = allIncidents.stream()
                .map(Incident::getAiConfidence)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        double avgConfidence = confidences.isEmpty() ? 0.0
                : confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);

        model.addAttribute("totalIncidents", totalIncidents);
        model.addAttribute("resolvedIncidents", resolvedIncidents);
        model.addAttribute("avgAiConfidence", Math.round(avgConfidence * 10.0) / 10.0);

        // ===== Achievements — REAL, derived by matching this user's fullName
        // ===== against Incident.assignedOfficer / Report.generatedBy (plain
        // ===== text fields, not FK relationships — best-effort real match).
        // ===== NOTE: reportService.getAllReports() could not be verified
        // ===== against actual source — ReportService.java was not provided
        // ===== in this audit. Left unchanged since it was already present
        // ===== and working in your existing project. =====
        List<Report> allReports = reportService.getAllReports();

        long resolvedByUser = allIncidents.stream()
                .filter(i -> user.getFullName() != null
                        && user.getFullName().equalsIgnoreCase(safe(i.getAssignedOfficer()))
                        && "RESOLVED".equalsIgnoreCase(i.getStatus()))
                .count();
        long assignedToUser = allIncidents.stream()
                .filter(i -> user.getFullName() != null
                        && user.getFullName().equalsIgnoreCase(safe(i.getAssignedOfficer())))
                .count();
        long reportsByUser = allReports.stream()
                .filter(r -> user.getFullName() != null
                        && user.getFullName().equalsIgnoreCase(safe(r.getGeneratedBy())))
                .count();

        // FIX: achievement titles/subtitles are now resolved via
        // MessageSource (Hindi/Marathi/English) instead of hardcoded
        // English Strings, with the original English text kept as the
        // fallback default so nothing breaks if a key is ever missing.
        List<Map<String, Object>> achievements = new ArrayList<>();
        achievements.add(achievement("🥇",
                msg("profile.achievement.firstResolved.title", "First Incident Resolved", locale),
                msg("profile.achievement.firstResolved.sub", "Resolved at least 1 assigned incident", locale),
                resolvedByUser >= 1));
        achievements.add(achievement("🏅",
                msg("profile.achievement.tenResolved.title", "10 Incidents Resolved", locale),
                msg("profile.achievement.tenResolved.sub", "Resolved 10+ assigned incidents", locale),
                resolvedByUser >= 10));
        achievements.add(achievement("🏆",
                msg("profile.achievement.fiftyResolved.title", "50 Incidents Resolved", locale),
                msg("profile.achievement.fiftyResolved.sub", "Resolved 50+ assigned incidents", locale),
                resolvedByUser >= 50));
        achievements.add(achievement("📊",
                msg("profile.achievement.reportGenerator.title", "Report Generator", locale),
                msg("profile.achievement.reportGenerator.sub", "Generated at least 1 report", locale),
                reportsByUser >= 1));
        achievements.add(achievement("📡",
                msg("profile.achievement.activeMonitoring.title", "Active Monitoring Contribution", locale),
                msg("profile.achievement.activeMonitoring.sub", "Assigned to at least 1 incident", locale),
                assignedToUser >= 1));
        model.addAttribute("achievements", achievements);

        // ===== Recent Activity — REAL data from the AuditLog table =====
        // FIX: activity titles and relative timestamps are now localized.
        // The raw AuditLog.action value stored in MySQL stays in English
        // (that's the persisted log record) — only the displayed string is
        // translated, with the original English action used as a safe
        // fallback for any action type not in the known mapping below.
        List<AuditLog> logs = auditLogService.getRecentForUser(user.getId(), 15);
        List<Map<String, Object>> recentActivity = logs.stream().map(log -> {
            String[] style = styleForAction(log.getAction());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("icon", style[0]);
            item.put("iconBg", style[1]);
            item.put("title", translateActivityAction(log.getAction(), locale));
            item.put("sub", log.getDetails() != null && !log.getDetails().isBlank() ? log.getDetails() : "—");
            item.put("timeDisplay", formatRelativeTime(log.getCreatedAt(), locale));
            return item;
        }).collect(Collectors.toList());
        model.addAttribute("recentActivity", recentActivity);

        return "profile";
    }

    // Update profile
    @PostMapping("/profile/update")
    public String updateProfile(
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String phoneNumber,
            @RequestParam(required = false) String organization,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String bio,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        Locale locale = LocaleContextHolder.getLocale();

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId())
                .orElse(null);

        if (user != null) {
            User existingWithEmail = userService.getUserByEmail(email);
            if (existingWithEmail != null && !existingWithEmail.getId().equals(user.getId())) {
                redirectAttributes.addFlashAttribute("profileError",
                    msg("profile.msg.emailExists", "❌ Email already registered. Please use a different email.", locale));
                return "redirect:/profile";
            }

            try {
                String oldEmail = user.getEmail();
                String oldPhone = user.getPhoneNumber();
                String oldOrg = user.getOrganization();
                String oldZone = user.getZone();
                String oldBio = user.getBio();

                user.setFullName(fullName);
                user.setEmail(email);
                user.setPhoneNumber(phoneNumber);
                user.setOrganization(organization);
                user.setZone(zone);
                user.setBio(bio);
                userService.saveUser(user);

                session.setAttribute("userName", fullName);
                session.setAttribute("loggedInUser", user);

                auditLogService.log(user.getId(), user.getFullName(), "Profile Updated", null);
                if (changed(oldEmail, email)) auditLogService.log(user.getId(), user.getFullName(), "Email Changed", null);
                if (changed(oldPhone, phoneNumber)) auditLogService.log(user.getId(), user.getFullName(), "Phone Updated", null);
                if (changed(oldOrg, organization)) auditLogService.log(user.getId(), user.getFullName(), "Organization Updated", null);
                if (changed(oldZone, zone)) auditLogService.log(user.getId(), user.getFullName(), "Zone Updated", null);
                if (changed(oldBio, bio)) auditLogService.log(user.getId(), user.getFullName(), "Bio Updated", null);

                trySendAlert(user, "CleanGuard AI: Your profile was successfully updated.");

                redirectAttributes.addFlashAttribute("success",
                    msg("profile.msg.profileUpdated", "Profile updated successfully!", locale));
            } catch (Exception e) {
                redirectAttributes.addFlashAttribute("profileError",
                    msg("profile.msg.updateFailed", "❌ Unable to update profile. Please check the details and try again.", locale));
            }
        }

        return "redirect:/profile";
    }

    // Change password — verifies current password (BCrypt), updates it in
    // MySQL, then sends an SMS security notification via the existing
    // SMSService.sendSecurityAlert(). No OTP/2FA involved anywhere.
    @PostMapping("/profile/change-password")
    public String changePassword(
            @RequestParam String currentPassword,
            @RequestParam String newPassword,
            @RequestParam String confirmPassword,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        Locale locale = LocaleContextHolder.getLocale();

        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("passwordError",
                msg("profile.msg.passwordMismatch", "New passwords do not match!", locale));
            return "redirect:/profile";
        }

        if (newPassword.length() < 8) {
            redirectAttributes.addFlashAttribute("passwordError",
                msg("profile.msg.passwordTooShort", "Password must be at least 8 characters!", locale));
            return "redirect:/profile";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId())
                .orElse(null);

        if (user != null) {
            if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
                redirectAttributes.addFlashAttribute("passwordError",
                    msg("profile.msg.currentPasswordIncorrect", "Current password is incorrect!", locale));
                return "redirect:/profile";
            }

            user.setPassword(passwordEncoder.encode(newPassword));
            userService.saveUser(user);

            auditLogService.log(user.getId(), user.getFullName(), "Password Changed", null);
            trySendAlert(user,
                "CleanGuard AI: Your password was changed successfully. "
                + "If you did not make this change, please contact the administrator.");

            redirectAttributes.addFlashAttribute("passwordSuccess",
                msg("profile.msg.passwordChanged", "Password changed successfully!", locale));
        }

        return "redirect:/profile";
    }

    // ===== Private helpers =====

    // Sends a non-critical security alert SMS. Failures must never break the
    // underlying profile/security operation, so the exception is still
    // swallowed here — but it is logged server-side (message only, no
    // stack trace of Twilio internals, no credentials) so a real delivery
    // failure can be diagnosed from the application logs instead of
    // vanishing silently.
    //
    // NOTE: this SMS body is intentionally left in English regardless of the
    // recipient's UI language selection. The app's language setting is
    // session-based (see LocalizationConfig), not a persisted per-user
    // preference, so at send time there is no reliable way to know what
    // language the user reads. Localizing this would require a persisted
    // User.preferredLanguage field, which does not exist in the User
    // entity — not invented here.
    private void trySendAlert(User user, String message) {
        try {
            smsService.sendSecurityAlert(user.getPhoneNumber(), message);
        } catch (Exception e) {
            logger.warn("Security alert SMS not sent for userId={}: {}",
                    user.getId(), e.getMessage());
        }
    }

    private boolean changed(String oldVal, String newVal) {
        String a = oldVal == null ? "" : oldVal;
        String b = newVal == null ? "" : newVal;
        return !a.equals(b);
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    private Map<String, Object> achievement(String icon, String title, String sub, boolean unlocked) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("icon", icon);
        m.put("title", title);
        m.put("sub", sub);
        m.put("unlocked", unlocked);
        return m;
    }

    private String[] styleForAction(String action) {
        if (action == null) return new String[]{"⚙️", "#f3e5f5"};
        switch (action) {
            case "Profile Updated": return new String[]{"📝", "#e3f2fd"};
            case "Password Changed": return new String[]{"🔑", "#fff3cd"};
            case "Password Reset": return new String[]{"🔑", "#fff3cd"};
            case "Email Changed": return new String[]{"📧", "#e3f2fd"};
            case "Phone Updated": return new String[]{"📱", "#e3f2fd"};
            case "Organization Updated": return new String[]{"🏢", "#f3e5f5"};
            case "Zone Updated": return new String[]{"📍", "#f3e5f5"};
            case "Bio Updated": return new String[]{"📄", "#f3e5f5"};
            case "2FA Enabled": return new String[]{"🔐", "#e8f5e9"};
            case "2FA Disabled": return new String[]{"🔓", "#fce4ec"};
            case "Role Changed": return new String[]{"👤", "#fff3cd"};
            case "Login Security Event": return new String[]{"✅", "#e8f5e9"};
            default: return new String[]{"⚙️", "#f3e5f5"};
        }
    }

    // Translates the fixed set of known AuditLog.action values into the
    // current locale for display. Any action not in this mapping (e.g. one
    // logged by a different, unrelated module) safely falls back to the
    // raw stored value.
    private String translateActivityAction(String action, Locale locale) {
        if (action == null) return action;
        String key;
        switch (action) {
            case "Profile Updated": key = "profile.activity.action.profileUpdated"; break;
            case "Password Changed": key = "profile.activity.action.passwordChanged"; break;
            case "Password Reset": key = "profile.activity.action.passwordReset"; break;
            case "Email Changed": key = "profile.activity.action.emailChanged"; break;
            case "Phone Updated": key = "profile.activity.action.phoneUpdated"; break;
            case "Organization Updated": key = "profile.activity.action.organizationUpdated"; break;
            case "Zone Updated": key = "profile.activity.action.zoneUpdated"; break;
            case "Bio Updated": key = "profile.activity.action.bioUpdated"; break;
            case "2FA Enabled": key = "profile.activity.action.twoFactorEnabled"; break;
            case "2FA Disabled": key = "profile.activity.action.twoFactorDisabled"; break;
            case "Role Changed": key = "profile.activity.action.roleChanged"; break;
            case "Login Security Event": key = "profile.activity.action.loginSecurityEvent"; break;
            default: return action;
        }
        return messageSource.getMessage(key, null, action, locale);
    }

    // Small wrapper around MessageSource.getMessage that always supplies a
    // safe default (the original English text), so a missing key never
    // throws NoSuchMessageException and never breaks the page.
    private String msg(String key, String defaultMessage, Locale locale, Object... args) {
        return messageSource.getMessage(key, args, defaultMessage, locale);
    }

    // Relative-time formatting for the Activity tab. Reuses the SAME
    // notifications.time.* keys already defined (and already translated
    // into Hindi/Marathi) for the Notifications page — single source of
    // truth for this phrase family, no duplicate keys created.
    private String formatRelativeTime(LocalDateTime dateTime, Locale locale) {
        if (dateTime == null) return "";
        LocalDateTime now = LocalDateTime.now();
        Duration diff = Duration.between(dateTime, now);
        long minutes = diff.toMinutes();

        if (minutes < 1) {
            return messageSource.getMessage("notifications.time.justNow", null, "Just now", locale);
        }
        if (minutes < 60) {
            return messageSource.getMessage("notifications.time.minAgo", new Object[]{minutes},
                    minutes + " min ago", locale);
        }
        if (dateTime.toLocalDate().equals(now.toLocalDate())) {
            long hours = diff.toHours();
            String key = (hours == 1) ? "notifications.time.hourAgo" : "notifications.time.hoursAgo";
            String defaultMsg = hours + (hours == 1 ? " hour ago" : " hours ago");
            return messageSource.getMessage(key, new Object[]{hours}, defaultMsg, locale);
        }
        if (dateTime.toLocalDate().equals(now.toLocalDate().minusDays(1))) {
            String time = dateTime.format(DateTimeFormatter.ofPattern("h:mm a", locale));
            return messageSource.getMessage("notifications.time.yesterdayAt", new Object[]{time},
                    "Yesterday, " + time, locale);
        }
        return dateTime.format(DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a", locale));
    }
}