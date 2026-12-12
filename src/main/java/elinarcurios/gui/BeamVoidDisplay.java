package elinarcurios.gui;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.Arrays;
import java.util.Locale;

/** Presentation state per open window. No references to Minecraft, the world or the server. */
final class BeamVoidDisplay {

    static final int WIDTH = 488;
    static final int HEIGHT = 328;
    static final int LEFT = 10;
    static final int TOP = 57;
    static final int COLUMN = 157;
    static final int ROW = 31;
    // Display order only. NBT and sync keys always use GT's particle ID.
    static final int[] ORDER = { 0, 1, 2, 3, 4, 19, 5, 6, 7, 8, 9, 10, 11, 12, 18, 13, 14, 20, 15, 16, 17 };

    private final NumberFormat format = NumberFormat.getIntegerInstance(Locale.US);
    private final BigInteger capacity;
    private boolean dirty = true;
    private int inputs = -1;
    private int outputs = -1;
    final long[] values;
    final String[] amounts;
    final String[] room;
    final String typeLimit;
    String inputText, outputText, stored, sum, space, percent;
    int basisPoints;

    BeamVoidDisplay(int count) {
        capacity = BigInteger.valueOf(Long.MAX_VALUE)
            .multiply(BigInteger.valueOf(count));
        typeLimit = "/" + count;
        values = new long[count];
        Arrays.fill(values, -1L);
        amounts = new String[count];
        room = new String[count];
    }

    static double scale(int width, int height) {
        return Math
            .min(1D, Math.min(Math.max(1, width - 12) / (double) WIDTH, Math.max(1, height - 12) / (double) HEIGHT));
    }

    static int particleAt(int x, int y, int count) {
        int dx = x - LEFT;
        int dy = y - TOP;
        if (dx < 0 || dy < 0 || dx >= 3 * COLUMN || dy >= 7 * ROW) return -1;
        if (dx % COLUMN >= COLUMN - 3 || dy % ROW >= ROW - 1) return -1;
        int id = ORDER[dy / ROW * 3 + dx / COLUMN];
        return id < count ? id : -1;
    }

    void setAmount(int id, long amount) {
        if (values[id] == amount) return;
        values[id] = amount;
        amounts[id] = format.format(amount);
        room[id] = format.format(Long.MAX_VALUE - amount);
        dirty = true;
    }

    void update(int in, int out) {
        if (inputs != in) inputText = Integer.toString(inputs = in);
        if (outputs != out) outputText = Integer.toString(outputs = out);
        if (!dirty) return;

        // The machine's getTotalCount() saturates at one long. The UI can sum all slots exactly.
        BigInteger total = BigInteger.ZERO;
        int used = 0;
        for (long value : values) {
            if (value <= 0) continue;
            used++;
            total = total.add(BigInteger.valueOf(value));
        }
        stored = Integer.toString(used);
        sum = format.format(total);
        space = format.format(capacity.subtract(total));
        basisPoints = total.multiply(BigInteger.valueOf(10000))
            .divide(capacity)
            .intValue();
        if (basisPoints == 10000) percent = "100%";
        else if (basisPoints == 0) percent = used == 0 ? "0%" : "<0.01%";
        else percent = String.format(Locale.ROOT, "%d.%02d%%", basisPoints / 100, basisPoints % 100);
        dirty = false;
    }
}
