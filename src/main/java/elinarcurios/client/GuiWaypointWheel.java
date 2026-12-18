package elinarcurios.client;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import elinarcurios.ElinarCurios;
import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;
import elinarcurios.util.DimensionNames;
import elinarcurios.waypoint.WaypointBook;
import elinarcurios.waypoint.WaypointBook.Node;
import elinarcurios.waypoint.WaypointItemIcon;
import elinarcurios.waypoint.WaypointPacket;
import elinarcurios.waypoint.WaypointPacket.Op;
import elinarcurios.waypoint.WaypointServer;

public final class GuiWaypointWheel extends GuiScreen {

    private enum Page {
        ROOT,
        CHOICE,
        DIMS,
        SLOTS,
        ACTIONS
    }

    private enum Part {
        BODY,
        EDIT,
        MOVE,
        DELETE
    }

    private static final int SPARK = 224, PLUS = 225, PENCIL = 226, TRASH = 227, MOVE = 228, PIN = 229;
    private static final int[] MODE_ICONS = { SPARK, PLUS, PENCIL };
    private static final String[] MODE_LABELS = { "go", "new", "edit" };
    private static final int AQUA = 0x22d3ee, GOLD = 0xfbbf24, PURPLE = 0xc084fc, GREEN = 0x34d399, BLUE = 0x38bdf8,
        RED = 0xfb7185, SLATE = 0x64748b;
    private static final int[] OUTER = { 23, 22, 21, 20, 19, 18, 17, 9, 10, 11, 12, 13, 14, 15 };
    private boolean clickToPlace;
    private static final int ICON_COLUMNS = 10, ICONS_PER_PAGE = 60, CELL_WIDTH = 24, CELL_HEIGHT = 20;
    private int iconPage, firstIconRow, thumbGrab = -1;
    private boolean inventoryPalette;
    private final int[] creationPosition = new int[3];
    private WaypointItemIcon itemIcon;
    private WaypointColorPicker colorPicker;
    private final WaypointIcons icons = new WaypointIcons();
    private int pinTarget = -1;
    private static int nextToken;
    private final int token = ++nextToken;
    private final WaypointBook book = WaypointHud.INSTANCE.book;
    private final List<Integer> dimensions = new ArrayList<>();
    private Page page = Page.ROOT;
    private Op mode = Op.GO, form;
    private boolean ready, waiting, fromPicker, canUndo;
    private boolean directEdit, ignoreOpeningRepeats;
    private Op pendingAction;
    private int dim, parent, sheet, selectedSlot, selectedId, icon, dragId, heldSlot = -1;
    private Integer pinDrag;
    private int dragHover = -99;
    private long hoverSince;
    private Node[] slots = new Node[24];
    private String status = "";
    private GuiTextField[] fields = new GuiTextField[0];
    private final WheelTile[][] tiles = new WheelTile[24][Part.values().length];
    private final FloatBuffer tiltMatrix = BufferUtils.createFloatBuffer(16);
    private double tiltX, tiltY;
    private long tiltTime;

    private static String tr(String key, Object... args) {
        return I18n.format("elinarcurios.wheel." + key, args);
    }

    public static void open(Minecraft mc) {
        if (mc.thePlayer == null || !mc.inGameHasFocus || mc.currentScreen != null) return;
        if (!WaypointServer.hasBag(mc.thePlayer)) {
            mc.thePlayer.addChatMessage(new ChatComponentTranslation("elinarcurios.wheel.bag"));
            return;
        }
        GuiWaypointWheel gui = new GuiWaypointWheel();
        mc.displayGuiScreen(gui);
        gui.send(gui.request(Op.OPEN));
    }

    static void editFromHoneycomb(Minecraft mc, Node point) {
        // The HUD already has the book and revision. Save through the normal, revision-checked editor.
        GuiWaypointWheel gui = new GuiWaypointWheel();
        mc.displayGuiScreen(gui);
        if (mc.currentScreen != gui) return;
        gui.ready = true;
        gui.directEdit = true;
        gui.ignoreOpeningRepeats = true;
        gui.mode = Op.EDIT;
        gui.enter(point.dim, point.parent);
        gui.openForm(Op.EDIT, point, point.slot);
    }

    public void receive(WaypointPacket.Reply reply) {
        if (reply.token != token) return;
        waiting = false;
        if (reply.status.equals("arrived") || reply.status.equals("bag")) {
            if (reply.status.equals("bag"))
                mc.thePlayer.addChatMessage(new ChatComponentTranslation("elinarcurios.wheel.bag"));
            mc.displayGuiScreen(null);
            return;
        }
        if (pendingAction == Op.BEGIN_ADD && reply.status.isEmpty()) {
            creationPosition[0] = reply.snapshot.getInteger("x");
            creationPosition[1] = reply.snapshot.getInteger("y");
            creationPosition[2] = reply.snapshot.getInteger("z");
            form = Op.ADD;
            buildForm(null);
            return;
        }
        if (reply.snapshot != null) {
            canUndo = reply.snapshot.getBoolean("undo");
            ready = true;
            if (page == Page.ACTIONS && !book.nodes.containsKey(selectedId)) page = Page.SLOTS;
            if (parent != 0 && !book.nodes.containsKey(parent)) parent = 0;
            if (page == Page.SLOTS && mode != Op.ADD
                && mode != Op.FOLDER
                && !book.dimensions()
                    .contains(dim)) {
                page = fromPicker ? Page.DIMS : Page.CHOICE;
            }
            refresh();
        }
        if (reply.status.isEmpty()) status = pendingAction == Op.OPEN ? "" : tr("saved");
        else if (reply.status.equals("depth")) status = tr("depth", WaypointBook.MAX_FOLDER_DEPTH);
        else status = tr(reply.status);
        if (form != null && (reply.status.isEmpty() || reply.status.equals("stale"))) {
            if (directEdit && reply.status.equals("stale"))
                mc.thePlayer.addChatMessage(new ChatComponentTranslation("elinarcurios.wheel.stale"));
            closeForm();
        }
        if (page == Page.ACTIONS && (reply.status.isEmpty() || reply.status.equals("stale"))) page = Page.SLOTS;
    }

    private void refresh() {
        slots = book.slots(dim, parent);
        dimensions.clear();
        dimensions.addAll(book.dimensions());
        dimensions.remove(Integer.valueOf(mc.thePlayer.dimension));
        sheet = Math.min(sheet, pages() - 1);
    }

    private int pages() {
        return Math.max(1, (dimensions.size() + 13) / 14);
    }

    private void flip(int delta) {
        sheet = Math.floorMod(sheet + delta, pages());
    }

    private WaypointPacket request(Op op) {
        WaypointPacket q = new WaypointPacket();
        q.op = op == Op.ADD ? Op.ADD_FROM_ORIGIN : op;
        q.token = token;
        q.revision = book.revision;
        q.dim = dim;
        q.parent = parent;
        q.slot = selectedSlot;
        q.id = selectedId;
        q.icon = icon;
        if (op == Op.EDIT || op == Op.ADD || op == Op.FOLDER || op == Op.WRAP) q.itemIcon = itemIcon;
        if (colorPicker != null && (op == Op.EDIT || op == Op.ADD)) q.hudColor = colorPicker.value;
        return q;
    }

