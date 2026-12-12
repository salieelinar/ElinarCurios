package elinarcurios.player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import thaumcraft.api.aspects.Aspect;

/**
 * Flushes dirty wand pools once per tick (one packet per player, not one per vis point) and sends the
 * full pool when the owner logs in.
 *
 * <p>
 * Every 101 ticks, split up to one point of a random compound into the same amount of each
 * component. Components that are themselves compounds can be picked on later ticks, down to
 * the last hundredth of a point. Primals are never selected.
 *
 * <p>
 * Registered from {@code ThaumcraftCompat#init} only when Thaumcraft is loaded: this class references
 * TC types through {@link WandPool}.
 */
public final class WandPoolTickHandler {

    /** Crucible cadence: 101 ticks ≈ 5.05 s. */
    private static final int DECOMPOSE_INTERVAL = 101;

    /** The pool stores raw vis (display x100); one displayed point is 100 raw, not 1 raw. */
    private static final long RAW_PER_POINT = 100L;

    @SubscribeEvent
    public void onPlayerTick(final TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof EntityPlayerMP)) return;
        if (event.player.worldObj == null || event.player.worldObj.isRemote) return;
        final EntityPlayerMP player = (EntityPlayerMP) event.player;

        if (player.ticksExisted % DECOMPOSE_INTERVAL == 0) decompose(player.getUniqueID(), player.worldObj.rand);
        WandPool.flush(player);
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        if (event.player.worldObj == null || event.player.worldObj.isRemote) return;
        final EntityPlayerMP player = (EntityPlayerMP) event.player;
        // Migrate the previous dev build's pool out of the player's NBT (one-time) BEFORE the sync.
        WandPool.migrateFromPlayerData(player);
        WandPool.sendFull(player);
    }

    /**
     * Crucible-style decomposition for the online player's pool. No wand stack is needed: the owner
     * UUID is the player's UUID, so the pool keeps converting even if the wand sits in a container
     * or machine while the player is online.
     */
    static void decompose(final UUID owner, final Random random) {
        final Map<String, Long> pool = WandPool.poolFor(owner);
        final List<Aspect> compounds = new ArrayList<Aspect>();
        for (final String tag : pool.keySet()) {
            final Aspect aspect = Aspect.getAspect(tag);
            if (aspect != null && !aspect.isPrimal()) compounds.add(aspect);
        }
        if (compounds.isEmpty()) return;

        final Aspect chosen = compounds.get(random.nextInt(compounds.size()));
        final long current = pool.get(chosen.getTag());
        final long amount = Math.min(current, RAW_PER_POINT);
        WandPool.setForOwner(owner, chosen, current - amount);
        for (final Aspect component : chosen.getComponents()) {
            // WandPoolData clamps each deposit to capacity and removes zero balances.
            WandPool.setForOwner(owner, component, WandPool.getForOwner(owner, component) + amount);
        }
    }
}
