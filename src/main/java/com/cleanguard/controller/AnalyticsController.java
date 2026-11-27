package com.cleanguard.controller;

import com.cleanguard.model.Incident;
import com.cleanguard.service.IncidentService;
import com.cleanguard.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Controller
public class AnalyticsController {

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private NotificationService notificationService;

    @GetMapping("/analytics")
    public String analytics(HttpSession session, Model model) {
        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        List<Incident> allIncidents = incidentService.getAllIncidents();

        // ---- Stat cards actually rendered on this page ----
        model.addAttribute("totalIncidents", incidentService.countTotal());
        model.addAttribute("userName", session.getAttribute("userName"));

        // FIX: was notificationService.countUnread() — a global, unfiltered
        // count. Now uses the existing role-scoped countVisibleUnread(role)
        // method so this badge matches the Notifications page for the same
        // logged-in user instead of leaking a system-wide number.
        String currentRole = (String) session.getAttribute("userRole");
        model.addAttribute("unreadNotificationCount", notificationService.countVisibleUnread(currentRole));

        // Average AI Confidence — real average of Incident.aiConfidence
        // across all incidents that actually have a value set.
        List<Double> confidences = allIncidents.stream()
                .map(Incident::getAiConfidence)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        double avgConfidence = confidences.isEmpty() ? 0.0
                : confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        model.addAttribute("avgAiConfidence", Math.round(avgConfidence * 10.0) / 10.0);

        // Real incident dataset, serialized as simple maps so the browser
        // can recompute any date range / any chart on the fly without a
        // new endpoint.
        List<Map<String, Object>> incidentsJson = allIncidents.stream().map(inc -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", inc.getIncidentId());
            row.put("date", inc.getDate() != null ? inc.getDate().toString() : null);
            row.put("status", inc.getStatus());
            row.put("wasteType", inc.getWasteType());
            row.put("location", inc.getLocation());
            row.put("aiConfidence", inc.getAiConfidence());
            return row;
        }).collect(Collectors.toList());
        model.addAttribute("incidentsJson", incidentsJson);

        return "analytics";
    }
}