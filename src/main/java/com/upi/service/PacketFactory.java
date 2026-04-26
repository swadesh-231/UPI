package com.upi.service;

import com.upi.entity.MeshPacket;

import java.math.BigDecimal;

/** Factory: builds and encrypts a MeshPacket for a given payment intent. */
public interface PacketFactory {

    MeshPacket create(String senderVpa, String receiverVpa,
                      BigDecimal amount, String pin, int ttl) throws Exception;
}
