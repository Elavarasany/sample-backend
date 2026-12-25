package com.villageseva;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileRepo extends JpaRepository<DeviceProfile, String> {
}
