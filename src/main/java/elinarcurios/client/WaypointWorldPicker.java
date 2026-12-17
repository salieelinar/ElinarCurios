package elinarcurios.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import elinarcurios.ElinarCurios;
import elinarcurios.gui.GuiInfiniteBackpack;
import elinarcurios.network.AeBackpackPacket;
import elinarcurios.waypoint.WaypointItemIcon;

public final class WaypointWorldPicker {

    public static final WaypointWorldPicker INSTANCE = new WaypointWorldPicker();
    private static final int PICK_DISTANCE = AeBackpackPacket.REACH;
    private GuiInfiniteBackpack binding;
    private GuiWaypointWheel editor;
    private WorldClient world;
    private boolean unavailable;
    private float previewPartialTicks;

    void begin(Minecraft mc, GuiWaypointWheel screen) {
        mc.displayGuiScreen(null);
        if (mc.currentScreen == null && mc.theWorld != null) {
            editor = screen;
            world = mc.theWorld;
            unavailable = false;
            previewPartialTicks = 1;
        }
    }

    // Hide the GUI without closing the live container. Restore the very same page and window ID.
    public void beginBinding(Minecraft mc, GuiInfiniteBackpack screen) {
        if (mc.currentScreen != screen || mc.theWorld == null) return;
        binding = screen;
        world = mc.theWorld;
        previewPartialTicks = 1;
        mc.displayGuiScreen(null);
        if (mc.currentScreen != null) clear();
    }

    public boolean isBinding(GuiInfiniteBackpack screen) {
        return binding == screen;
    }

    boolean isPicking() {
        return editor != null || binding != null;
    }

    public boolean cancelBinding(Minecraft mc) {
        if (binding == null) return false;
        finishBinding(mc, false);
        return true;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (binding == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != world || mc.thePlayer == null || mc.thePlayer.openContainer != binding.inventorySlots)
            clear();
    }

    private void finishBinding(Minecraft mc, boolean select) {
        GuiInfiniteBackpack screen = binding;
        MovingObjectPosition hit = select ? target(mc, previewPartialTicks) : null;
        clear();
        if (mc.thePlayer == null || !mc.thePlayer.isEntityAlive()
            || mc.thePlayer.openContainer != screen.inventorySlots) return;
        mc.displayGuiScreen(screen);
        if (select && mc.currentScreen == screen) {
            if (hit == null) screen.showAeFeedback("unknown");
            else ElinarCurios.networkWrapper.sendToServer(AeBackpackPacket.bind(screen.inventorySlots.windowId, hit));
        }
    }

    private void clear() {
        binding = null;
        editor = null;
        world = null;
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload event) {
        if (event.world == world) clear();
    }

    @SubscribeEvent
    public void openGui(GuiOpenEvent event) {
        if (!isPicking() || event.gui == null) return;
        if (event.gui instanceof GuiIngameMenu && Display.isActive() && escapePressed()) return;
        GuiInfiniteBackpack suspended = binding;
        clear();
        Minecraft mc = Minecraft.getMinecraft();
        if (suspended != null && mc.thePlayer != null && mc.thePlayer.openContainer == suspended.inventorySlots) {
            mc.thePlayer.closeScreen();
        }
    }

    private static boolean escapePressed() {
        return Keyboard.getEventKey() == Keyboard.KEY_ESCAPE && Keyboard.getEventKeyState();
    }

