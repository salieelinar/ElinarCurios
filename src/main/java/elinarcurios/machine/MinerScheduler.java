package elinarcurios.machine;

import java.util.Locale;

import net.minecraftforge.event.world.WorldEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import elinarcurios.Config;

/** One budget for all dimensions, independent of GT output hatch acceleration. */
public final class MinerScheduler {

    public static final MinerScheduler INSTANCE = new MinerScheduler();
    private static final Logger LOGGER = LogManager.getLogger("ElinarCurios");
    private final MinerFlushQueue<MTEComprehensiveMiningPlant> queue = new MinerFlushQueue<>(
        System::nanoTime,
        MinerScheduler::step);

    private MinerScheduler() {}

    void enqueue(MTEComprehensiveMiningPlant miner) {
        queue.enqueue(miner);
    }

    void cancel(MTEComprehensiveMiningPlant miner) {
        queue.remove(miner);
    }

    private static MinerFlushQueue.Result step(MTEComprehensiveMiningPlant miner) {
        try {
            return miner.flushOne();
        } catch (RuntimeException e) {
            // An optional storage provider must not abort every other miner's server tick.
            LOGGER.error("Mining plant AE transfer failed, retaining outstanding stock", e);
            return MinerFlushQueue.Result.DONE;
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) queue.runTick(Config.infMinerAeBudgetMs * 1_000_000L);
    }

    @SubscribeEvent
    public void onUnload(WorldEvent.Unload event) {
        if (event.world.isRemote) return;
        MiningResources.unload(event.world);
        queue.removeIf(
            miner -> !miner.isValid() || miner.getBaseMetaTileEntity()
                .getWorld() == event.world);
    }

    public String status() {
        return String.format(
            Locale.ROOT,
            "采掘工厂 AE 队列：%d 台等待，全服预算 %d ms/tick，最近一次处理 %d 轮用时 %.3f ms，累计用尽预算 %d tick",
            queue.size(),
            Config.infMinerAeBudgetMs,
            queue.turns,
            queue.elapsedNanos / 1_000_000.0,
            queue.exhaustedTicks);
    }
}
