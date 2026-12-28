package com.eventplatform.shared;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PlatformConfigService {

    private final JdbcClient jdbc;

    public PlatformConfigService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public String getString(String key, String defaultValue) {
        return jdbc.sql("SELECT config_value FROM platform_config WHERE config_key = :k")
                .param("k", key)
                .query(String.class)
                .optional()
                .orElse(defaultValue);
    }

    public int getInt(String key, int defaultValue) {
        return Integer.parseInt(getString(key, String.valueOf(defaultValue)));
    }

    public long getLong(String key, long defaultValue) {
        return Long.parseLong(getString(key, String.valueOf(defaultValue)));
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        return Boolean.parseBoolean(getString(key, String.valueOf(defaultValue)));
    }

    public MoneyUtils.FeeBreakdown calculateBookingFees(long vendorAmountPaise) {
        int convFeeBps = getInt("convenience_fee_bps", 500);
        int gstBps = getInt("convenience_fee_gst_bps", 1800);
        boolean inclusive = getBoolean("convenience_fee_inclusive_tax", true);
        int commissionBps = getInt("vendor_commission_bps", 0);
        return MoneyUtils.calculateBookingFees(vendorAmountPaise, convFeeBps, gstBps, inclusive, commissionBps);
    }

    public Map<String, String> getPublicConfig() {
        Map<String, String> out = new LinkedHashMap<>();
        jdbc.sql("SELECT config_key, config_value FROM platform_config WHERE is_public = TRUE ORDER BY config_key")
                .query((rs, rowNum) -> out.put(rs.getString("config_key"), rs.getString("config_value")))
                .list();
        return out;
    }
}
