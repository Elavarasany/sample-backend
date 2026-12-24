package com.villageseva;

import com.google.firebase.auth.FirebaseToken;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class FirebaseAuthController {
    private final FirebaseIdentityService firebase;
    private final DeviceRepo devices;
    private final JwtService jwt;

    public FirebaseAuthController(FirebaseIdentityService firebase, DeviceRepo devices, JwtService jwt) {
        this.firebase = firebase;
        this.devices = devices;
        this.jwt = jwt;
    }

    public record FirebaseLoginRequest(
            @NotBlank @Size(max = 8192) String idToken,
            @Size(max = 4096) String existingToken) {}

    public record FirebaseLoginResponse(String token, String deviceId, String phoneNumber, boolean newUser) {}

    /**
     * Exchanges a verified Firebase Phone Auth ID token for the app's existing JWT.
     * existingToken is optional; when supplied, it links the current anonymous device
     * to the verified phone identity and preserves that device's existing posts.
     */
    @PostMapping("/firebase")
    @Transactional
    FirebaseLoginResponse login(@Valid @RequestBody FirebaseLoginRequest request) {
        FirebaseToken identity = firebase.verifyPhoneIdToken(request.idToken());

        Object providerData = identity.getClaims().get("firebase");
        if (!(providerData instanceof Map<?, ?> provider)
                || !"phone".equals(provider.get("sign_in_provider"))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A verified phone sign-in is required");
        }

        Object phoneClaim = identity.getClaims().get("phone_number");
        if (!(phoneClaim instanceof String phoneNumber)
                || !phoneNumber.matches("\\+[1-9]\\d{7,14}")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Firebase token has no verified phone number");
        }

        String uid = identity.getUid();
        Device linkedDevice = devices.findByFirebaseUid(uid).orElse(null);
        Device device;

        if (request.existingToken() != null && !request.existingToken().isBlank()) {
            String existingDeviceId;
            try {
                existingDeviceId = jwt.deviceId(request.existingToken());
            } catch (Exception invalid) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Existing app session is invalid");
            }

            device = devices.findById(existingDeviceId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Existing app session not found"));

            if (device.firebaseUid != null && !device.firebaseUid.equals(uid)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This app installation is already linked to another phone account");
            }
            if (linkedDevice != null && !linkedDevice.id.equals(device.id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This phone account is already linked to another app installation");
            }
        } else if (linkedDevice != null) {
            device = linkedDevice;
        } else {
            device = new Device();
            device.recoveryHash = newRecoveryHash();
        }

        boolean newUser = linkedDevice == null;
        device.firebaseUid = uid;
        device.phoneNumber = phoneNumber;
        device = devices.save(device);

        return new FirebaseLoginResponse(jwt.create(device.id), device.id, phoneNumber, newUser);
    }

    // Keep the existing NOT NULL recovery_hash schema compatible. This random hash is
    // never disclosed, so it cannot be used as a recovery code.
    private static String newRecoveryHash() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
