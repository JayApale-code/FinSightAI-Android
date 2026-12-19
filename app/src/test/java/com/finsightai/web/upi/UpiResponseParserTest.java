package com.finsightai.web.upi;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UpiResponseParserTest {

    @Test
    public void successResponseMapsToUnverifiedNeverConfirmed() {
        String raw = "txnId=UPI12345&responseCode=00&Status=SUCCESS&txnRef=FS100&ApprovalRefNo=APP999";
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, raw, null, null, null, null, null
        );

        assertEquals(PaymentStatus.SUCCESS_UNVERIFIED, parsed.status);
        assertEquals("UPI12345", parsed.upiTxnId);
        assertEquals("FS100", parsed.txnRef);
        assertEquals("APP999", parsed.approvalRefNo);
        assertEquals("00", parsed.responseCode);
    }

    @Test
    public void submittedResponseMapsToSubmitted() {
        String raw = "txnId=UPI222&Status=Submitted&txnRef=FS200";
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, raw, null, null, null, null, null
        );

        assertEquals(PaymentStatus.SUBMITTED, parsed.status);
        assertEquals("UPI222", parsed.upiTxnId);
    }

    @Test
    public void failureResponseMapsToFailed() {
        String raw = "txnId=UPI333&responseCode=U30&Status=FAILURE";
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, raw, null, null, null, null, null
        );

        assertEquals(PaymentStatus.FAILED, parsed.status);
        assertEquals("U30", parsed.responseCode);
    }

    @Test
    public void nullResponseWithCanceledResultMapsToCancelled() {
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                UpiResponseParser.RESULT_CANCELED, null, null, null, null, null, null
        );

        assertEquals(PaymentStatus.CANCELLED, parsed.status);
    }

    @Test
    public void unrecognizedStatusMapsToUnknown() {
        String raw = "Status=SOMETHING_WEIRD&responseCode=XX";
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, raw, null, null, null, null, null
        );

        assertEquals(PaymentStatus.UNKNOWN, parsed.status);
    }

    @Test
    public void bareZeroResponseCodeWithoutStatusIsNotMarkedSuccess() {
        String raw = "responseCode=00&txnId=UPI777";
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, raw, null, null, null, null, null
        );

        assertEquals(PaymentStatus.UNKNOWN, parsed.status);
    }

    @Test
    public void fallbackExtrasUsedWhenRawStringMissing() {
        UpiResponseParser.ParsedUpiResponse parsed = UpiResponseParser.parse(
                -1, null, "failure", "TXN9", "REF9", "APR9", "ZM"
        );

        assertEquals(PaymentStatus.FAILED, parsed.status);
        assertEquals("TXN9", parsed.upiTxnId);
        assertEquals("APR9", parsed.approvalRefNo);
        assertEquals("ZM", parsed.responseCode);
    }
}
