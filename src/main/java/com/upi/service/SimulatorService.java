package com.upi.service;

import com.upi.config.UpiProperties;
import com.upi.dto.CreateAccountRequest;
import com.upi.dto.SimulatedPaymentRequest;
import com.upi.dto.SimulatedPaymentResponse;
import com.upi.dto.SimulatedUploadsResponse;
import com.upi.entity.PaymentStatus;
import com.upi.exception.ApiException;
import com.upi.mesh.MeshNetwork;
import com.upi.mesh.MeshPacket;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.PaymentInstruction;
import com.upi.packet.ServerKeys;
import java.math.BigDecimal;
import java.security.KeyPair;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Plays the part of the phones, so the whole journey can be shown without Android devices. It uses the same packet
 * code and the same {@link PacketService} as a real upload. Turn it off when real phones are used.
 */
@Service
@ConditionalOnProperty(name = "upi.simulator.enabled", havingValue = "true")
public class SimulatorService implements SmartInitializingSingleton {

    private record DemoCustomer(String vpa, String name, String balance, String phone) {
    }

    private static final Logger log = LoggerFactory.getLogger(SimulatorService.class);
    private static final String DEMO_PIN = "1234";
    private static final List<DemoCustomer> CUSTOMERS = List.of(
            new DemoCustomer("alice@demo", "Alice", "5000.00", "phone-alice"),
            new DemoCustomer("bob@demo", "Bob", "1000.00", "phone-bob"),
            new DemoCustomer("carol@demo", "Carol", "2500.00", "phone-carol"),
            new DemoCustomer("dave@demo", "Dave", "500.00", "phone-dave"));

    private final AccountService accounts;
    private final PacketService packets;
    private final ServerKeys serverKeys;
    private final Clock clock;
    private final int packetTtl;
    private final MeshNetwork mesh;
    private final Map<String, KeyPair> phoneKeys = new ConcurrentHashMap<>();

    public SimulatorService(AccountService accounts, PacketService packets, ServerKeys serverKeys, Clock clock,
                            UpiProperties properties) {
        this.accounts = accounts;
        this.packets = packets;
        this.serverKeys = serverKeys;
        this.clock = clock;
        this.packetTtl = properties.simulator().packetTtl();
        this.mesh = MeshNetwork.demo(properties.simulator().lossRate(), new Random());
    }

    /**
     * The simulated phones live in memory, so after a restart each customer registers a new phone. Spring calls this
     * before the web server accepts requests; an ApplicationRunner would run after that and an early request would
     * find no phone.
     */
    @Override
    public void afterSingletonsInstantiated() {
        for (DemoCustomer customer : CUSTOMERS) {
            KeyPair keys = DeviceKeys.generate();
            accounts.createOrReplaceDevice(new CreateAccountRequest(customer.vpa(), customer.name(),
                    new BigDecimal(customer.balance()), DEMO_PIN, DeviceKeys.toBase64(keys.getPublic())));
            phoneKeys.put(customer.vpa(), keys);
        }
    }

    /** The sender signs and encrypts on their own phone. Nothing is sent to the server yet. */
    public SimulatedPaymentResponse pay(SimulatedPaymentRequest request) {
        DemoCustomer sender = CUSTOMERS.stream()
                .filter(customer -> customer.vpa().equals(request.senderVpa())).findFirst()
                .orElseThrow(() -> ApiException.badRequest("NO_SIMULATED_PHONE",
                        "Only alice, bob, carol and dave@demo have a simulated phone"));
        if (request.senderVpa().equals(request.receiverVpa())) {
            throw ApiException.badRequest("SAME_ACCOUNT", "Sender and receiver must be different");
        }
        PaymentInstruction instruction = new PaymentInstruction(UUID.randomUUID(), request.senderVpa(),
                request.receiverVpa(), request.amount(), request.pin(), clock.instant());
        byte[] sealed = PacketCrypto.seal(
                instruction, phoneKeys.get(sender.vpa()).getPrivate(), serverKeys.publicKey());
        MeshPacket packet = new MeshPacket(
                UUID.randomUUID(), packetTtl, 0, Base64.getEncoder().encodeToString(sealed));
        mesh.inject(sender.phone(), packet);
        return new SimulatedPaymentResponse(
                instruction.paymentId(), packet.packetId(), sender.phone(), sealed.length);
    }

    public MeshNetwork.GossipRound gossip() {
        return mesh.gossip();
    }

    public Collection<MeshNetwork.PhoneView> phones() {
        return mesh.phones();
    }

    /** All bridges get internet at the same moment and upload everything they hold in parallel. */
    public SimulatedUploadsResponse upload() {
        List<MeshNetwork.Upload> uploads = mesh.pendingUploads();
        List<Future<SimulatedUploadsResponse.Result>> running = new ArrayList<>();
        try (ExecutorService bridges = Executors.newVirtualThreadPerTaskExecutor()) {
            uploads.forEach(upload -> running.add(bridges.submit(() -> upload(upload))));
        } // close() waits for all uploads
        List<SimulatedUploadsResponse.Result> results = running.stream().map(SimulatorService::resultOf).toList();
        return new SimulatedUploadsResponse(results.size(),
                results.stream().filter(r -> !r.duplicate() && r.status() == PaymentStatus.SETTLED).count(),
                results.stream().filter(SimulatedUploadsResponse.Result::duplicate).count(),
                results.stream().filter(r -> r.error() != null).count(),
                results);
    }

    /** Empties the phones. Accounts and payments stay as they are. */
    public void clearPhones() {
        mesh.clear();
    }

    private SimulatedUploadsResponse.Result upload(MeshNetwork.Upload upload) {
        MeshPacket packet = upload.packet();
        SettlementResult result;
        try {
            result = packets.process(packet.payload(), upload.bridge(), packet.hops());
        } catch (ApiException e) {
            mesh.uploaded(upload); // a refusal is a final answer too
            return failed(upload, e.code());
        } catch (RuntimeException e) {
            log.error("Simulated upload failed; the bridge keeps the packet and can try again", e);
            return failed(upload, "INTERNAL_SERVER_ERROR");
        }
        mesh.uploaded(upload);
        return new SimulatedUploadsResponse.Result(upload.bridge(), packet.hops(), result.paymentId(),
                result.status(), result.rejectionReason(), result.duplicate(), null);
    }

    private static SimulatedUploadsResponse.Result failed(MeshNetwork.Upload upload, String code) {
        return new SimulatedUploadsResponse.Result(
                upload.bridge(), upload.packet().hops(), null, null, null, false, code);
    }

    private static <T> T resultOf(Future<T> future) {
        try {
            return future.get();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
