package com.upi.service;

public record VerifiedSender(String deviceKey, String pinHash, boolean pinMatches) {
}
