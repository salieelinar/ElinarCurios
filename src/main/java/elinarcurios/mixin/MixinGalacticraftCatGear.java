package elinarcurios.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import elinarcurios.client.model.FantasyCatRenderer;

/** Filter only Galacticraft's extra player meshes. Gear data is also used for sounds and synchronization. */
@Pseudo
@Mixin(targets = "micdoodle8.mods.galacticraft.core.client.model.ModelPlayerGC", remap = false)
public abstract class MixinGalacticraftCatGear {

    @Unique
    private static final String elinarcurios$gear = "Lmicdoodle8/mods/galacticraft/core/wrappers/PlayerGearData;";

    @ModifyExpressionValue(
        method = { "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V",
            "render(Lnet/minecraft/entity/Entity;FFFFFF)V" },
        at = { @At(value = "INVOKE", target = elinarcurios$gear + "getRenderMask()Z"),
            @At(value = "INVOKE", target = elinarcurios$gear + "getRenderGear()Z"),
            @At(value = "INVOKE", target = elinarcurios$gear + "getRenderLeftTank()Z"),
            @At(value = "INVOKE", target = elinarcurios$gear + "getRenderRightTank()Z"),
            @At(value = "INVOKE", target = elinarcurios$gear + "getRenderFrequencyModule()Z") },
        remap = false,
        require = 0)
    private boolean elinarcurios$showGear(boolean visible, Entity entity) {
        // The gear cache is keyed by name and can outlive a respawn. Use the player being drawn.
        return visible && (!(entity instanceof EntityPlayer) || !FantasyCatRenderer.active((EntityPlayer) entity));
    }
}
