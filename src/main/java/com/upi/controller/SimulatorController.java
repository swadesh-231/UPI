package com.upi.controller;

import com.upi.dto.SimulatedPaymentRequest;
import com.upi.dto.SimulatedPaymentResponse;
import com.upi.dto.SimulatedUploadsResponse;
import com.upi.mesh.MeshNetwork;
import com.upi.service.SimulatorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Collection;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulator")
@ConditionalOnProperty(name = "upi.simulator.enabled", havingValue = "true")
@Tag(name = "2. Simulator", description = "Operator only. Plays the phones, so the demo needs no Android device.")
public class SimulatorController {

    private final SimulatorService simulator;

    public SimulatorController(SimulatorService simulator) {
        this.simulator = simulator;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Step 1: pay while offline", description = "The demo PIN is 1234.")
    public SimulatedPaymentResponse pay(@Valid @RequestBody SimulatedPaymentRequest request) {
        return simulator.pay(request);
    }

    @PostMapping("/rounds")
    @Operation(summary = "Step 2: phones pass packets on, one hop per call",
            description = "From Alice's phone the first bridge is 2 hops away and all three have it after 3.")
    public MeshNetwork.GossipRound gossip() {
        return simulator.gossip();
    }

    @PostMapping("/uploads")
    @Operation(summary = "Step 3: all bridges go online and upload in parallel",
            description = "Several copies arrive together. One settles and the others are reported as duplicates.")
    public SimulatedUploadsResponse upload() {
        return simulator.upload();
    }

    @GetMapping("/phones")
    @Operation(summary = "Show the phones, who can reach whom, and what they carry")
    public Collection<MeshNetwork.PhoneView> phones() {
        return simulator.phones();
    }

    @DeleteMapping("/packets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Empty all phones", description = "Accounts and payments stay as they are.")
    public void clear() {
        simulator.clearPhones();
    }
}
