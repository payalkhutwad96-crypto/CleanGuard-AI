package com.cleanguard.repository;

import com.cleanguard.model.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {
    List<Incident> findByStatus(String status);
    List<Incident> findByWasteType(String wasteType);
    long countByStatus(String status);

    // Added for Dashboard search bar: search across location, waste type,
    // and status in a single query. Existing methods above are unchanged.
    List<Incident> findByLocationContainingIgnoreCaseOrWasteTypeContainingIgnoreCaseOrStatusContainingIgnoreCase(
            String location, String wasteType, String status);
}