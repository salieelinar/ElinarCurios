package elinarcurios.machine;

import java.util.ArrayList;
import java.util.List;

import elinarcurios.machine.MinerFlushQueue.Result;

/**
 * After compileJava run
 * javac -cp build/classes/java/main -d build/classes/java/test tools/MiningPlantCheck.java
 * java -cp "build/classes/java/main;build/classes/java/test" elinarcurios.machine.MiningPlantCheck
 */
public final class MiningPlantCheck {

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void hundredMachines() {
        long[] now = { 0 };
        int[] turns = new int[100];
        List<Integer> order = new ArrayList<>();
        MinerFlushQueue<Integer> queue = new MinerFlushQueue<>(() -> now[0], id -> {
            order.add(id);
            now[0] += 250_000L; // controlled 0.25 ms per synchronous call
            return ++turns[id] == 30 ? Result.DONE : Result.MORE;
        });
        for (int i = 0; i < 100; i++) {
            queue.enqueue(i);
            queue.enqueue(i);
        }
        check(queue.size() == 100, "duplicate enqueue");
        int ticks = 0;
        while (queue.size() > 0) {
            queue.runTick(10_000_000L);
            check(queue.turns == 40 && queue.elapsedNanos == 10_000_000L, "not a single shared budget");
            check(++ticks <= 75, "queue stalled");
        }
        check(ticks == 75 && order.size() == 3000, "lost turns");
        for (int i = 0; i < order.size(); i++) check(order.get(i) == i % 100, "unfair turn at " + i);
        System.out.println("100 miners x 30 kinds, simulated 0.25 ms/call and 10 ms/tick: 40 calls/tick, 75 ticks");
    }

    private static void deferAndCancel() {
        long[] now = { 0 };
        List<Integer> order = new ArrayList<>();
        MinerFlushQueue<Integer> queue = new MinerFlushQueue<>(() -> now[0], id -> {
            order.add(id);
            now[0] += id == 1 ? 12_000_000L : 1;
            return id == 2 ? Result.NEXT_TICK : Result.DONE;
        });
        for (int i = 1; i <= 5; i++) queue.enqueue(i);
        queue.runTick(10_000_000L);
        check(order.size() == 1 && queue.size() == 4, "called AE after a slow insertion");
        queue.remove(4);
        queue.removeIf(i -> i == 5);
        queue.runTick(10_000_000L);
        check(order.size() == 3 && order.get(2) == 3 && queue.size() == 1, "blocked peer or stale entry");
        queue.enqueue(2);
        queue.runTick(10_000_000L);
        check(queue.turns == 1 && queue.size() == 1, "partial acceptance spun in one tick");
        queue.remove(2);
        check(queue.size() == 0, "deferred task not cancelled");
    }

    private static void transfer() {
        MinerStock<String> stock = new MinerStock<>();
        stock.stock.put("ore", 100L);
        stock.schedule();
        check(stock.commit("ore", 100, 60) == Result.NEXT_TICK, "partial insert");
        check(stock.stock.get("ore") == 60, "accepted amount not committed before disconnect");
        stock.schedule();
        stock.stock.merge("ore", 7L, Long::sum);
        check(stock.batch("ore") == 60, "future production leaked into the current batch");
        stock.commit("ore", 60, 0);
        check(stock.stock.get("ore") == 7 && stock.requests.isEmpty(), "replayed partial insert");
        stock.schedule();
        stock.commit("ore", 7, 7);
        check(stock.stock.get("ore") == 7 && stock.requests.isEmpty(), "full network lost items or spun");
        long max = 1_024_000L * 64 * 86400;
        stock.stock.put("ore", max);
        stock.schedule();
        long sent = 0;
        while (!stock.requests.isEmpty()) {
            int batch = stock.batch(stock.first());
            check(batch > 0, "negative batch");
            stock.commit("ore", batch, 0);
            sent += batch;
        }
        check(sent == max && stock.stock.isEmpty(), "large stock truncated");
    }

