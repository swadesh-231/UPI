package com.upi.dto;

import java.util.Map;

public record GossipResult(int transfers, Map<String, Integer> deviceCounts) {}
