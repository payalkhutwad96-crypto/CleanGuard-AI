package com.cleanguard.controller;

import com.cleanguard.model.User;
import com.cleanguard.service.AuditLogService;
import com.cleanguard.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class LoginController {

    @Autowired
    private UserService userService;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogService auditLogService;

    // ==============================
    // SHOW LOGIN PAGE
    // ==============================
    @GetMapping("/login")
    public String loginPage(
            @RequestParam(value = "registered", required = false) String registered,
            Model model) {

        if ("true".equals(registered)) {
            model.addAttribute(
                    "success",
                    "Account created successfully! Please login."
            );
        }

        return "login";
    }

    // ==============================
    // LOGIN
    // ==============================
    @PostMapping("/login")
    public String loginSubmit(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            HttpSession session,
            Model model) {

        // Check empty fields
        if (username == null || username.isBlank()
                || password == null || password.isBlank()) {

            model.addAttribute(
                    "error",
                    "Please enter both email/username and password."
            );

            return "login";
        }

        // First try login using username
        User user = userService.getUserByUsername(username);

        // If username is not found, try email
        if (user == null) {
            user = userService.getUserByEmail(username);
        }

        // User not found
        if (user == null) {
            model.addAttribute(
                    "error",
                    "Invalid email or password. Please try again."
            );

            return "login";
        }

        // ==============================
        // VERIFY PASSWORD
        // ==============================
        boolean passwordMatch;

        try {
            passwordMatch =
                    passwordEncoder.matches(
                            password,
                            user.getPassword()
                    );
        } catch (Exception e) {
            // Fallback for old/plain-text passwords
            passwordMatch =
                    password.equals(user.getPassword());
        }

        // Wrong password
        if (!passwordMatch) {
            model.addAttribute(
                    "error",
                    "Invalid email or password. Please try again."
            );

            return "login";
        }

        // ==============================
        // HANDLE INACTIVE ACCOUNT
        // ==============================
        if (!user.isActive()) {

            user.setActive(true);
            userService.saveUser(user);

            auditLogService.log(
                    user.getId(),
                    user.getFullName(),
                    "Account Reactivated",
                    "Account automatically reactivated via successful login"
            );
        }

        // ==============================
        // SUCCESSFUL LOGIN
        // NO OTP REQUIRED
        // ==============================
        completeLogin(user, session);

        return "redirect:/dashboard";
    }

    // ==============================
    // COMPLETE LOGIN
    // ==============================
    private void completeLogin(
            User user,
            HttpSession session) {

        session.setAttribute(
                "loggedInUser",
                user
        );

        session.setAttribute(
                "userName",
                user.getFullName()
        );

        session.setAttribute(
                "userRole",
                user.getRole()
        );

        // Save login activity
        auditLogService.log(
                user.getId(),
                user.getFullName(),
                "Login Security Event",
                "Successful login using username/email and password"
        );
    }

    // ==============================
    // LOGOUT
    // ==============================
    @GetMapping("/logout")
    public String logout(HttpSession session) {

        session.invalidate();

        return "redirect:/login";
    }
}