package elinarcurios.mixin;

import java.lang.ref.WeakReference;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import cpw.mods.fml.common.Loader;
import elinarcurios.compat.BackpackAe;
import elinarcurios.item.ItemInfiniteBackpack;
import elinarcurios.player.MagnetPickup;
import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;
import elinarcurios.util.ManualItemToss;

@Mixin(EntityItem.class)
public abstract class MixinEntityItemMerge implements MagnetPickup {

    @Unique
    private UUID elinarcurios$owner;
    @Unique
    private WeakReference<ItemStack> elinarcurios$bag;
    @Unique
    private long elinarcurios$serial;
    @Unique
    private int elinarcurios$until;

    @Override
    public void elinarcurios$attracted(UUID player, ItemStack bag, long serial, int untilTick) {
        elinarcurios$owner = player;
        if (elinarcurios$bag == null || elinarcurios$bag.get() != bag) elinarcurios$bag = new WeakReference<>(bag);
        elinarcurios$serial = serial;
        elinarcurios$until = untilTick;
    }

    // By this point Forge listeners, owner protection and the pickup timer have all had their say.
    @Redirect(
        method = "onCollideWithPlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/InventoryPlayer;addItemStackToInventory(Lnet/minecraft/item/ItemStack;)Z"),
        require = 1)
    private boolean elinarcurios$pickup(InventoryPlayer inventory, ItemStack stack) {
        EntityItem item = (EntityItem) (Object) this;
        EntityPlayer player = inventory.player;
        if (elinarcurios$owner == null || item.ticksExisted > elinarcurios$until
            || !elinarcurios$owner.equals(player.getUniqueID())
            || ItemInfiniteBackpack.isInfiniteBackpack(stack)) return inventory.addItemStackToInventory(stack);

        ItemStack bag = BagUtils.getWornInfiniteBackpack(player);
        if (bag == null || bag != elinarcurios$bag.get()
            || !BagSettings.getBoolean(bag, BagSettings.AE_PICKUP)
            || !Long.valueOf(elinarcurios$serial)
                .equals(BagSettings.aeKey(bag))
            || BagSettings.getFloat(bag, BagSettings.ITEM_MAGNET_RADIUS) <= 0
            || !ManualItemToss.canAttract(player, item)
            || !Loader.isModLoaded("appliedenergistics2")) return inventory.addItemStackToInventory(stack);

        // Retry on the next magnet pulse, not on every collision with a full inventory.
        elinarcurios$owner = null;
        int before = stack.stackSize;
        stack.stackSize = BackpackAe.insert(player, elinarcurios$serial, stack);
        if (stack.stackSize == 0) return true;
        boolean picked = inventory.addItemStackToInventory(stack);
        if (stack.stackSize > 0 && stack.stackSize < before) item.setEntityItemStack(stack);
        return picked;
    }

    @Inject(method = "combineItems", at = @At("HEAD"), cancellable = true, require = 1)
    private void elinarcurios$keepTossSeparate(final EntityItem other, final CallbackInfoReturnable<Boolean> cir) {
        final EntityItem self = (EntityItem) (Object) this;
        if (!self.worldObj.isRemote && !ManualItemToss.canMerge(self, other)) cir.setReturnValue(false);
    }
}
