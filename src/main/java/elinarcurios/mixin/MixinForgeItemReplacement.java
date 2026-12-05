package elinarcurios.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraftforge.common.ForgeInternalHandler;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import elinarcurios.util.ManualItemToss;

@Mixin(value = ForgeInternalHandler.class, remap = false)
public abstract class MixinForgeItemReplacement {

    @ModifyExpressionValue(
        method = "onEntityJoinWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/item/Item;createEntity(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/entity/Entity;"),
        require = 1)
    private Entity elinarcurios$copyToss(final Entity replacement, final EntityJoinWorldEvent event) {
        if (!event.world.isRemote && replacement instanceof EntityItem)
            ManualItemToss.copyToReplacement((EntityItem) event.entity, (EntityItem) replacement);
        return replacement;
    }
}
