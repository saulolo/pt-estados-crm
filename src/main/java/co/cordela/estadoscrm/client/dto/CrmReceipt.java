package co.cordela.estadoscrm.client.dto;

/** Proof of delivery returned by the CRM. The seal is null if the CRM omits the header. */
public record CrmReceipt(String seal) {
}
