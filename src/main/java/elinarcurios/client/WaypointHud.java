package elinarcurios.client;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.INetHandler;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import elinarcurios.ElinarCurios;
import elinarcurios.client.HoneycombLayout.Point;
import elinarcurios.client.HoneycombLayout.Slot;
import elinarcurios.client.HoneycombLayout.Sphere;
import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;
import elinarcurios.waypoint.WaypointBook;
import elinarcurios.waypoint.WaypointBook.Node;
import elinarcurios.waypoint.WaypointPacket;
import elinarcurios.waypoint.WaypointPacket.Op;

public final class WaypointHud {

    static final WaypointHud INSTANCE = new WaypointHud();
    final WaypointBook book = new WaypointBook("client");

    private enum Phase {
        IDLE,
        SCAN,
        LOCKED
    }

    private Phase phase = Phase.IDLE;
    private INetHandler connection;
    private WorldClient world;
    private boolean ready, down, active, projected;
    private int dimension, range, retry, requestToken, travelToken, travelWait;
    private double scanFraction = .176, lockYaw, lockPitch, pitchOverflow;
    private double cx, cy, sense;
    private int sphereDiameter = 100, tileSize = 100;
    private Sphere sphere;
    private boolean idleMarkers, keepLockTarget;
    private HoneycombStyle style = HoneycombStyle.CYAN;
    private int transparency;
    private int guiScale, focusedId = -1;
    private long focusedSince;
    private int page;
    private Slot target;
    private final WaypointIcons icons = new WaypointIcons();
    private final HoneycombLayout layout = new HoneycombLayout();
    private final List<Point> points = new ArrayList<>(), captured = new ArrayList<>();
    private List<Slot> slots = layout.slots;
    private final FloatBuffer model = BufferUtils.createFloatBuffer(16), projection = BufferUtils.createFloatBuffer(16);
    private final double[] clip = new double[16];
    private double originX, originY, originZ;
    private boolean eatLeftRelease, eatRightRelease;

    public static boolean dismissOnEscape() {
        if (INSTANCE.phase == Phase.IDLE) return false;
        INSTANCE.resetView();
        return true;
    }

    private void resetView() {
        phase = Phase.IDLE;
        target = null;
        layout.clear();
        slots = layout.slots;
        captured.clear();
        keepLockTarget = false;
        focusedId = -1;
        page = 0;
    }

    private void session(Minecraft mc) {
        if (connection != mc.getNetHandler()) {
            connection = mc.getNetHandler();
            book.readFromNBT(new net.minecraft.nbt.NBTTagCompound());
            ready = false;
            retry = travelToken = 0;
            resetView();
            points.clear();
            active = projected = false;
            eatLeftRelease = eatRightRelease = false;
        }
        if (world != mc.theWorld || mc.thePlayer != null && dimension != mc.thePlayer.dimension) {
            world = mc.theWorld;
            dimension = mc.thePlayer == null ? 0 : mc.thePlayer.dimension;
            projected = false;
            rebuildPoints();
        }
    }

    private void rebuildPoints() {
        resetView();
        points.clear();
        for (Node n : book.nodes.values()) if (!n.folder && n.dim == dimension) points.add(new Point(n.id));
    }

    void receive(Minecraft mc, WaypointPacket.Reply reply) {
        session(mc);
        // BEGIN_ADD also carries NBT, but that packet contains only the creation origin.
        if (reply.snapshot != null && reply.snapshot.hasKey("nodes", 9)
            && (!ready || reply.snapshot.getInteger("revision") >= book.revision)) {
            boolean changed = !ready || reply.snapshot.getInteger("revision") != book.revision;
            if (changed) {
                boolean scanning = phase == Phase.SCAN;
                book.readFromNBT(reply.snapshot);
                rebuildPoints();
                if (scanning) phase = Phase.SCAN;
            }
            ready = true;
        }
        if (travelToken != 0 && reply.token == travelToken) {
            travelToken = 0;
            if (!"arrived".equals(reply.status) && !reply.status.isEmpty())
                mc.thePlayer.addChatMessage(new ChatComponentTranslation("elinarcurios.wheel." + reply.status));
        }
    }

    private static boolean canInteract(Minecraft mc) {
        return mc.thePlayer != null && mc.thePlayer.isEntityAlive()
            && mc.currentScreen == null
            && mc.inGameHasFocus
            && !mc.gameSettings.hideGUI
            && !WaypointWorldPicker.INSTANCE.isPicking();
    }

