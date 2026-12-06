package elinarcurios.client;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.client.model.ModelBackpack;
import elinarcurios.util.BagUtils;
import elinarcurios.item.ItemLatexCatSuit;

/** Renders the Infinite Backpack whenever it is equipped in the back slot. */
@SideOnly(Side.CLIENT)
public class BackRenderHandler {

    private static final ModelBackpack MODEL = new ModelBackpack();

    @SubscribeEvent
    public void playerSpecialsRendering(final RenderPlayerEvent.Specials.Pre event) {
        final EntityPlayer player = event.entityPlayer;
        if (BagUtils.getWornInfiniteBackpack(player) == null) return;

        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            if (player.isInvisible()) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.15F);
                GL11.glDepthMask(false);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
            ItemStack chest = player.getCurrentArmor(2);
            MODEL.renderWorn(
                event.renderer.modelBipedMain.bipedBody,
                0.0625F,
                player.worldObj.getTotalWorldTime(),
                chest != null || player.getCurrentArmor(3) != null,
                chest != null && chest.getItem() instanceof ItemLatexCatSuit);
        } finally {
            GL11.glPopAttrib();
        }
    }
}
