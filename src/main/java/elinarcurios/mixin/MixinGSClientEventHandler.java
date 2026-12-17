package elinarcurios.mixin;

import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;

/** Client side: GalaxySpace's "atmospheric armour" check is a full 4-piece suit query. */
@Pseudo
@Mixin(targets = "galaxyspace.core.handler.GSClientEventHandler", remap = false)
public abstract class MixinGSClientEventHandler {

    @Inject(require = 0, method = "getAtmoArmor", at = @At("HEAD"), cancellable = true)
    private static void elinarcurios$atmoArmor(final EntityPlayer player, final CallbackInfoReturnable<Boolean> cir) {
        if (BagUtils.hasProtection(player, BagSettings.SPACE_SUIT)) {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
