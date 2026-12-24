package com.villageseva;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class DeviceController {
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final DeviceRepo devices;
    private final JwtService jwt;
    private final boolean firebaseAuthEnabled;

    public DeviceController(
            DeviceRepo devices,
            JwtService jwt,
            @Value("${app.firebase.enabled:false}") boolean firebaseAuthEnabled) {
        this.devices = devices;
        this.jwt = jwt;
        this.firebaseAuthEnabled = firebaseAuthEnabled;
    }

    public record Recover(String code) {}

    @GetMapping("/health")
    Map<String, String> health() { return Map.of("status", "ok"); }

    /** First app launch: silent, no user input. */
    @PostMapping("/devices")
    Map<String, String> create() {
        if (firebaseAuthEnabled) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in with your mobile number");
        }
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 12; i++) code.append(CHARS.charAt(random.nextInt(CHARS.length())));
        Device d = new Device();
        d.recoveryHash = hash(code.toString());
        devices.save(d);
        return Map.of("token", jwt.create(d.id), "recoveryCode", code.toString());
    }

    /** New phone or reinstall. */
    @PostMapping("/devices/recover")
    Map<String, String> recover(@RequestBody Recover body) {
        String code = body.code() == null ? "" : body.code().trim().toUpperCase();
        Device d = devices.findByRecoveryHash(hash(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Code not found"));
        if (d.firebaseUid != null && !d.firebaseUid.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account uses mobile OTP. Sign in with your verified number.");
        }
        return Map.of("token", jwt.create(d.id));
    }

    @PostMapping("/devices/refresh")
    Map<String, String> refresh(@AuthenticationPrincipal String deviceId) {
        return Map.of("token", jwt.create(deviceId));
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
