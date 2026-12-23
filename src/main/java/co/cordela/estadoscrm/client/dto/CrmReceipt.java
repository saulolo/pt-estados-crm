package co.cordela.estadoscrm.client.dto;

/** Comprobante de entrega del CRM. El sello es null si el CRM no envía el encabezado. */
public record CrmReceipt(String seal) {
}
