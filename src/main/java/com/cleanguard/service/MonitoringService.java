package com.cleanguard.service;

import com.cleanguard.model.Incident;
import com.cleanguard.model.Monitoring;
import com.cleanguard.model.Notification;
import com.cleanguard.repository.MonitoringRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class MonitoringService {

    @Autowired
    private MonitoringRepository monitoringRepository;

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private NotificationService notificationService;

    @Value("${yolo.service.url}")
    private String yoloServiceUrl;

    @Value("${yolo.detection.confidence-threshold}")
    private double confidenceThreshold;

    private static final ObjectMapper JSON_MAPPER =
            new ObjectMapper();

    private static final RestTemplate REST_TEMPLATE =
            buildRestTemplate();

    private static RestTemplate buildRestTemplate() {

        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(5000);
        factory.setReadTimeout(30000);

        return new RestTemplate(factory);
    }

    // ==========================================================
    // CLEAN GUARD AI WASTE CLASSES
    // ==========================================================

    private static final Map<String, String> WASTE_CLASS_MAP =
            Map.of(
                    "PAPER", "Paper",
                    "PLASTIC", "Plastic",
                    "GLASS", "Glass",
                    "METAL", "Metal",
                    "GARBAGE", "Garbage",
                    "TRASH", "Garbage",
                    "CARDBOARD", "Cardboard",
                    "OTHER_WASTE", "Other Waste",
                    "VEGETABLE_WASTE", "Vegetable Waste"
            );

    // ==========================================================
    // CAMERA METHODS
    // ==========================================================

    public List<Monitoring> getAllCameras() {
        return monitoringRepository.findAll();
    }

    public Optional<Monitoring> getCameraById(Long id) {
        return monitoringRepository.findById(id);
    }

    public List<Monitoring> getCamerasByStatus(String status) {
        return monitoringRepository.findByStatus(status);
    }

    public Monitoring saveCamera(Monitoring monitoring) {
        return monitoringRepository.save(monitoring);
    }

    public Monitoring updateCameraStatus(Long id, String status) {

        Optional<Monitoring> existing =
                monitoringRepository.findById(id);

        if (existing.isPresent()) {

            Monitoring camera = existing.get();

            camera.setStatus(status);

            return monitoringRepository.save(camera);
        }

        return null;
    }

    public void deleteCamera(Long id) {
        monitoringRepository.deleteById(id);
    }

    public long countActiveCameras() {
        return monitoringRepository.countByStatus("ONLINE");
    }

    public long countOfflineCameras() {
        return monitoringRepository.countByStatus("OFFLINE");
    }

    public Optional<Monitoring> getCameraByCameraId(String cameraId) {
        return monitoringRepository.findByCameraId(cameraId);
    }

    // ==========================================================
    // CALL PYTHON YOLO FASTAPI SERVICE
    // ==========================================================

    private String callYoloService(MultipartFile image)
            throws IOException {

        try {

            MultiValueMap<String, Object> body =
                    new LinkedMultiValueMap<>();

            ByteArrayResource fileResource =
                    new ByteArrayResource(image.getBytes()) {

                        @Override
                        public String getFilename() {

                            return image.getOriginalFilename() != null
                                    ? image.getOriginalFilename()
                                    : "upload.jpg";
                        }
                    };

            body.add("image", fileResource);

            HttpHeaders headers = new HttpHeaders();

            headers.setContentType(
                    MediaType.MULTIPART_FORM_DATA
            );

            HttpEntity<MultiValueMap<String, Object>> requestEntity =
                    new HttpEntity<>(body, headers);

            System.out.println(
                    "Calling YOLO service: "
                            + yoloServiceUrl
                            + "/detect"
            );

            ResponseEntity<String> response =
                    REST_TEMPLATE.postForEntity(
                            yoloServiceUrl + "/detect",
                            requestEntity,
                            String.class
                    );

            if (!response.getStatusCode().is2xxSuccessful()) {

                throw new IOException(
                        "YOLO service returned HTTP "
                                + response.getStatusCode().value()
                                + ": "
                                + response.getBody()
                );
            }

            System.out.println(
                    "YOLO response: "
                            + response.getBody()
            );

            return response.getBody();

        } catch (HttpStatusCodeException e) {

            System.err.println(
                    "YOLO HTTP error: "
                            + e.getStatusCode().value()
            );

            System.err.println(
                    e.getResponseBodyAsString()
            );

            throw new IOException(
                    "YOLO service returned HTTP "
                            + e.getStatusCode().value()
                            + ": "
                            + e.getResponseBodyAsString(),
                    e
            );

        } catch (ResourceAccessException e) {

            System.err.println(
                    "YOLO service connection error: "
                            + e.getMessage()
            );

            Throwable cause = e.getCause();

            if (cause instanceof SocketTimeoutException) {

                throw new HttpTimeoutException(
                        "YOLO service request timed out"
                );
            }

            if (cause instanceof ConnectException) {

                throw (ConnectException) cause;
            }

            throw new IOException(
                    "YOLO service is unreachable: "
                            + e.getMessage(),
                    e
            );
        }
    }

    // ==========================================================
    // ROUND HELPER
    // ==========================================================

    private static double roundToDecimals(
            double value,
            int decimals) {

        double factor = Math.pow(10, decimals);

        return Math.round(value * factor) / factor;
    }

    // ==========================================================
    // YOLO DETECTION
    // DETECTION -> INCIDENT -> NOTIFICATION
    // ==========================================================

    public String detectAndCreateIncident(
            MultipartFile image,
            Monitoring camera
    ) throws IOException {

        // ======================================================
        // STEP 1: CALL REAL YOLO SERVICE
        // ======================================================

        String yoloJson =
                callYoloService(image);

        JsonNode root =
                JSON_MAPPER.readTree(yoloJson);

        if (!(root instanceof ObjectNode)) {

            throw new IOException(
                    "Unexpected YOLO response format."
            );
        }

        ObjectNode result =
                (ObjectNode) root;

        String status =
                root.path("status").asText("");

        if (!"success".equals(status)) {

            result.put(
                    "incidentCreated",
                    false
            );

            result.put(
                    "incidentCount",
                    0
            );

            result.put(
                    "incidentMessage",
                    "YOLO detection did not complete successfully."
            );

            return JSON_MAPPER.writeValueAsString(result);
        }

        // ======================================================
        // STEP 2: GET ALL YOLO DETECTIONS
        // ======================================================

        JsonNode detections =
                root.path("detections");

        if (!detections.isArray()) {

            result.put(
                    "incidentCreated",
                    false
            );

            result.put(
                    "incidentCount",
                    0
            );

            result.put(
                    "incidentMessage",
                    "No detection array returned by YOLO."
            );

            return JSON_MAPPER.writeValueAsString(result);
        }

        System.out.println(
                "YOLO detections received: "
                        + detections.size()
        );

        // ======================================================
        // STEP 3: INCIDENT DATA
        // ======================================================

        List<Long> incidentIds =
                new ArrayList<>();

        List<String> incidentMessages =
                new ArrayList<>();

        Set<String> detectedWasteTypes =
                new LinkedHashSet<>();

        // Existing valid detection summary.
        Map<String, Integer> detectionCounts =
                new LinkedHashMap<>();

        // ======================================================
        // NEW:
        // ALL YOLO DETECTION COUNT
        //
        // This counts every parseable YOLO detection,
        // regardless of confidence threshold.
        // ======================================================

        Map<String, Integer> allDetectionCounts =
                new LinkedHashMap<>();

        int totalGarbageDetected = 0;

        double confidenceSum = 0.0;

        int validDetectionCount = 0;

        // ======================================================
        // STEP 4: PROCESS EVERY YOLO DETECTION
        // ======================================================

        for (JsonNode detection : detections) {

            if (!detection.isObject()) {
                continue;
            }

            String rawClassName =
                    detection.path("class")
                            .asText(null);

            if (rawClassName == null ||
                    rawClassName.isBlank()) {

                continue;
            }

            double confidence =
                    detection.path("confidence")
                            .asDouble(-1.0);

            if (confidence < 0) {
                continue;
            }

            // Supports both:
            //
            // 0.624 -> 62.4%
            //
            // 62.4 -> 62.4%

            if (confidence > 1.0) {
                confidence =
                        confidence / 100.0;
            }

            // Normalize confidence in response.
            ((ObjectNode) detection).put(
                    "confidence",
                    confidence
            );

            // ==================================================
            // ALL DETECTIONS COUNT
            // ==================================================

            totalGarbageDetected++;

            confidenceSum += confidence;

            String normalizedClass =
                    rawClassName
                            .trim()
                            .toUpperCase();

            String wasteType =
                    WASTE_CLASS_MAP.get(
                            normalizedClass
                    );

            // ==================================================
            // COUNT ALL KNOWN YOLO CLASSES
            //
            // These counts are independent of confidence
            // threshold.
            // ==================================================

            if (wasteType != null) {

                allDetectionCounts.merge(
                        wasteType,
                        1,
                        Integer::sum
                );
            }

            // ==================================================
            // UNKNOWN CLASS
            // ==================================================

            if (wasteType == null) {

                System.out.println(
                        "Ignoring unknown YOLO class: "
                                + rawClassName
                );

                continue;
            }

            // ==================================================
            // CONFIDENCE FILTER
            //
            // Only this part controls Incident creation.
            // ==================================================

            if (confidence < confidenceThreshold) {

                System.out.println(
                        "Ignoring low confidence detection: "
                                + wasteType
                                + " = "
                                + (confidence * 100)
                                + "%"
                );

                continue;
            }

            // ==================================================
            // VALID WASTE DETECTION
            // ==================================================

            validDetectionCount++;

            detectedWasteTypes.add(
                    wasteType
            );

            detectionCounts.merge(
                    wasteType,
                    1,
                    Integer::sum
            );

            // ==================================================
            // CREATE INCIDENT
            // ==================================================

            Incident incident =
                    new Incident();

            incident.setWasteType(
                    wasteType
            );

            incident.setAiConfidence(
                    confidence * 100
            );

            incident.setImageName(
                    image.getOriginalFilename()
            );

            incident.setLocation(
                    camera.getLocation()
            );

            Incident savedIncident =
                    incidentService.saveIncident(
                            incident
                    );

            Long incidentId =
                    savedIncident.getIncidentId();

            incidentIds.add(
                    incidentId
            );

            String incidentMessage =
                    "Incident #"
                            + incidentId
                            + " created: "
                            + wasteType
                            + " ("
                            + String.format(
                                    "%.2f",
                                    confidence * 100
                            )
                            + "% confidence).";

            incidentMessages.add(
                    incidentMessage
            );

            System.out.println(
                    incidentMessage
            );

            // ==================================================
            // CREATE NOTIFICATION
            // ==================================================

            Notification notification =
                    new Notification();

            notification.setTitle(
                    "AI Waste Detection Alert"
            );

            notification.setMessage(
                    "Waste detected: "
                            + wasteType
                            + " ("
                            + String.format(
                                    "%.2f",
                                    confidence * 100
                            )
                            + "% confidence). "
                            + "Incident #"
                            + incidentId
                            + " created."
            );

            notification.setType(
                    "CRITICAL"
            );

            notification.setRead(
                    false
            );

            notification.setRecipientRole(
                    "ALL"
            );

            notification.setIncidentId(
                    incidentId
            );

            notificationService.saveNotification(
                    notification
            );
        }

        // ======================================================
        // STEP 4B:
        // TOTAL + AVERAGE CONFIDENCE
        // ======================================================

        double averageDetectionConfidence =
                totalGarbageDetected > 0
                        ? confidenceSum / totalGarbageDetected
                        : 0.0;

        result.put(
                "totalGarbageDetected",
                totalGarbageDetected
        );

        result.put(
                "averageDetectionConfidence",
                roundToDecimals(
                        averageDetectionConfidence,
                        4
                )
        );

        // ======================================================
        // NEW:
        // ALL DETECTIONS CATEGORY SUMMARY
        //
        // Example:
        //
        // PAPER      12   30.77%
        // METAL       9   23.08%
        // TRASH      11   28.21%
        // GLASS       4   10.26%
        // PLASTIC     2    5.13%
        // CARDBOARD   1    2.56%
        //
        // TOTAL      39  100.00%
        // ======================================================

        ArrayNode allDetectionSummaryArray =
                result.putArray(
                        "allDetectionSummary"
                );

        for (Map.Entry<String, Integer> entry :
                allDetectionCounts.entrySet()) {

            String type =
                    entry.getKey();

            int count =
                    entry.getValue();

            double percentage =
                    totalGarbageDetected > 0
                            ? (count * 100.0)
                            / totalGarbageDetected
                            : 0.0;

            ObjectNode summaryItem =
                    JSON_MAPPER.createObjectNode();

            summaryItem.put(
                    "type",
                    type
            );

            summaryItem.put(
                    "count",
                    count
            );

            summaryItem.put(
                    "percentage",
                    roundToDecimals(
                            percentage,
                            2
                    )
            );

            allDetectionSummaryArray.add(
                    summaryItem
            );
        }

        // ======================================================
        // STEP 5:
        // NO VALID INCIDENT DETECTION
        // ======================================================

        if (validDetectionCount == 0) {

            result.put(
                    "incidentCreated",
                    false
            );

            result.put(
                    "incidentCount",
                    0
            );

            result.put(
                    "incidentMessage",
                    "No garbage detected above the configured confidence threshold."
            );

            result.put(
                    "confidenceThreshold",
                    confidenceThreshold
            );

            // Existing valid-detection summary remains empty.
            result.putArray(
                    "detectionSummary"
            );

            result.put(
                    "totalDetections",
                    0
            );

            result.put(
                    "totalPercentage",
                    0.0
            );

            return JSON_MAPPER.writeValueAsString(
                    result
            );
        }

        // ======================================================
        // STEP 6:
        // INCIDENT IDS
        // ======================================================

        ArrayNode incidentIdArray =
                result.putArray(
                        "incidentIds"
                );

        for (Long id : incidentIds) {

            incidentIdArray.add(id);
        }

        // ======================================================
        // STEP 7:
        // INCIDENT MESSAGES
        // ======================================================

        ArrayNode messageArray =
                result.putArray(
                        "incidentMessages"
                );

        for (String message :
                incidentMessages) {

            messageArray.add(message);
        }

        // ======================================================
        // STEP 8:
        // INCIDENT SUMMARY
        // ======================================================

        result.put(
                "incidentCreated",
                true
        );

        result.put(
                "incidentCount",
                incidentIds.size()
        );

        result.put(
                "validDetectionCount",
                validDetectionCount
        );

        result.put(
                "confidenceThreshold",
                confidenceThreshold
        );

        result.put(
                "incidentMessage",
                validDetectionCount
                        + " valid waste detection(s) processed and incident(s) created."
        );

        // ======================================================
        // DETECTED WASTE TYPES
        // ======================================================

        ArrayNode wasteTypesArray =
                result.putArray(
                        "detectedWasteTypes"
                );

        for (String wasteType :
                detectedWasteTypes) {

            wasteTypesArray.add(
                    wasteType
            );
        }

        // ======================================================
        // EXISTING VALID DETECTION SUMMARY
        //
        // This summary contains only detections that passed
        // confidence threshold.
        // ======================================================

        ArrayNode detectionSummaryArray =
                result.putArray(
                        "detectionSummary"
                );

        for (Map.Entry<String, Integer> entry :
                detectionCounts.entrySet()) {

            String type =
                    entry.getKey();

            int count =
                    entry.getValue();

            double percentage =
                    roundToDecimals(
                            (count * 100.0)
                                    / validDetectionCount,
                            2
                    );

            ObjectNode summaryItem =
                    JSON_MAPPER.createObjectNode();

            summaryItem.put(
                    "type",
                    type
            );

            summaryItem.put(
                    "count",
                    count
            );

            summaryItem.put(
                    "percentage",
                    percentage
            );

            detectionSummaryArray.add(
                    summaryItem
            );
        }

        result.put(
                "totalDetections",
                validDetectionCount
        );

        result.put(
                "totalPercentage",
                100.0
        );

        // ======================================================
        // LOGS
        // ======================================================

        System.out.println(
                "All YOLO detections: "
                        + totalGarbageDetected
        );

        System.out.println(
                "Valid detections: "
                        + validDetectionCount
        );

        System.out.println(
                "Incidents created: "
                        + incidentIds.size()
        );

        System.out.println(
                "All detection summary: "
                        + allDetectionCounts
        );

        System.out.println(
                "Average detection confidence: "
                        + averageDetectionConfidence
        );

        return JSON_MAPPER.writeValueAsString(
                result
        );
    }
}
