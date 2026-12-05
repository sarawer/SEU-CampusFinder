package me.sarawer.lost_and_found_campus_portal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class EmailService {

    private final RestClient resendClient = RestClient.create();
    private final String resendApiKey;
    private final String resendFrom;

    public EmailService(
            @Value("${resend.api-key:}") String resendApiKey,
            @Value("${resend.from:onboarding@resend.dev}") String resendFrom) {
        this.resendApiKey = resendApiKey;
        this.resendFrom = resendFrom;
    }

    public void sendOtp(String to, String otp) {
        String text =
                "Hello,\n\n" +
                        "Your SEU CampusFinder verification code is:\n\n" +
                        otp +
                        "\n\n" +
                        "This code will expire in 5 minutes.\n\n" +
                        "If you did not try to register, you can ignore this email.\n\n" +
                        "Regards,\n" +
                        "SEU CampusFinder";

        sendWithResend(to, "SEU CampusFinder - Email Verification", text, "OTP email");
    }

    public void sendPasswordResetEmail(String to, String resetLink) {
        String text =
                "Hello,\n\n" +
                        "We received a request to reset your SEU CampusFinder password.\n\n" +
                        "Click the link below to reset it:\n\n" +
                        resetLink +
                        "\n\n" +
                        "This link will expire in 15 minutes.\n\n" +
                        "If you did not request this, you can ignore this email.\n\n" +
                        "Regards,\n" +
                        "SEU CampusFinder";

        sendWithResend(to, "SEU CampusFinder - Password Reset Request", text, "Password reset email");
    }

    private void sendWithResend(String to, String subject, String text, String emailType) {
        if (resendApiKey.isBlank()) {
            throw new IllegalStateException("Resend API key is missing. Set RESEND_API_KEY.");
        }

        log.info("Attempting to send {} through Resend to: {}", emailType, to);
        resendClient.post()
                .uri("https://api.resend.com/emails")
                .header("Authorization", "Bearer " + resendApiKey)
                .body(Map.of(
                        "from", resendFrom,
                        "to", List.of(to),
                        "subject", subject,
                        "text", text))
                .retrieve()
                .toBodilessEntity();
        log.info("Successfully sent {} through Resend to: {}", emailType, to);
    }
}
