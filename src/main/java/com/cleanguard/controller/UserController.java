package com.cleanguard.controller;

import com.cleanguard.model.User;
import com.cleanguard.service.AuditLogService;
import com.cleanguard.service.SMSService;
import com.cleanguard.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
public class UserController {

    @Autowired
    private UserService userService;

    // Already an existing bean (from SecurityConfig) — reused, not recreated.
    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    // Reused, existing services — no duplicates created.
    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private SMSService smsService;

    // Spring Boot auto-configures this bean from messages.properties /
    // messages_hi.properties / messages_mr.properties on the classpath —
    // the same bean SettingsController already injects. Reused here, not
    // recreated, so the Users page's flash messages (add/edit/delete
    // success and error text) can finally be localized like Settings'
    // already are.
    @Autowired
    private MessageSource messageSource;

    // Show all users
    @GetMapping("/users")
    public String users(HttpSession session, Model model) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        List<User> users = userService.getAllUsers();
        model.addAttribute("users", users);
        model.addAttribute("totalUsers", userService.countUsers());
        model.addAttribute("userName", session.getAttribute("userName"));

        long activeUsers = users.stream().filter(User::isActive).count();
        long officerCount = users.stream()
                .filter(u -> u.getRole() != null && u.getRole().equalsIgnoreCase("OFFICER"))
                .count();
        long adminCount = users.stream()
                .filter(u -> u.getRole() != null && u.getRole().equalsIgnoreCase("ADMIN"))
                .count();
        model.addAttribute("activeUsers", activeUsers);
        model.addAttribute("officerCount", officerCount);
        model.addAttribute("adminCount", adminCount);

        // Admin-only role editing: this project has no existing
        // role-based access control anywhere, so this is the minimal
        // session-based check needed. Reuses the "userRole" session
        // attribute already set at login — no new security architecture.
        boolean isAdmin = "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
        model.addAttribute("isAdmin", isAdmin);

        return "users";
    }

    // Add new user — ADMIN-ONLY.
    // FIX (confirmed audit bug): this endpoint previously had a login
    // check but NO admin check at all — inconsistent with editUser() and
    // deleteUser(), which both already enforce ADMIN-only access via the
    // same "userRole" session attribute. Any authenticated non-admin user
    // (Officer/Viewer) could previously create accounts, including new
    // Admin accounts, by calling this endpoint directly. Mirrors the
    // existing editUser()/deleteUser() pattern exactly — no new security
    // architecture introduced.
    @PostMapping("/users/add")
    public String addUser(
            @RequestParam String username,
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String phoneNumber,
            @RequestParam String role,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        boolean isAdmin = "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
        if (!isAdmin) {
            redirectAttributes.addFlashAttribute("addUserError", msg("users.msg.addForbidden"));
            return "redirect:/users";
        }

        if (userService.getUserByEmail(email) != null) {
            redirectAttributes.addFlashAttribute("addUserError", msg("users.msg.emailExists"));
            return "redirect:/users";
        }
        if (userService.getUserByUsername(username) != null) {
            redirectAttributes.addFlashAttribute("addUserError", msg("users.msg.usernameExists"));
            return "redirect:/users";
        }

        try {
            User user = new User();
            user.setUsername(username);
            user.setFullName(fullName);
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(password));
            user.setPhoneNumber(phoneNumber);
            user.setRole(role);
            user.setActive(true);
            userService.saveUser(user);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("addUserError", msg("users.msg.addFailed"));
        }

        return "redirect:/users";
    }

    // Edit user — ADMIN-ONLY. Minimal session-based security check
    // reusing the existing "userRole" session attribute.
    @PostMapping("/users/edit/{id}")
    public String editUser(
            @PathVariable Long id,
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String phoneNumber,
            @RequestParam String role,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        boolean isAdmin = "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
        if (!isAdmin) {
            redirectAttributes.addFlashAttribute("editUserError", msg("users.msg.editForbidden"));
            return "redirect:/users";
        }

        User existingWithEmail = userService.getUserByEmail(email);
        if (existingWithEmail != null && !existingWithEmail.getId().equals(id)) {
            redirectAttributes.addFlashAttribute("editUserError", msg("users.msg.emailExistsOther"));
            return "redirect:/users";
        }

        Optional<User> existingOpt = userService.getUserById(id);
        String oldRole = existingOpt.map(User::getRole).orElse(null);

        User updatedData = new User();
        updatedData.setFullName(fullName);
        updatedData.setEmail(email);
        updatedData.setPhoneNumber(phoneNumber);
        updatedData.setRole(role);

        User result = userService.updateUser(id, updatedData);
        if (result == null) {
            redirectAttributes.addFlashAttribute("editUserError", msg("users.msg.userNotFound"));
        } else {
            if (oldRole != null && role != null && !oldRole.equalsIgnoreCase(role)) {
                auditLogService.log(result.getId(), result.getFullName(),
                        "Role Changed", "Changed from " + oldRole + " to " + role);

                // Security alert SMS to the affected user — best-effort,
                // never blocks the role-change operation itself.
                try {
                    smsService.sendSecurityAlert(result.getPhoneNumber(),
                            "CleanGuard AI: Your account role was changed to " + role + " by an administrator.");
                } catch (Exception smsEx) {
                    // Intentionally swallowed — SMS delivery failure must
                    // never break the underlying role update.
                }
            }
            redirectAttributes.addFlashAttribute("editUserSuccess", msg("users.msg.editSuccess"));
        }

        return "redirect:/users";
    }

    // Delete user — ADMIN-ONLY.
    @PostMapping("/users/delete/{id}")
    public String deleteUser(
            @PathVariable Long id,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }

        boolean isAdmin = "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
        if (!isAdmin) {
            redirectAttributes.addFlashAttribute("deleteUserError", msg("users.msg.deleteForbidden"));
            return "redirect:/users";
        }

        userService.deleteUser(id);
        return "redirect:/users";
    }

    // Resolves a message key against whichever locale LocalizationConfig's
    // LocaleResolver determined for THIS request (from the existing
    // session "language" value) — same helper pattern already used by
    // SettingsController's msg().
    private String msg(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}