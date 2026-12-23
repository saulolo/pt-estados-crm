package co.cordela.estadoscrm.exception;

/** The CRM did not confirm the delivery (timeout, connection or server error). It must be retried. */
public class CrmUnavailableException extends RuntimeException {

  public CrmUnavailableException(String message) {
    super(message);
  }

  public CrmUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }

}
