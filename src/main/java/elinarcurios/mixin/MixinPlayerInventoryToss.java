package elinarcurios.mixin;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.ForgeHooks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import elinarcurios.util.ManualItemToss;

@Mixin(EntityPlayer.class)
public abstract class MixinPlayerInventoryToss {

    @Redirect(
        method = "dropPlayerItemWithRandomChoice",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/common/ForgeHooks;onPlayerTossEvent(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/item/ItemStack;Z)Lnet/minecraft/entity/item/EntityItem;",
            remap = false),
        require = 1)
    private EntityItem elinarcurios$inventoryToss(final EntityPlayer player, final ItemStack stack,
        final boolean includeName, final ItemStack input, final boolean manual) {
        if (player.worldObj.isRemote) return ForgeHooks.onPlayerTossEvent(player, stack, includeName);
        final ItemStack previous = ManualItemToss.swapInventoryToss(manual ? stack : null);
        try {
            return ForgeHooks.onPlayerTossEvent(player, stack, includeName);
        } finally {
            ManualItemToss.swapInventoryToss(previous);
        }
    }
}
