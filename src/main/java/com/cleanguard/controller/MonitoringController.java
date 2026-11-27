package com.cleanguard.controller;

import com.cleanguard.model.Incident;
import com.cleanguard.model.Monitoring;
import com.cleanguard.service.IncidentService;
import com.cleanguard.service.MonitoringService;
import com.cleanguard.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Controller
public class MonitoringController {

    @Autowired
    private MonitoringService monitoringService;

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private NotificationService notificationService;

    @GetMapping("/monitoring")
    public String monitoring(HttpSession session, Model model) {

        Object loggedInUser = session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/login";
        }

        List<Monitoring> cameras = monitoringService.getAllCameras();
        model.addAttribute("cameras", cameras);
        model.addAttribute("activeCameras", monitoringService.countActiveCameras());
        model.addAttribute("offlineCameras", monitoringService.countOfflineCameras());
        model.addAttribute("userName", session.getAttribute("userName"));

        List<Incident> allIncidents = incidentService.getAllIncidents();
        List<Incident> liveAlerts = allIncidents.stream()
                .sorted(Comparator.comparing(Incident::getIncidentId,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(4)
                .collect(Collectors.toList());
        model.addAttribute("liveAlerts", liveAlerts);

        LocalDate today = LocalDate.now();
        long detectionsToday = allIncidents.stream()
                .filter(inc -> today.equals(inc.getDate()))
                .count();
        model.addAttribute("detectionsToday", detectionsToday);

        // FIX: was notificationService.countUnread() — a global, unfiltered
        // count that could show a role notifications it isn't allowed to see
        // on /notifications. Now uses the existing role-scoped
        // countVisibleUnread(role) method, the same one IncidentController
        // already uses, so this badge matches the Notifications page for
        // the same logged-in user.
        String currentRole = (String) session.getAttribute("userRole");
        model.addAttribute("unreadNotificationCount", notificationService.countVisibleUnread(currentRole));

        return "monitoring";
    }

    @PostMapping("/monitoring/update-status/{id}")
    public String updateStatus(@PathVariable Long id,
                               @RequestParam String status,
                               HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        monitoringService.updateCameraStatus(id, status);
        return "redirect:/monitoring";
    }

    @PostMapping("/monitoring/delete/{id}")
    public String deleteCamera(@PathVariable Long id, HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        monitoringService.deleteCamera(id);
        return "redirect:/monitoring";
    }

    // ===== YOLO Detection -> Incident Creation -> Notification Creation =====
    // Requires the selected camera's cameraId so a qualifying detection can
    // be tied to a real Monitoring camera and its location. If cameraId is
    // missing or does not match an existing camera, no YOLO call is made and
    // no Incident/Notification is created — a clear error is returned
    // instead. Internal YOLO/server error detail is never sent to the
    // browser beyond a short, generic status message.
    @PostMapping(value = "/monitoring/detect", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<String> detectWaste(@RequestParam("image") MultipartFile image,
                                               @RequestParam("cameraId") String cameraId,
                                               HttpSession session) {

        if (session.getAttribute("loggedInUser") == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("{\"status\":\"error\",\"message\":\"Not authenticated\"}");
        }

        if (image == null || image.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body("{\"status\":\"error\",\"message\":\"No image provided\"}");
        }

        if (cameraId == null || cameraId.isBlank()) {
            return ResponseEntity.badRequest()
                    .body("{\"status\":\"error\",\"message\":\"No camera selected\"}");
        }

        Optional<Monitoring> camera = monitoringService.getCameraByCameraId(cameraId);
        if (camera.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body("{\"status\":\"error\",\"message\":\"Selected camera does not exist\"}");
        }

        try {
            // Returns the YOLO service's JSON with incidentCreated/incidentId/
            // incidentMessage appended by MonitoringService, which also
            // handles Notification creation for a qualifying detection.
            String resultJson = monitoringService.detectAndCreateIncident(image, camera.get());
            return ResponseEntity.ok(resultJson);

        } catch (HttpTimeoutException e) {
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                    .body("{\"status\":\"error\",\"message\":\"YOLO detection service timed out\"}");

        } catch (ConnectException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("{\"status\":\"error\",\"message\":\"YOLO detection service is unreachable\"}");

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("{\"status\":\"error\",\"message\":\"YOLO detection failed\"}");
        }
    }


    // ===== AI Camera Detection Endpoint =====


@PostMapping(
        value = "/monitoring/camera-detect",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@ResponseBody
public ResponseEntity<String> detectFromCamera(
        @RequestParam("image") MultipartFile image,
        @RequestParam("cameraId") String cameraId,
        HttpSession session
) {

    if (session.getAttribute("loggedInUser") == null) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body("""
                        {
                          "status":"error",
                          "message":"Not authenticated"
                        }
                        """);
    }

    if (image == null || image.isEmpty()) {
        return ResponseEntity.badRequest()
                .body("""
                        {
                          "status":"error",
                          "message":"No camera frame provided"
                        }
                        """);
    }

    if (cameraId == null || cameraId.isBlank()) {
        return ResponseEntity.badRequest()
                .body("""
                        {
                          "status":"error",
                          "message":"No camera selected"
                        }
                        """);
    }

    Optional<Monitoring> camera =
            monitoringService.getCameraByCameraId(cameraId);

    if (camera.isEmpty()) {
        return ResponseEntity.badRequest()
                .body("""
                        {
                          "status":"error",
                          "message":"Selected camera does not exist"
                        }
                        """);
    }

    try {

        String resultJson =
                monitoringService.detectAndCreateIncident(
                        image,
                        camera.get()
                );

        return ResponseEntity.ok(resultJson);

    } catch (HttpTimeoutException e) {

        return ResponseEntity
                .status(HttpStatus.GATEWAY_TIMEOUT)
                .body("""
                        {
                          "status":"error",
                          "message":"YOLO detection service timed out"
                        }
                        """);

    } catch (ConnectException e) {

        return ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body("""
                        {
                          "status":"error",
                          "message":"YOLO detection service is unreachable"
                        }
                        """);

    } catch (Exception e) {

        return ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body("""
                        {
                          "status":"error",
                          "message":"AI camera detection failed"
                        }
                        """);
    }
}


}