package com.cleanguard.service;

import com.cleanguard.model.AuditLog;
import com.cleanguard.repository.AuditLogRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditLogService {

    @Autowired
    private AuditLogRepository auditLogRepository;

    public void log(Long userId, String userFullName, String action, String details) {
        AuditLog entry = new AuditLog();
        entry.setUserId(userId);
        entry.setUserFullName(userFullName);
        entry.setAction(action);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }

    public List<AuditLog> getRecentForUser(Long userId, int limit) {
        List<AuditLog> all = auditLogRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return all.size() > limit ? all.subList(0, limit) : all;
    }

    public void clearLogsForUser(Long userId) {
        auditLogRepository.deleteByUserId(userId);
    }
}