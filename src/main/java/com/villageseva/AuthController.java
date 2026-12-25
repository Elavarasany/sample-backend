package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final DeviceRepo devices;
    private final PhoneOtpService otps;
    private final JwtService jwt;
    private final ProfileRepo profiles;
    private final PostRepo posts;
    private final RequestRepo requests;
    private final ReportRepo reports;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final SecureRandom random = new SecureRandom();

    public AuthController(DeviceRepo devices, PhoneOtpService otps, JwtService jwt, ProfileRepo profiles,
                          PostRepo posts, RequestRepo requests, ReportRepo reports) {
        this.devices = devices;
        this.otps = otps;
        this.jwt = jwt;
        this.profiles = profiles;
        this.posts = posts;
        this.requests = requests;
        this.reports = reports;
    }

    public record PhoneInput(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$", message = "Enter a valid Indian mobile number")
            String phoneNumber) {}
    public record OtpInput(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$") String phoneNumber,
            @NotBlank @Pattern(regexp = "^[0-9]{6}$") String code) {}
    public record PasswordInput(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$") String phoneNumber,
            @NotBlank @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters") String password,
            @Size(max = 40) String name, @Size(max = 60) String village, @Size(max = 100) String landmark) {}
    public record LoginInput(
            @NotBlank @Pattern(regexp = "^\\+91[6-9][0-9]{9}$") String phoneNumber,
            @NotBlank String password) {}

    @PostMapping("/register/send-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> registerSend(@Valid @RequestBody PhoneInput in) {
        otps.send(in.phoneNumber(), "REGISTER");
        return Map.of("message", "If registration can proceed, a verification code has been sent.");
    }

    @PostMapping("/register/verify-otp")
    Map<String, Boolean> registerVerify(@Valid @RequestBody OtpInput in) {
        otps.verify(in.phoneNumber(), in.code(), "REGISTER");
        return Map.of("verified", true);
    }

    @PostMapping("/register/complete")
    @Transactional
    Map<String, String> registerComplete(@Valid @RequestBody PasswordInput in,
                                         @AuthenticationPrincipal String currentDeviceId) {
        Device device = devices.findByPhoneNumber(in.phoneNumber()).orElse(null);
        if (device != null && device.passwordHash != null && !device.passwordHash.isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists. Please log in.");
        }
        otps.consumeVerified(in.phoneNumber(), "REGISTER");
        if (device == null && currentDeviceId != null) {
            Device current = devices.findById(currentDeviceId).orElse(null);
            if (current != null && (current.phoneNumber == null || current.phoneNumber.isBlank())) {
                current.phoneNumber = in.phoneNumber();
                device = current;
            }
        }
        if (device == null) {
            device = new Device();
            device.phoneNumber = in.phoneNumber();
            byte[] recovery = new byte[32];
            random.nextBytes(recovery);
            device.recoveryHash = HexFormat.of().formatHex(recovery);
        }
        device.passwordHash = passwords.encode(in.password());
        Device saved = devices.save(device);
        if (currentDeviceId != null && !currentDeviceId.equals(saved.id)) {
            migrateGuestData(currentDeviceId, saved.id);
        }
        if ((in.name() != null && !in.name().isBlank()) || (in.village() != null && !in.village().isBlank())
                || (in.landmark() != null && !in.landmark().isBlank())) {
            if (!profiles.existsById(saved.id)) {
                DeviceProfile profile = new DeviceProfile();
                profile.deviceId = saved.id;
                profile.name = in.name() == null ? "" : in.name().trim();
                profile.village = in.village() == null ? "" : in.village().trim();
                profile.landmark = in.landmark() == null ? "" : in.landmark().trim();
                profiles.save(profile);
            }
        }
        return session(saved);
    }

    @PostMapping("/login")
    Map<String, String> login(@Valid @RequestBody LoginInput in) {
        Device device = devices.findByPhoneNumber(in.phoneNumber()).orElse(null);
        if (device == null || device.passwordHash == null || !passwords.matches(in.password(), device.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Mobile number or password is incorrect");
        }
        return session(device);
    }

    @PostMapping("/forgot-password/send-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> forgotSend(@Valid @RequestBody PhoneInput in) {
        otps.send(in.phoneNumber(), "RESET");
        return Map.of("message", "If an account exists for this number, a verification code has been sent.");
    }

    @PostMapping("/forgot-password/verify-otp")
    Map<String, Boolean> forgotVerify(@Valid @RequestBody OtpInput in) {
        otps.verify(in.phoneNumber(), in.code(), "RESET");
        return Map.of("verified", true);
    }

    @PostMapping("/forgot-password/reset")
    @Transactional
    Map<String, String> reset(@Valid @RequestBody PasswordInput in) {
        Device device = devices.findByPhoneNumber(in.phoneNumber()).orElse(null);
        if (device == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to reset password. Check the number and try again.");
        }
        otps.consumeVerified(in.phoneNumber(), "RESET");
        device.passwordHash = passwords.encode(in.password());
        devices.save(device);
        return Map.of("message", "Password reset successfully");
    }

    /** Merge any pre-verification guest records only after the phone has been OTP-verified. */
    private void migrateGuestData(String sourceId, String targetId) {
        Device source = devices.findById(sourceId).orElse(null);
        if (source == null || (source.phoneNumber != null && !source.phoneNumber.isBlank())) return;

        posts.reassignDeviceId(sourceId, targetId);
        requests.reassignCustomer(sourceId, targetId);
        requests.reassignProvider(sourceId, targetId);
        for (Report report : reports.findByDeviceId(sourceId)) {
            if (reports.existsByPostIdAndDeviceId(report.postId, targetId)) {
                reports.delete(report);
            } else {
                report.deviceId = targetId;
                reports.save(report);
            }
        }

        DeviceProfile guestProfile = profiles.findById(sourceId).orElse(null);
        if (guestProfile != null) {
            DeviceProfile accountProfile = profiles.findById(targetId).orElse(null);
            if (accountProfile == null) {
                guestProfile.deviceId = targetId;
                profiles.save(guestProfile);
            } else {
                if (accountProfile.name == null || accountProfile.name.isBlank()) accountProfile.name = guestProfile.name;
                if (accountProfile.village == null || accountProfile.village.isBlank()) accountProfile.village = guestProfile.village;
                if (accountProfile.landmark == null || accountProfile.landmark.isBlank()) accountProfile.landmark = guestProfile.landmark;
                profiles.save(accountProfile);
                profiles.delete(guestProfile);
            }
        }
    }

    private Map<String, String> session(Device device) {
        return Map.of("token", jwt.create(device.id), "phoneNumber", device.phoneNumber);
    }
}
