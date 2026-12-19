package com.finsightai.web.upi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpiUriBuilderTest {

    @Test
    public void buildsFullUpiUriWithEncodedSpaces() {
        String uri = UpiUriBuilder.buildUriString(
                "merchant@okaxis",
                "Fresh Mart",
                1250.5,
                "Groceries - Milk and bread",
                "FS123456ABCDEF"
        );

        assertTrue(uri.startsWith("upi://pay?"));
        assertTrue(uri.contains("pa=merchant%40okaxis"));
        assertTrue(uri.contains("pn=Fresh%20Mart"));
        assertTrue(uri.contains("tr=FS123456ABCDEF"));
        assertTrue(uri.contains("tn=Groceries%20-%20Milk%20and%20bread"));
        assertTrue(uri.contains("am=1250.50"));
        assertTrue(uri.contains("cu=INR"));
        assertFalse(uri.contains("+"));
    }

    @Test
    public void omitsOptionalRecipientFieldsWhenBlank() {
        String uri = UpiUriBuilder.buildUriString("", "   ", 100.0, "Food", "FS999");

        assertFalse(uri.contains("pa="));
        assertFalse(uri.contains("pn="));
        assertTrue(uri.contains("am=100.00"));
        assertTrue(uri.contains("cu=INR"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsZeroAmount() {
        UpiUriBuilder.buildUriString("a@b", "Test", 0.0, "Note", "FS1");
    }

    @Test
    public void validatesUpiIdFormat() {
        assertTrue(UpiUriBuilder.isValidUpiId("rahul.sharma@okaxis"));
        assertTrue(UpiUriBuilder.isValidUpiId("merchant-1@ybl"));
        assertFalse(UpiUriBuilder.isValidUpiId(""));
        assertFalse(UpiUriBuilder.isValidUpiId("not-a-upi-id"));
        assertFalse(UpiUriBuilder.isValidUpiId("bad name@okaxis"));
    }

    @Test
    public void generatesUniqueClientTxnRefs() {
        String r1 = UpiUriBuilder.generateClientTxnRef(1700000000000L);
        String r2 = UpiUriBuilder.generateClientTxnRef(1700000000000L);
        assertTrue(r1.startsWith("FS1700000000000"));
        assertNotEquals(r1, r2);
    }

    @Test
    public void restrictsPaymentAppsStrictlyToGooglePayAndPhonePe() {
        assertEquals(2, UpiPaymentApp.values().length);
        assertEquals("com.google.android.apps.nbu.paisa.user", UpiPaymentApp.GOOGLE_PAY.getPackageName());
        assertEquals("com.phonepe.app", UpiPaymentApp.PHONE_PE.getPackageName());
    }

    @Test
    public void formatsIndianCurrencyCorrectly() {
        String formatted = CurrencyFormatter.formatInr(1250.5);
        assertTrue(formatted.contains("1,250.50"));
        assertTrue(formatted.contains("₹"));
    }
}
