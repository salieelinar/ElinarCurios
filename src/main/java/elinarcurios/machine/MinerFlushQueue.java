package elinarcurios.machine;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** Single server-thread queue. Each turn performs at most one AE insertion. */
final class MinerFlushQueue<T> {

    enum Result {
        DONE,
        MORE,
        NEXT_TICK
    }

    private final Set<T> ready = new LinkedHashSet<>();
    private final Set<T> deferred = new LinkedHashSet<>();
    private final LongSupplier clock;
    private final Function<T, Result> step;
    long elapsedNanos;
    int turns;
    long exhaustedTicks;

    MinerFlushQueue(LongSupplier clock, Function<T, Result> step) {
        this.clock = clock;
        this.step = step;
    }

    void enqueue(T task) {
        if (!deferred.contains(task)) ready.add(task);
    }

    void remove(T task) {
        ready.remove(task);
        deferred.remove(task);
    }

    void removeIf(Predicate<T> invalid) {
        ready.removeIf(invalid);
        deferred.removeIf(invalid);
    }

    int size() {
        return ready.size() + deferred.size();
    }

    void runTick(long budgetNanos) {
        if (size() == 0) return;
        long start = clock.getAsLong();
        turns = 0;
        if (!deferred.isEmpty()) {
            ready.addAll(deferred);
            deferred.clear();
        }
        // AE is synchronous. Check the deadline before every subsequent call, including between kinds.
        do {
            T task = ready.iterator()
                .next();
            ready.remove(task);
            Result result = step.apply(task);
            if (result == Result.MORE) ready.add(task);
            else if (result == Result.NEXT_TICK) deferred.add(task);
            turns++;
            elapsedNanos = clock.getAsLong() - start;
        } while (!ready.isEmpty() && elapsedNanos < budgetNanos);
        if (!ready.isEmpty()) exhaustedTicks++;
    }
}
