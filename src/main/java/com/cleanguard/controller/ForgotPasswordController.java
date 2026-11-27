package com.cleanguard.controller;

import com.cleanguard.model.User;
import com.cleanguard.service.AuditLogService;
import com.cleanguard.service.SMSService;
import com.cleanguard.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDateTime;

@Controller
public class ForgotPasswordController {

    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 30;

    @Autowired
    private UserService userService;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private SMSService smsService;

    @Autowired
    private AuditLogService auditLogService;

    // ==============================
    // STEP 1: SHOW FORGOT PASSWORD
    // ==============================
    @GetMapping("/forgot-password")
    public String forgotPasswordPage(HttpSession session) {
        session.removeAttribute("forgotPasswordUserId");
        session.removeAttribute("forgotPasswordOtpAttempts");
        session.removeAttribute("forgotPasswordOtpLastSentAt");
        return "forgot-password";
    }

    // ==========================================
    // STEP 2: EMAIL ENTER -> SEND OTP TO MOBILE
    // ==========================================
    @PostMapping("/forgot-password")
    public String handleForgotPassword(
            @RequestParam("email") String email,
            HttpSession session,
            Model model) {

        User user = userService.getUserByEmail(email);

        if (user == null) {
            model.addAttribute("error",
                    "No account found with this email address.");
            return "forgot-password";
        }

        if (user.getPhoneNumber() == null || user.getPhoneNumber().isBlank()) {
            model.addAttribute("error",
                    "No mobile number is registered for this account. Please contact support.");
            return "forgot-password";
        }

        try {
            // Automatically generate a new 6-digit OTP
            // and send it to the registered mobile number.
            userService.generateAndSendOtp(user);

            session.setAttribute("forgotPasswordUserId", user.getId());
            session.setAttribute("forgotPasswordOtpAttempts", 0);
            session.setAttribute("forgotPasswordOtpLastSentAt", LocalDateTime.now());

            return "redirect:/forgot-password/verify-otp";

        } catch (Exception e) {
            model.addAttribute("error",
                    "Unable to send OTP to your registered mobile number. Please check SMS configuration.");
            return "forgot-password";
        }
    }

    // ==============================
    // STEP 3: SHOW OTP VERIFY PAGE
    // ==============================
    @GetMapping("/forgot-password/verify-otp")
    public String verifyForgotPasswordOtpPage(
            HttpSession session,
            Model model) {

        Long userId = (Long) session.getAttribute("forgotPasswordUserId");

        if (userId == null) {
            return "redirect:/forgot-password";
        }

        User user = userService.getUserById(userId).orElse(null);

        if (user == null) {
            clearForgotPasswordSession(session);
            return "redirect:/forgot-password";
        }

        model.addAttribute("maskedPhone", maskPhone(user.getPhoneNumber()));
        return "forgot-password-otp";
    }

    // ==============================
    // STEP 4: VERIFY OTP
    // ==============================
    @PostMapping("/forgot-password/verify-otp")
    public String verifyForgotPasswordOtp(
            @RequestParam("otp") String otp,
            HttpSession session,
            Model model) {

        Long userId = (Long) session.getAttribute("forgotPasswordUserId");

        if (userId == null) {
            return "redirect:/forgot-password";
        }

        User user = userService.getUserById(userId).orElse(null);

        if (user == null) {
            clearForgotPasswordSession(session);
            return "redirect:/forgot-password";
        }

        if (userService.verifyOtp(user, otp)) {

            // OTP is single-use
            userService.clearOtp(user);

            // Mark forgot-password OTP as verified
            session.setAttribute("forgotPasswordVerifiedUserId", user.getId());

            session.removeAttribute("forgotPasswordUserId");
            session.removeAttribute("forgotPasswordOtpAttempts");
            session.removeAttribute("forgotPasswordOtpLastSentAt");

            return "redirect:/reset-password";
        }

        Integer attemptsValue =
                (Integer) session.getAttribute("forgotPasswordOtpAttempts");

        int attempts = attemptsValue == null ? 1 : attemptsValue + 1;
        session.setAttribute("forgotPasswordOtpAttempts", attempts);

        if (attempts >= MAX_OTP_ATTEMPTS) {
            clearForgotPasswordSession(session);

            model.addAttribute("error",
                    "Too many incorrect attempts. Please start Forgot Password again.");

            return "forgot-password";
        }

        model.addAttribute("error",
                "Invalid or expired OTP. "
                        + (MAX_OTP_ATTEMPTS - attempts)
                        + " attempt(s) remaining.");

        model.addAttribute("maskedPhone", maskPhone(user.getPhoneNumber()));

        return "forgot-password-otp";
    }

