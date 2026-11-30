package com.faeries.cosmeticcoins.util;

public final class CoinFormat {

    private volatile String grouping = ",";

    public void setGrouping(String grouping) {
        this.grouping = grouping == null ? "" : grouping;
    }

    public String format(long amount) {
        String digits = Long.toString(Math.abs(amount));
        String sep = grouping;
        if (sep.isEmpty() || digits.length() <= 3) {
            return amount < 0 ? "-" + digits : digits;
        }
        StringBuilder sb = new StringBuilder();
        int first = digits.length() % 3;
        if (first > 0) {
            sb.append(digits, 0, first);
        }
        for (int i = first; i < digits.length(); i += 3) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(digits, i, i + 3);
        }
        return amount < 0 ? "-" + sb : sb.toString();
    }
}