    @SubscribeEvent
    public void keyInput(KeyInputEvent event) {
        if (editor == null || !escapePressed()) return;
        // Vanilla pauses single-player audio after opening the menu. Close it during the same key event to resume it.
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof GuiIngameMenu) mc.displayGuiScreen(null);
        clear();
    }

    private MovingObjectPosition target(Minecraft mc, float partial) {
        if (mc.renderViewEntity == null || mc.theWorld != world
            || mc.thePlayer == null
            || mc.thePlayer.isDead
            || mc.currentScreen != null) return null;
        Vec3 eye = mc.renderViewEntity.getPosition(partial);
        Vec3 look = mc.renderViewEntity.getLook(partial);
        // Vanilla can miss a face exactly at the ray endpoint. Trace slightly beyond it
        // and enforce the actual distance to the first hit, keeping the original eye position.
        double reach = PICK_DISTANCE + .01;
        Vec3 end = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        MovingObjectPosition hit;
        try {
            hit = world.rayTraceBlocks(eye.addVector(0, 0, 0), end, true);
        } catch (RuntimeException | LinkageError | AssertionError ignored) {
            return null;
        }
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || hit.hitVec == null)
            return null;
        return eye.squareDistanceTo(hit.hitVec) <= PICK_DISTANCE * PICK_DISTANCE ? hit : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(MouseEvent event) {
        if (binding != null) {
            // Keep the held bag selected and never attack/use a block while picking.
            if (event.button >= 0 || event.dwheel != 0) event.setCanceled(true);
            if (event.buttonstate && (event.button == 0 || event.button == 1))
                finishBinding(Minecraft.getMinecraft(), event.button == 0);
            return;
        }
        if (editor == null || (event.button != 0 && event.button != 1)) return;
        event.setCanceled(true);
        if (!event.buttonstate) return;
        Minecraft mc = Minecraft.getMinecraft();
        GuiWaypointWheel screen = editor;
        if (event.button == 0) {
            // Use the displayed camera interpolation even when moving across a block edge.
            MovingObjectPosition hit = target(mc, previewPartialTicks);
            if (hit == null) return;
            Block block = world.getBlock(hit.blockX, hit.blockY, hit.blockZ);
            WaypointItemIcon icon = null;
            try {
                icon = WaypointItemIcon
                    .fromStack(block.getPickBlock(hit, world, hit.blockX, hit.blockY, hit.blockZ, mc.thePlayer));
            } catch (RuntimeException | LinkageError | AssertionError ignored) {
                // Some modded blocks only implement picking for specific tile states.
            }
            if (icon == null) {
                try {
                    IIcon face = block.getIcon(world, hit.blockX, hit.blockY, hit.blockZ, hit.sideHit);
                    if (face != null) icon = WaypointItemIcon
                        .fromFace(face.getIconName(), block.colorMultiplier(world, hit.blockX, hit.blockY, hit.blockZ));
                } catch (RuntimeException | LinkageError | AssertionError ignored) {
                    // This block supplies neither a usable pick stack nor a face sprite.
                }
            }
            if (icon == null) {
                unavailable = true;
                return;
            }
            screen.chooseItem(icon);
        }
        clear();
        mc.displayGuiScreen(screen);
    }

    @SubscribeEvent
    public void hint(RenderGameOverlayEvent.Text event) {
        if (binding != null) event.left.add(I18n.format("elinarcurios.ae.pick", PICK_DISTANCE));
        if (editor != null) event.left
            .add(I18n.format("elinarcurios.wheel." + (unavailable ? "noBlockIcon" : "pickHint"), PICK_DISTANCE));
    }

    @SubscribeEvent
    public void highlight(RenderWorldLastEvent event) {
        if (!isPicking()) return;
        Minecraft mc = Minecraft.getMinecraft();
        float partial = event.partialTicks;
        previewPartialTicks = partial;
        MovingObjectPosition hit = target(mc, partial);
        if (hit == null) return;
        int x = hit.blockX, y = hit.blockY, z = hit.blockZ;
        Block block = world.getBlock(x, y, z);
        AxisAlignedBB bounds = null;
        try {
            block.setBlockBoundsBasedOnState(world, x, y, z);
            bounds = block.getSelectedBoundingBoxFromPool(world, x, y, z);
        } catch (RuntimeException | LinkageError | AssertionError ignored) {
            // Render a full-block outline when a custom selection box is unavailable.
        }
        if (bounds == null) bounds = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        EntityLivingBase camera = mc.renderViewEntity;
        double cx = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
        double cy = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
        double cz = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDepthMask(false);
            GL11.glColor4f(.30f, 1f, .74f, 1f);
            GL11.glLineWidth(3f);
            RenderGlobal.drawOutlinedBoundingBox(
                bounds.expand(.003, .003, .003)
                    .getOffsetBoundingBox(-cx, -cy, -cz),
                -1);
        } finally {
            GL11.glPopAttrib();
        }
    }
}
