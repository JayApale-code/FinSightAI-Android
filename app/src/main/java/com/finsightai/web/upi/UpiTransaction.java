package com.finsightai.web.upi;

/**
 * Local model representing a UPI payment attempt and its app-reported outcome.
 */
public class UpiTransaction {

    private long id;
    private final String clientTxnRef;
    private final String recipientName;
    private final String recipientUpiId;
    private final double amountInr;
    private final String category;
    private final String description;
    private final String paymentMethod;
    private final String packageName;
    private PaymentStatus status;
    private String upiTxnId;
    private String approvalRefNo;
    private String responseCode;
    private String rawResponse;
    private final long createdAtMillis;
    private long updatedAtMillis;
    private boolean syncedToBackend;

    public UpiTransaction(
            long id,
            String clientTxnRef,
            String recipientName,
            String recipientUpiId,
            double amountInr,
            String category,
            String description,
            String paymentMethod,
            String packageName,
            PaymentStatus status,
            String upiTxnId,
            String approvalRefNo,
            String responseCode,
            String rawResponse,
            long createdAtMillis,
            long updatedAtMillis,
            boolean syncedToBackend
    ) {
        this.id = id;
        this.clientTxnRef = clientTxnRef;
        this.recipientName = recipientName != null ? recipientName : "";
        this.recipientUpiId = recipientUpiId != null ? recipientUpiId : "";
        this.amountInr = amountInr;
        this.category = category != null ? category : "Other";
        this.description = description != null ? description : "";
        this.paymentMethod = paymentMethod != null ? paymentMethod : "";
        this.packageName = packageName != null ? packageName : "";
        this.status = status != null ? status : PaymentStatus.UNKNOWN;
        this.upiTxnId = upiTxnId != null ? upiTxnId : "";
        this.approvalRefNo = approvalRefNo != null ? approvalRefNo : "";
        this.responseCode = responseCode != null ? responseCode : "";
        this.rawResponse = rawResponse != null ? rawResponse : "";
        this.createdAtMillis = createdAtMillis;
        this.updatedAtMillis = updatedAtMillis;
        this.syncedToBackend = syncedToBackend;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getClientTxnRef() {
        return clientTxnRef;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public String getRecipientUpiId() {
        return recipientUpiId;
    }

    public double getAmountInr() {
        return amountInr;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public String getPackageName() {
        return packageName;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status != null ? status : PaymentStatus.UNKNOWN;
    }

    public String getUpiTxnId() {
        return upiTxnId;
    }

    public void setUpiTxnId(String upiTxnId) {
        this.upiTxnId = upiTxnId != null ? upiTxnId : "";
    }

    public String getApprovalRefNo() {
        return approvalRefNo;
    }

    public void setApprovalRefNo(String approvalRefNo) {
        this.approvalRefNo = approvalRefNo != null ? approvalRefNo : "";
    }

    public String getResponseCode() {
        return responseCode;
    }

    public void setResponseCode(String responseCode) {
        this.responseCode = responseCode != null ? responseCode : "";
    }

    public String getRawResponse() {
        return rawResponse;
    }

    public void setRawResponse(String rawResponse) {
        this.rawResponse = rawResponse != null ? rawResponse : "";
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public long getUpdatedAtMillis() {
        return updatedAtMillis;
    }

    public void setUpdatedAtMillis(long updatedAtMillis) {
        this.updatedAtMillis = updatedAtMillis;
    }

    public boolean isSyncedToBackend() {
        return syncedToBackend;
    }

    public void setSyncedToBackend(boolean syncedToBackend) {
        this.syncedToBackend = syncedToBackend;
    }

    /**
     * Returns the best available recipient label for display.
     */
    public String getDisplayRecipient() {
        if (!recipientName.isEmpty()) {
            return recipientName;
        }
        if (!recipientUpiId.isEmpty()) {
            return recipientUpiId;
        }
        return paymentMethod.isEmpty() ? "UPI Recipient" : "Selected in " + paymentMethod;
    }

    /**
     * Returns the best available UPI reference for display.
     */
    public String getBestReference() {
        if (!upiTxnId.isEmpty()) {
            return upiTxnId;
        }
        if (!approvalRefNo.isEmpty()) {
            return approvalRefNo;
        }
        return clientTxnRef;
    }
}
