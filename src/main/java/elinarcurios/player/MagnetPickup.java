package elinarcurios.player;

import java.util.UUID;

import net.minecraft.item.ItemStack;

/** Transient server-side association on a pulled EntityItem, never on its stored item stack. */
public interface MagnetPickup {

    void elinarcurios$attracted(UUID player, ItemStack bag, long serial, int untilTick);
}
