package com.villageseva;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepo extends JpaRepository<Report, String> {
    boolean existsByPostIdAndDeviceId(String postId, String deviceId);
    long countByPostId(String postId);
    java.util.List<Report> findByDeviceId(String deviceId);
}
