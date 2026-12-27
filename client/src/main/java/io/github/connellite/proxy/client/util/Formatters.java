package io.github.connellite.proxy.client.util;

import com.google.gwt.i18n.client.NumberFormat;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.CommonMessages;

public final class Formatters {

    private static final NumberFormat BYTE_AMOUNT = NumberFormat.getFormat("0.0");

    private Formatters() {
    }

    /** Decimal byte units (kB, MB, …). */
    public static String formatBytes(long bytes) {
        if (bytes < 0) {
            long abs = bytes == Long.MIN_VALUE ? Long.MAX_VALUE : -bytes;
            return "-" + formatBytes(abs);
        }
        CommonMessages text = AppMessages.COMMON;
        if (bytes == 0) {
            return text.zeroBytes();
        }
        if (bytes < 1000) {
            return text.bytesWithUnit(BYTE_AMOUNT.format(bytes), text.unitB());
        }
        double value = bytes;
        String[] units = {text.unitKb(), text.unitMb(), text.unitGb(), text.unitTb(), text.unitPb()};
        int unit = -1;
        do {
            value /= 1000.0;
            unit++;
        } while (value >= 1000.0 && unit < units.length - 1);
        return text.bytesWithUnit(BYTE_AMOUNT.format(value), units[unit]);
    }

    public static String formatRate(long bps) {
        if (bps <= 0) {
            return AppMessages.COMMON.zeroRate();
        }
        return AppMessages.COMMON.rate(formatBytes(bps));
    }

    /** Values {@code < 0} render as the infinity symbol. */
    public static String formatLimit(long value) {
        return value < 0 ? AppMessages.COMMON.infinity() : formatBytes(value);
    }

    /** Values {@code < 0} render as the infinity symbol. */
    public static String formatRateLimit(long bps) {
        return bps < 0 ? AppMessages.COMMON.infinity() : formatRate(bps);
    }

    /** Short duration such as {@code 17m} or {@code 2h 3m}. */
    public static String formatUptime(long millis) {
        CommonMessages text = AppMessages.COMMON;
        long seconds = Math.max(0, millis) / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;
        minutes %= 60;
        hours %= 24;
        if (days > 0) {
            return hours > 0 ? text.days(days) + " " + text.hours(hours) : text.days(days);
        }
        if (hours > 0) {
            return minutes > 0 ? text.hours(hours) + " " + text.minutes(minutes) : text.hours(hours);
        }
        return text.minutes(minutes);
    }

    public static String dash(String value) {
        return value == null || value.isEmpty() ? AppMessages.COMMON.dash() : value;
    }

    public static String never(String value) {
        return value == null || value.isEmpty() ? AppMessages.COMMON.never() : value;
    }
}
