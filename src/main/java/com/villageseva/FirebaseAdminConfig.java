package com.villageseva;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Initializes Firebase Admin only after the Render service-account secret is configured. */
@Configuration
@ConditionalOnProperty(name = "app.firebase.enabled", havingValue = "true")
public class FirebaseAdminConfig {

    @Bean
    FirebaseApp villageSevaFirebaseApp(
            @Value("${app.firebase.service-account-json-base64:}") String encodedServiceAccount,
            @Value("${FIREBASE_PROJECT_ID:}") String projectId) throws IOException {
        if (encodedServiceAccount.isBlank() || projectId.isBlank()) {
            throw new IllegalStateException(
                    "FIREBASE_SERVICE_ACCOUNT_JSON_BASE64 and FIREBASE_PROJECT_ID are required when FIREBASE_AUTH_ENABLED=true");
        }

        byte[] json = Base64.getDecoder().decode(encodedServiceAccount.trim());
        GoogleCredentials credentials = GoogleCredentials.fromStream(new ByteArrayInputStream(json));
        FirebaseOptions options = FirebaseOptions.builder().setCredentials(credentials).setProjectId(projectId.trim()).build();
        return FirebaseApp.initializeApp(options, "village-seva");
    }

    @Bean
    FirebaseAuth villageSevaFirebaseAuth(FirebaseApp villageSevaFirebaseApp) {
        return FirebaseAuth.getInstance(villageSevaFirebaseApp);
    }
}
