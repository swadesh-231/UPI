package com.upi.mesh;

import java.util.Map;

/** Result of one gossip round: how many transfers happened, and per-device packet counts. */
public record GossipResult(int transfers, Map<String, Integer> deviceCounts) {}
