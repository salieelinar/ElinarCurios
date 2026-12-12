package elinarcurios.machine;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import gregtech.api.util.GTUtility;

/** Only the open server container can withdraw. No client-provided stack, quantity or destination. */
final class MinerWithdrawal {

    private MinerWithdrawal() {}

    static void take(MTEComprehensiveMiningPlant plant, PanelSyncManager sync, GTUtility.ItemId key, Fluid fluid,
        boolean right, boolean shift) {
        InventoryPlayer bag = sync.getPlayer().inventory;
        ItemStack cursor = sync.getCursorItem();
        if (fluid == null) {
            if (cursor != null || key == null) return;
            MinerStock<GTUtility.ItemId> ores = plant.stock().items;
            long available = ores.stock.getOrDefault(key, 0L);
            if (available <= 0) return;
            ItemStack stack = key.getItemStack(1);
            int size = (int) Math.min(available, Math.min(64, stack.getMaxStackSize()));
            if (right && !shift) size = (size + 1) / 2;
            if (size <= 0) return;
            stack.stackSize = size;
            if (shift) size = insert(bag, stack);
            if (size <= 0) return;
            ores.withdraw(key, size);
            if (!shift) sync.setCursorItem(stack);
        } else {
            if (cursor == null || cursor.stackSize < 1) return;
            MinerStock<Fluid> fluids = plant.stock().fluids;
            ItemStack hand = cursor.copy();
            int limit = shift ? Math.min(hand.stackSize, 64) : 1;
            boolean moved = false;
            for (int i = 0; i < limit; i++) {
                long available = fluids.stock.getOrDefault(fluid, 0L);
                if (available <= 0) break;
                // Fill a single copy just as the AE fluid terminal does. A failed fill never changes the cursor.
                ItemStack filled = hand.copy();
                filled.stackSize = 1;
                int offer = (int) Math.min(Integer.MAX_VALUE, available);
                FluidStack source = new FluidStack(fluid, offer);
                int used;
                if (filled.getItem() instanceof IFluidContainerItem) {
                    used = ((IFluidContainerItem) filled.getItem()).fill(filled, source, true);
                } else {
                    filled = FluidContainerRegistry.fillFluidContainer(source, filled);
                    if (filled == null) break;
                    FluidStack content = FluidContainerRegistry.getFluidForFilledItem(filled);
                    if (content == null || content.getFluid() != fluid) break;
                    used = content.amount;
                }
                if (used <= 0 || used > offer || filled.stackSize != 1) break;
                boolean toCursor = hand.stackSize == 1;
                if (!toCursor && insert(bag, filled) == 0) break;
                fluids.withdraw(fluid, used);
                moved = true;
                if (toCursor) {
                    hand = filled;
                    break;
                }
                hand.stackSize--;
            }
            if (!moved) return;
            sync.setCursorItem(hand);
        }
        bag.markDirty();
        plant.markDirty();
    }

    // Vanilla creative insertion reports success even when the inventory is full. Count real moved items only.
    private static int insert(InventoryPlayer bag, ItemStack stack) {
        int left = stack.stackSize;
        int max = Math.min(stack.getMaxStackSize(), bag.getInventoryStackLimit());
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < bag.mainInventory.length && left > 0; i++) {
                ItemStack dest = bag.mainInventory[i];
                if (pass == 0) {
                    if (dest == null || !dest.isStackable()
                        || !dest.isItemEqual(stack)
                        || !ItemStack.areItemStackTagsEqual(dest, stack)) continue;
                    int take = Math.min(left, max - dest.stackSize);
                    if (take <= 0) continue;
                    dest.stackSize += take;
                    left -= take;
                } else if (dest == null) {
                    ItemStack copy = stack.copy();
                    copy.stackSize = Math.min(left, max);
                    bag.setInventorySlotContents(i, copy);
                    left -= copy.stackSize;
                }
            }
        }
        return stack.stackSize - left;
    }
}
