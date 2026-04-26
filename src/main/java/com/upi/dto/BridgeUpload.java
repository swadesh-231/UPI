package com.upi.dto;

import com.upi.entity.MeshPacket;

public record BridgeUpload(String bridgeNodeId, MeshPacket packet) {}
