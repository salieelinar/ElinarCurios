package elinarcurios.mixin;

import java.nio.DoubleBuffer;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import elinarcurios.client.model.ModelCatSuit;
import elinarcurios.item.ItemLatexCatSuit;

/** Mask just the player's skin pass; leave armor, held-item transforms and other players untouched. */
@Mixin(ModelBiped.class)
public abstract class MixinLatexSuitPlayerSkin {

    @Unique
    private static final DoubleBuffer elinarcurios$plane = BufferUtils.createDoubleBuffer(4);

    @Redirect(
        method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelRenderer;render(F)V"))
    private void elinarcurios$coveredSkin(ModelRenderer part, float scale, Entity entity, float swing, float amount,
        float time, float yaw, float pitch, float renderScale) {
        if (!ModelCatSuit.hasLatexModel() || !(entity instanceof EntityPlayer)) {
            part.render(scale);
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        Render renderer = RenderManager.instance.getEntityRenderObject(player);
        if (!(renderer instanceof RenderPlayer) || ((RenderPlayer) renderer).modelBipedMain != (Object) this) {
            part.render(scale);
            return;
        }
        ModelBiped skin = ((RenderPlayer) renderer).modelBipedMain;
        boolean jacket = elinarcurios$wears(player, 2);
        boolean legs = elinarcurios$wears(player, 1);
        boolean boots = elinarcurios$wears(player, 0);
        if (part == skin.bipedHeadwear && elinarcurios$wears(player, 3)) return;
        if ((part == skin.bipedRightArm || part == skin.bipedLeftArm) && jacket) return;
        boolean upper;
        boolean lower;
        double cut;
        if (part == skin.bipedBody) {
            upper = jacket;
            lower = legs;
            cut = (1.409 - .976) * 12 / .589;
        } else if (part == skin.bipedLeftLeg || part == skin.bipedRightLeg) {
            upper = legs;
            lower = boots;
            cut = 12 - .49 * 12 / .82;
        } else {
            part.render(scale);
            return;
        }
        if (upper && lower) return;
        if (!upper && !lower) {
            part.render(scale);
            return;
        }
        // Define the cut in the rotating joint's local coordinates, then draw the original skin UVs.
        double sign = upper ? 1 : -1;
        elinarcurios$plane.clear();
        elinarcurios$plane.put(0)
            .put(sign)
            .put(0)
            .put(-sign * cut * scale)
            .flip();
        GL11.glPushAttrib(GL11.GL_TRANSFORM_BIT | GL11.GL_ENABLE_BIT);
        try {
            GL11.glPushMatrix();
            try {
                part.postRender(scale);
                GL11.glClipPlane(GL11.GL_CLIP_PLANE0, elinarcurios$plane);
            } finally {
                GL11.glPopMatrix();
            }
            GL11.glEnable(GL11.GL_CLIP_PLANE0);
            part.render(scale);
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Unique
    private static boolean elinarcurios$wears(EntityPlayer player, int index) {
        ItemStack stack = player.inventory.armorInventory[index];
        return stack != null && stack.getItem() instanceof ItemLatexCatSuit;
    }
}