    private static void accounting() {
        MinerProgress progress = new MinerProgress();
        for (int i = 0; i < 19; i++) progress.paidTick(1, 0);
        progress.paidTick(48000, 2000);
        check(progress.ticks == 20 && progress.oreTicks == 48019 && progress.fluidTicks == 2000, "parallel change");
        progress.settled();
        int exports = 0;
        for (int tick = 0; tick < 18000; tick++) {
            boolean working = tick % 1800 < 1200;
            if (working) progress.paidTick(1, 0);
            if (progress.flushDue(2400, false, progress.ticks >= 20, working)) exports++;
            if (progress.ticks == 20) progress.settled();
        }
        check(exports == 7, "on/off cycles reset the export timer");
        progress.restore(2000, 2000, 2000, 0, 48000, 2000);
        check(progress.ticks == 2000 && progress.flushDue(600, true, progress.ticks >= 600, true),
            "shorter interval lost paid time");
        progress.settled();
        for (int tick = 0; tick < 400; tick++) {
            if (tick % 20 == 0) progress.paidTick(1, 1);
            check(!progress.flushDue(2400, true, false, tick % 20 == 0), "settled while paused");
        }
        check(progress.ticks == 20, "counted non-working ticks");
    }

    private static void terminal() {
        MinerStock<String> pool = new MinerStock<>();
        pool.stock.put("ore", 100L);
        pool.schedule();
        pool.stock.put("ore", 180L);
        pool.withdraw("ore", 64);
        check(pool.batch("ore") == 36, "hand extraction replayed by AE");
        pool.commit("ore", 36, 4);
        pool.withdraw("ore", 16);
        check(pool.stock.get("ore") == 68 && pool.requests.isEmpty(), "stale requests after taking a partial batch");
        pool.schedule();
        pool.withdraw("ore", 68);
        check(pool.stock.isEmpty() && pool.requests.isEmpty(), "empty stock in queue");
        boolean rejected = false;
        try {
            pool.withdraw("ore", 1);
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "stale viewer extracted unavailable item");

        int ores = 1_024_000, fluids = 64_000;
        long buffer = MinerMath.capacity(ores, fluids);
        check(buffer == 85_563_801_600_000L, "buffer depends on available lanes");
        for (int flags = 0; flags < 4; flags++) {
            int o = MinerMath.active(ores, (flags & 1) != 0);
            int f = MinerMath.active(fluids, (flags & 2) != 0);
            long cost = MinerMath.power(o, f);
            check(cost == new long[] { 0, 33_554_432_000L, 2_097_152_000L, 35_651_584_000L }[flags], "idle cost");
            long left = buffer - cost * 20;
            long[] returned = { 0 };
            check(MinerMath.refund(left, eu -> false) == left, "failed refund lost balance");
            for (int i = 0; i < 2; i++) left = MinerMath.refund(left, eu -> { returned[0] += eu; return true; });
            check(left == 0 && returned[0] + cost * 20 == buffer, "double refund or idle drain");
        }
        java.util.Random rng = new java.util.Random(104);
        for (int i = 0; i < 10000; i++) {
            int amount = i == 0 ? Integer.MAX_VALUE : rng.nextInt(Integer.MAX_VALUE);
            long ticks = (long) (i == 0 ? MinerProgress.MAX_TICKS : rng.nextInt(MinerProgress.MAX_TICKS)) * fluids;
            long carry = rng.nextInt(MinerProgress.FLUID_DIVISOR);
            java.math.BigInteger[] result = java.math.BigInteger.valueOf(amount).multiply(java.math.BigInteger.valueOf(ticks))
                .add(java.math.BigInteger.valueOf(carry)).divideAndRemainder(java.math.BigInteger.valueOf(MinerProgress.FLUID_DIVISOR));
            check(MinerMath.fluidWhole(amount, ticks, carry) == result[0].longValueExact(), "overflow in fluid batch");
            check(MinerMath.fluidRemainder(amount, ticks, carry) == result[1].longValueExact(), "lost fluid carry");
        }
        check(MinerMath.fluidWhole(400_000_000, 64_000L * 20 * 86400, 0) == 442_368_000_000_000L, "24 hour batch");
    }

    public static void main(String[] args) {
        hundredMachines();
        deferAndCancel();
        transfer();
        accounting();
        terminal();
        System.out.println("Mining plant checks passed.");
    }
}
