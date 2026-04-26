package com.upi.controller;

import com.upi.config.MeshProperties;
import com.upi.crypto.ServerKeyHolder;
import com.upi.dto.DemoSendRequest;
import com.upi.dto.DemoSendResponse;
import com.upi.dto.DeviceStateView;
import com.upi.dto.FlushResponse;
import com.upi.dto.FlushUploadResult;
import com.upi.dto.MeshStateResponse;
import com.upi.dto.ServerKeyResponse;
import com.upi.model.Account;
import com.upi.model.MeshPacket;
import com.upi.model.Transaction;
import com.upi.repository.AccountRepository;
import com.upi.repository.TransactionRepository;
import com.upi.service.BridgeIngestionService;
import com.upi.service.IdempotencyService;
import com.upi.service.MeshSimulatorService;
import com.upi.service.PacketFactory;
import com.upi.service.VirtualDevice;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApiController {

    private final ServerKeyHolder serverKey;
    private final PacketFactory packetFactory;
    private final MeshSimulatorService mesh;
    private final BridgeIngestionService bridge;
    private final AccountRepository accountRepo;
    private final TransactionRepository txRepo;
    private final IdempotencyService idempotency;
    private final MeshProperties props;

    // ------------------------------------------------------------------ key

    @GetMapping("/server-key")
    public ServerKeyResponse getServerPublicKey() {
        return new ServerKeyResponse(
                serverKey.getPublicKeyBase64(),
                "RSA-2048 / OAEP-SHA256",
                "RSA-OAEP encrypts an AES-256-GCM session key"
        );
    }

    // ---------------------------------------------------------------- demo

    @PostMapping("/demo/send")
    public ResponseEntity<DemoSendResponse> demoSend(@Valid @RequestBody DemoSendRequest req) throws Exception {
        int ttl = req.getTtl() == null ? props.getDefaultTtl() : req.getTtl();
        String startDevice = req.getStartDevice() == null ? props.getDefaultStartDevice() : req.getStartDevice();

        MeshPacket packet = packetFactory.create(
                req.getSenderVpa(), req.getReceiverVpa(),
                req.getAmount(), req.getPin(), ttl);

        mesh.inject(startDevice, packet);

        return ResponseEntity.ok(new DemoSendResponse(
                packet.getPacketId(),
                packet.getCiphertext().substring(0, 64) + "...",
                packet.getTtl(),
                startDevice
        ));
    }

    // -------------------------------------------------------------- mesh sim

    @GetMapping("/mesh/state")
    public MeshStateResponse meshState() {
        List<DeviceStateView> deviceData = new ArrayList<>();
        for (VirtualDevice d : mesh.getDevices()) {
            List<String> packetIds = d.getHeldPackets().stream()
                    .map(p -> p.getPacketId().substring(0, 8))
                    .toList();
            deviceData.add(new DeviceStateView(
                    d.getDeviceId(), d.hasInternet(), d.packetCount(), packetIds));
        }
        return new MeshStateResponse(deviceData, idempotency.size());
    }

    @PostMapping("/mesh/gossip")
    public Map<String, Object> meshGossip() {
        MeshSimulatorService.GossipResult r = mesh.gossipOnce();
        return Map.of(
                "transfers", r.transfers(),
                "deviceCounts", r.deviceCounts()
        );
    }

    /**
     * "All bridge nodes simultaneously walk outside and get 4G."
     * Uploads everything they hold to the ingestion pipeline in parallel —
     * THIS is the duplicate-storm idempotency test path.
     */
    @PostMapping("/mesh/flush")
    public FlushResponse meshFlush() {
        List<MeshSimulatorService.BridgeUpload> uploads = mesh.collectBridgeUploads();
        List<FlushUploadResult> results = new ArrayList<>();

        uploads.parallelStream().forEach(up -> {
            BridgeIngestionService.IngestResult r =
                    bridge.ingest(up.packet(), up.bridgeNodeId(), 5 - up.packet().getTtl());
            FlushUploadResult row = new FlushUploadResult(
                    up.bridgeNodeId(),
                    up.packet().getPacketId().substring(0, 8),
                    r.outcome(),
                    r.reason() == null ? "" : r.reason(),
                    r.transactionId() == null ? -1 : r.transactionId()
            );
            synchronized (results) {
                results.add(row);
            }
        });

        return new FlushResponse(uploads.size(), results);
    }

    @PostMapping("/mesh/reset")
    public Map<String, String> meshReset() {
        mesh.resetMesh();
        idempotency.clear();
        return Map.of("status", "mesh and idempotency cache cleared");
    }

    // -------------------------------------------------------------- bridge

    /** The production endpoint a real Android bridge would POST to. */
    @PostMapping("/bridge/ingest")
    public ResponseEntity<BridgeIngestionService.IngestResult> ingest(
            @Valid @RequestBody MeshPacket packet,
            @RequestHeader(value = "X-Bridge-Node-Id", defaultValue = "unknown") String bridgeNodeId,
            @RequestHeader(value = "X-Hop-Count", defaultValue = "0") int hopCount) {

        return ResponseEntity.ok(bridge.ingest(packet, bridgeNodeId, hopCount));
    }

    // ------------------------------------------------------------- accounts

    @GetMapping("/accounts")
    public List<Account> listAccounts() {
        return accountRepo.findAll();
    }

    @GetMapping("/transactions")
    public List<Transaction> listTransactions() {
        return txRepo.findTop20ByOrderByIdDesc();
    }
}
