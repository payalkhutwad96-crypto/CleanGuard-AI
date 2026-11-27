package com.cleanguard.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Makes the existing session-based "theme" and "accentColor" preferences
 * (already saved by SettingsController.updateSettings() through the
 * existing /settings/update endpoint) available to every page's Model —
 * not just the Settings page.
 *
 * This does NOT add a new endpoint, table, or business component. It only
 * reads the same two session attributes SettingsController already writes,
 * so it is safe to add without modifying any other controller.
 *
 * FIX: previously took an HttpSession parameter directly, which causes
 * Spring to call request.getSession(true) and force-create a new HTTP
 * session on EVERY request to EVERY controller (including pages reached
 * before login), even when no session existed yet. Now takes
 * HttpServletRequest and calls request.getSession(false), which only
 * reads an existing session and never creates one as a side effect of
 * this advice running.
 *
 * SettingsController.settings() (the GET /settings handler) also adds
 * "theme"/"accentColor" to its own Model explicitly — that explicit value
 * simply overrides this default within the same request. No conflict.
 */
@ControllerAdvice
public class GlobalAppearanceModelAdvice {

    @ModelAttribute("theme")
    public String theme(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object saved = (session != null) ? session.getAttribute("theme") : null;
        return (saved != null) ? (String) saved : "light";
    }

    @ModelAttribute("accentColor")
    public String accentColor(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object saved = (session != null) ? session.getAttribute("accentColor") : null;
        return (saved != null) ? (String) saved : "#28a745";
    }
}