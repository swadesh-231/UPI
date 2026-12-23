package com.upi.packet;

import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;

public final class SignedPayment {

    private final PaymentInstruction instruction;
    private final byte[] signedBytes;
    private final byte[] signature;

    SignedPayment(PaymentInstruction instruction, byte[] signedBytes, byte[] signature) {
        this.instruction = instruction;
        this.signedBytes = signedBytes;
        this.signature = signature;
    }

    public PaymentInstruction instruction() {
        return instruction;
    }

    public boolean isSignedBy(PublicKey deviceKey) {
        try {
            Signature verifier = Signature.getInstance(PacketCrypto.SIGNATURE_ALGORITHM);
            verifier.initVerify(deviceKey);
            verifier.update(PacketCrypto.SIGNATURE_CONTEXT);
            verifier.update(signedBytes);
            return verifier.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}
