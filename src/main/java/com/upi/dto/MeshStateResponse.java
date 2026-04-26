package com.upi.dto;

import java.util.List;

public record MeshStateResponse(
        List<DeviceStateView> devices,
        int idempotencyCacheSize
) {}
