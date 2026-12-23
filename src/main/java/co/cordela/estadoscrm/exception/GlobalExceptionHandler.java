package co.cordela.estadoscrm.exception;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(InvalidStatusTransitionException.class)
  public ProblemDetail handleInvalidTransition(InvalidStatusTransitionException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
  }

  @ExceptionHandler({OptimisticLockingFailureException.class, DuplicateKeyException.class})
  public ProblemDetail handleConcurrentChange(Exception ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
        "The shipment was modified by another request, please retry");
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  public ProblemDetail handleValidation(HandlerMethodValidationException ex) {
    String detail = ex.getAllErrors().stream()
        .map(MessageSourceResolvable::getDefaultMessage)
        .collect(Collectors.joining(", "));
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
  }

}
