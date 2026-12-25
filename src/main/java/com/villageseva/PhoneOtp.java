package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "phone_otps")
public class PhoneOtp {
    @Id
    @Column(length = 16)
    public String phoneNumber;

    @Column(nullable = false, length = 64)
    public String codeHash;

    @Column(nullable = false)
    public Instant expiresAt;

    @Column(nullable = false)
    public Instant lastSentAt;

    @Column(nullable = false)
    public Instant requestWindowStartedAt;

    @Column(nullable = false)
    public int requestCount;

    @Column(nullable = false)
    public int attempts;

    @Column(length = 20)
    public String purpose;

    @Column(length = 20)
    public String verifiedPurpose;

    public Instant verifiedAt;
}
