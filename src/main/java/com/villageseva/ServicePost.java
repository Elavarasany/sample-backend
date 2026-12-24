package com.villageseva;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(indexes = {@Index(columnList = "deviceId"), @Index(columnList = "category"), @Index(columnList = "lat,lng")})
public class ServicePost {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false) public String deviceId;
    @Column(nullable = false, length = 40) public String category;
    @Column(nullable = false, length = 60) public String title;
    @Column(nullable = false, length = 40) public String providerName;
    @Column(nullable = false, length = 10) public String phone;
    @Column(nullable = false, length = 60) public String village;
    public Double lat;
    public Double lng;
    @Column(precision = 10, scale = 2) public BigDecimal price;
    @Column(length = 10) public String unit;
    @Column(length = 200) public String about;
    @Column(length = 2048) public String imageUrl;
    public boolean available = true;
    public boolean hidden = false;
    public Instant createdAt = Instant.now();
}
