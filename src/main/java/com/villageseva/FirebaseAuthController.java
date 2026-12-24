package com.villageseva;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Exchanges a verified Firebase phone identity for the app's existing device JWT. */
@RestController
@RequestMapping("/api/auth")
public class FirebaseAuthController {
    private final ObjectProvider<FirebaseAuth> firebaseAuthProvider;
    private final DeviceRepo devices;
    private final JwtService jwt;

    public FirebaseAuthController(
            ObjectProvider<FirebaseAuth> firebaseAuthProvider, DeviceRepo devices, JwtService jwt) {
        this.firebaseAuthProvider = firebaseAuthProvider;
        this.devices = devices;
        this.jwt = jwt;
    }

    public record FirebaseLogin(
            @NotBlank String idToken,
            String appToken) {}

    public record LoginResult(String token, String phoneNumber, boolean newAccount) {}

    @PostMapping("/firebase")
    @Transactional
    public LoginResult login(@Valid @RequestBody FirebaseLogin request) {
        FirebaseAuth firebaseAuth = firebaseAuthProvider.getIfAvailable();
        if (firebaseAuth == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Phone login is not configured on the server");
        }

        final FirebaseToken decoded;
        try {
            // checkRevoked=true also rejects sessions revoked in Firebase Authentication.
            decoded = firebaseAuth.verifyIdToken(request.idToken(), true);
        } catch (FirebaseAuthException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired Firebase login", ex);
        }

        String firebaseUid = decoded.getUid();
        Object phoneClaim = decoded.getClaims().get("phone_number");
        if (!(phoneClaim instanceof String phoneNumber) || phoneNumber.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Verified phone number is missing");
        }

        Optional<Device> existingAccount = devices.findByFirebaseUid(firebaseUid);
        if (existingAccount.isPresent()) {
            Device device = existingAccount.get();
            return new LoginResult(jwt.create(device.id), phoneNumber, false);
        }

        // If this installation already has an app session, attach it to Firebase so
        // existing posts and requests keep their current device ID after first OTP login.
        Device device = findUnlinkedCurrentDevice(request.appToken()).orElseGet(Device::new);
        boolean newAccount = device.id == null;
        device.firebaseUid = firebaseUid;
        if (device.recoveryHash == null || device.recoveryHash.isBlank()) {
            device.recoveryHash = hash(UUID.randomUUID().toString());
        }
        devices.save(device);

        return new LoginResult(jwt.create(device.id), phoneNumber, newAccount);
    }

    private Optional<Device> findUnlinkedCurrentDevice(String appToken) {
        if (appToken == null || appToken.isBlank()) return Optional.empty();
        try {
            String deviceId = jwt.deviceId(appToken);
            return devices.findById(deviceId).filter(device -> device.firebaseUid == null
                    || device.firebaseUid.isBlank());
        } catch (RuntimeException invalidOrExpiredToken) {
            return Optional.empty();
        }
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