    // ==============================
    // STEP 5: RESEND OTP
    // ==============================
    @PostMapping("/forgot-password/resend-otp")
    public String resendForgotPasswordOtp(
            HttpSession session,
            Model model) {

        Long userId = (Long) session.getAttribute("forgotPasswordUserId");

        if (userId == null) {
            return "redirect:/forgot-password";
        }

        User user = userService.getUserById(userId).orElse(null);

        if (user == null) {
            clearForgotPasswordSession(session);
            return "redirect:/forgot-password";
        }

        LocalDateTime lastSent =
                (LocalDateTime) session.getAttribute("forgotPasswordOtpLastSentAt");

        if (lastSent != null) {
            long secondsSince =
                    Duration.between(lastSent, LocalDateTime.now()).getSeconds();

            if (secondsSince < RESEND_COOLDOWN_SECONDS) {
                model.addAttribute("error",
                        "Please wait "
                                + (RESEND_COOLDOWN_SECONDS - secondsSince)
                                + " second(s) before requesting a new OTP.");

                model.addAttribute("maskedPhone", maskPhone(user.getPhoneNumber()));

                return "forgot-password-otp";
            }
        }

        try {
            // Automatically generates a completely NEW OTP
            userService.generateAndSendOtp(user);

            session.setAttribute(
                    "forgotPasswordOtpLastSentAt",
                    LocalDateTime.now()
            );

            session.setAttribute("forgotPasswordOtpAttempts", 0);

            model.addAttribute("success",
                    "A new OTP has been sent to your registered mobile number.");

        } catch (Exception e) {
            model.addAttribute("error",
                    "Unable to resend OTP. Please check SMS configuration.");
        }

        model.addAttribute("maskedPhone", maskPhone(user.getPhoneNumber()));

        return "forgot-password-otp";
    }

    // =====================================
    // STEP 6: SHOW NEW PASSWORD PAGE
    // ONLY AFTER SUCCESSFUL OTP VERIFICATION
    // =====================================
    @GetMapping("/reset-password")
    public String resetPasswordPage(
            HttpSession session,
            Model model) {

        Long userId =
                (Long) session.getAttribute("forgotPasswordVerifiedUserId");

        if (userId == null) {
            return "redirect:/forgot-password";
        }

        User user = userService.getUserById(userId).orElse(null);

        if (user == null) {
            session.removeAttribute("forgotPasswordVerifiedUserId");
            return "redirect:/forgot-password";
        }

        model.addAttribute("userEmail", user.getEmail());

        return "reset-password";
    }

    // =====================================
    // STEP 7: SAVE NEW PASSWORD
    // =====================================
    @PostMapping("/reset-password")
    public String handleResetPassword(
            @RequestParam("newPassword") String newPassword,
            @RequestParam("confirmPassword") String confirmPassword,
            HttpSession session,
            RedirectAttributes redirectAttributes,
            Model model) {

        Long userId =
                (Long) session.getAttribute("forgotPasswordVerifiedUserId");

        if (userId == null) {
            return "redirect:/forgot-password";
        }

        if (newPassword == null || newPassword.length() < 8) {
            model.addAttribute("error",
                    "Password must be at least 8 characters!");

            return "reset-password";
        }

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("error",
                    "Passwords do not match!");

            return "reset-password";
        }

        User user = userService.getUserById(userId).orElse(null);

        if (user == null) {
            session.removeAttribute("forgotPasswordVerifiedUserId");
            return "redirect:/forgot-password";
        }

        user.setPassword(passwordEncoder.encode(newPassword));

        // Extra safety: remove any pending OTP
        user.setOtpCodeHash(null);
        user.setOtpExpiry(null);

        userService.saveUser(user);

        auditLogService.log(
                user.getId(),
                user.getFullName(),
                "Password Reset",
                "Password successfully reset after mobile OTP verification"
        );

        // Security notification - best effort
        try {
            smsService.sendSecurityAlert(
                    user.getPhoneNumber(),
                    "CleanGuard AI: Your password was successfully reset. "
                            + "If you did not make this change, please contact the administrator."
            );
        } catch (Exception e) {
            // SMS alert failure must not stop password reset
        }

        session.removeAttribute("forgotPasswordVerifiedUserId");

        redirectAttributes.addFlashAttribute(
                "success",
                "Password reset successfully! Please login with your new password."
        );

        return "redirect:/login";
    }

    // ==============================
    // PRIVATE HELPERS
    // ==============================

    private void clearForgotPasswordSession(HttpSession session) {
        session.removeAttribute("forgotPasswordUserId");
        session.removeAttribute("forgotPasswordOtpAttempts");
        session.removeAttribute("forgotPasswordOtpLastSentAt");
        session.removeAttribute("forgotPasswordVerifiedUserId");
    }

    private String maskPhone(String phone) {

        if (phone == null || phone.length() < 4) {
            return "your registered mobile number";
        }

        String last4 = phone.substring(phone.length() - 4);

        return "•••• •••• " + last4;
    }
}
