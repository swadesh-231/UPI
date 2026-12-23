package com.upi.service;

import com.upi.exception.ApiException;
import com.upi.packet.DeviceKeys;
import com.upi.packet.PacketCrypto;
import com.upi.packet.ServerKeys;
import com.upi.packet.SignedPayment;
import com.upi.repository.AccountRepository;
import java.util.Base64;
import org.springframework.stereotype.Service;

/**
 * Handles one uploaded packet: open it, check who signed it, then settle it.
 *
 * <p>Deliberately not transactional. The slow cryptography runs before any row is locked, and a forged packet is
 * refused without writing to the database.
 */
@Service
public class PacketService {

    private final ServerKeys serverKeys;
    private final AccountRepository accounts;
    private final SettlementService settlement;

    public PacketService(ServerKeys serverKeys, AccountRepository accounts, SettlementService settlement) {
        this.serverKeys = serverKeys;
        this.accounts = accounts;
        this.settlement = settlement;
    }

    public SettlementResult process(String payload, String bridgeId, int hops) {
        SignedPayment payment = PacketCrypto.open(decode(payload), serverKeys);
        String deviceKey = accounts.findDevicePublicKey(payment.instruction().senderVpa())
                .orElseThrow(ApiException::senderNotVerified);
        if (!payment.isSignedBy(DeviceKeys.fromBase64(deviceKey))) {
            throw ApiException.senderNotVerified();
        }
        return settlement.settle(payment.instruction(), bridgeId, hops);
    }

    private static byte[] decode(String payload) {
        try {
            return Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("PACKET_UNREADABLE", "The payload is not valid base64");
        }
    }
}
