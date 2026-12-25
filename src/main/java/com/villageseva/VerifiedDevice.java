package com.villageseva;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Enforces phone verification for account-owned service actions. */
final class VerifiedDevice {
    private VerifiedDevice() {}

    static void require(DeviceRepo devices, String deviceId) {
        requireAndGet(devices, deviceId);
    }

    static Device requireAndGet(DeviceRepo devices, String deviceId) {
        Device device = devices.findById(deviceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (device.phoneNumber == null || device.phoneNumber.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your mobile number to use this feature");
        }
        return device;
    }
}
