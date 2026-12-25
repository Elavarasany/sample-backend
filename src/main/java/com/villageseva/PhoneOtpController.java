package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth/otp")
public class PhoneOtpController {
    private final PhoneOtpService service;

    public PhoneOtpController(PhoneOtpService service) {
        this.service = service;
    }

    public record PhoneRequest(
            @NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "Use international format, e.g. +919876543210")
            String phoneNumber) {}

    public record VerifyRequest(
            @NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "Use international format, e.g. +919876543210")
            String phoneNumber,
            @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "OTP must contain 6 digits")
            String code) {}

    @PostMapping("/send")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> send(@Valid @RequestBody PhoneRequest request) {
        service.send(request.phoneNumber());
        return Map.of("message", "OTP request accepted by TextBee");
    }

    @PostMapping("/verify")
    Map<String, String> verify(
            @Valid @RequestBody VerifyRequest request,
            @AuthenticationPrincipal String currentDeviceId) {
        return service.verify(request.phoneNumber(), request.code(), currentDeviceId);
    }
}
