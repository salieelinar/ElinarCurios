package elinarcurios.gui;

import static elinarcurios.gui.MinerDisplay.*;

public final class MinerDisplayCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void estimates() {
        MinerDisplay numbers = new MinerDisplay();
        Period period = Period.SECOND;
        for (int seconds : new int[] { 1, 60, 3600, 86400, 604800, 2592000 }) {
            check(period.seconds == seconds);
            check(numbers.estimate(3_072_000, period, false).equals(numbers.number(3_072_000L * seconds)));
            check(numbers.estimate(320_000_000, period, false).equals(numbers.number(320_000_000L * seconds)));
            check(numbers.estimate(0, period, true).equals("0"));
            period = period.next();
        }
        check(period == Period.SECOND);
        check(numbers.estimate(0.25, Period.SECOND, true).equals("<1"));
        check(numbers.estimate(0.25, Period.MINUTE, true).equals("15"));
        check(numbers.estimate(0.25, Period.HOUR, false).equals("900"));
        check(numbers.estimate(65_536_000, Period.MONTH, false).equals("169,869,312,000,000"));
        check(numbers.estimate(25_600_000_000L, Period.MONTH, false).equals("66,355,200,000,000,000"));
        check(numbers.estimate(5_120_000_000L, Period.MONTH, true).equals("13.3P"));
        for (int x : LEFT) {
            check(overEstimate(0, x + 450, 375) && overEstimate(0, x + 600, 375));
            check(!overEstimate(0, x + 152, 375) && !overEstimate(0, x + 450, TOP));
            check(!overEstimate(1, x + 450, 375));
        }
    }

    public static void main(String[] args) {
        estimates();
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
        System.out.println("Estimate periods, click targets, grid, scroll, compact value, timer and 64-bit checks passed.");
    }
}
