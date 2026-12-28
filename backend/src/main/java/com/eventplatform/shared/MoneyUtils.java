package com.eventplatform.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Deterministic monetary calculations strictly using integer minor currency units (paise)
 * and BigDecimal with explicit HALF_UP rounding. Floating-point arithmetic is prohibited.
 */
public final class MoneyUtils {

    private static final BigDecimal BPS_DIVISOR = BigDecimal.valueOf(10_000L);

    private MoneyUtils() {}

    public record FeeBreakdown(
            long vendorAmountPaise,
            long convenienceFeePaise,
            long platformFeeExGstPaise,
            long gstPaise,
            long vendorCommissionPaise,
            long totalCustomerPaise,
            long vendorNetPayablePaise,
            int convenienceFeeBps,
            int gstBps,
            int vendorCommissionBps,
            boolean inclusiveTax
    ) {}

    public static FeeBreakdown calculateBookingFees(
            long vendorAmountPaise,
            int convenienceFeeBps,
            int gstBps,
            boolean inclusiveTax,
            int vendorCommissionBps
    ) {
        if (vendorAmountPaise < 0) {
            throw new IllegalArgumentException("Vendor amount cannot be negative");
        }
        if (convenienceFeeBps < 0 || gstBps < 0 || vendorCommissionBps < 0) {
            throw new IllegalArgumentException("Fee and tax rates cannot be negative");
        }

        long rawFeePaise = applyBps(vendorAmountPaise, convenienceFeeBps);
        long totalConvenienceFeePaise;
        long platformFeeExGstPaise;
        long gstPaise;

        if (inclusiveTax) {
            // Fee already includes GST: exGst = round(totalFee * 10000 / (10000 + gstBps))
            totalConvenienceFeePaise = rawFeePaise;
            BigDecimal denominator = BPS_DIVISOR.add(BigDecimal.valueOf(gstBps));
            platformFeeExGstPaise = BigDecimal.valueOf(totalConvenienceFeePaise)
                    .multiply(BPS_DIVISOR)
                    .divide(denominator, 0, RoundingMode.HALF_UP)
                    .longValueExact();
            gstPaise = totalConvenienceFeePaise - platformFeeExGstPaise;
        } else {
            platformFeeExGstPaise = rawFeePaise;
            gstPaise = applyBps(platformFeeExGstPaise, gstBps);
            totalConvenienceFeePaise = platformFeeExGstPaise + gstPaise;
        }

        long vendorCommissionPaise = applyBps(vendorAmountPaise, vendorCommissionBps);
        long totalCustomerPaise = Math.addExact(vendorAmountPaise, totalConvenienceFeePaise);
        long vendorNetPayablePaise = Math.subtractExact(vendorAmountPaise, vendorCommissionPaise);

        return new FeeBreakdown(
                vendorAmountPaise,
                totalConvenienceFeePaise,
                platformFeeExGstPaise,
                gstPaise,
                vendorCommissionPaise,
                totalCustomerPaise,
                vendorNetPayablePaise,
                convenienceFeeBps,
                gstBps,
                vendorCommissionBps,
                inclusiveTax
        );
    }

    public static long applyBps(long amountPaise, int bps) {
        return BigDecimal.valueOf(amountPaise)
                .multiply(BigDecimal.valueOf(bps))
                .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    public static long toPaise(BigDecimal rupees) {
        return rupees.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
