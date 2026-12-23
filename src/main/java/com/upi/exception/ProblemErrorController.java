package com.upi.exception;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Answers errors that happen before Spring MVC, where {@link ApiExceptionHandler} cannot see them: a missing login or
 * a URL that the firewall refuses. Tomcat forwards them to /error. Replaces Spring Boot's own error format.
 */
@RestController
@Hidden // from Swagger
public class ProblemErrorController implements ErrorController {

    @RequestMapping("${spring.web.error.path:/error}")
    ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        // No code: somebody opened /error directly.
        HttpStatus resolved = code instanceof Integer value ? HttpStatus.resolve(value) : HttpStatus.NOT_FOUND;
        HttpStatus status = resolved != null ? resolved : HttpStatus.INTERNAL_SERVER_ERROR;
        ProblemDetail problem = ApiExceptionHandler.problem(status, messageFor(status));
        if (request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String path) {
            problem.setInstance(UriComponentsBuilder.fromPath(path).build().toUri()); // not "/error"
        }
        return ResponseEntity.status(status).body(problem);
    }

    private static String messageFor(HttpStatus status) {
        return status == HttpStatus.UNAUTHORIZED ? "Sign in as the operator" : status.getReasonPhrase();
    }
}
