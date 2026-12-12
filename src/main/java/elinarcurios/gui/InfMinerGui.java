package elinarcurios.gui;

import static elinarcurios.gui.MinerDisplay.*;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import com.cleanroommc.modularui.api.UpOrDown;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widget.sizer.Unit;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.machine.MTEComprehensiveMiningPlant;
import elinarcurios.machine.MinerTerminal;
import elinarcurios.machine.MinerTerminal.Entry;
import gregtech.common.gui.modularui.multiblock.base.MTEMultiBlockBaseGui;

public final class InfMinerGui extends MTEMultiBlockBaseGui<MTEComprehensiveMiningPlant> {

    public InfMinerGui(MTEComprehensiveMiningPlant multiblock) {
        super(multiblock);
    }

    @Override
    public ModularPanel build(PosGuiData data, PanelSyncManager sm, UISettings settings) {
        MinerTerminal terminal = new MinerTerminal(multiblock);
        sm.syncValue("miningTerminal", terminal);
        settings.canInteractWith(terminal::canUse);
        return new Panel(new Board(terminal));
    }

    private static final class Panel extends ModularPanel {

        final Board board;

        Panel(Board board) {
            super("elinarMiningPlant");
            this.board = board;
            width(() -> Math.floor(W * fit()), Unit.Measure.PIXEL);
            height(() -> Math.floor(H * fit()), Unit.Measure.PIXEL);
            disableThemeBackground(true);
            disableHoverThemeBackground(true);
            child(board.full());
            child(
                SlotGroupWidget.playerInventory(false)
                    .right(14)
                    .bottom(39)
                    .setEnabledIf(w -> board.bag));
        }

        private double fit() {
            if (!isValid()) return .25;
            return Math.min(
                .25,
                Math.min(
                    Math.max(1, getParentArea().w() - 8) / (double) W,
                    Math.max(1, getParentArea().h() - 8) / (double) H));
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean onKeyPressed(char typedChar, int code) {
            return board.key(typedChar, code) || super.onKeyPressed(typedChar, code);
        }
    }

    static final class Pool {

        final List<Entry> entries = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        String total = "0";
        int row;

        void scroll(int offset) {
            row = Math.max(0, Math.min(rows(entries.size()), row + offset));
        }

        void refresh(MinerTerminal data, boolean fluid, boolean stock, MinerDisplay numbers, Period period) {
            entries.clear();
            labels.clear();
            BigInteger sum = BigInteger.ZERO;
            double rate = 0;
            for (Entry e : data.entries()) {
                if (e.isFluid() != fluid || (stock ? e.amount == 0 : !e.inPool())) continue;
                entries.add(e);
                if (stock) {
                    labels.add(compact(e.amount));
                    sum = sum.add(BigInteger.valueOf(e.amount));
                } else {
                    labels.add(numbers.estimate(e.rate, period, true));
                    rate += e.rate;
                }
            }
            total = stock ? numbers.number(sum) : numbers.estimate(rate, period, false);
            scroll(0);
        }
    }

    static final class Board extends Widget<Board> implements Interactable {

        final MinerTerminal data;
        final MinerDisplay numbers = new MinerDisplay();
        final Pool[][] pages = { { new Pool(), new Pool() }, { new Pool(), new Pool() } };
        final Entry[] selected = new Entry[2];
        Period period = Period.SECOND;
        int page, edit, revision = -1, dragging = -1, dragOffset;
        boolean bag;
        String input = "";
        @SideOnly(Side.CLIENT)
        private MinerRenderer renderer;

        Board(MinerTerminal data) {
            this.data = data;
        }

        void refresh() {
            if (data.revision == revision) return;
            revision = data.revision;
            for (int p = 0; p < pages.length; p++) refreshPage(p);
        }

        private void refreshPage(int p) {
            Pool[] pools = pages[p];
            for (int i = 0; i < pools.length; i++) pools[i].refresh(data, i == 1, p == 1, numbers, period);
            if (selected[p] != null && (p == 0 || selected[p].amount > 0)) return;
            Pool first = pools[0].entries.isEmpty() ? pools[1] : pools[0];
            selected[p] = first.entries.isEmpty() ? null : first.entries.get(0);
        }

        Period displayPeriod() {
            return page == 0 ? period : Period.SECOND;
        }

        boolean overBag(int x, int y) {
            if (!bag) return false;
            int w = Math.max(1, getArea().w()), h = Math.max(1, getArea().h());
            return x >= W - 180 * W / w && x < W - 10 * W / w && y >= H - 119 * H / h && y < H - 35 * H / h;
        }

