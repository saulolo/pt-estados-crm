package co.cordela.estadoscrm.exception;

/** The CRM answered that the data is invalid. Retrying the same data will not help. */
public class CrmRejectedException extends RuntimeException {

  public CrmRejectedException(String message) {
    super(message);
  }

}