    private void send(WaypointPacket q) {
        if (waiting) return;
        pendingAction = q.op;
        waiting = true;
        status = "";
        ElinarCurios.networkWrapper.sendToServer(q);
    }

    private void enter(int dimension, int folder) {
        page = Page.SLOTS;
        dim = dimension;
        parent = folder;
        refresh();
    }

    private void back() {
        if (form != null) {
            closeForm();
            return;
        }
        if (dragId != 0 || pinDrag != null) {
            cancelDrag();
            return;
        }
        if (pinTarget >= 0) {
            pinTarget = -1;
            return;
        }
        switch (page) {
            case ACTIONS:
                page = Page.SLOTS;
                break;
            case ROOT:
                mc.displayGuiScreen(null);
                break;
            case CHOICE:
                page = Page.ROOT;
                break;
            case DIMS:
                page = Page.CHOICE;
                break;
            case SLOTS:
                if (parent != 0) enter(dim, book.nodes.get(parent).parent);
                else page = fromPicker ? Page.DIMS : Page.CHOICE;
                break;
        }
    }

    private String dimensionName(int id) {
        String name = DimensionNames.ofId(id);
        if (name == null && mc.theWorld.provider.dimensionId == id) name = mc.theWorld.provider.getDimensionName();
        return name == null ? "DIM " + id : name;
    }

    private boolean dual() {
        return page == Page.DIMS || page == Page.SLOTS;
    }

    private int radius() {
        int available = Math.min(285, Math.min(width / 2 - 7, height / 2 - 25));
        return Math.max(24, Math.round(available * elinarcurios.Config.waypointWheelScale / 100f));
    }

    private int centerRadius() {
        return Math.max(13, radius() * 25 / 100);
    }

    private int middleRadius() {
        return radius() * 62 / 100;
    }

    // Angles start at three o'clock and increase clockwise. Geometry and hit testing share the same boundaries.
    private double[] bounds(int slot) {
        if (dual()) {
            int count = slot < 8 ? 8 : 16, i = slot < 8 ? slot : slot - 8;
            return new double[] { (i - 0.5) * 360 / count, (i + 0.5) * 360 / count };
        }
        if (page == Page.ACTIONS) {
            double mid = slot * 360.0 / count();
            return new double[] { mid - 180.0 / count(), mid + 180.0 / count() };
        }
        if (page == Page.ROOT) {
            if (slot == 0) return new double[] { -90, 90 };
            return slot == 1 ? new double[] { 180, 270 } : new double[] { 90, 180 };
        }
        if (mode == Op.EDIT) return slot == 0 ? new double[] { -90, 90 } : new double[] { 90, 270 };
        if (slot == 0) return new double[] { -64, 90 };
        return slot == 1 ? new double[] { 90, 244 } : new double[] { 244, 296 };
    }

    private int count() {
        if (page == Page.ACTIONS) {
            Node node = book.nodes.get(selectedId);
            return node != null && node.folder ? 4 : 3;
        }
        return dual() ? 24 : page == Page.CHOICE && mode == Op.EDIT ? 2 : 3;
    }

    private void updateTilt(int mx, int my) {
        int dx = mx - width / 2, dy = my - height / 2;
        double normalization = Math.max(radius(), Math.hypot(dx, dy));
        long now = System.nanoTime();
        double seconds = tiltTime == 0 ? 0 : Math.min(.05, (now - tiltTime) * 1e-9);
        tiltTime = now;
        double blend = -Math.expm1(-seconds / .095);
        // At the rim, the near side grows by at most 2.7%. The wheel origin remains fixed.
        tiltX += (.026 * dx / normalization - tiltX) * blend;
        tiltY += (.026 * dy / normalization - tiltY) * blend;
    }

    private void applyTilt(int cx, int cy) {
        tiltMatrix.put(0, 1)
            .put(5, 1)
            .put(10, 1)
            .put(15, 1);
        tiltMatrix.put(3, (float) (-tiltX / radius()))
            .put(7, (float) (-tiltY / radius()));
        GL11.glTranslatef(cx, cy, 0);
        GL11.glMultMatrix(tiltMatrix);
        GL11.glTranslatef(-cx, -cy, 0);
    }

    private double pointerScale(double dx, double dy) {
        return 1 / (1 + (tiltX * dx + tiltY * dy) / radius());
    }

    private int hit(int x, int y) {
        double dx = x - width / 2, dy = y - height / 2;
        double scale = pointerScale(dx, dy);
        dx *= scale;
        dy *= scale;
        double r = Math.hypot(dx, dy);
        if (r <= centerRadius() - tileGap() / 2) return -2;
        if (r > radius()) return -1;
        double angle = (Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360;
        for (int i = 0; i < count(); i++) {
            if (dual() && (r < middleRadius()) != (i < 8)) continue;
            double[] b = bounds(i);
            if ((angle - b[0] + 360) % 360 < b[1] - b[0]) {
                Part target = partAt(i, dx, dy);
                return tile(i, target).contains(dx, dy) ? i : -1;
            }
        }
        return -1;
    }

    private Integer picker(int slot) {
        if (slot < 8) return book.pins[slot];
        for (int i = 0; i < 14; i++) {
            int index = sheet * 14 + i;
            if (OUTER[i] == slot && index < dimensions.size()) return dimensions.get(index);
        }
        return null;
    }

    private String label(int i) {
        if (page == Page.ACTIONS) return tr(new String[] { "edit", "move", "delete", "openFolder" }[i]);
        if (page == Page.ROOT) return tr(MODE_LABELS[i]);
        if (page == Page.CHOICE) {
            if (mode == Op.ADD || mode == Op.FOLDER) return tr(new String[] { "point", "folder", "sethome" }[i]);
            return tr(new String[] { "current", "cross", "home" }[i]);
        }
        if (page == Page.DIMS) {
            if (i == 8 || i == 16) return i == 8 ? ">" : "<";
            Integer d = picker(i);
            return d == null ? (mode == Op.EDIT && i < 8 ? "+" : "") : dimensionName(d);
        }
        if (slots[i] != null) return slots[i].name;
        return mode == Op.ADD || mode == Op.FOLDER ? "+" : "";
    }

    private static void arc(int x, int y, double inner, double outer, double a, double b, int color) {
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_TRIANGLE_STRIP);
        t.setColorRGBA_I(color, 235);
        int steps = Math.max(4, (int) ((b - a) / 5));
        for (int s = 0; s <= steps; s++) {
            double rad = Math.toRadians(a + (b - a) * s / steps);
            double u = Math.cos(rad), v = Math.sin(rad);
            t.addVertex(x + u * inner, y + v * inner, 0);
            t.addVertex(x + u * outer, y + v * outer, 0);
        }
        t.draw();
    }

    private String fit(String value, int pixels) {
        return WaypointIcons.fit(fontRendererObj, value, pixels);
    }

    private int inner(int i) {
        return dual() && i >= 8 ? middleRadius() : centerRadius();
    }

    private int outer(int i) {
        return dual() && i < 8 ? middleRadius() : radius();
    }

