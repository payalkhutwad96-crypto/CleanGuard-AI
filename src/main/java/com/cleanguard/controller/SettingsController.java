package com.cleanguard.controller;

import com.cleanguard.model.User;
import com.cleanguard.service.AuditLogService;
import com.cleanguard.service.NotificationService;
import com.cleanguard.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class SettingsController {

    @Autowired
    private UserService userService;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private MessageSource messageSource;

    @GetMapping("/settings")
    public String settings(HttpSession session, Model model) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId())
                .orElse(loggedInUser);

        model.addAttribute("user", user);
        model.addAttribute("userName", session.getAttribute("userName"));
        model.addAttribute("userRole", session.getAttribute("userRole"));

        String currentRole = (String) session.getAttribute("userRole");
        model.addAttribute("unreadNotificationCount", notificationService.countVisibleUnread(currentRole));

        String savedTheme = (String) session.getAttribute("theme");
        String savedAccent = (String) session.getAttribute("accentColor");
        model.addAttribute("theme", savedTheme != null ? savedTheme : "light");
        model.addAttribute("accentColor", savedAccent != null ? savedAccent : "#28a745");

        String savedLanguage = (String) session.getAttribute("language");
        model.addAttribute("language", savedLanguage != null ? savedLanguage : "English");

        model.addAttribute("criticalAlerts", getNotifPref(session, "criticalAlerts", true));
        model.addAttribute("newIncident", getNotifPref(session, "newIncident", true));
        model.addAttribute("incidentResolved", getNotifPref(session, "incidentResolved", true));
        model.addAttribute("weeklyReport", getNotifPref(session, "weeklyReport", false));
        model.addAttribute("cameraOffline", getNotifPref(session, "cameraOffline", true));
        model.addAttribute("userActivity", getNotifPref(session, "userActivity", false));
        model.addAttribute("emailNotif", getNotifPref(session, "emailNotif", true));
        model.addAttribute("smsNotif", getNotifPref(session, "smsNotif", false));
        model.addAttribute("pushNotif", getNotifPref(session, "pushNotif", true));

        return "settings";
    }

    @PostMapping("/settings/update")
    public String updateSettings(
            @RequestParam(required = false) String theme,
            @RequestParam(required = false) String accentColor,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String notifications,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        if (theme != null) {
            session.setAttribute("theme", theme);
        }
        if (accentColor != null) {
            session.setAttribute("accentColor", accentColor);
        }
        if (language != null) {
            session.setAttribute("language", language);
        }
        if (notifications != null) {
            session.setAttribute("notifications", notifications);
        }

        redirectAttributes.addFlashAttribute("success", msg("settings.msg.settingsSaved"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/update-notifications")
    public String updateNotifications(
            @RequestParam(required = false) Boolean criticalAlerts,
            @RequestParam(required = false) Boolean newIncident,
            @RequestParam(required = false) Boolean incidentResolved,
            @RequestParam(required = false) Boolean weeklyReport,
            @RequestParam(required = false) Boolean cameraOffline,
            @RequestParam(required = false) Boolean userActivity,
            @RequestParam(required = false) Boolean emailNotif,
            @RequestParam(required = false) Boolean smsNotif,
            @RequestParam(required = false) Boolean pushNotif,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        session.setAttribute("notif_criticalAlerts", criticalAlerts != null);
        session.setAttribute("notif_newIncident", newIncident != null);
        session.setAttribute("notif_incidentResolved", incidentResolved != null);
        session.setAttribute("notif_weeklyReport", weeklyReport != null);
        session.setAttribute("notif_cameraOffline", cameraOffline != null);
        session.setAttribute("notif_userActivity", userActivity != null);
        session.setAttribute("notif_emailNotif", emailNotif != null);
        session.setAttribute("notif_smsNotif", smsNotif != null);
        session.setAttribute("notif_pushNotif", pushNotif != null);

        redirectAttributes.addFlashAttribute("success", msg("settings.msg.notificationsSaved"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/update-profile")
    public String updateProfile(
            @RequestParam String fullName,
            @RequestParam(required = false) String zone,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId()).orElse(null);

        if (user == null) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.accountNotFound"));
            return "redirect:/settings";
        }

        if (fullName == null || fullName.isBlank()) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.fullNameEmpty"));
            return "redirect:/settings";
        }

        user.setFullName(fullName.trim());

        if (zone != null) {
            user.setZone(zone.trim());
        }

        userService.saveUser(user);

        session.setAttribute("loggedInUser", user);
        session.setAttribute("userName", user.getFullName());

        redirectAttributes.addFlashAttribute("success", msg("settings.msg.profileUpdated"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/update-password")
    public String updatePassword(
            @RequestParam String currentPassword,
            @RequestParam String newPassword,
            @RequestParam String confirmPassword,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId()).orElse(null);

        if (user == null) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.accountNotFound"));
            return "redirect:/settings";
        }

        boolean currentMatches;
        try {
            currentMatches = passwordEncoder.matches(currentPassword, user.getPassword());
        } catch (Exception e) {
            currentMatches = currentPassword.equals(user.getPassword());
        }

        if (!currentMatches) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.currentPasswordIncorrect"));
            return "redirect:/settings";
        }

        if (newPassword == null || newPassword.length() < 8) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.passwordTooShort"));
            return "redirect:/settings";
        }

        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("error", msg("settings.msg.passwordMismatch"));
            return "redirect:/settings";
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userService.saveUser(user);

        redirectAttributes.addFlashAttribute("success", msg("settings.msg.passwordUpdated"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/deactivate")
    public String deactivateAccount(
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        User user = userService.getUserById(loggedInUser.getId())
                .orElse(null);

        if (user != null) {
            user.setActive(false);
            userService.saveUser(user);
            session.invalidate();
            return "redirect:/login";
        }

        redirectAttributes.addFlashAttribute("error", msg("settings.msg.deactivateFailed"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/clear-logs")
    public String clearActivityLogs(
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        auditLogService.clearLogsForUser(loggedInUser.getId());

        redirectAttributes.addFlashAttribute("success", msg("settings.msg.logsCleared"));
        return "redirect:/settings";
    }

    @PostMapping("/settings/delete-account")
    public String deleteAccount(
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        User loggedInUser = (User) session.getAttribute("loggedInUser");
        Long userId = loggedInUser.getId();

        auditLogService.clearLogsForUser(userId);
        userService.deleteUser(userId);

        session.invalidate();
        return "redirect:/login";
    }

    private boolean getNotifPref(HttpSession session, String key, boolean defaultValue) {
        Object stored = session.getAttribute("notif_" + key);
        return stored != null ? (Boolean) stored : defaultValue;
    }

    private String msg(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}