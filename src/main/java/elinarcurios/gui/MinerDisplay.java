package elinarcurios.gui;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.Locale;

/** Shared render and hit-test coordinates in the original 1824 x 1184 artwork. */
final class MinerDisplay {

    static final int W = 1824, H = 1184, PITCH = 66, GRID = PITCH * 9, TOP = 414;
    static final int[] LEFT = { 495, 1156 };
    private static final String SUFFIX = " kMGTPE";
    private final NumberFormat format = NumberFormat.getIntegerInstance(Locale.US);

    String number(long value) {
        return format.format(value);
    }

    String number(BigInteger value) {
        return format.format(value);
    }

    static String compact(long value) {
        if (value < 1000) return Long.toString(value);
        int index = 0;
        double scaled = value;
        while (scaled >= 1000 && index < SUFFIX.length() - 1) {
            scaled /= 1000;
            index++;
        }
        int precision = scaled >= 100 ? 1 : scaled >= 10 ? 10 : 100;
        long n = Math.round(scaled * precision);
        if (n == 1000 * precision) return "1" + SUFFIX.charAt(index + 1);
        String s = n % precision == 0 ? Long.toString(n / precision) : Double.toString(n / (double) precision);
        return s + SUFFIX.charAt(index);
    }

    static int rows(int size) {
        return Math.max(0, (size + 8) / 9 - 9);
    }

    static int thumb(int size) {
        return Math.max(44, 550 * 9 / (rows(size) + 9));
    }

    static int thumbY(int size, int row) {
        int max = rows(size);
        return 436 + (max == 0 ? 0 : Math.round((550 - thumb(size)) * row / (float) max));
    }

    static int drag(int size, int y) {
        return Math
            .max(0, Math.min(rows(size), Math.round((y - 436) * (float) rows(size) / Math.max(1, 550 - thumb(size)))));
    }

    static int cell(int x, int y, int side, int row, int size) {
        int dx = x - LEFT[side];
        int dy = y - TOP;
        if (dx < 0 || dx >= GRID || dy < 0 || dy >= GRID) return -1;
        int i = (dy / PITCH + row) * 9 + dx / PITCH;
        return i < size ? i : -1;
    }

    static String timer(int seconds) {
        int minutes = seconds / 60;
        return (minutes >= 60 ? pad(minutes / 60) + ":" : "") + pad(minutes % 60) + ":" + pad(seconds % 60);
    }

    private static String pad(int n) {
        return n < 10 ? "0" + n : Integer.toString(n);
    }
}