    private int band(int i) {
        int thickness = outer(i) - inner(i);
        return Math.min(thickness / 3, Math.max(6, Math.min(21, thickness / 5)));
    }

    private boolean hasTools(int i) {
        if (mode != Op.EDIT || dragId != 0 || pinDrag != null || !dual() || band(i) < 2) return false;
        return page == Page.SLOTS ? slots[i] != null : picker(i) != null;
    }

    private Part part(int i, int x, int y) {
        double dx = x - width / 2, dy = y - height / 2;
        double scale = pointerScale(dx, dy);
        return partAt(i, dx * scale, dy * scale);
    }

    private Part partAt(int i, double dx, double dy) {
        if (i < 0 || !hasTools(i)) return Part.BODY;
        double r = Math.hypot(dx, dy);
        if (page == Page.SLOTS && r < inner(i) + band(i)) return Part.EDIT;
        if (r < outer(i) - band(i)) return Part.BODY;
        if (page == Page.DIMS && i >= 8) return Part.MOVE;
        double[] b = bounds(i);
        // Screen angles increase clockwise. Measure from the start of this sector across the 0-degree seam.
        double offset = (Math.toDegrees(Math.atan2(dy, dx)) - b[0] + 360) % 360;
        return offset < (b[1] - b[0]) / 2 ? Part.MOVE : Part.DELETE;
    }

    private int color(int i) {
        if (page == Page.ACTIONS) return new int[] { GREEN, BLUE, RED, GOLD }[i];
        if (page == Page.ROOT) return new int[] { PURPLE, GREEN, GOLD }[i];
        if (page == Page.CHOICE) {
            if (i == 2) return GOLD;
            if (mode == Op.ADD || mode == Op.FOLDER) return i == 0 ? GREEN : AQUA;
            return i == 0 ? AQUA : PURPLE;
        }
        if (page == Page.DIMS) {
            if (i == 8 || i == 16) return 0x818cf8;
            if (pinTarget == i) return GREEN;
            return picker(i) != null ? PURPLE : i < 8 && mode == Op.EDIT ? GREEN : SLATE;
        }
        Node n = slots[i];
        if (n == null) return mode == Op.ADD || mode == Op.FOLDER || dragId != 0 ? GREEN : SLATE;
        return n.folder ? GOLD : AQUA;
    }

    private int symbol(int i) {
        if (page == Page.ACTIONS) return new int[] { PENCIL, MOVE, TRASH, 7 }[i];
        if (page == Page.ROOT) return MODE_ICONS[i];
        if (page == Page.CHOICE) {
            if (mode == Op.ADD || mode == Op.FOLDER) return new int[] { 0, 7, 1 }[i];
            return new int[] { 19, 20, 1 }[i];
        }
        if (page == Page.DIMS) {
            Integer id = picker(i);
            return id == null ? -1 : dimensionSymbol(id);
        }
        Node n = slots[i];
        return n == null || n.icon < 0 || n.icon >= WaypointBook.ICON_COUNT ? -1 : n.icon;
    }

    private static int dimensionSymbol(int id) {
        return id == 0 ? 19 : id == -1 ? 11 : id == 28 ? 18 : id == 7 ? 12 : 20;
    }

