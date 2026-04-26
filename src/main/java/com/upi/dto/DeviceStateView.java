package com.upi.dto;

import java.util.List;

public record DeviceStateView(
        String deviceId,
        boolean hasInternet,
        int packetCount,
        List<String> packetIds
) {}
