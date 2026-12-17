package elinarcurios.mixin;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import elinarcurios.client.model.FantasyCatRenderer;

@Mixin(ModelBiped.class)
public abstract class MixinFantasyCatSkin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void elinarcurios$renderCat(Entity entity, float swing, float amount, float age, float yaw, float pitch,
        float scale, CallbackInfo ci) {
        if (!(entity instanceof EntityPlayer)) return;
        EntityPlayer player = (EntityPlayer) entity;
        ModelBiped biped = (ModelBiped) (Object) this;
        if (!FantasyCatRenderer.replaces(player, biped)) return;
        // GuiInventory keeps the previous world body yaw. Drop whole turns before FantasyPose clamps the head.
        biped.setRotationAngles(swing, amount, age, MathHelper.wrapAngleTo180_float(yaw), pitch, scale, player);
        FantasyCatRenderer.draw(player, biped, scale);
        ci.cancel();
    }
}
