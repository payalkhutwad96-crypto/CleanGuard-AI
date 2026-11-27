package com.cleanguard.service;
import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Reusable SMS service for the CleanGuard AI project using Twilio.
 *
 * Used for:
 * 1. OTP delivery for authentication and password reset.
 * 2. Security alert notifications.
 *
 * Required application.properties values:
 * twilio.account.sid
 * twilio.auth.token
 * twilio.phone.number
 */
@Service
public class SMSService {

    @Value("${twilio.account.sid:}")
    private String accountSid;

    @Value("${twilio.auth.token:}")
    private String authToken;

    @Value("${twilio.phone.number:}")
    private String fromNumber;

    private boolean configured = false;

    @PostConstruct
    public void init() {

        boolean validAccountSid =
                accountSid != null
                        && !accountSid.isBlank()
                        && !accountSid.startsWith("REPLACE_");

        boolean validAuthToken =
                authToken != null
                        && !authToken.isBlank()
                        && !authToken.startsWith("REPLACE_");

        boolean validFromNumber =
                fromNumber != null
                        && !fromNumber.isBlank()
                        && !fromNumber.startsWith("REPLACE_");

        if (validAccountSid && validAuthToken && validFromNumber) {
            Twilio.init(accountSid, authToken);
            configured = true;
        }
    }

    public boolean isConfigured() {
        return configured;
    }

    /**
     * Sends a 6-digit OTP to the user's registered mobile number.
     */
    public void sendOtpSms(String toPhoneNumber, String otp) {

        if (otp == null || otp.isBlank()) {
            throw new IllegalArgumentException("OTP cannot be empty.");
        }

        String message =
                "CleanGuard AI: Your OTP is " + otp
                        + ". It expires in 5 minutes. "
                        + "Do not share this code with anyone.";

        send(toPhoneNumber, message);
    }

    /**
     * Sends a security notification SMS.
     */
    public void sendSecurityAlert(String toPhoneNumber, String message) {

        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException(
                    "Security alert message cannot be empty."
            );
        }

        send(toPhoneNumber, message);
    }

    /**
     * Sends an SMS through Twilio.
     */
    private void send(String toPhoneNumber, String message) {

        if (!configured) {
            throw new IllegalStateException(
                    "SMS provider is not configured. "
                            + "Please set twilio.account.sid, "
                            + "twilio.auth.token and "
                            + "twilio.phone.number in application.properties."
            );
        }

        String normalizedToNumber = normalize(toPhoneNumber);
        String normalizedFromNumber = normalize(fromNumber);

        Message.creator(
                new PhoneNumber(normalizedToNumber),
                new PhoneNumber(normalizedFromNumber),
                message
        ).create();
    }

    /**
     * Converts phone numbers to E.164 format.
     *
     * Examples:
     * 9373550933  -> +919373550933
     * +919373550933 -> +919373550933
     * 919373550933 -> +919373550933
     */
    private String normalize(String phoneNumber) {

        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new IllegalStateException(
                    "No phone number is available for SMS delivery."
            );
        }

        String cleaned =
                phoneNumber.replaceAll("[\\s()\\-]", "");

        if (cleaned.startsWith("+")) {
            return cleaned;
        }

        if (cleaned.length() == 10) {
            return "+91" + cleaned;
        }

        if (cleaned.startsWith("91") && cleaned.length() == 12) {
            return "+" + cleaned;
        }

        return "+" + cleaned;
    }
}
