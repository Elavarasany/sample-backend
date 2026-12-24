package com.villageseva;

import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"postId", "deviceId"}))
public class Report {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    public String postId;
    public String deviceId;
}