        Entry at(int x, int y) {
            int side = x >= 1133 ? 1 : 0;
            Pool pool = pages[page][side];
            int i = cell(x, y, side, pool.row, pool.entries.size());
            return i < 0 ? null : pool.entries.get(i);
        }

        @SideOnly(Side.CLIENT)
        int x() {
            return getContext().getMouseX() * W / Math.max(1, getArea().w());
        }

        @SideOnly(Side.CLIENT)
        int y() {
            return getContext().getMouseY() * H / Math.max(1, getArea().h());
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void draw(ModularGuiContext context, WidgetThemeEntry<?> theme) {
            refresh();
            if (renderer == null) renderer = new MinerRenderer();
            renderer.draw(this, getArea().w(), getArea().h(), x(), y());
        }

        @SideOnly(Side.CLIENT)
        void commit() {
            if (edit != 0 && !input.isEmpty()) data.request(edit, Integer.parseInt(input), 0);
            input = "";
            edit = 0;
        }

        @SideOnly(Side.CLIENT)
        boolean key(char c, int code) {
            if (edit == 0) {
                if (bag && code == Keyboard.KEY_ESCAPE) {
                    bag = false;
                    return true;
                }
                return false;
            }
            if (code == Keyboard.KEY_ESCAPE) {
                input = "";
                edit = 0;
            } else if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER || code == Keyboard.KEY_TAB) {
                int previous = edit;
                commit();
                if (code == Keyboard.KEY_TAB) edit = 3 - previous;
            } else if (code == Keyboard.KEY_BACK && !input.isEmpty()) input = input.substring(0, input.length() - 1);
            else if (c >= '0' && c <= '9' && input.length() < 7) input += c;
            return true;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public Result onMousePressed(int button) {
            if (button < 0 || button > 1) return Result.SUCCESS;
            int x = x(), y = y();
            dragging = -1;
            boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
            commit();
            if (overBag(x, y)) return Result.SUCCESS;
            if (x >= 1672 && x < 1770 && y >= 72 && y < 170) {
                data.request(MinerTerminal.POWER, data.enabled ? 0 : 1, 0);
            } else if (y >= 250 && y < 312 && x >= 488 && x < 983) {
                page = (x - 488) / 250;
            } else if (x >= 1375 && x < 1503 && y >= 255 && y < 307) {
                bag = !bag;
            } else if (button == 0 && overEstimate(page, x, y)) {
                period = period.next();
                refreshPage(page);
            } else if (x >= 64 && x < 438 && y >= 735 && y < 831 && (x - 64) % 128 < 118) {
                data.request(MinerTerminal.MODE, 1 + (x - 64) / 128, 0);
            } else if (x >= 65 && x < 436 && ((y >= 378 && y < 444) || (y >= 505 && y < 571))) {
                int target = y < 460 ? MinerTerminal.ORES : MinerTerminal.FLUIDS;
                if (x >= 130 && x < 370) edit = target;
                else {
                    int step = shift ? 10 : 1;
                    data.request(target, x < 130 ? -step : step, 1);
                }
            } else if (x >= 480 && x < 1786 && y >= TOP && y < TOP + GRID) {
                int side = x >= 1133 ? 1 : 0;
                Pool pool = pages[page][side];
                int size = pool.entries.size();
                if (x >= LEFT[side] + 598 && x < LEFT[side] + 623 && rows(size) > 0) {
                    int top = thumbY(size, pool.row);
                    if (y < 436) pool.scroll(-1);
                    else if (y >= 986) pool.scroll(1);
                    else if (y < top) pool.scroll(-9);
                    else if (y >= top + thumb(size)) pool.scroll(9);
                    else {
                        dragging = side;
                        dragOffset = y - top;
                    }
                } else {
                    Entry entry = at(x, y);
                    if (entry != null) {
                        selected[page] = entry;
                        if (page == 1) data.request(MinerTerminal.TAKE, entry.id, button | (shift ? 2 : 0));
                    }
                }
            }
            return Result.SUCCESS;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean onMouseScroll(UpOrDown direction, int amount) {
            if (x() < 480 || x() >= 1786 || y() < 336 || y() >= 1026) return false;
            pages[page][x() >= 1133 ? 1 : 0].scroll(direction.isUp() ? -1 : 1);
            return true;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void onMouseDrag(int button, long time) {
            if (dragging < 0) return;
            Pool pool = pages[page][dragging];
            pool.row = drag(pool.entries.size(), y() - dragOffset);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean onMouseRelease(int button) {
            dragging = -1;
            return true;
        }
    }
}
