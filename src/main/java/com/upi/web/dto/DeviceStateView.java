package com.upi.web.dto;

import java.util.List;

public record DeviceStateView(
        String deviceId,
        boolean hasInternet,
        int packetCount,
        List<String> packetIds
) {}
