package com.villageseva;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RequestRepo extends JpaRepository<ServiceRequest, String> {
    List<ServiceRequest> findTop100ByCustomerDeviceIdOrderByCreatedAtDesc(String id);
    List<ServiceRequest> findTop100ByProviderDeviceIdOrderByCreatedAtDesc(String id);
    long countByCustomerDeviceIdAndStatus(String id, ServiceRequest.Status status);

    @Modifying
    @Query("update ServiceRequest r set r.customerDeviceId = :target where r.customerDeviceId = :source")
    int reassignCustomer(@Param("source") String source, @Param("target") String target);

    @Modifying
    @Query("update ServiceRequest r set r.providerDeviceId = :target where r.providerDeviceId = :source")
    int reassignProvider(@Param("source") String source, @Param("target") String target);
}
