package com.upi.mesh;

/** A single packet held by a bridge-capable device, ready to upload. */
public record BridgeUpload(String bridgeNodeId, MeshPacket packet) {}
