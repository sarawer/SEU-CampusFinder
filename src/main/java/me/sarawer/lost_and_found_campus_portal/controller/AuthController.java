package me.sarawer.lost_and_found_campus_portal.controller;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.sarawer.lost_and_found_campus_portal.dto.RegistrationForm;
import me.sarawer.lost_and_found_campus_portal.entity.AppUser;
import me.sarawer.lost_and_found_campus_portal.service.AppUserService;
import me.sarawer.lost_and_found_campus_portal.service.EmailRateLimiter;
import me.sarawer.lost_and_found_campus_portal.service.EmailService;
import me.sarawer.lost_and_found_campus_portal.service.PasswordResetService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Controller
@RequiredArgsConstructor
public class AuthController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int OTP_MAX_ATTEMPTS = 5;

    private final AppUserService appUserService;
    private final EmailService emailService;
    private final PasswordResetService passwordResetService;
    private final EmailRateLimiter emailRateLimiter;

    @Value("${app.public-base-url:http://localhost:9090}")
    private String publicBaseUrl;


    // =========================
    // REGISTER PAGE
    // =========================

    @GetMapping("/register")
    public String showRegisterForm(
            Model model,
            @RequestParam(value = "otpAttemptsExceeded", required = false) boolean otpAttemptsExceeded) {

        model.addAttribute("appUser", new RegistrationForm());
        model.addAttribute("passwordMismatch", false);
        model.addAttribute("userTaken", false);
        if (otpAttemptsExceeded) {
            model.addAttribute("emailError", "Too many incorrect codes. Please register again.");
        }

        return "register";
    }


    // =========================
    // REGISTER
    // =========================

    @PostMapping("/register")
    public String registerUser(
            @Valid @ModelAttribute("appUser") RegistrationForm registrationForm,
            BindingResult bindingResult,
            Model model,
            HttpSession session,
            HttpServletRequest request) {

        model.addAttribute("passwordMismatch", false);
        model.addAttribute("userTaken", false);


        // Password mismatch
        boolean passwordMismatch = registrationForm.getPassword() != null
                && registrationForm.getConfirmPassword() != null
                && !registrationForm.getPassword().equals(registrationForm.getConfirmPassword());

        model.addAttribute("passwordMismatch", passwordMismatch);


        // Validation errors
        if (bindingResult.hasErrors() || passwordMismatch) {
            return "register";
        }

        registrationForm.setUsername(registrationForm.getUsername().trim());

        // Check email already exists
        String result =
                appUserService.checkUsername(registrationForm.getUsername());

        boolean userTaken = result.equals("username-taken");

        model.addAttribute("userTaken", userTaken);

        if (userTaken) {
            return "register";
        }

        if (!emailRateLimiter.allowSend(registrationForm.getUsername(), request.getRemoteAddr())) {
            model.addAttribute("emailError", "Too many email requests. Please wait before trying again.");
            return "register";
        }

        AppUser appUser = new AppUser();
        appUser.setName(registrationForm.getName().trim());
        appUser.setUsername(registrationForm.getUsername().trim());
        appUser.setPassword(registrationForm.getPassword());


        // Generate 6 digit OTP
        String otp = String.format(
                "%06d",
                SECURE_RANDOM.nextInt(1000000)
        );


        // Store registration data in session
        session.setAttribute("pendingUser", appUser);

        session.setAttribute("otp", otp);
        session.setAttribute("otpAttempts", 0);

        session.setAttribute(
                "otpExpiry",
                System.currentTimeMillis() + (5 * 60 * 1000)
        );


        // Send OTP email
        try {

            emailService.sendOtp(
                    appUser.getUsername(),
                    otp
            );

        } catch (Exception e) {
            log.error("Failed to send OTP email to user {}. Exception type: {}, Message: {}", 
                    appUser.getUsername(), e.getClass().getName(), e.getMessage(), e);

            session.removeAttribute("pendingUser");
            session.removeAttribute("otp");
            session.removeAttribute("otpExpiry");
            session.removeAttribute("otpAttempts");

            model.addAttribute(
                    "emailError",
                    "Unable to send verification email. Please try again."
            );

            return "register";
        }


        return "redirect:/verify-otp";
    }


    // =========================
    // OTP PAGE
    // =========================

    @GetMapping("/verify-otp")
    public String showVerifyOtpPage(HttpSession session, Model model) {

        AppUser pendingUser =
                (AppUser) session.getAttribute("pendingUser");

        if (pendingUser == null) {
            return "redirect:/register";
        }

        model.addAttribute(
                "email",
                pendingUser.getUsername()
        );

        return "verify-otp";
    }


    // =========================
    // VERIFY OTP
    // =========================

    @PostMapping("/verify-otp")
    public String verifyOtp(
            @RequestParam("otp") String enteredOtp,
            HttpSession session,
            Model model) {


        AppUser pendingUser =
                (AppUser) session.getAttribute("pendingUser");

        String storedOtp =
                (String) session.getAttribute("otp");

        Long expiry =
                (Long) session.getAttribute("otpExpiry");


        // No registration session
        if (pendingUser == null
                || storedOtp == null
                || expiry == null) {

            return "redirect:/register";
        }


        // OTP expired
        if (System.currentTimeMillis() > expiry) {

            model.addAttribute(
                    "error",
                    "OTP has expired. Please register again."
            );

            model.addAttribute(
                    "email",
                    pendingUser.getUsername()
            );

            return "verify-otp";
        }


        // Wrong OTP
        if (!storedOtp.equals(enteredOtp)) {

            Integer attempts = (Integer) session.getAttribute("otpAttempts");
            int attemptCount = (attempts == null ? 0 : attempts) + 1;
            if (attemptCount >= OTP_MAX_ATTEMPTS) {
                session.removeAttribute("pendingUser");
                session.removeAttribute("otp");
                session.removeAttribute("otpExpiry");
                session.removeAttribute("otpAttempts");
                return "redirect:/register?otpAttemptsExceeded=true";
            }
            session.setAttribute("otpAttempts", attemptCount);

            model.addAttribute(
                    "error",
                    "Invalid verification code. " + (OTP_MAX_ATTEMPTS - attemptCount) + " attempts remaining."
            );

            model.addAttribute(
                    "email",
                    pendingUser.getUsername()
            );

            return "verify-otp";
        }


        // OTP correct
        appUserService.saveVerifiedUser(pendingUser);


        // Clear session
        session.removeAttribute("pendingUser");
        session.removeAttribute("otp");
        session.removeAttribute("otpExpiry");
        session.removeAttribute("otpAttempts");


        return "redirect:/login?registered";
    }


    // =========================
    // LOGIN PAGE
    // =========================

    @GetMapping("/login")
    public String showLoginForm() {
        return "login";
    }

    // =========================
    // FORGOT PASSWORD
    // =========================

    @GetMapping("/forgot-password")
    public String showForgotPasswordForm() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String processForgotPassword(
            HttpServletRequest request,
            @RequestParam("email") String userEmail,
            Model model) {

        if (!emailRateLimiter.allowSend(userEmail, request.getRemoteAddr())) {
            model.addAttribute("message", "If an account exists for that email, reset instructions will be sent.");
            return "forgot-password";
        }

        AppUser user = appUserService.findByUsername(userEmail);
        if (user != null) {
            String appUrl = publicBaseUrl.replaceAll("/+$", "");
            passwordResetService.createPasswordResetTokenForUser(user, appUrl);
        }
        model.addAttribute("message", "If an account exists for that email, reset instructions will be sent.");

        return "forgot-password";
    }

    // =========================
    // RESET PASSWORD
    // =========================

    @GetMapping("/reset-password")
    public String showResetPasswordForm(@RequestParam("token") String token, Model model) {
        String result = passwordResetService.validatePasswordResetToken(token);
        
        if (result != null) {
            return "redirect:/login?resetError";
        }
        
        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String processResetPassword(
            @RequestParam("token") String token,
            @RequestParam("password") String password,
            @RequestParam("confirmPassword") String confirmPassword,
            Model model) {

        String result = passwordResetService.validatePasswordResetToken(token);
        if (result != null) {
            return "redirect:/login?resetError";
        }
        
        if (password == null || password.length() < 4) {
            model.addAttribute("error", "Password must contain at least 4 characters.");
            model.addAttribute("token", token);
            return "reset-password";
        }

        if (!password.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match.");
            model.addAttribute("token", token);
            return "reset-password";
        }

        AppUser user = passwordResetService.getUserByPasswordResetToken(token);
        if (user != null) {
            appUserService.updatePassword(user, password);
            passwordResetService.deleteToken(token);
            return "redirect:/login?resetSuccess";
        } else {
            return "redirect:/login?resetError";
        }
    }
}
