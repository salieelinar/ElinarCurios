package elinarcurios.client;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.INetHandler;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.client.model.FantasyCatRenderer;
import elinarcurios.client.model.ModelBackpack;
import elinarcurios.util.BagUtils;
import elinarcurios.util.CatAppearance;

/** Renders the Infinite Backpack whenever it is equipped in the back slot. */
@SideOnly(Side.CLIENT)
public class BackRenderHandler {

    private static final ModelBackpack MODEL = new ModelBackpack();

    // Tracking can precede entity creation. Entity IDs are scoped to the connection.
    private static final Map<INetHandler, Map<Integer, Integer>> tracked = new WeakHashMap<>();

    static synchronized void updateAppearance(INetHandler connection, int entityId, int appearance) {
        if (CatAppearance.worn(appearance)) {
            tracked.computeIfAbsent(connection, ignored -> new HashMap<>())
                .put(entityId, appearance);
        } else {
            Map<Integer, Integer> entries = tracked.get(connection);
            if (entries != null) entries.remove(entityId);
        }
    }

    public static synchronized int appearance(EntityPlayer player) {
        Minecraft mc = Minecraft.getMinecraft();
        if (player == mc.thePlayer) return CatAppearance.of(BagUtils.getWornInfiniteBackpack(player));
        Map<Integer, Integer> entries = tracked.get(mc.getNetHandler());
        return entries == null ? 0 : entries.getOrDefault(player.getEntityId(), 0);
    }

    @SubscribeEvent
    public void armor(RenderPlayerEvent.SetArmorModel event) {
        // The complete rig already drew all four pieces in the main player pass.
        if (FantasyCatRenderer.active(event.entityPlayer)) event.result = 0;
    }

    @SubscribeEvent
    public void playerSpecialsRendering(final RenderPlayerEvent.Specials.Pre event) {
        final EntityPlayer player = event.entityPlayer;
        if (FantasyCatRenderer.active(player)) {
            event.renderCape = false;
            return;
        }
        if (!CatAppearance.worn(appearance(player))) return;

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
                chest != null || player.getCurrentArmor(3) != null);
        } finally {
            GL11.glPopAttrib();
        }
    }
}
