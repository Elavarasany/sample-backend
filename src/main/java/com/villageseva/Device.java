package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

/** One installed app. No name, password or login. */
@Entity
@Table(indexes = @Index(columnList = "recoveryHash", unique = true))
public class Device {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false, length = 64) public String recoveryHash;
    public Instant createdAt = Instant.now();
}
