package com.villageseva;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(indexes = {@Index(columnList = "providerDeviceId"), @Index(columnList = "customerDeviceId")})
public class ServiceRequest {
    public enum Status { PENDING, ACCEPTED, DECLINED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    public String postId;
    public String serviceTitle;
    public String providerName;
    public String providerPhone;
    public String providerDeviceId;
    public String customerDeviceId;
    public String customerName;
    public String customerPhone;
    public String pickup;
    public String dropPlace;
    public String whenNeeded;
    @Column(length = 300) public String details;
    @Enumerated(EnumType.STRING) @Column(length = 12) public Status status = Status.PENDING;
    public Instant createdAt = Instant.now();
}
