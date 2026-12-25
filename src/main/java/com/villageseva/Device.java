package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

/** One installed app or phone-linked account. */
@Entity
@Table(indexes = @Index(columnList = "recoveryHash", unique = true))
public class Device {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false, length = 64) public String recoveryHash;
    @Column(length = 16, unique = true) public String phoneNumber;
    @Column(length = 100) public String passwordHash;
    public Instant createdAt = Instant.now();
}
