package com.cleanguard.controller;

import com.cleanguard.model.Incident;
import com.cleanguard.model.User;
import com.cleanguard.service.IncidentService;
import com.cleanguard.service.MonitoringService;
import com.cleanguard.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class DashboardController {

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private MonitoringService monitoringService;

    @Autowired
    private NotificationService notificationService;

    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/login";
        }

        model.addAttribute("userName", loggedInUser.getFullName());
        model.addAttribute("userRole", loggedInUser.getRole());

        // FIX: was notificationService.countUnread() — a global, unfiltered
        // count across every role's notifications. Now uses the existing
        // role-scoped countVisibleUnread(role) method (already implemented
        // in NotificationService/NotificationRepository for the
        // Notifications page), so this badge matches what the same user
        // sees on /notifications instead of showing a different, leakier
        // system-wide number.
        model.addAttribute("unreadNotifications", notificationService.countVisibleUnread(loggedInUser.getRole()));

        List<Incident> all = incidentService.getAllIncidents();

        // ---- Stat cards (real MySQL data) ----
        model.addAttribute("totalIncidents", incidentService.countTotal());
        model.addAttribute("pendingIncidents", incidentService.countByStatus("PENDING"));
        model.addAttribute("resolvedIncidents", incidentService.countByStatus("RESOLVED"));
        model.addAttribute("activeCameras", monitoringService.countActiveCameras());

        // ---- Recent Incidents table: latest 5 by ID, real data ----
        List<Incident> recent = all.stream()
                .sorted(Comparator.comparing(Incident::getIncidentId,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .collect(Collectors.toList());
        model.addAttribute("recentIncidents", recent);
        model.addAttribute("latestIncident", recent.isEmpty() ? null : recent.get(0));

        // ---- Line chart: last 7 days, detected vs resolved, real data ----
        // FIX: DateTimeFormatter.ofPattern("dd MMM") with no Locale argument
        // formatted month abbreviations using the server's default JVM
        // locale, so the chart's x-axis never matched the user's selected
        // interface language (Hindi/Marathi). Now built with the current
        // request locale via LocaleContextHolder, which is already
        // populated by the app's existing session-based locale resolution
        // (same mechanism that drives th:lang="${#locale.language}" and
        // the language switch on the Settings page) — no new component
        // introduced.
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM", LocaleContextHolder.getLocale());
        LocalDate today = LocalDate.now();

        List<String> chartLabels = new ArrayList<>();
        List<Long> chartDetectedData = new ArrayList<>();
        List<Long> chartResolvedData = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            chartLabels.add(day.format(fmt));
            long detectedCount = all.stream().filter(inc -> day.equals(inc.getDate())).count();
            long resolvedCount = all.stream()
                    .filter(inc -> day.equals(inc.getDate()) && "RESOLVED".equalsIgnoreCase(inc.getStatus()))
                    .count();
            chartDetectedData.add(detectedCount);
            chartResolvedData.add(resolvedCount);
        }
        model.addAttribute("chartLabels", chartLabels);
        model.addAttribute("chartDetectedData", chartDetectedData);
        model.addAttribute("chartResolvedData", chartResolvedData);

        // "Last 30 Days" option for the chart filter. Reuses the exact
        // same trend-computation pattern already used in AnalyticsController
        // (same allIncidents list already fetched above — no new query, no
        // new service/repository method).
        List<String> chartLabels30 = new ArrayList<>();
        List<Long> chartDetectedData30 = new ArrayList<>();
        List<Long> chartResolvedData30 = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            chartLabels30.add(day.format(fmt));
            long detectedCount = all.stream().filter(inc -> day.equals(inc.getDate())).count();
            long resolvedCount = all.stream()
                    .filter(inc -> day.equals(inc.getDate()) && "RESOLVED".equalsIgnoreCase(inc.getStatus()))
                    .count();
            chartDetectedData30.add(detectedCount);
            chartResolvedData30.add(resolvedCount);
        }
        model.addAttribute("chartLabels30", chartLabels30);
        model.addAttribute("chartDetectedData30", chartDetectedData30);
        model.addAttribute("chartResolvedData30", chartResolvedData30);

        // ---- Donut chart: incidents grouped by waste type, real data ----
        Map<String, Long> categoryCounts = all.stream()
                .filter(inc -> inc.getWasteType() != null && !inc.getWasteType().isBlank())
                .collect(Collectors.groupingBy(Incident::getWasteType, LinkedHashMap::new, Collectors.counting()));

        List<String> palette = Arrays.asList(
                "#28a745", "#3498db", "#9b59b6", "#f39c12",
                "#e74c3c", "#16a085", "#d35400", "#7f8c8d");

        List<String> categoryLabels = new ArrayList<>();
        List<Long> categoryValues = new ArrayList<>();
        List<Double> categoryPercents = new ArrayList<>();
        List<String> categoryColors = new ArrayList<>();

        long categoryTotal = categoryCounts.values().stream().mapToLong(Long::longValue).sum();
        int idx = 0;
        for (Map.Entry<String, Long> entry : categoryCounts.entrySet()) {
            categoryLabels.add(entry.getKey());
            categoryValues.add(entry.getValue());
            double pct = categoryTotal == 0 ? 0 : Math.round((entry.getValue() * 1000.0) / categoryTotal) / 10.0;
            categoryPercents.add(pct);
            categoryColors.add(palette.get(idx % palette.size()));
            idx++;
        }
        model.addAttribute("categoryLabels", categoryLabels);
        model.addAttribute("categoryValues", categoryValues);
        model.addAttribute("categoryPercents", categoryPercents);
        model.addAttribute("categoryColors", categoryColors);

        return "dashboard";
    }
}