package com.finsightai.web.split;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java financial calculation engine for Split & Settle.
 * Uses integer paise (100 paise = ₹1.00) so rounding errors and floating-point
 * drift can NEVER break the invariant: sum(shares) == totalPaise.
 */
public final class SplitCalculator {

    private SplitCalculator() {}

    public static final class TransactionImpact {
        public final long actualPaidPaise;
        public final long mySharePaise;
        public final long recoverablePaise;
        public final long outstandingPaise;
        public final long netExpensePaise;

        public TransactionImpact(long actualPaidPaise, long mySharePaise) {
            this.actualPaidPaise = actualPaidPaise;
            this.mySharePaise = mySharePaise;
            long diff = actualPaidPaise - mySharePaise;
            this.recoverablePaise = diff > 0 ? diff : 0L;
            this.outstandingPaise = diff < 0 ? -diff : 0L;
            this.netExpensePaise = mySharePaise;
        }
    }

    public static final class Transfer {
        public final String fromPerson;
        public final String toPerson;
        public final long amountPaise;

        public Transfer(String fromPerson, String toPerson, long amountPaise) {
            this.fromPerson = fromPerson;
            this.toPerson = toPerson;
            this.amountPaise = amountPaise;
        }
    }

    public static long toPaise(double rupees) {
        if (!Double.isFinite(rupees)) return 0L;
        return Math.round(rupees * 100.0);
    }

    public static double toRupees(long paise) {
        return paise / 100.0;
    }

    /**
     * Equal split with deterministic remainder distribution so sum(result) == totalPaise.
     */
    public static long[] calculateEqual(long totalPaise, int participantCount) {
        if (totalPaise <= 0) {
            throw new IllegalArgumentException("Total amount must be greater than ₹0");
        }
        if (participantCount <= 0) {
            throw new IllegalArgumentException("Select at least one participant");
        }
        long base = totalPaise / participantCount;
        long remainder = totalPaise % participantCount;
        long[] shares = new long[participantCount];
        for (int i = 0; i < participantCount; i++) {
            shares[i] = base + (i < remainder ? 1L : 0L);
        }
        return shares;
    }

    /**
     * Validates custom amounts sum exactly to totalPaise.
     */
    public static long[] validateCustom(long totalPaise, long[] customPaise) {
        if (totalPaise <= 0) {
            throw new IllegalArgumentException("Total amount must be greater than ₹0");
        }
        if (customPaise == null || customPaise.length == 0) {
            throw new IllegalArgumentException("Enter custom amounts for participants");
        }
        long sum = 0L;
        for (long amt : customPaise) {
            if (amt < 0) {
                throw new IllegalArgumentException("Custom amounts cannot be negative");
            }
            sum += amt;
        }
        if (sum != totalPaise) {
            throw new IllegalArgumentException(
                    "Custom amounts must equal total (difference: ₹"
                            + String.format(java.util.Locale.US, "%.2f", Math.abs(totalPaise - sum) / 100.0) + ")"
            );
        }
        return Arrays.copyOf(customPaise, customPaise.length);
    }

    /**
     * Percentage split using largest-remainder rounding. Validates sum == 100% (±0.01).
     */
    public static long[] calculatePercentage(long totalPaise, double[] percentages) {
        if (totalPaise <= 0) {
            throw new IllegalArgumentException("Total amount must be greater than ₹0");
        }
        if (percentages == null || percentages.length == 0) {
            throw new IllegalArgumentException("Enter percentages for participants");
        }
        double sumPct = 0.0;
        for (double pct : percentages) {
            if (!Double.isFinite(pct) || pct < 0) {
                throw new IllegalArgumentException("Percentages must be non-negative numbers");
            }
            sumPct += pct;
        }
        if (Math.abs(sumPct - 100.0) > 0.01) {
            throw new IllegalArgumentException(
                    "Percentages must add up to 100% (currently "
                            + String.format(java.util.Locale.US, "%.2f", sumPct) + "%)"
            );
        }
        return allocateByWeights(totalPaise, percentages);
    }

    /**
     * Share-based split (e.g. 2, 1, 1) using largest-remainder rounding so sum == totalPaise.
     */
    public static long[] calculateShares(long totalPaise, double[] weights) {
        if (totalPaise <= 0) {
            throw new IllegalArgumentException("Total amount must be greater than ₹0");
        }
        if (weights == null || weights.length == 0) {
            throw new IllegalArgumentException("Enter share values for participants");
        }
        double totalWeight = 0.0;
        for (double w : weights) {
            if (!Double.isFinite(w) || w <= 0) {
                throw new IllegalArgumentException("Share values must be greater than 0");
            }
            totalWeight += w;
        }
        if (totalWeight <= 0) {
            throw new IllegalArgumentException("Total shares must be greater than 0");
        }
        return allocateByWeights(totalPaise, weights);
    }