    static int mix(int from, int to, float amount) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (from >> shift) & 255, b = (to >> shift) & 255;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }

    private double tileGap() {
        return Math.max(1, Math.min(3.5, radius() * .016));
    }

    private WheelTile tile(int i, Part part) {
        int in = inner(i), out = outer(i);
        double[] angles = bounds(i);
        double start = angles[0], end = angles[1];
        if (hasTools(i)) {
            if (part == Part.EDIT) out = in + band(i);
            else if (part == Part.BODY) {
                if (page == Page.SLOTS) in += band(i);
                out -= band(i);
            } else {
                in = out - band(i);
                if (part == Part.DELETE) start = (start + end) / 2;
                else if (page == Page.SLOTS || i < 8) end = (start + end) / 2;
            }
        }
        double gap = tileGap();
        WheelTile cached = tiles[i][part.ordinal()];
        if (cached == null || cached.inner != in
            || cached.outer != out
            || cached.start != start
            || cached.end != end
            || cached.gap != gap) {
            cached = new WheelTile(in, out, start, end, gap);
            tiles[i][part.ordinal()] = cached;
        }
        return cached;
    }

    private void slice(WheelTile tile, int tint, boolean hot, boolean dimmed) {
        int fill = mix(0x101327, tint, hot ? .60f : dimmed ? .07f : .26f);
        int light = mix(0x4d526a, tint, hot ? .88f : dimmed ? .16f : .65f);
        tile.draw(width / 2, height / 2, fill, light, mix(0x111525, tint, dimmed ? .10f : .30f));
    }

    private void tool(int i, Part action, boolean hot) {
        boolean inside = action == Part.EDIT;
        WheelTile tile = tile(i, action);
        int tint = inside ? GREEN : action == Part.MOVE ? BLUE : RED;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        slice(tile, tint, hot, false);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        double angle = Math.toRadians((tile.start + tile.end) / 2);
        int r = (tile.inner + tile.outer) / 2;
        icons.iconAt(
            inside ? PENCIL : action == Part.MOVE ? MOVE : TRASH,
            width / 2 + (int) (Math.cos(angle) * r),
            height / 2 + (int) (Math.sin(angle) * r),
            Math.min(13, band(i) - 1));
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawGradientRect(0, 0, width, height, 0xd416152b, 0xe0080c18);
        if (!ready) {
            drawCenteredString(fontRendererObj, tr("loading"), width / 2, height / 2, 0xffffff);
            return;
        }
        if (form != null) {
            drawForm(mx, my, partial);
            return;
        }
        updateTilt(mx, my);
        int hover = hit(mx, my), cx = width / 2, cy = height / 2;
        updateDragNavigation(hover);
        Part active = part(hover, mx, my);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glPushMatrix();
        applyTilt(cx, cy);
        int accent = page == Page.ROOT ? PURPLE : mode == Op.EDIT ? GOLD : mode == Op.GO ? PURPLE : GREEN;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        arc(cx, cy, radius() + 1, radius() + 2, 0, 360, mix(0x172234, accent, .42f));
        for (int i = 0; i < count(); i++) {
            double[] b = bounds(i);
            boolean empty = dual() && label(i).isEmpty() && dragId == 0 && pinDrag == null;
            if (page == Page.SLOTS && slots[i] != null && slots[i].id == dragId) empty = true;
            slice(tile(i, Part.BODY), color(i), i == hover && active == Part.BODY, empty);
            if (page == Page.SLOTS && slots[i] != null && slots[i].folder && !hasTools(i)) {
                double mid = (b[0] + b[1]) / 2, tab = (b[1] - b[0]) * .15;
                double edge = outer(i) - tileGap() / 2;
                arc(cx, cy, edge - Math.min(2, (outer(i) - inner(i)) / 4.0), edge, mid - tab, mid + tab, GOLD);
            }
        }
        double hub = centerRadius() - tileGap() / 2;
        arc(cx, cy, 0, hub, 0, 360, mix(0x172034, accent, .60f));
        arc(cx, cy, 0, hub - 1, 0, 360, 0x15182b);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        for (int i = 0; i < count(); i++) {
            double[] b = bounds(i);
            double mid = (b[0] + b[1]) / 2;
            boolean controls = hasTools(i);
            if (controls) {
                if (page == Page.SLOTS) tool(i, Part.EDIT, i == hover && active == Part.EDIT);
                tool(i, Part.MOVE, i == hover && active == Part.MOVE);
                if (page == Page.SLOTS || i < 8) tool(i, Part.DELETE, i == hover && active == Part.DELETE);
            }
            String name = label(i);
            if (name.isEmpty()) continue;
            int in = inner(i) + (controls && page == Page.SLOTS ? band(i) : 0);
            int out = outer(i) - (controls ? band(i) : 0);
            int r = (in + out) / 2;
            double angle = Math.toRadians(mid);
            int x = cx + (int) (Math.cos(angle) * r), y = cy + (int) (Math.sin(angle) * r);
            int room = (int) Math
                .min(outer(i) - inner(i) - 4, 2 * r * Math.sin(Math.toRadians(Math.min(160, b[1] - b[0]) / 2)) - 4);
            if (controls) {
                // Leave the edit and move/delete bands clear even when the label spans the radial direction.
                double horizontal = Math.abs(Math.cos(angle));
                room = Math.min(room, (int) ((out - in - 3) / Math.max(.4, horizontal)));
            }
            int sym = symbol(i);
            int size = dual() ? Math.min(controls ? 13 : 17, Math.max(0, out - in - 12)) : Math.min(30, radius() / 5);
            if (size >= 8 && sym >= 0) {
                icons.entryIcon(sym, page == Page.SLOTS && slots[i] != null ? slots[i].itemIcon : null, x, y - 5, size);
                y += size / 2 + 2;
            }
            drawCenteredString(
                fontRendererObj,
                fit(name, Math.max(8, room)),
                x,
                y - 4,
                i == hover ? 0xffffff : mix(0xffffff, color(i), .18f));
            if (page == Page.ROOT && radius() >= 112) {
                String sub = tr(new String[] { "goSub", "newSub", "editSub" }[i]);
                drawCenteredString(fontRendererObj, fit(sub, room), x, y + 8, mix(0xffffff, color(i), .55f));
            }
        }
        String subject = hover >= 0 ? label(hover) : "";
        String action = active == Part.BODY ? ""
            : tr(
                active.name()
                    .toLowerCase(java.util.Locale.ROOT));
        String center = action.isEmpty() ? subject : action;
        if (center.isEmpty()) center = page == Page.ROOT ? tr("title") : tr("back");
        int centerWidth = Math.max(12, (int) (centerRadius() * 1.65));
        List<String> lines = fontRendererObj.listFormattedStringToWidth(center, centerWidth);
        int visible = Math.min(centerRadius() >= 28 ? 3 : 2, lines.size());
        for (int line = 0; line < visible; line++) drawCenteredString(
            fontRendererObj,
            fit(lines.get(line), centerWidth),
            cx,
            cy + (line * 2 - visible + 1) * 5 - 4,
            0xffe7bc);
        GL11.glPopMatrix();
        drawBreadcrumbs();
        String detail = subject;
        if (page == Page.SLOTS && hover >= 0 && slots[hover] != null) {
            Node n = slots[hover];
            detail = (action.isEmpty() ? "" : action + "  ·  ") + n.name
                + "   DIM "
                + dim
                + (n.folder ? "" : "   " + compact(n.x) + ", " + compact(n.y) + ", " + compact(n.z));
        }
        if (dragId != 0 && book.nodes.containsKey(dragId)) {
            Node n = book.nodes.get(dragId);
            detail = tr("placing", n.name);
            icons.entryIcon(n.icon, n.itemIcon, mx + 10, my - 9, 14);
        }
        if (pinDrag != null) {
            icons.iconAt(PIN, mx + 9, my - 8, 14);
            detail = tr("pinHint");
        }
        if (pinTarget >= 0) detail = tr("choosePin");
        drawCenteredString(fontRendererObj, fit(detail, width - 10), cx, height - 22, 0xe6e9f8);
        String hint = mode == Op.EDIT && page == Page.SLOTS ? tr("toolsHint")
            : page == Page.DIMS && mode == Op.EDIT ? tr("pinHint") : tr("navHint");
        int foot = canUndo ? 114 : 10;
        drawCenteredString(
            fontRendererObj,
            fit(status.isEmpty() ? hint : status, width - foot),
            cx,
            height - 11,
            0xd5cde5);
        if (canUndo) {
            drawRect(width - 52, height - 16, width - 3, height - 2, 0xf235405e);
            drawCenteredString(fontRendererObj, tr("undo"), width - 28, height - 13, 0xa7f3d0);
        }
        GL11.glPopAttrib();
    }

    private final class Crumb {

        final String label;
        final int symbol, pixels;

        final WaypointItemIcon item;

        Crumb(int symbol, String text) {
            this(symbol, text, null);
        }

        Crumb(int symbol, String text, WaypointItemIcon item) {
            this.item = item;
            this.symbol = symbol;
            label = fit(text, Math.max(12, width / 3 - 12));
            pixels = 12 + fontRendererObj.getStringWidth(label);
        }
    }

    private List<Crumb> breadcrumbs() {
        List<Crumb> trail = new ArrayList<>();
        if (page == Page.ROOT) {
            trail.add(new Crumb(SPARK, tr("title")));
            return trail;
        }
        int operation = mode == Op.EDIT ? 2 : mode == Op.GO ? 0 : 1;
        trail.add(new Crumb(MODE_ICONS[operation], tr(MODE_LABELS[operation])));
        if (page == Page.DIMS) trail.add(new Crumb(20, tr("cross") + "  " + (sheet + 1) + "/" + pages()));
        if (page == Page.SLOTS || page == Page.ACTIONS) {
            if (mode == Op.ADD || mode == Op.FOLDER) {
                trail.add(new Crumb(mode == Op.ADD ? 0 : 7, tr(mode == Op.ADD ? "point" : "folder")));
            }
            trail.add(new Crumb(dimensionSymbol(dim), dimensionName(dim)));
            int folderStart = trail.size();
            for (Node n = book.nodes.get(parent); n != null; n = book.nodes.get(n.parent))
                trail.add(new Crumb(n.icon, n.name, n.itemIcon));
            java.util.Collections.reverse(trail.subList(folderStart, trail.size()));
            Node selected = book.nodes.get(selectedId);
            if (page == Page.ACTIONS && selected != null)
                trail.add(new Crumb(selected.icon, selected.name, selected.itemIcon));
        }
        return trail;
    }

    private void drawBreadcrumbs() {
        List<Crumb> trail = breadcrumbs();
        String separator = " / ", skipped = " / … / ";
        int gap = fontRendererObj.getStringWidth(separator), skipGap = fontRendererObj.getStringWidth(skipped);
        int total = (trail.size() - 1) * gap;
        for (Crumb crumb : trail) total += crumb.pixels;
        int firstVisible = 1;
        if (total > width - 8 && trail.size() > 2) {
            total += skipGap - gap;
            while (total > width - 8 && firstVisible < trail.size() - 1)
                total -= trail.get(firstVisible++).pixels + gap;
        }
        int x = (width - total) / 2;
        for (int i = 0; i < trail.size(); i++) {
            if (i > 0 && i < firstVisible) continue;
            if (i > 0) {
                boolean omitted = i == firstVisible && firstVisible > 1;
                drawString(fontRendererObj, omitted ? skipped : separator, x, 5, 0xb1a8c9);
                x += omitted ? skipGap : gap;
            }
            Crumb crumb = trail.get(i);
            icons.entryIcon(crumb.symbol, crumb.item, x + 5, 9, 10);
            drawString(fontRendererObj, crumb.label, x + 12, 5, 0xf1e9ff);
            x += crumb.pixels;
        }
    }

    private static String compact(double value) {
        return Integer.toString(MathHelper.floor_double(value));
    }

    private void updateDragNavigation(int hover) {
        if (dragId == 0 || clickToPlace || page != Page.SLOTS) return;
        if (hover != dragHover) {
            dragHover = hover;
            hoverSince = System.currentTimeMillis();
            return;
        }
        if (System.currentTimeMillis() - hoverSince < 480) return;
        if (hover == -2 && parent != 0) enter(dim, book.nodes.get(parent).parent);
        else if (hover >= 0 && slots[hover] != null && slots[hover].folder && slots[hover].id != dragId)
            if (!isDescendant(slots[hover].id, dragId)) enter(dim, slots[hover].id);
        hoverSince = System.currentTimeMillis();
    }

    private void cancelDrag() {
        clickToPlace = false;
        dragId = 0;
        pinDrag = null;
        heldSlot = -1;
        dragHover = -99;
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (!ready || waiting) return;
        if (form != null) {
            if (colorPicker != null && colorPicker.click(x, y, button)) return;
            if (button == 1) {
                closeForm();
                return;
            }
            if (button == 0 && form != Op.DELETE && clickPalette(x, y)) return;
            for (GuiTextField field : fields) field.mouseClicked(x, y, button);
            super.mouseClicked(x, y, button);
            return;
        }
        if (button == 1) {
            back();
            return;
        }
        if (button != 0) return;
        int i = hit(x, y);
        status = "";
        if (canUndo && x >= width - 52 && x < width - 3 && y >= height - 16 && y < height - 2) {
            send(request(Op.UNDO));
            return;
        }
        if (clickToPlace && page == Page.SLOTS) {
            if (i == -2 && parent != 0) enter(dim, book.nodes.get(parent).parent);
            else if (i >= 0 && slots[i] != null && slots[i].folder && slots[i].id != dragId) {
                if (!isDescendant(slots[i].id, dragId)) enter(dim, slots[i].id);
                else status = tr("cycle");
            } else if (i >= 0) finishMove(i, parent);
            return;
        }
        if (i == -2) {
            if (page == Page.SLOTS && (mode == Op.ADD || mode == Op.FOLDER)) {
                int free = book.free(dim, parent);
                if (free >= 0) openForm(mode, null, free);
                else status = tr("slot");
            } else back();
            return;
        }
        if (i < 0) return;
        if (page == Page.ACTIONS) {
            Node n = book.nodes.get(selectedId);
            if (n == null) {
                page = Page.SLOTS;
                return;
            }
            if (i == 0 || i == 2) openForm(i == 0 ? Op.EDIT : Op.DELETE, n, n.slot);
            else if (i == 1) {
                page = Page.SLOTS;
                dragId = n.id;
                clickToPlace = true;
            } else enter(dim, n.id);
            return;
        }
        if (page == Page.ROOT) {
            mode = new Op[] { Op.GO, Op.ADD, Op.EDIT }[i];
            page = Page.CHOICE;
            fromPicker = false;
        } else if (page == Page.CHOICE) {
            if (mode == Op.ADD || mode == Op.FOLDER) {
                if (i == 2) {
                    WaypointPacket q = request(Op.HOME_HERE);
                    q.parent = 0;
                    q.dim = mc.thePlayer.dimension;
                    q.name = tr("home");
                    q.icon = 1;
                    send(q);
                } else {
                    mode = i == 0 ? Op.ADD : Op.FOLDER;
                    if (mode == Op.FOLDER && !book.dimensions()
                        .contains(mc.thePlayer.dimension)) {
                        status = tr("first");
                        return;
                    }
                    enter(mc.thePlayer.dimension, 0);
                }
            } else if (i == 2) {
                if (book.home == 0) status = tr("nohome");
                else {
                    WaypointPacket q = request(Op.GO);
                    q.id = book.home;
                    send(q);
                }
            } else if (i == 0) {
                fromPicker = false;
                if (book.dimensions()
                    .contains(mc.thePlayer.dimension)) enter(mc.thePlayer.dimension, 0);
                else status = tr("first");
            } else {
                fromPicker = true;
                page = Page.DIMS;
                sheet = 0;
                refresh();
            }
        } else if (page == Page.DIMS) {
            if (i == 8 || i == 16) {
                flip(i == 8 ? 1 : -1);
                return;
            }
            Integer d = picker(i);
            if (pinTarget >= 0) {
                if (d != null) {
                    WaypointPacket q = request(Op.PIN);
                    q.slot = pinTarget;
                    q.dim = d;
                    q.id = 1;
                    pinTarget = -1;
                    send(q);
                }
                return;
            }
            if (d == null) {
                if (i < 8 && mode == Op.EDIT) pinTarget = i;
                return;
            }
            Part action = part(i, x, y);
            if (action == Part.DELETE) {
                WaypointPacket q = request(Op.PIN);
                q.slot = i;
                q.id = 0;
                send(q);
            } else if (action == Part.MOVE) {
                pinDrag = d;
                heldSlot = i;
            } else enter(d, 0);
        } else {
            Node n = slots[i];
            if (mode == Op.EDIT && n != null) {
                Part action = part(i, x, y);
                if (action == Part.MOVE) {
                    dragId = n.id;
                    heldSlot = i;
                    dragHover = i;
                    hoverSince = System.currentTimeMillis();
                } else if (action == Part.DELETE || action == Part.EDIT) {
                    openForm(action == Part.DELETE ? Op.DELETE : Op.EDIT, n, i);
                } else if (n.folder) enter(dim, n.id);
                else {
                    selectedId = n.id;
                    selectedSlot = i;
                    page = Page.ACTIONS;
                }
            } else if (n != null && n.folder) enter(dim, n.id);
            else if (mode == Op.GO && n != null) {
                WaypointPacket q = request(Op.GO);
                q.id = n.id;
                send(q);
            } else if (n == null && (mode == Op.ADD || mode == Op.FOLDER)) openForm(mode, null, i);
        }
    }

    private boolean isDescendant(int directory, int moving) {
        for (Node n = book.nodes.get(directory); n != null; n = book.nodes.get(n.parent))
            if (n.id == moving) return true;
        return false;
    }

    private void finishMove(int targetSlot, int targetParent) {
        Node n = book.nodes.get(dragId);
        cancelDrag();
        if (n == null || (targetSlot == n.slot && targetParent == n.parent)) return;
        if (targetSlot < 0) {
            status = tr("slot");
            return;
        }
        if (isDescendant(targetParent, n.id)) {
            status = tr("cycle");
            return;
        }
        WaypointPacket q = request(Op.MOVE);
        q.id = n.id;
        q.parent = targetParent;
        q.slot = targetSlot;
        send(q);
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0) thumbGrab = -1;
        super.mouseMovedOrUp(x, y, button);
        if (button != 0 || waiting || form != null) return;
        int i = hit(x, y);
        if (pinDrag != null) {
            int d = pinDrag, source = heldSlot;
            cancelDrag();
            if (i != source && i >= 0 && i < 8) {
                WaypointPacket q = request(Op.PIN);
                q.dim = d;
                q.id = 1;
                q.slot = i;
                send(q);
            }
            return;
        }
        if (dragId == 0 || clickToPlace) return;
        Node n = book.nodes.get(dragId);
        if (n == null || i == -1 || i >= 0 && slots[i] == n) {
            cancelDrag();
            return;
        }
        int targetParent = parent;
        if (i == -2) {
            if (parent == 0) {
                cancelDrag();
                return;
            }
            targetParent = book.nodes.get(parent).parent;
            i = book.free(dim, targetParent);
        } else if (slots[i] != null && slots[i].folder) {
            targetParent = slots[i].id;
            i = book.free(dim, targetParent);
        }
        finishMove(i, targetParent);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (colorPicker != null && colorPicker.open) return;
        if (delta != 0 && form != null && form != Op.DELETE && !inventoryPalette && !waiting) {
            int x = Mouse.getEventX() * width / mc.displayWidth;
            int y = height - 1 - Mouse.getEventY() * height / mc.displayHeight;
            if (x >= left() + 10 && x < left() + 263 && y >= gridY() && y < gridY() + trackHeight()) {
                scrollRows(firstIconRow + (delta < 0 ? 1 : -1));
            }
            return;
        }
        if (delta != 0 && page == Page.DIMS && form == null && !waiting) flip(delta < 0 ? 1 : -1);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        for (GuiTextField field : fields) field.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void openForm(Op op, Node n, int slot) {
        selectedSlot = slot;
        selectedId = n == null ? 0 : n.id;
        inventoryPalette = false;
        itemIcon = n == null ? null : n.itemIcon;
        icon = n == null ? (op == Op.FOLDER ? 7 : 0) : n.icon;
        revealIcon();
        if (op == Op.ADD) {
            send(request(Op.BEGIN_ADD));
            return;
        }
        form = op;
        buildForm(null);
    }

    private void closeForm() {
        thumbGrab = -1;
        colorPicker = null;
        form = null;
        fields = new GuiTextField[0];
        buttonList.clear();
        Keyboard.enableRepeatEvents(false);
        if (directEdit) mc.displayGuiScreen(null);
    }

    @Override
    public void initGui() {
        if (form != null) {
            String[] saved = new String[fields.length];
            for (int i = 0; i < fields.length; i++) saved[i] = fields[i].getText();
            buildForm(saved);
        }
    }

    private int left() {
        return (width - 272) / 2;
    }

    private int top() {
        return (height - panelHeight()) / 2;
    }

    private int panelHeight() {
        return Math.min(242, height - 8);
    }

    private int gridY() {
        return top() + 65;
    }

    private int visibleRows() {
        return Math.max(1, Math.min(5, (panelHeight() - 142) / CELL_HEIGHT));
    }

    private int trackHeight() {
        return visibleRows() * CELL_HEIGHT;
    }

    private int maxRow() {
        return ICONS_PER_PAGE / ICON_COLUMNS - visibleRows();
    }

    private int thumbHeight() {
        return Math.max(12, trackHeight() * visibleRows() / (ICONS_PER_PAGE / ICON_COLUMNS));
    }

    private int thumbY() {
        return gridY() + (trackHeight() - thumbHeight()) * firstIconRow / maxRow();
    }

    private void scrollRows(int row) {
        firstIconRow = Math.max(0, Math.min(maxRow(), row));
    }

    private void revealIcon() {
        iconPage = icon / ICONS_PER_PAGE;
        scrollRows(icon % ICONS_PER_PAGE / ICON_COLUMNS - visibleRows() + 1);
        thumbGrab = -1;
    }

    private void dragThumb(int mouseY) {
        float t = (float) (mouseY - gridY() - thumbGrab) / (trackHeight() - thumbHeight());
        scrollRows(Math.round(t * maxRow()));
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (button == 0 && thumbGrab >= 0 && form != null) dragThumb(y);
        else super.mouseClickMove(x, y, button, elapsed);
    }

    private int inventoryPitch() {
        return Math.max(10, Math.min(24, (panelHeight() - 125) / 4));
    }

    // Main inventory rows occupy slots 9..35. The bottom row is the hotbar (0..8).
    private int inventorySlotAt(int x, int y) {
        int pitch = inventoryPitch();
        int dx = x - (width - 9 * pitch) / 2;
        int dy = y - (top() + 44);
        if (dx < 0 || dx >= 9 * pitch || dy < 0) return -1;
        if (dy >= 3 * pitch) {
            dy -= 3 * pitch + 3;
            return dy >= 0 && dy < pitch ? dx / pitch : -1;
        }
        return 9 + dy / pitch * 9 + dx / pitch;
    }

    void chooseItem(WaypointItemIcon choice) {
        status = "";
        itemIcon = choice;
        inventoryPalette = false;
        thumbGrab = -1;
    }

    private void drawInventory(int mx, int my) {
        int pitch = inventoryPitch();
        int hovered = inventorySlotAt(mx, my);
        for (int i = 0; i < 36; i++) {
            int slot = (i + 9) % 36;
            int x = (width - 9 * pitch) / 2 + i % 9 * pitch;
            int y = top() + 44 + i / 9 * pitch + (slot < 9 ? 3 : 0);
            drawRect(x, y, x + pitch - 1, y + pitch - 1, hovered == slot ? 0xff6ee7b7 : 0xff39465d);
            drawRect(x + 1, y + 1, x + pitch - 2, y + pitch - 2, 0xff21293c);
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && !icons.drawStack(stack, x + pitch / 2, y + pitch / 2, Math.min(16, pitch - 3)))
                icons.iconAt(0, x + pitch / 2, y + pitch / 2, Math.min(16, pitch - 3));
        }
    }

    private boolean clickPalette(int x, int y) {
        if (inventoryPalette) {
            int slot = inventorySlotAt(x, y);
            if (slot < 0) return false;
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack == null) return true;
            WaypointItemIcon choice = null;
            try {
                choice = WaypointItemIcon.fromStack(stack);
            } catch (RuntimeException | LinkageError | AssertionError ignored) {
                // Some items require tile data even to report their metadata.
            }
            if (choice == null) status = tr("iconUnavailable");
            if (choice != null) {
                chooseItem(choice);
                initGui();
            }
            return true;
        }
        int dx = x - left() - 10, dy = y - gridY();
        if (dx >= 0 && dx < 252 && dy >= -18 && dy < -3) {
            iconPage = dx / 84;
            scrollRows(0);
            return true;
        }
        if (dy < 0 || dy >= trackHeight()) return false;
        if (dx >= 243 && dx < 253) {
            if (y >= thumbY() && y < thumbY() + thumbHeight()) thumbGrab = y - thumbY();
            else {
                thumbGrab = thumbHeight() / 2;
                dragThumb(y);
            }
            return true;
        }
        if (dx < 0 || dx >= ICON_COLUMNS * CELL_WIDTH) return false;
        if (dx % CELL_WIDTH < CELL_WIDTH - 2 && dy % CELL_HEIGHT < CELL_HEIGHT - 2) {
            itemIcon = null;
            icon = iconPage * ICONS_PER_PAGE + (firstIconRow + dy / CELL_HEIGHT) * ICON_COLUMNS + dx / CELL_WIDTH;
        }
        return true;
    }

    private void drawPalette(int mx, int my) {
        int x = left() + 10, y = gridY();
        String[] categories = { "industry", "nature", "animals" };
        for (int i = 0; i < categories.length; i++) {
            int tx = x + i * 84;
            boolean hot = mx >= tx && mx < tx + 82 && my >= y - 18 && my < y - 3;
            drawRect(tx, y - 18, tx + 82, y - 3, i == iconPage ? 0xff23594f : hot ? 0xff394760 : 0xff252d41);
            if (i == iconPage) drawRect(tx, y - 5, tx + 82, y - 3, 0xff6ee7b7);
            drawCenteredString(
                fontRendererObj,
                tr(categories[i]),
                tx + 41,
                y - 15,
                i == iconPage ? 0xffddfff3 : 0xffdae4f2);
        }
        int first = iconPage * ICONS_PER_PAGE + firstIconRow * ICON_COLUMNS;
        for (int cell = 0; cell < visibleRows() * ICON_COLUMNS; cell++) {
            int tx = x + cell % ICON_COLUMNS * CELL_WIDTH, ty = y + cell / ICON_COLUMNS * CELL_HEIGHT,
                id = first + cell;
            boolean hot = mx >= tx && mx < tx + CELL_WIDTH - 2 && my >= ty && my < ty + CELL_HEIGHT - 2;
            drawRect(
                tx,
                ty,
                tx + CELL_WIDTH - 2,
                ty + CELL_HEIGHT - 2,
                itemIcon == null && id == icon ? 0xff6ee7b7 : hot ? 0xff91a0b9 : 0xff39465d);
            drawRect(
                tx + 1,
                ty + 1,
                tx + CELL_WIDTH - 3,
                ty + CELL_HEIGHT - 3,
                itemIcon == null && id == icon ? 0xff1c574a : 0xff21293c);
            icons.iconAt(id, tx + (CELL_WIDTH - 2) / 2, ty + (CELL_HEIGHT - 2) / 2, 16);
        }
        drawRect(x + 244, y, x + 252, y + trackHeight(), 0xff263048);
        drawRect(x + 245, thumbY(), x + 251, thumbY() + thumbHeight(), thumbGrab >= 0 ? 0xffa7f3d0 : 0xff669a9b);
    }

    private final class WheelButton extends GuiButton {

        private final int tint;

        WheelButton(int id, int x, int y, int w, String key, int tint) {
            super(id, left() + x, top() + y, w, 17, tr(key));
            this.tint = tint;
        }

        @Override
        public void drawButton(Minecraft client, int mx, int my) {
            if (!visible) return;
            boolean hot = mx >= xPosition && mx < xPosition + width && my >= yPosition && my < yPosition + height;
            drawRect(
                xPosition,
                yPosition,
                xPosition + width,
                yPosition + height,
                0xff000000 | mix(0x192033, tint, hot ? .85f : .48f));
            drawRect(
                xPosition + 1,
                yPosition + 1,
                xPosition + width - 1,
                yPosition + height - 1,
                0xff000000 | mix(0x12182b, tint, hot ? .4f : .18f));
            drawCenteredString(
                client.fontRenderer,
                displayString,
                xPosition + width / 2,
                yPosition + 5,
                hot ? 0xffffff : 0xe0e9f1);
        }
    }

    private final class CoordinateField extends GuiTextField {

        CoordinateField(int x, int y) {
            super(fontRendererObj, x, y, 80, 16);
            setMaxStringLength(10);
        }

        @Override
        public void writeText(String value) {
            int start = Math.min(getCursorPosition(), getSelectionEnd());
            int end = Math.max(getCursorPosition(), getSelectionEnd());
            String candidate = getText().substring(0, start) + value + getText().substring(end);
            if (candidate.length() <= getMaxStringLength() && candidate.matches("-?[0-9]*")) super.writeText(value);
        }
    }

    private void buildForm(String[] saved) {
        buttonList.clear();
        scrollRows(firstIconRow);
        thumbGrab = -1;
        Node n = book.nodes.get(selectedId);
        Keyboard.enableRepeatEvents(true);
        if (form == Op.DELETE) {
            fields = new GuiTextField[0];
            buttonList.add(new WheelButton(0, 10, 118, 108, "cancel", SLATE));
            buttonList.add(new WheelButton(1, 126, 118, 116, "delete", RED));
            return;
        }
        boolean coords = form == Op.EDIT && n != null && !n.folder;
        if (form == Op.ADD || coords) {
            // Rebuilding after a window resize or item pick must preserve the unsaved choice.
            int color = colorPicker != null ? colorPicker.value : coords ? n.hudColor : WaypointBook.FOLLOW_BAG;
            int titleWidth = fontRendererObj.getStringWidth(pointTitle());
            colorPicker = new WaypointColorPicker(left() + 32 + titleWidth, top() + 5, color);
        } else colorPicker = null;
        fields = new GuiTextField[coords ? 4 : 1];
        fields[0] = new GuiTextField(fontRendererObj, left() + 10, top() + 25, 252, 16);
        fields[0].setMaxStringLength(48);
        fields[0].setText(n == null || form == Op.WRAP ? "" : n.name);
        fields[0].setFocused(true);
        for (int i = 1; i < fields.length; i++) {
            fields[i] = new CoordinateField(left() + 10 + (i - 1) * 85, top() + panelHeight() - 48);
            fields[i].setText(compact(i == 1 ? n.x : i == 2 ? n.y : n.z));
        }
        if (saved != null) for (int i = 0; i < Math.min(fields.length, saved.length); i++) fields[i].setText(saved[i]);
        int pickRow = panelHeight() - 77;
        buttonList.add(new WheelButton(6, 10, pickRow, 112, "worldPick", GREEN));
        buttonList.add(new WheelButton(7, 150, pickRow, 112, inventoryPalette ? "builtins" : "inventoryPick", BLUE));
        int footer = panelHeight() - 22;
        if (form == Op.EDIT) {
            buttonList.add(new WheelButton(5, 10, footer, 43, "actions", BLUE));
            buttonList.add(new WheelButton(3, 55, footer, 75, "wrap", GOLD));
            if (!n.folder) buttonList.add(new WheelButton(4, 132, footer, 43, "sethome", PURPLE));
            buttonList.add(new WheelButton(0, 178, footer, 40, "cancel", SLATE));
            buttonList.add(new WheelButton(1, 220, footer, 42, "save", GREEN));
        } else {
            buttonList.add(new WheelButton(0, 10, footer, 122, "cancel", SLATE));
            buttonList.add(new WheelButton(1, 138, footer, 124, "save", GREEN));
        }
    }

    private String pointTitle() {
        return fit(tr(form == Op.ADD ? "add" : "editPoint"), 98);
    }

    private void drawForm(int mx, int my, float partial) {
        Node n = book.nodes.get(selectedId);
        boolean deleting = form == Op.DELETE;
        int tint = deleting ? RED : form == Op.EDIT ? GOLD : GREEN;
        int x = left(), y = top(), start = deleting ? 48 : 1, end = deleting ? 150 : panelHeight();
        drawRect(x, y + start, x + 272, y + end, 0xff000000 | mix(0x29314a, tint, .35f));
        drawRect(x + 1, y + start + 1, x + 271, y + end - 1, 0xff151a2b);
        drawRect(x + 1, y + start + 1, x + 271, y + start + 3, 0xff000000 | tint);
        icons.iconAt(deleting ? TRASH : form == Op.EDIT ? PENCIL : PLUS, x + 16, y + start + 13, 13);
        String heading = deleting ? tr("delete")
            : tr(
                form.name()
                    .toLowerCase(java.util.Locale.ROOT));
        if (colorPicker != null) heading = pointTitle();
        else if (form == Op.EDIT && n != null) heading = tr("editFolder");
        drawString(fontRendererObj, heading, x + 28, y + start + 9, 0xfff1d9);
        String dimension = dimensionName(dim) + "  ·  DIM " + dim;
        drawString(
            fontRendererObj,
            fit(dimension, 112),
            x + 262 - Math.min(112, fontRendererObj.getStringWidth(dimension)),
            y + start + 9,
            0xaac4d2);
        if (deleting && n != null) {
            drawCenteredString(fontRendererObj, fit(tr("confirm", n.name), 230), width / 2, y + 83, 0xffc7c6);
            if (n.folder) {
                int descendants = 0;
                for (Node child : book.nodes.values()) if (isDescendant(child.parent, n.id)) descendants++;
                drawCenteredString(fontRendererObj, tr("contents", descendants), width / 2, y + 99, 0xd6bdca);
            }
        } else if (!deleting) {
            if (inventoryPalette) drawInventory(mx, my);
            else drawPalette(mx, my);
            icons.entryIcon(icon, itemIcon, x + 136, y + panelHeight() - 69, 16);
            if (fields.length == 4 || form == Op.ADD) {
                String[] labels = { "X", tr("height"), "Z" };
                for (int i = 0; i < labels.length; i++) {
                    int column = x + 10 + i * 85;
                    drawString(fontRendererObj, labels[i], column, y + panelHeight() - 59, 0xb7c8d9);
                    if (form == Op.ADD) {
                        drawString(
                            fontRendererObj,
                            Integer.toString(creationPosition[i]),
                            column,
                            y + panelHeight() - 45,
                            0xe0e9f1);
                    }
                }
            }
            for (GuiTextField field : fields) field.drawTextBox();
        }
        super.drawScreen(mx, my, partial);
        if (colorPicker != null) {
            ItemStack bag = BagUtils.waypointBag(mc.thePlayer);
            HoneycombStyle style = HoneycombStyle.get((int) BagSettings.getFloat(bag, BagSettings.HUD_COLOR));
            colorPicker.draw(fontRendererObj, style, mx, my);
            if (colorPicker.open) return;
            if (colorPicker.overButton(mx, my)) {
                String label = colorPicker.value == WaypointBook.FOLLOW_BAG ? tr("followBag") : tr("fixedColor");
                String color = style.resolve(colorPicker.value)
                    .label();
                drawHoveringText(
                    java.util.Arrays.asList(label + " · " + color, tr("colorHelp")),
                    mx,
                    Math.max(my, 17),
                    fontRendererObj);
            }
        }
        if (!deleting && inventoryPalette) {
            int slot = inventorySlotAt(mx, my);
            ItemStack stack = slot < 0 ? null : mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null) {
                String name;
                try {
                    name = stack.getDisplayName();
                } catch (RuntimeException | LinkageError | AssertionError ignored) {
                    name = net.minecraft.item.Item.itemRegistry.getNameForObject(stack.getItem());
                }
                if (name != null) drawHoveringText(java.util.Collections.singletonList(name), mx, my, fontRendererObj);
            }
        }
        if (!status.isEmpty())
            drawCenteredString(fontRendererObj, fit(status, 252), width / 2, y + end - (deleting ? 11 : 31), 0xffbdab);
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (waiting) return;
        if (b.id == 0) {
            closeForm();
            return;
        }
        if (b.id == 6) {
            WaypointWorldPicker.INSTANCE.begin(mc, this);
            return;
        }
        if (b.id == 7) {
            inventoryPalette = !inventoryPalette;
            initGui();
            return;
        }
        if (b.id == 5) {
            directEdit = false;
            closeForm();
            page = Page.ACTIONS;
            return;
        }
        if (b.id == 3) {
            form = Op.WRAP;
            inventoryPalette = false;
            itemIcon = null;
            icon = 7;
            revealIcon();
            buildForm(null);
            return;
        }
        if (b.id == 4) {
            send(request(Op.SET_HOME));
            return;
        }
        WaypointPacket q = request(form);
        if (form != Op.DELETE) {
            q.name = fields[0].getText()
                .trim();
            if (!WaypointBook.validText(q.name)) {
                status = tr("name");
                return;
            }
            if (fields.length == 4) {
                try {
                    q.x = Integer.parseInt(fields[1].getText());
                    q.y = Integer.parseInt(fields[2].getText());
                    q.z = Integer.parseInt(fields[3].getText());
                } catch (NumberFormatException e) {
                    status = tr("invalid");
                    return;
                }
                if (!WaypointBook.validPosition(q.x, q.y, q.z)) {
                    status = tr("invalid");
                    return;
                }
            }
        }
        send(q);
    }

    @Override
    protected void keyTyped(char c, int key) {
        // A held scan or edit key must not type into the focused name field.
        if (ignoreOpeningRepeats && Keyboard.isRepeatEvent()) return;
        ignoreOpeningRepeats = false;
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
            return;
        }
        if (waiting) return;
        if (form != null) {
            if (colorPicker != null && colorPicker.open) return;
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                for (Object item : buttonList) {
                    GuiButton button = (GuiButton) item;
                    if (button.id == 1) {
                        actionPerformed(button);
                        break;
                    }
                }
            } else if (key == Keyboard.KEY_TAB && fields.length > 0) {
                int next = 0;
                for (int i = 0; i < fields.length; i++) if (fields[i].isFocused()) next = (i + 1) % fields.length;
                for (int i = 0; i < fields.length; i++) fields[i].setFocused(i == next);
            } else for (GuiTextField field : fields) field.textboxKeyTyped(c, key);
        } else if (key == Keyboard.KEY_Z && isCtrlKeyDown() && canUndo) send(request(Op.UNDO));
        else if (key == KeyBindings.waypoints.getKeyCode()) mc.displayGuiScreen(null);
    }
}
