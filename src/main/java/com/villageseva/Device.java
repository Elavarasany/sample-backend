package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

/** One installed app / authenticated account. Existing device IDs remain the application identity. */
@Entity
@Table(indexes = {
        @Index(columnList = "recoveryHash", unique = true),
        @Index(columnList = "firebaseUid", unique = true)
})
public class Device {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false, length = 64) public String recoveryHash;
    @Column(unique = true, length = 128) public String firebaseUid;
    public Instant createdAt = Instant.now();
}