    /**
     * Validates that payer contributions sum exactly to totalPaise.
     */
    public static void validatePayers(long totalPaise, long[] payerAmountsPaise) {
        if (payerAmountsPaise == null || payerAmountsPaise.length == 0) {
            throw new IllegalArgumentException("Select who paid for this expense");
        }
        long sum = 0L;
        for (long amt : payerAmountsPaise) {
            if (amt < 0) {
                throw new IllegalArgumentException("Paid amounts cannot be negative");
            }
            sum += amt;
        }
        if (sum != totalPaise) {
            throw new IllegalArgumentException(
                    "Payer contributions must equal total (difference: ₹"
                            + String.format(java.util.Locale.US, "%.2f", Math.abs(totalPaise - sum) / 100.0) + ")"
            );
        }
    }

    /**
     * Computes exact transaction integration impact for the current user.
     * Example: paid ₹1,500, my share ₹500 -> recoverable ₹1,000, net expense ₹500.
     */
    public static TransactionImpact computeTransactionImpact(long myPaidPaise, long mySharePaise) {
        return new TransactionImpact(myPaidPaise, mySharePaise);
    }

    /**
     * Combines opposing balances per person into a single net balance:
     * Positive = person owes ME. Negative = I owe person.
     */
    public static Map<String, Long> computeNetBalances(
            Map<String, Long> theyOweMe,
            Map<String, Long> iOweThem
    ) {
        Map<String, Long> net = new LinkedHashMap<>();
        if (theyOweMe != null) {
            for (Map.Entry<String, Long> e : theyOweMe.entrySet()) {
                net.put(e.getKey(), net.getOrDefault(e.getKey(), 0L) + e.getValue());
            }
        }
        if (iOweThem != null) {
            for (Map.Entry<String, Long> e : iOweThem.entrySet()) {
                net.put(e.getKey(), net.getOrDefault(e.getKey(), 0L) - e.getValue());
            }
        }
        return net;
    }

    /**
     * Simplifies multi-person balances using greedy min-cash-flow matching to minimize settlements.
     * Input map: person -> net balance (+ means they receive money, - means they owe money).
     */
    public static List<Transfer> simplifyDebts(Map<String, Long> netBalances) {
        List<Map.Entry<String, Long>> debtors = new ArrayList<>();
        List<Map.Entry<String, Long>> creditors = new ArrayList<>();

        for (Map.Entry<String, Long> e : netBalances.entrySet()) {
            long val = e.getValue();
            if (val < 0) {
                debtors.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), -val));
            } else if (val > 0) {
                creditors.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), val));
            }
        }

        debtors.sort(Comparator.comparingLong(Map.Entry<String, Long>::getValue).reversed());
        creditors.sort(Comparator.comparingLong(Map.Entry<String, Long>::getValue).reversed());

        List<Transfer> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < debtors.size() && j < creditors.size()) {
            long debt = debtors.get(i).getValue();
            long credit = creditors.get(j).getValue();
            long settled = Math.min(debt, credit);
            if (settled > 0) {
                result.add(new Transfer(debtors.get(i).getKey(), creditors.get(j).getKey(), settled));
            }
            debtors.get(i).setValue(debt - settled);
            creditors.get(j).setValue(credit - settled);
            if (debtors.get(i).getValue() == 0) i++;
            if (creditors.get(j).getValue() == 0) j++;
        }
        return result;
    }

    private static long[] allocateByWeights(long totalPaise, double[] weights) {
        int n = weights.length;
        double totalWeight = 0.0;
        for (double w : weights) totalWeight += w;

        long[] allocated = new long[n];
        double[] remainders = new double[n];
        long sumFloor = 0L;

        for (int i = 0; i < n; i++) {
            double exact = (totalPaise * weights[i]) / totalWeight;
            long floored = (long) Math.floor(exact);
            allocated[i] = floored;
            remainders[i] = exact - floored;
            sumFloor += floored;
        }

        long left = totalPaise - sumFloor;
        Integer[] indices = new Integer[n];
        for (int i = 0; i < n; i++) indices[i] = i;
        Arrays.sort(indices, (a, b) -> Double.compare(remainders[b], remainders[a]));

        for (int k = 0; k < left; k++) {
            allocated[indices[k % n]] += 1L;
        }
        return allocated;
    }
}
