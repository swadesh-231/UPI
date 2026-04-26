package com.upi.service;

import com.upi.dto.IngestResult;
import com.upi.entity.MeshPacket;

/**
 * Server-side facade for one inbound packet from a bridge node.
 * Pipeline: hash → idempotency claim → decrypt → freshness check → settle.
 */
public interface BridgeIngestionService {

    IngestResult ingest(MeshPacket packet, String bridgeNodeId, int hopCount);
}
