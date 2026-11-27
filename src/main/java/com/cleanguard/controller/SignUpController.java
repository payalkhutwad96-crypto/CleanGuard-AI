package com.cleanguard.controller;

import com.cleanguard.model.User;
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

@Controller
public class SignUpController {

    @Autowired
    private UserService userService;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    // Show signup page
    @GetMapping("/signup")
    public String signupPage() {
        return "signup";
    }

    // Handle signup form
    @PostMapping("/signup")
    public String signupSubmit(
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String mobile,
            @RequestParam String password,
            @RequestParam String confirmPassword,
            @RequestParam String role,
            Model model,
            RedirectAttributes redirectAttributes) {

        // Validate passwords match
        if (!password.equals(confirmPassword)) {
            model.addAttribute("error",
                "Passwords do not match!");
            return "signup";
        }

        // Validate password length
        if (password.length() < 8) {
            model.addAttribute("error",
                "Password must be at least 8 characters!");
            return "signup";
        }

        // Validate mobile number
        if (!mobile.matches("[0-9]{10}")) {
            model.addAttribute("error",
                "Mobile number must be exactly 10 digits!");
            return "signup";
        }

        // Check email already exists
        User existingEmail = userService.getUserByEmail(email);
        if (existingEmail != null) {
            model.addAttribute("error",
                "Email already registered! Please login.");
            return "signup";
        }

        // Check mobile already exists
        User existingMobile = userService.getUserByPhone(mobile);
        if (existingMobile != null) {
            model.addAttribute("error",
                "Mobile number already registered!");
            return "signup";
        }

        // Encrypt password using BCrypt
        String encryptedPassword = passwordEncoder.encode(password);

        // Create and save user
        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setUsername(email);
        user.setPhoneNumber(mobile);
        user.setPassword(encryptedPassword);
        user.setRole(role);
        user.setActive(true);

        userService.saveUser(user);

        // Redirect to login with success message
        redirectAttributes.addFlashAttribute("success",
            "Registration Successful! Please login.");
        return "redirect:/login";
    }
}