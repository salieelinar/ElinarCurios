package elinarcurios.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.IItemRenderer.ItemRendererHelper;

import org.lwjgl.opengl.GL11;

import elinarcurios.client.model.ModelElinarWand;
import thaumcraft.api.wands.ItemFocusBasic;
import thaumcraft.client.lib.UtilsFX;
import thaumcraft.common.items.wands.ItemWandCasting;

/**
 * Positions the long Celestial Wand and pivots casting animations around its grip.
 */
public final class ElinarWandRenderer implements IItemRenderer {

    // Two thirds of the extra length goes above the grip, one third below it.
    private static final float GRIP = 24 / 16F;
    private static final float ICON_SCALE = 1.875F / ModelElinarWand.LENGTH;
    private final ModelElinarWand model = new ModelElinarWand();

    @Override
    public boolean handleRenderType(final ItemStack item, final ItemRenderType type) {
        return true;
    }

    @Override
    public boolean shouldUseRenderHelper(final ItemRenderType type, final ItemStack item,
        final ItemRendererHelper helper) {
        return helper != ItemRendererHelper.BLOCK_3D;
    }

    @Override
    public void renderItem(final ItemRenderType type, final ItemStack item, final Object... data) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (item == null || !(item.getItem() instanceof ItemWandCasting)) return;

        final ItemWandCasting wand = (ItemWandCasting) item.getItem();
        final ItemStack focusStack = wand.getFocusItem(item);
        final float pt = UtilsFX.getTimer(mc).renderPartialTicks;

        EntityLivingBase wielder = null;
        if (type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            wielder = (EntityLivingBase) data[1];
        }

        GL11.glPushMatrix();
        if (type == ItemRenderType.INVENTORY || (type == ItemRenderType.ENTITY && RenderItem.renderInFrame)) {
            if (type == ItemRenderType.INVENTORY) GL11.glRotatef(66.0F, 0.0F, 0.0F, 1.0F);
            GL11.glScalef(ICON_SCALE, ICON_SCALE, ICON_SCALE);
            GL11.glTranslatef(0, ModelElinarWand.CENTER, 0);
        } else if (type == ItemRenderType.ENTITY) {
            GL11.glTranslatef(0, ModelElinarWand.CENTER + ModelElinarWand.LENGTH / 2, 0);
        } else {
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            if (type == ItemRenderType.EQUIPPED_FIRST_PERSON) GL11.glScalef(1, 1.1F, 1);
        }

        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        if (wielder instanceof EntityPlayer && ((EntityPlayer) wielder).getItemInUse() != null) {
            float t = ((EntityPlayer) wielder).getItemInUseDuration() + pt;
            if (t > 3.0F) t = 3.0F;

            if (type != ItemRenderType.EQUIPPED_FIRST_PERSON) {
                GL11.glRotatef(33.0F, 0.0F, 0.0F, 1.0F);
            } else {
                GL11.glRotatef(10.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(10.0F, 0.0F, 0.0F, 1.0F);
            }
            GL11.glRotatef(60.0F * (t / 3.0F), -1.0F, 0.0F, 0.0F);
            if (wand.animation != ItemFocusBasic.WandFocusAnimation.WAVE
                && (wand.getFocus(item) == null || wand.getFocus(item)
                    .getAnimation(focusStack) != ItemFocusBasic.WandFocusAnimation.WAVE)) {
                if (wand.getFocus(item) != null && wand.getFocus(item)
                    .getAnimation(focusStack) == ItemFocusBasic.WandFocusAnimation.CHARGE) {
                    float wave = MathHelper.sin((((EntityPlayer) wielder).getItemInUseDuration() + pt) / 0.8F) * 1.0F;
                    GL11.glRotatef(wave, 0.0F, 0.0F, 1.0F);
                    wave = MathHelper.sin((((EntityPlayer) wielder).getItemInUseDuration() + pt) / 0.7F) * 1.0F;
                    GL11.glRotatef(wave, 1.0F, 0.0F, 0.0F);
                }
            } else {
                float wave = MathHelper.sin((((EntityPlayer) wielder).getItemInUseDuration() + pt) / 10.0F) * 10.0F;
                GL11.glRotatef(wave, 0.0F, 0.0F, 1.0F);
                wave = MathHelper.sin((((EntityPlayer) wielder).getItemInUseDuration() + pt) / 15.0F) * 10.0F;
                GL11.glRotatef(wave, 1.0F, 0.0F, 0.0F);
            }
        }
        if (type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON)
            GL11.glTranslatef(0, -GRIP, 0);

        final float lightX = OpenGlHelper.lastBrightnessX;
        final float lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1, 1, 1, 1);
            this.model.render(item, pt);
        } finally {
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
        }
    }
}
