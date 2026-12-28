package com.eventplatform.shared;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoneyUtilsTest {

    @Test
    void calculatesDefaultFivePercentInclusiveGstCorrectlyForOneLakh() {
        // ₹1,00,000 = 10,000,000 paise
        MoneyUtils.FeeBreakdown b = MoneyUtils.calculateBookingFees(
                10_000_000L, 500, 1800, true, 0);

        assertEquals(10_000_000L, b.vendorAmountPaise());
        assertEquals(500_000L, b.convenienceFeePaise()); // ₹5,000.00
        assertEquals(423_729L, b.platformFeeExGstPaise()); // ₹4,237.29
        assertEquals(76_271L, b.gstPaise()); // ₹762.71
        assertEquals(b.convenienceFeePaise(), b.platformFeeExGstPaise() + b.gstPaise());
        assertEquals(0L, b.vendorCommissionPaise());
        assertEquals(10_500_000L, b.totalCustomerPaise()); // ₹1,05,000.00
        assertEquals(10_000_000L, b.vendorNetPayablePaise());
    }

    @Test
    void supportsExclusiveTaxAndFutureVendorCommission() {
        MoneyUtils.FeeBreakdown b = MoneyUtils.calculateBookingFees(
                10_000_000L, 500, 1800, false, 200);

        assertEquals(500_000L, b.platformFeeExGstPaise());
        assertEquals(90_000L, b.gstPaise());
        assertEquals(590_000L, b.convenienceFeePaise());
        assertEquals(200_000L, b.vendorCommissionPaise());
        assertEquals(9_800_000L, b.vendorNetPayablePaise());
        assertEquals(10_590_000L, b.totalCustomerPaise());
    }

    @Test
    void ledgerEquationAlwaysBalancesForArbitraryAmounts() {
        long[] samples = {100L, 123_456L, 999_999L, 15_000_000L, 24_999_900L};
        for (long amt : samples) {
            MoneyUtils.FeeBreakdown b = MoneyUtils.calculateBookingFees(amt, 500, 1800, true, 0);
            long totalDebits = b.totalCustomerPaise();
            long totalCredits = b.vendorNetPayablePaise() + b.platformFeeExGstPaise() + b.gstPaise() + b.vendorCommissionPaise();
            assertEquals(totalDebits, totalCredits, "Double-entry ledger imbalance for amount " + amt);
        }
    }

    @Test
    void rejectsNegativeAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> MoneyUtils.calculateBookingFees(-1L, 500, 1800, true, 0));
    }
}
