package com.cleanguard.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "monitoring")
public class Monitoring {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "camera_id", nullable = false)
    private String cameraId;

    @Column(name = "camera_name")
    private String cameraName;

    @Column(name = "location", nullable = false)
    private String location;

    @Column(name = "zone")
    private String zone;

    @Column(name = "status")
    private String status;

    @Column(name = "ai_active")
    private boolean aiActive = true;

    @Column(name = "fps")
    private Integer fps = 30;

    @Column(name = "last_detection_at")
    private LocalDateTime lastDetectionAt;

    @Column(name = "installed_at")
    private LocalDateTime installedAt;

    public Monitoring() {
        this.installedAt = LocalDateTime.now();
        this.status = "ONLINE";
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCameraId() { return cameraId; }
    public void setCameraId(String cameraId) { this.cameraId = cameraId; }

    public String getCameraName() { return cameraName; }
    public void setCameraName(String cameraName) { this.cameraName = cameraName; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean isAiActive() { return aiActive; }
    public void setAiActive(boolean aiActive) { this.aiActive = aiActive; }

    public Integer getFps() { return fps; }
    public void setFps(Integer fps) { this.fps = fps; }

    public LocalDateTime getLastDetectionAt() { return lastDetectionAt; }
    public void setLastDetectionAt(LocalDateTime t) { this.lastDetectionAt = t; }

    public LocalDateTime getInstalledAt() { return installedAt; }
    public void setInstalledAt(LocalDateTime t) { this.installedAt = t; }
}