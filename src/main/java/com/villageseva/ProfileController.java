package com.villageseva;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {
    private final ProfileRepo profiles;
    private final DeviceRepo devices;

    public ProfileController(ProfileRepo profiles, DeviceRepo devices) {
        this.profiles = profiles;
        this.devices = devices;
    }

    public record ProfileInput(@Size(max = 40) String name,
                               @Size(max = 60) String village,
                               @Size(max = 100) String landmark) {}
    public record ProfileView(String name, String phone, String village, String landmark) {}

    @GetMapping
    ProfileView get(@AuthenticationPrincipal String deviceId) {
        Device device = VerifiedDevice.requireAndGet(devices, deviceId);
        DeviceProfile p = profiles.findById(deviceId).orElseGet(DeviceProfile::new);
        return new ProfileView(p.name == null ? "" : p.name, device.phoneNumber,
                p.village == null ? "" : p.village, p.landmark == null ? "" : p.landmark);
    }

    @PutMapping
    ProfileView save(@AuthenticationPrincipal String deviceId, @Valid @RequestBody ProfileInput in) {
        Device device = VerifiedDevice.requireAndGet(devices, deviceId);
        DeviceProfile p = profiles.findById(deviceId).orElseGet(() -> {
            DeviceProfile fresh = new DeviceProfile();
            fresh.deviceId = deviceId;
            return fresh;
        });
        p.name = in.name() == null ? "" : in.name().trim();
        p.village = in.village() == null ? "" : in.village().trim();
        p.landmark = in.landmark() == null ? "" : in.landmark().trim();
        profiles.save(p);
        return new ProfileView(p.name, device.phoneNumber, p.village, p.landmark);
    }
}
