package com.upi.controller;

import com.upi.dto.ServerKeyResponse;
import com.upi.dto.UploadPacketRequest;
import com.upi.dto.UploadPacketResponse;
import com.upi.packet.ServerKeys;
import com.upi.service.PacketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "1. Packets", description = "Used by phones. No login: the signature inside the packet is the proof.")
@SecurityRequirements
public class PacketController {

    private final PacketService packets;
    private final ServerKeys serverKeys;

    public PacketController(PacketService packets, ServerKeys serverKeys) {
        this.packets = packets;
        this.serverKeys = serverKeys;
    }

    @GetMapping("/server-key")
    @Operation(summary = "Public key that phones use to encrypt payments")
    public ServerKeyResponse serverKey() {
        return new ServerKeyResponse(serverKeys.keyId(), serverKeys.publicKeyBase64(), "RSA-OAEP-SHA256");
    }

    @PostMapping("/packets")
    @Operation(summary = "Upload a packet from a bridge phone",
            description = "Safe to repeat: every copy of a payment gets the same final result.")
    public UploadPacketResponse upload(@Valid @RequestBody UploadPacketRequest request) {
        return UploadPacketResponse.of(packets.process(request.payload(), request.bridgeId(), request.hops()));
    }
}
