package org.telegram.messenger;

import java.util.HashMap;
import java.util.Map;

public final class PersianItn {
    private static final Map<String, Long> UNITS = new HashMap<>();
    private static final Map<String, Long> SCALES = new HashMap<>();
    private static final char[] FA_DIGITS = {
        '\u06F0', '\u06F1', '\u06F2', '\u06F3', '\u06F4',
        '\u06F5', '\u06F6', '\u06F7', '\u06F8', '\u06F9'
    };

    static {
        UNITS.put("صفر", 0L);
        UNITS.put("یک", 1L);
        UNITS.put("دو", 2L);
        UNITS.put("سه", 3L);
        UNITS.put("چهار", 4L);
        UNITS.put("پنج", 5L);
        UNITS.put("شش", 6L);
        UNITS.put("شیش", 6L);
        UNITS.put("هفت", 7L);
        UNITS.put("هشت", 8L);
        UNITS.put("نه", 9L);

        UNITS.put("ده", 10L);
        UNITS.put("یازده", 11L);
        UNITS.put("دوازده", 12L);
        UNITS.put("سیزده", 13L);
        UNITS.put("چهارده", 14L);
        UNITS.put("پانزده", 15L);
        UNITS.put("پونزده", 15L);
        UNITS.put("شانزده", 16L);
        UNITS.put("شونزده", 16L);
        UNITS.put("هفده", 17L);
        UNITS.put("هیفده", 17L);
        UNITS.put("هجده", 18L);
        UNITS.put("هیجده", 18L);
        UNITS.put("نوزده", 19L);

        UNITS.put("بیست", 20L);
        UNITS.put("سی", 30L);
        UNITS.put("چهل", 40L);
        UNITS.put("پنجاه", 50L);
        UNITS.put("شصت", 60L);
        UNITS.put("هفتاد", 70L);
        UNITS.put("هشتاد", 80L);
        UNITS.put("نود", 90L);

        UNITS.put("صد", 100L);
        UNITS.put("یکصد", 100L);
        UNITS.put("دویست", 200L);
        UNITS.put("سیصد", 300L);
        UNITS.put("چهارصد", 400L);
        UNITS.put("پانصد", 500L);
        UNITS.put("پونصد", 500L);
        UNITS.put("ششصد", 600L);
        UNITS.put("شیشصد", 600L);
        UNITS.put("هفتصد", 700L);
        UNITS.put("هشتصد", 800L);
        UNITS.put("نهصد", 900L);

        SCALES.put("هزار", 1000L);
        SCALES.put("میلیون", 1000000L);
        SCALES.put("میلیارد", 1000000000L);
    }

    private PersianItn() {
    }

    public static String itn(String text, boolean persianDigits) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        String[] ws = text.trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < ws.length) {
            String w0 = ws[i];
            if (UNITS.containsKey(w0) || SCALES.containsKey(w0)) {
                long total = 0;
                long cur = 0;
                int j = i;
                while (j < ws.length) {
                    String w = ws[j];
                    if ("و".equals(w)) {
                        j++;
                        continue;
                    }
                    Long scale = SCALES.get(w);
                    if (scale != null) {
                        total += (cur != 0 ? cur : 1L) * scale;
                        cur = 0;
                        j++;
                        continue;
                    }
                    Long unit = UNITS.get(w);
                    if (unit != null) {
                        cur += unit;
                        j++;
                        continue;
                    }
                    break;
                }
                total += cur;
                String s = Long.toString(total);
                if (out.length() > 0) {
                    out.append(' ');
                }
                if (persianDigits) {
                    for (int k = 0; k < s.length(); k++) {
                        char c = s.charAt(k);
                        if (c >= '0' && c <= '9') {
                            out.append(FA_DIGITS[c - '0']);
                        } else {
                            out.append(c);
                        }
                    }
                } else {
                    out.append(s);
                }
                i = j;
            } else {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(w0);
                i++;
            }
        }
        return out.toString();
    }
}
