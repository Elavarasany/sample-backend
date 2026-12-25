package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/otp")
public class PhoneOtpController {
    private final PhoneOtpService service;

    public PhoneOtpController(PhoneOtpService service) {
        this.service = service;
    }

    public record PhoneRequest(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$", message = "Enter a valid Indian mobile number")
            String phoneNumber) {}

    public record VerifyRequest(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$", message = "Enter a valid Indian mobile number")
            String phoneNumber,
            @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "OTP must contain 6 digits")
            String code) {}

    @PostMapping("/send")
    @ResponseStatus(HttpStatus.GONE)
    Map<String, String> send() {
        throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.GONE, "Use the registration or password-recovery OTP flow");
    }

    @PostMapping("/verify")
    @ResponseStatus(HttpStatus.GONE)
    Map<String, String> verify() {
        throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.GONE, "OTP sign-in is disabled. Use mobile number and password");
    }
}
