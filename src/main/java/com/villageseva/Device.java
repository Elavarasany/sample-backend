package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

/** One Village Seva app identity. Existing anonymous device records remain valid during migration. */
@Entity
@Table(indexes = {
        @Index(columnList = "recoveryHash", unique = true),
        @Index(columnList = "firebaseUid", unique = true)
})
public class Device {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;

    // Nullable for Firebase-authenticated accounts created after OTP login.
    @Column(nullable = false, length = 64) public String recoveryHash;

    // Set only after the backend verifies a Firebase ID token.
    @Column(length = 128) public String firebaseUid;

    @Column(length = 24) public String phoneNumber;

    @Column(nullable = false) public Instant createdAt = Instant.now();
}
