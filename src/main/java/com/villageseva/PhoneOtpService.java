package com.villageseva;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class PhoneOtpService {
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration RESEND_DELAY = Duration.ofSeconds(60);
    private static final Duration REQUEST_WINDOW = Duration.ofHours(1);
    private static final int MAX_REQUESTS_PER_HOUR = 5;
    private static final int MAX_ATTEMPTS = 5;
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final PhoneOtpRepo otps;
    private final DeviceRepo devices;
    private final JwtService jwt;
    private final RestClient http = RestClient.create();
    private final SecureRandom random = new SecureRandom();
    private final String apiKey;
    private final String hashSecret;

    public PhoneOtpService(
            PhoneOtpRepo otps,
            DeviceRepo devices,
            JwtService jwt,
            @Value("${app.textbee.api-key:}") String apiKey,
            @Value("${app.jwt.secret}") String hashSecret) {
        this.otps = otps;
        this.devices = devices;
        this.jwt = jwt;
        this.apiKey = apiKey;
        this.hashSecret = hashSecret;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void send(String phoneNumber) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "OTP service is not configured");
        }

        Instant now = Instant.now();
        PhoneOtp otp = otps.findById(phoneNumber).orElseGet(() -> {
            PhoneOtp fresh = new PhoneOtp();
            fresh.phoneNumber = phoneNumber;
            fresh.requestWindowStartedAt = now;
            fresh.requestCount = 0;
            fresh.attempts = 0;
            fresh.lastSentAt = Instant.EPOCH;
            fresh.expiresAt = Instant.EPOCH;
            fresh.codeHash = "";
            return fresh;
        });

        if (now.isBefore(otp.lastSentAt.plus(RESEND_DELAY))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another OTP");
        }
        if (!now.isBefore(otp.requestWindowStartedAt.plus(REQUEST_WINDOW))) {
            otp.requestWindowStartedAt = now;
            otp.requestCount = 0;
        }
        if (otp.requestCount >= MAX_REQUESTS_PER_HOUR) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "OTP request limit reached. Try again later");
        }

        String code = String.format("%06d", random.nextInt(1_000_000));
        otp.codeHash = hash(phoneNumber + ":" + code + ":" + hashSecret);
        otp.expiresAt = now.plus(OTP_TTL);
        otp.lastSentAt = now;
        otp.requestCount++;
        otp.attempts = 0;
        otps.save(otp);

        String message = "Your Village Seva verification code is " + code + ". It expires in 5 minutes. Do not share this code.";
        try {
            http.post()
                    .uri("https://api.textbee.dev/api/v1/gateway/send-sms")
                    .header("x-api-key", apiKey)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("recipients", List.of(phoneNumber), "message", message))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException providerError) {
            // Keep the request counter, but don't strand the user behind a cooldown
            // or leave a code active when TextBee did not accept the SMS request.
            otp.codeHash = "";
            otp.expiresAt = Instant.EPOCH;
            otp.lastSentAt = now.minus(RESEND_DELAY);
            otp.requestCount = Math.max(0, otp.requestCount - 1);
            otps.save(otp);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The SMS provider could not accept the OTP request. Please try again.",
                    providerError);
        }
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, String> verify(String phoneNumber, String code, String currentDeviceId) {
        PhoneOtp otp = otps.findById(phoneNumber)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request a new OTP first"));
        Instant now = Instant.now();
        if (!now.isBefore(otp.expiresAt)) {
            otp.codeHash = "";
            otp.expiresAt = Instant.EPOCH;
            otps.save(otp);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP expired. Request a new one");
        }
        if (otp.attempts >= MAX_ATTEMPTS) {
            otp.codeHash = "";
            otp.expiresAt = Instant.EPOCH;
            otps.save(otp);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect attempts. Request a new OTP");
        }

        String submittedHash = hash(phoneNumber + ":" + code + ":" + hashSecret);
        if (!MessageDigest.isEqual(otp.codeHash.getBytes(StandardCharsets.US_ASCII),
                submittedHash.getBytes(StandardCharsets.US_ASCII))) {
            otp.attempts++;
            if (otp.attempts >= MAX_ATTEMPTS) {
                otp.codeHash = "";
                otp.expiresAt = Instant.EPOCH;
            }
            otps.save(otp);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect OTP");
        }
        otp.codeHash = "";
        otp.expiresAt = Instant.EPOCH;
        otp.attempts = 0;
        otps.save(otp);

        Device device = devices.findByPhoneNumber(phoneNumber).orElse(null);
        if (device == null && currentDeviceId != null) {
            Device current = devices.findById(currentDeviceId).orElse(null);
            if (current != null && (current.phoneNumber == null || current.phoneNumber.equals(phoneNumber))) {
                current.phoneNumber = phoneNumber;
                device = devices.save(current);
            }
        }
        if (device == null) {
            device = new Device();
            device.phoneNumber = phoneNumber;
            device.recoveryHash = randomRecoveryHash();
            device = devices.save(device);
        }
        return Map.of("token", jwt.create(device.id), "phoneNumber", phoneNumber);
    }

    private String randomRecoveryHash() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
