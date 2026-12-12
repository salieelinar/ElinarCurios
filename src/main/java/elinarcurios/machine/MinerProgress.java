package elinarcurios.machine;

/** Paid work and the independent export timer. All counters are in game ticks. */
final class MinerProgress {

    static final int SECOND = 20;
    static final int MAX_TICKS = 86400 * SECOND;
    static final int FLUID_DIVISOR = 5000 * SECOND;

    int ticks;
    long oreTicks;
    long fluidTicks;
    int flushTicks;

    void paidTick(int ores, int fluids) {
        ticks++;
        oreTicks += ores;
        fluidTicks += fluids;
    }

    void settled() {
        ticks = 0;
        oreTicks = 0;
        fluidTicks = 0;
    }

    boolean flushDue(int interval, boolean settleMode, boolean produced, boolean working) {
        // While running, mod3 uses the paid-work clock alone. Stopped machines can still retry stock.
        if (settleMode && working && !produced) return false;
        boolean exportNow = produced && (settleMode || interval == SECOND);
        if (!exportNow && ++flushTicks < interval) return false;
        flushTicks = 0;
        return true;
    }

    void restore(int paid, long ore, long fluid, int elapsed, int maxOres, int maxFluids) {
        // A newly shortened interval must trigger settlement, never discard previously paid work.
        ticks = Math.max(0, Math.min(MAX_TICKS, paid));
        oreTicks = Math.max(0L, Math.min((long) ticks * maxOres, ore));
        fluidTicks = Math.max(0L, Math.min((long) ticks * maxFluids, fluid));
        flushTicks = Math.max(0, Math.min(MAX_TICKS, elapsed));
    }
}
