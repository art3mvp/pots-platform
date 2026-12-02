package dev.pots.ledger.adapter.in.rest;

import dev.pots.ledger.domain.PaymentNotFoundException;
import dev.pots.ledger.domain.PaymentNotReadyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into RFC 9457 {@code application/problem+json} responses, so every error
 * from this API has the same shape.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /**
     * Maps a missing payment to 404.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(PaymentNotFoundException.class)
    public ProblemDetail notFound(PaymentNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Maps a notification that arrived too early to 409, which tells the bank to send it again.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(PaymentNotReadyException.class)
    public ProblemDetail notReady(PaymentNotReadyException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /**
     * Maps an unsigned or wrongly signed webhook call to 401.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(InvalidSignatureException.class)
    public ProblemDetail invalidSignature(InvalidSignatureException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }
}
