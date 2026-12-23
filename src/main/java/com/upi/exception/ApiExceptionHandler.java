package com.upi.exception;

import com.upi.packet.PacketException;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns errors into RFC 9457 problem responses with a stable code. The parent class handles Spring's own errors, such
 * as an unknown path or malformed JSON; {@link ProblemErrorController} handles errors outside Spring MVC.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handle(ApiException e) {
        return problem(e.status(), e.code(), e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(PacketException e) {
        return problem(HttpStatus.BAD_REQUEST, "PACKET_" + e.reason(), e.getMessage());
    }

    /** The details go to the log only, so internal messages never reach the client. */
    @ExceptionHandler
    ProblemDetail handle(Exception e) {
        log.error("Unexpected error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new TreeMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return handleExceptionInternal(e, invalidFields(fields), headers, status, request);
    }

    /** An invalid query parameter, such as size=0. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new TreeMap<>();
        e.getParameterValidationResults().forEach(result -> fields.putIfAbsent(
                result.getMethodParameter().getParameterName(),
                result.getResolvableErrors().getFirst().getDefaultMessage()));
        return handleExceptionInternal(e, invalidFields(fields), headers, status, request);
    }

    /** Every error that the parent class handles passes through here. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            problem.setProperty("code", codeFor(HttpStatus.valueOf(status.value())));
        }
        return response;
    }

    private static ProblemDetail invalidFields(Map<String, String> fields) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Some fields are not valid");
        problem.setProperty("fields", fields);
        return problem;
    }

    static ProblemDetail problem(HttpStatus status, String message) {
        return problem(status, codeFor(status), message);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setProperty("code", code);
        return problem;
    }

    private static String codeFor(HttpStatus status) {
        return status == HttpStatus.BAD_REQUEST ? "INVALID_REQUEST" : status.name();
    }
}
