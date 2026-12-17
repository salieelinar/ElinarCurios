package elinarcurios.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.brandon3055.draconicevolution.common.items.armor.ArmorSummary;

import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;

/**
 * DE handles shield recharge and movement in separate calls from the same tick handler. Let the
 * shield work when backpack damage immunity is off, without stacking flight or movement effects.
 */
@Pseudo
@Mixin(targets = "com.brandon3055.draconicevolution.common.items.armor.CustomArmorHandler", remap = false)
public abstract class MixinDraconicArmorHandler {

    @Inject(require = 0, method = "onLivingAttack", at = @At("HEAD"), cancellable = true)
    private void elinarcurios$skipDraconicAttack(final LivingAttackEvent event, final CallbackInfo ci) {
        if (event.entityLiving instanceof EntityPlayer
            && BagUtils.hasProtection((EntityPlayer) event.entityLiving, BagSettings.DAMAGE_IMMUNITY)) {
            ci.cancel();
        }
    }

    @Inject(require = 0, method = "onLivingDeath", at = @At("HEAD"), cancellable = true)
    private void elinarcurios$skipDraconicDeath(final LivingDeathEvent event, final CallbackInfo ci) {
        if (event.entityLiving instanceof EntityPlayer
            && BagUtils.hasProtection((EntityPlayer) event.entityLiving, BagSettings.DEATH_IMMUNITY)) {
            ci.cancel();
        }
    }

    @Inject(require = 0, method = "tickShield", at = @At("HEAD"), cancellable = true)
    private void elinarcurios$skipShield(ArmorSummary armor, EntityPlayer player, CallbackInfo ci) {
        if (BagUtils.hasProtection(player, BagSettings.DAMAGE_IMMUNITY)) ci.cancel();
    }

    @Inject(require = 0, method = "tickArmorEffects", at = @At("HEAD"), cancellable = true)
    private void elinarcurios$skipArmorEffects(ArmorSummary armor, EntityPlayer player, CallbackInfo ci) {
        if (player != null && BagUtils.isWearingInfiniteBackpack(player)) ci.cancel();
    }
}
