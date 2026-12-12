package elinarcurios.machine;

import java.util.function.LongPredicate;

/** Buffer capacity includes idle lanes. Only productive lanes pay and accrue work. */
final class MinerMath {

    static final int EU_PER_LANE = 32768;

    private MinerMath() {}

    static int active(int configured, boolean available) {
        return available ? configured : 0;
    }

    static long power(int ores, int fluids) {
        return (ores + (long) fluids) * EU_PER_LANE;
    }

    static long capacity(int ores, int fluids) {
        return power(ores, fluids) * MinerProgress.SECOND * 120;
    }

    static long refund(long balance, LongPredicate credit) {
        return balance > 0 && credit.test(balance) ? 0 : balance;
    }

    // Divide before multiplying. Even 64,000 lanes for 24 hours fit with an int-max deposit.
    static long fluidWhole(int amount, long ticks, long carry) {
        long d = MinerProgress.FLUID_DIVISOR;
        return (ticks / d) * amount + ((ticks % d) * amount + carry) / d;
    }

    static long fluidRemainder(int amount, long ticks, long carry) {
        long d = MinerProgress.FLUID_DIVISOR;
        return ((ticks % d) * amount + carry) % d;
    }
}
