package com.upi.exception;

import org.springframework.http.HttpStatus;

/** An error that the caller of the API should see, with a stable code that a client can check. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /** The same answer for a bad signature and an unknown sender, so nobody can test which VPAs exist. */
    public static ApiException senderNotVerified() {
        return new ApiException(HttpStatus.FORBIDDEN, "SENDER_NOT_VERIFIED",
                "The payment is not signed by a registered device of the sender");
    }

    public static ApiException accountNotFound(String vpa) {
        return new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "There is no account " + vpa);
    }

    public static ApiException accountExists(String vpa) {
        return new ApiException(HttpStatus.CONFLICT, "ACCOUNT_EXISTS", "There is already an account " + vpa);
    }

    public static ApiException paymentIdReused() {
        return new ApiException(HttpStatus.CONFLICT, "PAYMENT_ID_REUSED",
                "The sender has already used this payment id for a different payment");
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