    @SubscribeEvent
    public void gui(GuiOpenEvent event) {
        if (event.gui != null) resetView();
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        session(mc);
        int key = KeyBindings.honeycomb.getKeyCode();
        boolean pressed = key > 0 && key < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(key)
            || key >= -100 && key < 0 && key + 100 < Mouse.getButtonCount() && Mouse.isButtonDown(key + 100);
        boolean start = pressed && !down, release = !pressed && down;
        down = pressed;
        ItemStack bag = mc.thePlayer == null ? null : BagUtils.waypointBag(mc.thePlayer);
        active = bag != null && canInteract(mc);
        if (travelToken != 0 && --travelWait <= 0) travelToken = 0;
        if (!active) {
            if (phase != Phase.IDLE) resetView();
            return;
        }
        range = BagSettings.hudRange(BagSettings.getFloat(bag, BagSettings.HUD_RANGE));
        idleMarkers = BagSettings.getBoolean(bag, BagSettings.HUD_IDLE_MARKERS);
        sphereDiameter = (int) BagSettings.getFloat(bag, BagSettings.HUD_SPHERE_DIAMETER);
        tileSize = (int) BagSettings.getFloat(bag, BagSettings.HUD_TILE_SIZE);
        style = HoneycombStyle.get((int) BagSettings.getFloat(bag, BagSettings.HUD_COLOR));
        transparency = (int) BagSettings.getFloat(bag, BagSettings.HUD_TRANSPARENCY);
        if (!ready && --retry <= 0) {
            send(Op.HUD_SYNC, 0);
            retry = 100;
        }
        if (start && travelToken == 0) {
            resetView();
            phase = Phase.SCAN;
        }
        if (release && phase == Phase.SCAN) {
            layout.lock();
            if (slots.isEmpty()) resetView();
            else {
                phase = Phase.LOCKED;
                lockYaw = yaw(mc);
                lockPitch = pitch(mc);
                pitchOverflow = 0;
                keepLockTarget = target != null;
            }
        }
    }

    private void send(Op op, int id) {
        WaypointPacket packet = new WaypointPacket();
        packet.token = --requestToken;
        packet.op = op;
        packet.dim = dimension;
        packet.revision = book.revision;
        packet.id = id;
        if (op == Op.HUD_GO) {
            travelToken = packet.token;
            travelWait = 200;
        }
        ElinarCurios.networkWrapper.sendToServer(packet);
    }

    private static double yaw(Minecraft mc) {
        return mc.renderViewEntity.rotationYaw;
    }

