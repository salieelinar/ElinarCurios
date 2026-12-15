package elinarcurios.mixin;

import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import elinarcurios.client.model.FantasyCatRenderer;

@Mixin(RenderPlayer.class)
public abstract class MixinFantasyCatHand {

    // Forge 1.7.10 has two postRender calls. The first belongs to head accessories.
    @Redirect(
        method = "renderEquippedItems(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelRenderer;postRender(F)V", ordinal = 1))
    private void elinarcurios$grip(ModelRenderer arm, float scale, AbstractClientPlayer player, float partialTick) {
        RenderPlayer renderer = (RenderPlayer) (Object) this;
        if (arm != renderer.modelBipedMain.bipedRightArm
            || !FantasyCatRenderer.attachItem(player, renderer.modelBipedMain, scale)) arm.postRender(scale);
    }
}
