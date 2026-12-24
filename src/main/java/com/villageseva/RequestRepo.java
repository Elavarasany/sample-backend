package com.villageseva;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestRepo extends JpaRepository<ServiceRequest, String> {
    List<ServiceRequest> findTop100ByCustomerDeviceIdOrderByCreatedAtDesc(String id);
    List<ServiceRequest> findTop100ByProviderDeviceIdOrderByCreatedAtDesc(String id);
    long countByCustomerDeviceIdAndStatus(String id, ServiceRequest.Status status);
}
