package com.cleanguard.service;

import com.cleanguard.model.Incident;
import com.cleanguard.repository.IncidentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class IncidentService {

    @Autowired
    private IncidentRepository incidentRepository;

    // Get all incidents
    public List<Incident> getAllIncidents() {
        return incidentRepository.findAll();
    }

    // Get incident by ID
    public Optional<Incident> getIncidentById(Long id) {
        return incidentRepository.findById(id);
    }

    // Get incidents by status
    public List<Incident> getIncidentsByStatus(String status) {
        return incidentRepository.findByStatus(status);
    }

    // Get incidents by waste type
    public List<Incident> getIncidentsByWasteType(String wasteType) {
        return incidentRepository.findByWasteType(wasteType);
    }

    // Save / Create incident
    public Incident saveIncident(Incident incident) {
        return incidentRepository.save(incident);
    }

    // Update incident status
    public Incident updateStatus(Long id, String status) {
        Optional<Incident> existing = incidentRepository.findById(id);
        if (existing.isPresent()) {
            Incident incident = existing.get();
            incident.setStatus(status);
            return incidentRepository.save(incident);
        }
        return null;
    }

    // Delete incident
    public void deleteIncident(Long id) {
        incidentRepository.deleteById(id);
    }

    // Count by status
    public long countByStatus(String status) {
        return incidentRepository.countByStatus(status);
    }

    // Count total incidents
    public long countTotal() {
        return incidentRepository.count();
    }

    // Added for Dashboard search bar. Thin wrapper around the new
    // repository method, following the same pattern as methods above.
    public List<Incident> searchIncidents(String keyword) {
        return incidentRepository.findByLocationContainingIgnoreCaseOrWasteTypeContainingIgnoreCaseOrStatusContainingIgnoreCase(
                keyword, keyword, keyword);
    }
}