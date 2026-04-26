package com.upi.web.dto;

import java.util.List;

public record MeshStateResponse(
        List<DeviceStateView> devices,
        int idempotencyCacheSize
) {}
