package com.villageseva;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Lazily initializes Firebase Admin so the existing service can still boot before Render is configured. */
@Component
public class FirebaseIdentityService {
    private static final String APP_NAME = "villageseva";
    private final String serviceAccountJson;
    private volatile FirebaseAuth firebaseAuth;

    public FirebaseIdentityService(
            @Value("${app.firebase.service-account-json:}") String serviceAccountJson) {
        this.serviceAccountJson = serviceAccountJson;
    }

    public FirebaseToken verifyPhoneIdToken(String idToken) {
        try {
            return firebaseAuth().verifyIdToken(idToken);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            // Do not expose token contents, service-account JSON, or upstream internals to clients.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired Firebase ID token");
        }
    }

    private FirebaseAuth firebaseAuth() {
        FirebaseAuth current = firebaseAuth;
        if (current != null) return current;

        synchronized (this) {
            if (firebaseAuth != null) return firebaseAuth;
            if (serviceAccountJson == null || serviceAccountJson.isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Phone login is not configured on the server");
            }

            try {
                GoogleCredentials credentials = GoogleCredentials.fromStream(
                        new ByteArrayInputStream(serviceAccountJson.getBytes(StandardCharsets.UTF_8)));
                FirebaseOptions.Builder options = FirebaseOptions.builder().setCredentials(credentials);
                if (credentials instanceof ServiceAccountCredentials serviceAccount
                        && serviceAccount.getProjectId() != null && !serviceAccount.getProjectId().isBlank()) {
                    options.setProjectId(serviceAccount.getProjectId());
                }

                FirebaseApp app = FirebaseApp.getApps().stream()
                        .filter(existing -> APP_NAME.equals(existing.getName()))
                        .findFirst()
                        .orElseGet(() -> FirebaseApp.initializeApp(options.build(), APP_NAME));
                firebaseAuth = FirebaseAuth.getInstance(app);
                return firebaseAuth;
            } catch (IOException | IllegalStateException e) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Firebase phone login could not be initialized");
            }
        }
    }
}
