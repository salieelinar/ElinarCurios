package elinarcurios.gui;

import static elinarcurios.gui.MinerDisplay.*;

public final class MinerDisplayCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    public static void main(String[] args) {
        check(rows(81) == 0 && rows(82) == 1 && rows(108) == 3);
        for (int side = 0; side < 2; side++) {
            for (int n = 0; n <= 500; n++) {
                int last = rows(n);
                check(drag(n, thumbY(n, last)) == last);
                for (int i = 0; i < n; i++) {
                    int row = Math.min(last, i / 9);
                    int y = TOP + (i / 9 - row) * PITCH + 32;
                    check(cell(LEFT[side] + (i % 9) * PITCH + 32, y, side, row, n) == i);
                }
                check(cell(LEFT[side] + GRID, TOP, side, last, n) == -1);
            }
        }
        check(compact(Long.MAX_VALUE).equals("9.22E"));
        check(compact(999999).equals("1M"));
        check(compact(442_368_000_000_000L).equals("442T"));
        check(new MinerDisplay().number(Long.MAX_VALUE).equals("9,223,372,036,854,775,807"));
        check(timer(86400).equals("24:00:00") && timer(120).equals("02:00"));
        System.out.println("Grid, scroll, compact value, timer and 64-bit detail checks passed.");
    }
}
