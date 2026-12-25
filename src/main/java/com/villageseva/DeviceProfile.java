package com.villageseva;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "device_profiles")
public class DeviceProfile {
    @Id
    @Column(length = 36)
    public String deviceId;

    @Column(length = 40)
    public String name = "";

    @Column(length = 60)
    public String village = "";

    @Column(length = 100)
    public String landmark = "";

    /** Persist only against the exact device/account; never merge profile data by phone implicitly. */
    void saveNew(DeviceRepo ignored) {
        // Persistence is handled by ProfileRepo when the profile endpoint is used.
    }
}
