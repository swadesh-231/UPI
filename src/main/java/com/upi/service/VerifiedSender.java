package com.upi.service;

/**
 * What {@link PacketService} found out about the sender before any row was locked. The account can change in the
 * meantime, so {@link SettlementService} compares both values with the locked account before it trusts the result.
 *
 * @param deviceKey  the key that verified the signature
 * @param pinHash    the hash that the PIN was checked against
 * @param pinMatches whether the PIN belongs to that hash
 */
public record VerifiedSender(String deviceKey, String pinHash, boolean pinMatches) {
}
