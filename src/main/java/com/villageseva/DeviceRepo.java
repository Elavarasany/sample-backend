package com.villageseva;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepo extends JpaRepository<Device, String> {
    Optional<Device> findByRecoveryHash(String recoveryHash);
    Optional<Device> findByFirebaseUid(String firebaseUid);
}
