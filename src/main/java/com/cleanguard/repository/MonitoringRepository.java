package com.cleanguard.repository;

import com.cleanguard.model.Monitoring;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MonitoringRepository extends JpaRepository<Monitoring, Long> {
    List<Monitoring> findByStatus(String status);
    long countByStatus(String status);

    // Added for Step 2 (YOLO -> Incident integration): looks up a camera by
    // its business identifier (cam.cameraId, e.g. "CAM-001"), which is what
    // monitoring.html's camera tiles/list actually expose to the browser —
    // not the JPA primary key `id`. No new repository/table was created,
    // only this one derived-query method on the existing interface.
    Optional<Monitoring> findByCameraId(String cameraId);
}