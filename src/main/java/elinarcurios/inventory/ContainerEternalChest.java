package elinarcurios.inventory;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import elinarcurios.tile.TileEntityEternalChest;

/** Per-window page over the shared chest inventory. Only the client slots cache display stacks. */
public final class ContainerEternalChest extends ContainerMultiPage {

    public final TileEntityEternalChest chest;
    private int pageIndex;

    public ContainerEternalChest(@Nonnull final TileEntityEternalChest chest, final InventoryPlayer inventoryPlayer) {
        super(inventoryPlayer, chest);
        this.chest = chest;
        chest.openInventory();
    }

    @Override
    protected Slot createStorageSlot(final IInventory inventory, final int index, final int x, final int y) {
        // NB: must use the constructor argument, not this.chest — createStorageSlot is called
        // from the super constructor, before this.chest is assigned (Java init-order trap).
        return new EternalChestSlot((TileEntityEternalChest) inventory, index, x, y);
    }

    @Override
    public int getCurrentPage() {
        return pageIndex;
    }

    @Override
    protected void putStackWithMerge(final Slot slot, final ItemStack stack) {
        if (slot instanceof EternalChestSlot) ((EternalChestSlot) slot).insertStack(stack);
        else slot.putStack(stack);
    }

    @Override
    public int getPageCount() {
        return TileEntityEternalChest.PAGE_COUNT;
    }

    /** Client-side: adopt the server-confirmed page. */
    @Override
    public void syncPage(final int page) {
        if (page >= 0 && page < getPageCount()) pageIndex = page;
    }

    @Override
    public void switchPage(final int page) {
        if (page < 0 || page >= getPageCount() || page == pageIndex) return;
        pageIndex = page;
        resyncAllToPlayers();
    }

    public void refreshAndResyncAll() {
        resyncAllToPlayers();
    }

    private final class EternalChestSlot extends Slot {

        private final TileEntityEternalChest chest;
        private final int slotInPage;
        private ItemStack localStack;

        private EternalChestSlot(final TileEntityEternalChest chest, final int slotInPage, final int x, final int y) {
            super(chest, slotInPage, x, y);
            this.chest = chest;
            this.slotInPage = slotInPage;
        }

        private int globalSlot() {
            return pageIndex * TileEntityEternalChest.STORAGE_SLOTS + slotInPage;
        }

        @Override
        public ItemStack getStack() {
            return chest.getWorldObj().isRemote ? localStack : chest.getStackInSlot(globalSlot());
        }

        /** Replace the slot exactly. Normal item insertion uses the whole-chest merge below. */
        @Override
        public void putStack(final ItemStack stack) {
            if (chest.getWorldObj().isRemote) {
                localStack = stack;
            } else {
                chest.rawSetStack(globalSlot(), stack);
                onSlotChanged();
            }
        }

        /**
         * Insert with the whole-chest merge (hopper / player drop path): the stack merges
         * into an existing same-item stack anywhere in the 12 pages; the slot then shows
         * whatever the storage actually holds in this view slot.
         */
        public void insertStack(final ItemStack stack) {
            if (chest.getWorldObj().isRemote) localStack = stack;
            else chest.setInventorySlotContents(globalSlot(), stack);
        }

        @Override
        public ItemStack decrStackSize(final int amount) {
            if (!chest.getWorldObj().isRemote) return chest.decrStackSize(globalSlot(), amount);
            if (localStack == null || amount <= 0) return null;
            ItemStack result = localStack.splitStack(Math.min(amount, localStack.stackSize));
            if (localStack.stackSize <= 0) localStack = null;
            return result;
        }

        @Override
        public void onSlotChanged() {
            if (!chest.getWorldObj().isRemote) super.onSlotChanged();
        }

        @Override
        public boolean isItemValid(final ItemStack stack) {
            return chest.isItemValidForSlot(slotInPage, stack);
        }
    }
}
