package elinarcurios.mixin;

import net.minecraft.entity.item.EntityItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import elinarcurios.util.ManualItemToss;

@Mixin(EntityItem.class)
public abstract class MixinEntityItemMerge {

    @Inject(method = "combineItems", at = @At("HEAD"), cancellable = true, require = 1)
    private void elinarcurios$keepTossSeparate(final EntityItem other, final CallbackInfoReturnable<Boolean> cir) {
        final EntityItem self = (EntityItem) (Object) this;
        if (!self.worldObj.isRemote && !ManualItemToss.canMerge(self, other)) cir.setReturnValue(false);
    }
}
