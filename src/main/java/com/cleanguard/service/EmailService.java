package com.cleanguard.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Reusable email-sending service for the whole project.
 * Used ONLY for Forgot Password reset emails (ForgotPasswordController).
 * OTP delivery uses SMS (SMSService), not email — do not add OTP email
 * logic back here; that would create two competing OTP delivery paths.
 */
@Service
public class EmailService {

    @Autowired
    private JavaMailSender mailSender;

    public void sendPasswordResetEmail(String to, String resetLink) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setTo(to);
        msg.setSubject("CleanGuard AI - Password Reset Request");
        msg.setText(
                "We received a request to reset your CleanGuard AI password." +
                "\n\nClick the link below to reset it (valid for 30 minutes):\n" + resetLink +
                "\n\nIf you did not request this, you can safely ignore this email."
        );
        mailSender.send(msg);
    }
}