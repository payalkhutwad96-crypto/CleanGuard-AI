package com.cleanguard.service;

import com.cleanguard.model.User;
import com.cleanguard.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Random;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    // Reused existing bean (from SecurityConfig) — not recreated.
    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    // OTP is now delivered via SMS (Twilio), not email. EmailService is
    // no longer used here — it remains in use only by
    // ForgotPasswordController for password reset emails.
    @Autowired
    private SMSService smsService;

    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public User getUserByPhone(String phoneNumber) {
        return userRepository.findByPhoneNumber(phoneNumber);
    }

    public User getUserByResetToken(String token) {
        return userRepository.findByResetToken(token);
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public Optional<User> getUserById(Long id) {
        return userRepository.findById(id);
    }

    public User saveUser(User user) {
        return userRepository.save(user);
    }

    public User updateUser(Long id, User updatedUser) {
        Optional<User> existing = userRepository.findById(id);
        if (existing.isPresent()) {
            User user = existing.get();
            user.setFullName(updatedUser.getFullName());
            user.setEmail(updatedUser.getEmail());
            user.setPhoneNumber(updatedUser.getPhoneNumber());
            user.setRole(updatedUser.getRole());
            return userRepository.save(user);
        }
        return null;
    }

    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }

    public long countUsers() {
        return userRepository.count();
    }

    // ===== Real OTP-based 2FA via SMS. Reused by both ProfileController
    // ===== (Enable 2FA flow) and LoginController (login verification
    // ===== flow) so the OTP logic exists in exactly one place. =====

    /**
     * Generates a 6-digit OTP and sends it via SMS (Twilio) FIRST. Only if
     * the SMS actually sends successfully is the OTP hash + expiry
     * persisted — this avoids leaving a "pending" OTP stored in the
     * database that the user never actually received.
     * Throws IllegalStateException if SMS is not configured or the user
     * has no phone number — callers MUST catch this.
     */
    public void generateAndSendOtp(User user) {
        String otp = generateSixDigitOtp();
        smsService.sendOtpSms(user.getPhoneNumber(), otp);

        user.setOtpCodeHash(passwordEncoder.encode(otp));
        user.setOtpExpiry(LocalDateTime.now().plusMinutes(5));
        userRepository.save(user);
    }

    /**
     * Verifies a submitted OTP against the stored hash and expiry.
     * Does NOT clear the OTP on success — callers must call clearOtp()
     * explicitly, so a single verification can't be silently reused if
     * the caller forgets to clear it (enforces single-use).
     */
    public boolean verifyOtp(User user, String submittedOtp) {
        if (user.getOtpCodeHash() == null || user.getOtpExpiry() == null) {
            return false;
        }
        if (submittedOtp == null || submittedOtp.isBlank()) {
            return false;
        }
        if (LocalDateTime.now().isAfter(user.getOtpExpiry())) {
            return false;
        }
        return passwordEncoder.matches(submittedOtp, user.getOtpCodeHash());
    }

    /**
     * Clears the OTP hash/expiry so it cannot be reused after a
     * successful verification (or when explicitly invalidated).
     */
    public void clearOtp(User user) {
        user.setOtpCodeHash(null);
        user.setOtpExpiry(null);
        userRepository.save(user);
    }

    private String generateSixDigitOtp() {
        return String.valueOf(100000 + new Random().nextInt(900000));
    }
}