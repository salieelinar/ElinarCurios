package elinarcurios.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;

import elinarcurios.ElinarCurios;
import elinarcurios.inventory.ContainerMultiPage;
import elinarcurios.network.QuickDepositPacket;

/** One gesture per storage screen. All coordinates are in the GUI's own (possibly scaled) space. */
final class QuickDeposit {

    interface HitTest {

        Slot at(int x, int y);
    }

    private final ContainerMultiPage container;
    private final HitTest hitTest;
    private boolean active;
    private long visited;
    private int page;
    private int lastX;
    private int lastY;
    private Slot firstClick;
    private long firstClickTime;

    QuickDeposit(Container container, HitTest hitTest) {
        this.container = (ContainerMultiPage) container;
        this.hitTest = hitTest;
    }

    void reset() {
        active = false;
        firstClick = null;
    }

    boolean press(Slot slot, int x, int y, int button) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (button != 0 || !isPlayerSlot(slot)
            || !GuiScreen.isShiftKeyDown()
            || mc.gameSettings.touchscreen
            || mc.thePlayer.inventory.getItemStack() != null) {
            reset();
            return false;
        }

        final long now = Minecraft.getSystemTime();
        final boolean matching = firstClick == slot && page == container.getCurrentPage()
            && now - firstClickTime < 250L;
        active = true;
        // A double click consumes the whole second press, even if the first slot still looks occupied.
        visited = matching ? -1L : 0L;
        page = container.getCurrentPage();
        lastX = x;
        lastY = y;
        firstClick = null;
        if (matching) {
            // The server remembers the first stack even if the client already shows an empty slot.
            send(slot, true);
        } else if (visit(slot)) {
            firstClick = slot;
            firstClickTime = now;
        }
        return true;
    }

    boolean move(int x, int y, int button) {
        if (!active || button != 0) return false;
        if (!GuiScreen.isShiftKeyDown() || page != container.getCurrentPage()
            || Minecraft.getMinecraft().thePlayer.inventory.getItemStack() != null) {
            reset();
            return true;
        }
        if (visited == -1L || x == lastX && y == lastY) return true;
        // Sparse mouse events can span several 18-pixel slots during a fast sweep.
        final int dx = x - lastX;
        final int dy = y - lastY;
        final int steps = Math.max(1, (Math.max(Math.abs(dx), Math.abs(dy)) + 7) / 8);
        for (int i = 1; i <= steps; i++) {
            final Slot slot = hitTest.at(lastX + dx * i / steps, lastY + dy * i / steps);
            if (slot != firstClick) firstClick = null;
            if (isPlayerSlot(slot)) visit(slot);
        }
        lastX = x;
        lastY = y;
        return true;
    }

    boolean release(int x, int y, int button) {
        if (!move(x, y, button)) return false;
        active = false;
        return true;
    }

    private static boolean isPlayerSlot(Slot slot) {
        return slot != null && slot.slotNumber >= ContainerMultiPage.PLAYER_SLOT_START
            && slot.slotNumber < ContainerMultiPage.PLAYER_SLOT_END;
    }

    private boolean visit(Slot slot) {
        final long bit = 1L << (slot.slotNumber - ContainerMultiPage.PLAYER_SLOT_START);
        if ((visited & bit) != 0 || !slot.getHasStack() || !slot.canTakeStack(Minecraft.getMinecraft().thePlayer))
            return false;
        visited |= bit;
        send(slot, false);
        return true;
    }

    private void send(Slot slot, boolean matching) {
        ElinarCurios.networkWrapper
            .sendToServer(new QuickDepositPacket.Message(container.windowId, page, slot.slotNumber, matching));
    }
}
