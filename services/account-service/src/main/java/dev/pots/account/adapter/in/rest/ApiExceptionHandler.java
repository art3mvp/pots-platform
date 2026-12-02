package dev.pots.account.adapter.in.rest;

import dev.pots.account.domain.AccountNotFoundException;
import dev.pots.account.domain.DepositNotFoundException;
import dev.pots.account.domain.IsaAllowanceExceededException;
import dev.pots.account.domain.NoIsaAllowanceException;
import dev.pots.account.domain.PotNotFoundException;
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
     * Maps a missing account, pot, deposit or allowance to 404.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler({
        AccountNotFoundException.class, PotNotFoundException.class, DepositNotFoundException.class,
        NoIsaAllowanceException.class
    })
    public ProblemDetail notFound(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Maps a broken domain rule (bad currency, non-positive goal and so on) to 422.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler({IllegalArgumentException.class, ArithmeticException.class})
    public ProblemDetail invalid(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    /**
     * Maps a deposit over the ISA allowance to 422 with a stable {@code type}, so clients can
     * show a specific message.
     *
     * @param exception the failure
     * @return the problem body
     */
    @ExceptionHandler(IsaAllowanceExceededException.class)
    public ProblemDetail allowanceExceeded(IsaAllowanceExceededException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
        problem.setTitle("ISA allowance exceeded");
        problem.setType(java.net.URI.create("urn:pots:problem:isa-allowance-exceeded"));
        return problem;
    }
}
