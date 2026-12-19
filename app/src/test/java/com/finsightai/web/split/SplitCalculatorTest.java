package com.finsightai.web.split;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SplitCalculatorTest {

    @Test
    public void equalSplitHandlesRemainderWithoutLosingPaise() {
        long[] shares = SplitCalculator.calculateEqual(10000L, 3); // ₹100.00 / 3
        assertEquals(3334L, shares[0]);
        assertEquals(3333L, shares[1]);
        assertEquals(3333L, shares[2]);
        assertEquals(10000L, shares[0] + shares[1] + shares[2]);
    }

    @Test
    public void customSplitValidatesExactTotal() {
        long[] valid = SplitCalculator.validateCustom(150000L, new long[]{50000L, 60000L, 40000L});
        assertEquals(150000L, valid[0] + valid[1] + valid[2]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void customSplitRejectsMismatch() {
        SplitCalculator.validateCustom(150000L, new long[]{50000L, 50000L, 40000L});
    }

    @Test
    public void percentageSplitSumsExactlyToTotal() {
        long[] shares = SplitCalculator.calculatePercentage(10000L, new double[]{33.33, 33.33, 33.34});
        assertEquals(10000L, shares[0] + shares[1] + shares[2]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void percentageSplitRejectsInvalidSum() {
        SplitCalculator.calculatePercentage(10000L, new double[]{50.0, 40.0});
    }

    @Test
    public void shareBasedSplitDistributesProportionallyAndExactly() {
        long[] shares = SplitCalculator.calculateShares(120000L, new double[]{2, 1, 1}); // ₹1,200 in 2:1:1
        assertEquals(60000L, shares[0]);
        assertEquals(30000L, shares[1]);
        assertEquals(30000L, shares[2]);
    }

    @Test
    public void transactionImpactExampleMatchesSpec() {
        // Total dinner ₹1,500; I paid ₹1,500; my share ₹500
        SplitCalculator.TransactionImpact impact = SplitCalculator.computeTransactionImpact(150000L, 50000L);
        assertEquals(150000L, impact.actualPaidPaise);
        assertEquals(100000L, impact.recoverablePaise);
        assertEquals(0L, impact.outstandingPaise);
        assertEquals(50000L, impact.netExpensePaise);
    }

    @Test
    public void netBalanceCombinesOpposingDebts() {
        Map<String, Long> owedToMe = new LinkedHashMap<>();
        owedToMe.put("Rahul", 50000L); // ₹500
        Map<String, Long> iOwe = new LinkedHashMap<>();
        iOwe.put("Rahul", 20000L); // ₹200

        Map<String, Long> net = SplitCalculator.computeNetBalances(owedToMe, iOwe);
        assertEquals(Long.valueOf(30000L), net.get("Rahul")); // Rahul owes me ₹300
    }

    @Test
    public void simplifyDebtsMinimizesTransfers() {
        Map<String, Long> net = new LinkedHashMap<>();
        net.put("A", -50000L); // owes ₹500
        net.put("B", 20000L);  // receives ₹200
        net.put("C", 30000L);  // receives ₹300

        List<SplitCalculator.Transfer> transfers = SplitCalculator.simplifyDebts(net);
        assertEquals(2, transfers.size());
        long sum = 0L;
        for (SplitCalculator.Transfer t : transfers) {
            assertEquals("A", t.fromPerson);
            sum += t.amountPaise;
        }
        assertTrue(sum == 50000L);
    }
}
