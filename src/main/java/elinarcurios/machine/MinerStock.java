package elinarcurios.machine;

import java.util.LinkedHashMap;
import java.util.Map;

/** Stock is authoritative. The ordered requests cap exports at the last due batch, even across ticks. */
final class MinerStock<K> {

    final Map<K, Long> stock = new LinkedHashMap<>();
    final Map<K, Long> requests = new LinkedHashMap<>();

    void schedule() {
        requests.putAll(stock);
    }

    K first() {
        return requests.keySet()
            .iterator()
            .next();
    }

    int batch(K key) {
        return (int) Math.min(Integer.MAX_VALUE, requests.get(key));
    }

    // Commit immediately after the AE call. A later grid failure must not replay an accepted transfer.
    MinerFlushQueue.Result commit(K key, int batch, long rejected) {
        long due = requests.remove(key);
        long accepted = batch - rejected;
        if (accepted <= 0) return MinerFlushQueue.Result.DONE;
        long remaining = stock.remove(key) - accepted;
        if (remaining > 0) stock.put(key, remaining);
        if (accepted < due) requests.put(key, due - accepted);
        // Power/storage limited. Give this network a tick to recover before trying again.
        return rejected > 0 ? MinerFlushQueue.Result.NEXT_TICK : MinerFlushQueue.Result.MORE;
    }

    void clear() {
        stock.clear();
        requests.clear();
    }
}
