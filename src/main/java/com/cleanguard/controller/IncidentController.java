package com.cleanguard.controller;

import com.cleanguard.model.Incident;
import com.cleanguard.service.IncidentService;
import com.cleanguard.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Controller
public class IncidentController {

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private NotificationService notificationService;

    // Show all incidents
    @GetMapping("/incidents")
    public String incidents(HttpSession session, Model model) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        List<Incident> incidents = incidentService.getAllIncidents();
        model.addAttribute("incidents", incidents);
        model.addAttribute("totalIncidents", incidentService.countTotal());
        model.addAttribute("pendingIncidents", incidentService.countByStatus("PENDING"));
        model.addAttribute("resolvedIncidents", incidentService.countByStatus("RESOLVED"));
        model.addAttribute("inProgressIncidents", incidentService.countByStatus("IN_PROGRESS"));
        model.addAttribute("userName", session.getAttribute("userName"));

        // FIX: was notificationService.countUnread() — a global, unfiltered
        // count. Now uses the existing role-scoped countVisibleUnread(role)
        // method so this badge matches the Notifications page for the same
        // logged-in user instead of leaking a system-wide number.
        String currentRole = (String) session.getAttribute("userRole");
        model.addAttribute("unreadNotificationCount", notificationService.countVisibleUnread(currentRole));

        return "incidents";
    }

    // Update incident status
    @PostMapping("/incidents/update-status/{id}")
    public String updateStatus(@PathVariable Long id,
                               @RequestParam String status) {
        incidentService.updateStatus(id, status);
        return "redirect:/incidents";
    }

    // Delete incident
    @PostMapping("/incidents/delete/{id}")
    public String deleteIncident(@PathVariable Long id) {
        incidentService.deleteIncident(id);
        return "redirect:/incidents";
    }

    // ===== Existing JSON endpoints — unchanged, reused by Dashboard AND now by Incidents page =====

    @GetMapping("/incidents/details/{id}")
    @ResponseBody
    public ResponseEntity<Incident> getIncidentDetails(@PathVariable Long id) {
        Optional<Incident> incident = incidentService.getIncidentById(id);
        return incident.map(ResponseEntity::ok)
                        .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/incidents/latest")
    @ResponseBody
    public ResponseEntity<Incident> getLatestIncident() {
        List<Incident> all = incidentService.getAllIncidents();
        Incident latest = all.stream()
                .max(Comparator.comparing(Incident::getIncidentId))
                .orElse(null);
        return latest != null ? ResponseEntity.ok(latest) : ResponseEntity.notFound().build();
    }

    @GetMapping("/incidents/search")
    @ResponseBody
    public ResponseEntity<List<Incident>> searchIncidentsJson(@RequestParam String keyword) {
        return ResponseEntity.ok(incidentService.searchIncidents(keyword));
    }
}