    private static double pitch(Minecraft mc) {
        return mc.renderViewEntity.rotationPitch * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1);
    }

    private boolean pointingAtCell() {
        // Scan highlights the nearest cell even in a gap. Editing requires an actual hit.
        return target != null && target.underCrosshair();
    }

    private void editTarget(Minecraft mc) {
        if (!active || !ready
            || phase == Phase.IDLE
            || travelToken != 0
            || !pointingAtCell()
            || !canInteract(mc)
            || mc.theWorld != world
            || mc.thePlayer.dimension != dimension) return;
        Node point = book.nodes.get(target.point.id);
        if (point == null || point.folder || point.dim != dimension || BagUtils.waypointBag(mc.thePlayer) == null)
            return;
        GuiWaypointWheel.editFromHoneycomb(mc, point);
    }

    @SubscribeEvent
    public void keyInput(KeyInputEvent event) {
        int key = KeyBindings.honeycombEdit.getKeyCode();
        if (key > 0 && Keyboard.getEventKey() == key && Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent())
            editTarget(Minecraft.getMinecraft());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!event.buttonstate && (event.button == 0 && eatLeftRelease || event.button == 1 && eatRightRelease)) {
            if (event.button == 0) eatLeftRelease = false;
            else eatRightRelease = false;
            event.setCanceled(true);
            return;
        }
        if (!active || phase == Phase.IDLE || !canInteract(mc)) return;
        if (event.button >= 0 && event.buttonstate && KeyBindings.honeycombEdit.getKeyCode() == event.button - 100) {
            event.setCanceled(true);
            editTarget(mc);
            return;
        }
        // Vanilla clamps pitch at the poles. Let the remaining mouse motion reach the far rows
        // of a locked grid when a player scans straight up or down a shaft.
        if (phase == Phase.LOCKED && event.dy != 0 && Math.abs(mc.thePlayer.rotationPitch) >= 89.99) {
            double sensitivity = mc.gameSettings.mouseSensitivity * .6 + .2;
            double delta = event.dy * sensitivity
                * sensitivity
                * sensitivity
                * 1.2
                * (mc.gameSettings.invertMouse ? 1 : -1);
            if (delta * mc.thePlayer.rotationPitch > 0) {
                double sign = mc.gameSettings.thirdPersonView == 2 ? -1 : 1;
                pitchOverflow = Math.max(-180, Math.min(180, pitchOverflow + delta * sign));
            }
        }
        if (event.dwheel != 0) {
            event.setCanceled(true);
            int delta = Integer.signum(event.dwheel);
            if (phase == Phase.SCAN) {
                scanFraction = Math.max(.055, Math.min(.36, scanFraction + .015 * delta));
            } else if (layout.ordered.size() > HoneycombLayout.PAGE_SIZE) {
                page = Math.floorMod(page - delta, pageCount());
                slots = layout.lockedPage(page, System.nanoTime());
                lockYaw = yaw(mc);
                lockPitch = pitch(mc);
                pitchOverflow = 0;
                target = null;
                keepLockTarget = false;
            }
        }
        if ((event.button != 0 && event.button != 1) || !event.buttonstate) return;
        event.setCanceled(true);
        eatLeftRelease |= event.button == 0;
        eatRightRelease |= event.button == 1;
        if (event.button == 0 && target != null && travelToken == 0 && mc.thePlayer.dimension == dimension)
            send(Op.HUD_GO, target.point.id);
        resetView();
    }

    // Capture the real world camera before Forge switches to the orthographic HUD.
    // Ignore far-plane Z clipping: saved coordinates do not require the target chunk to be loaded.
    @SubscribeEvent
    public void camera(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        projected = false;
        if (!active || points.isEmpty() || world != mc.theWorld || mc.renderViewEntity == null) return;
        if (phase == Phase.IDLE && !idleMarkers) return;
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, model);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projection);
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                double sum = 0;
                for (int k = 0; k < 4; k++) sum += projection.get(k * 4 + row) * model.get(col * 4 + k);
                clip[col * 4 + row] = sum;
            }
        }
        Entity eye = mc.renderViewEntity;
        originX = eye.lastTickPosX + (eye.posX - eye.lastTickPosX) * event.partialTicks;
        originY = eye.lastTickPosY + (eye.posY - eye.lastTickPosY) * event.partialTicks;
        originZ = eye.lastTickPosZ + (eye.posZ - eye.lastTickPosZ) * event.partialTicks;
        projected = true;
    }

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || !active || !projected) return;
        if (phase == Phase.IDLE && !idleMarkers) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!canInteract(mc) || world != mc.theWorld || mc.thePlayer.dimension != dimension) return;
        cx = event.resolution.getScaledWidth_double() * .5;
        cy = event.resolution.getScaledHeight_double() * .5;
        guiScale = event.resolution.getScaleFactor();
        sense = 2 * cy * scanFraction;
        // The live projection belongs to world markers. Sprinting or drawing a bow must not
        // shift a locked selection under a stationary crosshair.
        sphere = new Sphere(cx, cy, mc.gameSettings.fovSetting, sphereDiameter, tileSize);
        long now = System.nanoTime();
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(cx, cy, 0);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (phase != Phase.LOCKED) {
                beacons(mc);
                if (phase == Phase.SCAN) layout.scan(captured, now);
            } else {
                // Membership and layout stay locked, but the world ends of the tethers follow the camera.
                for (Slot slot : slots) projectMarker(slot.point, book.nodes.get(slot.point.id));
            }
            if (phase == Phase.SCAN) circle();
            if (phase != Phase.IDLE) cells(mc, now);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void projectMarker(Point p, Node n) {
        double x = n.x - originX, y = n.y - originY, z = n.z - originZ;
        double w = clip[3] * x + clip[7] * y + clip[11] * z + clip[15];
        p.inFront = w > .02;
        if (p.inFront) {
            p.markerX = cx * (clip[0] * x + clip[4] * y + clip[8] * z + clip[12]) / w;
            p.markerY = -cy * (clip[1] * x + clip[5] * y + clip[9] * z + clip[13]) / w;
        }
    }

    private void beacons(Minecraft mc) {
        captured.clear();
        double cutoff = (double) range * range;
        GL11.glColor4f(.38f, .9f, 1, .8f);
        GL11.glBegin(GL11.GL_QUADS);
        for (Point p : points) {
            Node n = book.nodes.get(p.id);
            p.distance2 = mc.thePlayer.getDistanceSq(n.x, n.y, n.z);
            if (p.distance2 > cutoff) {
                p.inFront = false;
                continue;
            }
            projectMarker(p, n);
            if (!p.inFront) continue;
            if (Math.abs(p.markerX) > cx || Math.abs(p.markerY) > cy) continue;
            if (phase == Phase.SCAN) {
                // Keep tracking the last tile while it fades just outside the scan circle.
                sphere.locate(p);
                double captureRadius = p.visible ? sense + Math.max(1, cy * .012) : sense;
                if (p.markerX * p.markerX + p.markerY * p.markerY <= captureRadius * captureRadius) captured.add(p);
            }
            marker(p);
        }
        GL11.glEnd();
    }

    private int pageCount() {
        return (layout.ordered.size() + HoneycombLayout.PAGE_SIZE - 1) / HoneycombLayout.PAGE_SIZE;
    }

    private void circle() {
        GL11.glColor4f(.25f, .85f, .94f, .65f);
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            GL11.glVertex2d(sense * Math.cos(a), sense * Math.sin(a));
        }
        GL11.glEnd();
    }

    private void cells(Minecraft mc, long now) {
        boolean locked = phase == Phase.LOCKED;
        double dx = locked ? Math.toRadians(MathHelper.wrapAngleTo180_double(yaw(mc) - lockYaw)) : 0;
        double dy = locked ? Math.toRadians(pitch(mc) - lockPitch + pitchOverflow) : 0;
        sphere.turn(dx, dy);
        // Keep the last scan selection until the view moves half a GUI pixel.
        if (keepLockTarget && Math.hypot(dx, dy) * sphere.focal > .5) keepLockTarget = false;
        int bottom = HoneycombLayout.footerY(cy);
        for (Slot s : slots) s.project(sphere, page == 0 ? layout.offsetX : 0, page == 0 ? layout.offsetY : 0, now);
        if (!keepLockTarget || target == null || !target.onScreen)
            target = HoneycombLayout.pick(slots, target, sphere.focal * sphere.pitch / sphere.radius, !locked);
        int focus = target == null ? -1 : target.point.id;
        if (focus != focusedId) {
            focusedId = focus;
            focusedSince = now;
        }
        // Composite the tile fill over the world tethers, then draw labels and icons on top.
        drawTethers();
        style.draw(slots, target, transparency);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
        for (Slot s : slots) if (s != target) drawContents(mc, s, now);
        if (target != null) drawContents(mc, target, now);
        // The HUD is drawn after vanilla's crosshair. Leave a reticle over the selected cell.
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, .95f);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2d(-4, 0);
        GL11.glVertex2d(-1, 0);
        GL11.glVertex2d(1, 0);
        GL11.glVertex2d(4, 0);
        GL11.glVertex2d(0, -4);
        GL11.glVertex2d(0, -1);
        GL11.glVertex2d(0, 1);
        GL11.glVertex2d(0, 4);
        GL11.glEnd();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        String label = null;
        if (target != null) {
            Node n = book.nodes.get(target.point.id);
            label = n.name + "  " + Math.round(Math.sqrt(mc.thePlayer.getDistanceSq(n.x, n.y, n.z))) + " m";
            int editKey = KeyBindings.honeycombEdit.getKeyCode();
            if (editKey != Keyboard.KEY_NONE && pointingAtCell())
                label += "   " + I18n.format("elinarcurios.hud.edit", GameSettings.getKeyDisplayString(editKey));
        }
        String hint = I18n.format("elinarcurios.hud." + (locked ? "pick" : "scan"));
        if (locked && pageCount() > 1) hint += "   " + I18n.format("elinarcurios.hud.pages", page + 1, pageCount());
        // A panned grid can extend behind the travel instructions.
        int labelWidth = label == null ? 0 : mc.fontRenderer.getStringWidth(label);
        int hintWidth = mc.fontRenderer.getStringWidth(hint);
        int halfWidth = (Math.max(labelWidth, hintWidth) + 1) / 2 + 5;
        Gui.drawRect(-halfWidth, (label == null ? bottom + 11 : bottom) - 3, halfWidth, bottom + 22, 0xFF08151E);
        if (label != null) mc.fontRenderer.drawStringWithShadow(label, -labelWidth / 2, bottom, 0xffffd985);
        mc.fontRenderer.drawStringWithShadow(hint, -hintWidth / 2, bottom + 11, 0xffa9e5ed);
    }

    private void drawTethers() {
        GL11.glColor4f(.45f, .82f, .9f, .38f);
        GL11.glBegin(GL11.GL_LINES);
        for (Slot s : slots) {
            if (s != target && s.onScreen && s.point.inFront) tether(s);
        }
        if (target != null && target.point.inFront) {
            GL11.glColor4f(1, .8f, .36f, .85f);
            tether(target);
        }
        GL11.glEnd();
        // SCAN already drew each world marker in beacons().
        if (phase == Phase.SCAN) return;
        GL11.glColor4f(.38f, .9f, 1, .8f);
        GL11.glBegin(GL11.GL_QUADS);
        for (Slot s : slots) if (s.point.inFront) marker(s.point);
        GL11.glEnd();
    }

    private void marker(Point p) {
        double r = Math.max(1.4, Math.min(3, cy * .011));
        GL11.glVertex2d(p.markerX, p.markerY - r);
        GL11.glVertex2d(p.markerX + r, p.markerY);
        GL11.glVertex2d(p.markerX, p.markerY + r);
        GL11.glVertex2d(p.markerX - r, p.markerY);
    }

    private static void tether(Slot slot) {
        GL11.glVertex2d(slot.point.markerX, slot.point.markerY);
        GL11.glVertex2d(slot.x, slot.y);
    }

    private void drawContents(Minecraft mc, Slot s, long now) {
        if (!s.onScreen || s.opacity < .2) return;
        Node n = book.nodes.get(s.point.id);
        double width = s.span(0);
        double height = 2 * s.size;
        double top = s.y;
        double band = Math.min(mc.fontRenderer.FONT_HEIGHT + 1, height * .25);
        int room = (int) Math.floor(Math.min(width, s.span(band)) - 2);
        boolean caption = s.size >= 8 && height >= 16 && room >= 14;
        // With a caption the upper icon corners must fit inside the inscribed circle.
        int icon = (int) (caption ? (s.size * Math.sqrt(3) - 2) / Math.sqrt(5) : s.size);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(s.x, s.y, 0);
            if (icon < 3) {
                // The atlas needs at least three GUI units. Scale down a centered quad on
                // small screens at the widest FOV instead of leaving a blank hexagon.
                icon = 4;
                GL11.glScaled(s.size / icon, s.size / icon, 1);
            }
            icons.entryIcon(n.icon, n.itemIcon, 0, caption ? -icon / 2 - 1 : 0, icon);
        } finally {
            GL11.glPopMatrix();
        }
        if (caption) drawName(mc.fontRenderer, s, n.name, room, top, band, now);
    }

    private void drawName(FontRenderer font, Slot s, String name, int room, double top, double band, long now) {
        if (s.labelWidth < 0) {
            int end = name.offsetByCodePoints(0, Math.min(4, name.codePointCount(0, name.length())));
            s.fourGlyphWidth = Math.max(4 * font.getCharWidth('传'), font.getStringWidth(name.substring(0, end)));
            s.nameWidth = font.getStringWidth(name);
        }
        // Reserve one font pixel for the shadow. Fit four actual glyphs even with a custom Unicode font.
        double scale = Math.min(band / (font.FONT_HEIGHT + 1), (double) room / (s.fourGlyphWidth + 1));
        int capacity = (int) Math.floor(room / scale + 1e-6) - 1;
        if (s.labelWidth != capacity) {
            s.label = font.trimStringToWidth(name, capacity);
            s.labelWidth = capacity;
        }
        boolean scroll = s == target && s.nameWidth > capacity;
        String text = scroll ? name : s.label;
        double left = scroll ? s.x - room * .5 : s.x - font.getStringWidth(text) * scale * .5;
        if (scroll) {
            int x0 = (int) Math.ceil((cx + left) * guiScale);
            int x1 = (int) Math.floor((cx + left + room) * guiScale);
            GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x0, 0, x1 - x0, (int) Math.ceil(2 * cy * guiScale));
            left -= scale * scrollOffset(s.nameWidth - capacity, now - focusedSince);
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(left, top, 0);
            GL11.glScaled(scale, scale, 1);
            font.drawStringWithShadow(text, 0, 0, 0xffd8eef3);
        } finally {
            GL11.glPopMatrix();
            if (scroll) GL11.glPopAttrib();
        }
    }

    private static double scrollOffset(int overflow, long elapsed) {
        double speed = 18, pause = .75;
        double cycle = overflow / speed + 2 * pause;
        double seconds = elapsed / 1_000_000_000.0 % cycle;
        return Math.max(0, Math.min(overflow, (seconds - pause) * speed));
    }

}
