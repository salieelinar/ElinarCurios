package elinarcurios.gui;

/*
 * Created by WanionCane(https://github.com/WanionCane). This Source Code Form is subject to the terms of the Mozilla
 * Public License, v. 2.0. If a copy of the MPL was not distributed with this file, You can obtain one at
 * http://mozilla.org/MPL/2.0/.
 */

import java.util.Iterator;

import javax.annotation.Nonnull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiLabel;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import elinarcurios.ElinarCurios;
import elinarcurios.client.HoneycombStyle;
import elinarcurios.client.RenderItemInfinity;
import elinarcurios.client.WaypointWorldPicker;
import elinarcurios.gui.BackpackButton.Style;
import elinarcurios.inventory.ContainerInfiniteBackpack;
import elinarcurios.inventory.InventoryInfiniteBackpack;
import elinarcurios.item.ItemInfiniteBackpack;
import elinarcurios.network.EquipUnequipBagPacket;
import elinarcurios.network.InfiniteBagClick;
import elinarcurios.network.RequestCurrentPagePacket;
import elinarcurios.network.SetBagSettingPacket;
import elinarcurios.network.SwitchPagePacket;
import elinarcurios.network.ToggleBuffPacket;
import elinarcurios.player.BackpackBuffHandler;
import elinarcurios.util.BagSettings;

public final class GuiInfiniteBackpack extends GuiContainer {

    private static final RenderItemInfinity renderItemInfinity = new RenderItemInfinity();
    private final boolean fromWearing;
    private static final int EAR_HEIGHT = 12;
    private static final int CONFIRM_WIDTH = 240;
    private static final int CONFIRM_HEIGHT = 82;
    private boolean confirmingUnequip;
    private BackpackButton keepWearing;
    private BackpackButton confirmUnequip;

    // Extra configuration overlay (movement / perception), opened from the top bar.
    private static final int BTN_EXTRA_CONFIG = 200;
    private static final int BTN_EXTRA_DONE = 201;
    private static final int BTN_BIND_AE = 202;
    private String aeFeedback = "";
    private int aeFeedbackTicks;
    private static final int BTN_EXTRA_BASE = 300;
    private static final int BUTTONS_PER_SETTING = 4;
    private static final int BTN_EXTRA_PAGE_BASE = 500;
    private static final int CONFIG_PAGE_SLOTS = 8;
    private static final int ACTIVE_CONFIG_PAGES = BagSettings.PAGE_APPEARANCE;
    private static final int PANEL_WIDTH = 420;
    private static final int PANEL_HEIGHT = 236;
    private static final int ROW_TOP = 51;
    private static final int ROW_HEIGHT = 14;
    private static final int VALUE_BOX_WIDTH = 42;
    private static final int SLIDER_WIDTH = 100;
    private static final int PALETTE_X = 116, PALETTE_OFFSET = 15;
    private static final int SWATCH_WIDTH = 36, SWATCH_HEIGHT = 20, SWATCH_COLUMNS = 8;
    private static final int HUD_ROW_HEIGHT = 18, HUD_TOP = 47, HUD_BOTTOM = 158;
    private static final int HUD_TRACK_X = 408, HUD_TRACK_HEIGHT = HUD_BOTTOM - HUD_TOP;
    private static final int HUD_PREVIEW_TOP = HUD_BOTTOM + 3, HUD_PREVIEW_HEIGHT = 60;
    private int hudScroll, hudThumbGrab = -1, dragSetting = -1, dragValue;
    private boolean extraConfigOpen;
    private int configPage = 1;
    private GuiTextField valueEditor;
    private int valueEditorId = -1;

    private final QuickDeposit quickDeposit = new QuickDeposit(inventorySlots, this::getSlotAtPosition);
    private Slot clickedSlot;
    private boolean isRightMouseClick;
    private GuiButton selectedButton;
    private ItemStack draggedStack;
    private int field_147011_y;
    private int field_147010_z;
    private Slot returningStackDestSlot;
    private long returningStackTime;
    private ItemStack returningStack;
    private Slot field_146985_D;
    private long field_146986_E;
    private int field_146987_F;
    private int field_146988_G;
    private boolean field_146995_H;
    private int field_146996_I;
    private long field_146997_J;
    private Slot field_146998_K;
    private int field_146992_L;
    private boolean field_146993_M;
    private ItemStack field_146994_N;

    public GuiInfiniteBackpack(@Nonnull final ItemStack bagStack, final boolean fromWearing,
        final InventoryPlayer inventoryPlayer) {
        super(new ContainerInfiniteBackpack(bagStack, inventoryPlayer));
        this.fromWearing = fromWearing;
        xSize = 500;
        ySize = 304 + EAR_HEIGHT;
        // Shift the client container's display coordinates together; slot IDs and inventories stay in order.
        for (Object entry : inventorySlots.inventorySlots) {
            ((Slot) entry).yDisplayPosition += 26 + EAR_HEIGHT;
        }
    }

    private int panelX() {
        return (width - PANEL_WIDTH) / 2;
    }

    private int panelY() {
        return (height - PANEL_HEIGHT) / 2;
    }

    private static String ui(String key) {
        return I18n.format("elinarcurios.bagui." + key);
    }

    @Override
    public void initGui() {
        super.initGui();
        quickDeposit.reset();
        cancelValueEditor();
        resetHoneycombScroll();
        buttonList.clear();
        final int bodyTop = guiTop + EAR_HEIGHT;
        final int dialogX = (width - CONFIRM_WIDTH) / 2;
        final int dialogY = (height - CONFIRM_HEIGHT) / 2;
        keepWearing = new BackpackButton(-1, dialogX + 62, dialogY + 48, 80, 16, ui("keep"), Style.ACTION);
        confirmUnequip = new BackpackButton(-2, dialogX + 149, dialogY + 48, 79, 16, ui("confirm"), Style.TAB);
        confirmUnequip.selected = true;
        buttonList.add(
            new BackpackButton(
                0,
                guiLeft + 10,
                bodyTop + 286,
                88,
                16,
                I18n.format(fromWearing ? "button.elinarcurios.unequip" : "button.elinarcurios.equip"),
                Style.CLASP));

        final boolean[] flags = ItemInfiniteBackpack.getBuffFlags(getContainer().getBagStack());
        for (int i = 0; i < flags.length; i++) {
            BackpackButton toggle = new BackpackButton(
                1 + i,
                guiLeft + 443,
                bodyTop + 230 + i * 26,
                46,
                15,
                stateLabel(flags[i]),
                Style.SWITCH);
            toggle.selected = flags[i];
            buttonList.add(toggle);
        }
        final int currentPage = getContainer().getCurrentPage();
        for (int i = 0; i < ItemInfiniteBackpack.PAGE_COUNT; i++) {
            BackpackButton tab = new BackpackButton(
                100 + i,
                guiLeft + 72 + i * 19,
                bodyTop + 26,
                16,
                13,
                Integer.toString(i + 1),
                Style.TAB);
            tab.selected = i == currentPage;
            buttonList.add(tab);
        }
        // Ask the server which page is active (query only, never switches). The client-side
        // copy of a worn bag is stale after page switches (it is only synced on
        // equip/unequip/login), so the remembered page must come from the server; the reply
        // refreshes the tab highlight. Sending a SwitchPagePacket here would be destructive:
        // the server would switch (and re-remember) the page back to the stale client value.
        ElinarCurios.networkWrapper.sendToServer(new RequestCurrentPagePacket.Message());

        buttonList.add(
            new BackpackButton(
                BTN_EXTRA_CONFIG,
                guiLeft + 425,
                bodyTop + 6,
                64,
                15,
                I18n.format("button.elinarcurios.extra"),
                Style.ACTION));
        buildExtraConfigButtons();
    }

    private void buildExtraConfigButtons() {
        final int x = panelX();
        final int y = panelY();
        buttonList.add(
            new BackpackButton(
                BTN_EXTRA_DONE,
                x + 359,
                y + 6,
                49,
                15,
                I18n.format("button.elinarcurios.extra.done"),
                Style.ACTION));
        buttonList.add(
            new BackpackButton(
                BTN_BIND_AE,
                x + 351,
                rowY(BagSettings.AE_PICKUP) + ROW_HEIGHT,
                53,
                12,
                ui("ae.bind"),
                Style.ACTION));
        for (int page = 1; page <= CONFIG_PAGE_SLOTS; page++) {
            boolean available = page <= ACTIVE_CONFIG_PAGES;
            BackpackButton tab = new BackpackButton(
                BTN_EXTRA_PAGE_BASE + page,
                x + 16,
                y + 51 + (page - 1) * 21,
                83,
                17,
                ui(available ? "category." + page : "category.pending"),
                available ? Style.CATEGORY : Style.PENDING);
            tab.enabled = available;
            if (available) tab.withCategoryIcon(page);
            buttonList.add(tab);
        }
        for (int id = 0; id < BagSettings.COUNT; id++) {
            if (BagSettings.pageOf(id) == 0 || id == BagSettings.HUD_COLOR
                || id == BagSettings.HUD_CURVATURE
                || !BackpackBuffHandler.isAvailable(id)) continue;
            final int row = rowY(id);
            final int button = BTN_EXTRA_BASE + id * BUTTONS_PER_SETTING;
            if (BagSettings.isChoice(id)) {
                int choices = (int) BagSettings.maxValue(id) + 1;
                boolean inline = id == BagSettings.HUD_CURVE_MODE;
                int left = x + (inline ? 176 : 198);
                int width = inline ? 39 : 208 / choices;
                for (int i = 0; i < choices; i++) {
                    String label = I18n.format(BagSettings.LANG_KEYS[id] + "." + i);
                    buttonList
                        .add(new BackpackButton(button + i, left + i * width, row, width - 2, 12, label, Style.STEP));
                }
            } else if (BagSettings.isBoolean(id)) {
                buttonList.add(new BackpackButton(button, x + 351, row, 53, 12, "", Style.SWITCH));
            } else {
                buttonList.add(new BackpackButton(button, x + 325, row, 14, 12, "-", Style.STEP));
                buttonList.add(new BackpackButton(button + 1, x + 387, row, 17, 12, "+", Style.STEP));
            }
        }
        refreshConfigVisibility();
        refreshExtraConfig();
    }

    private int rowY(int id) {
        int page = BagSettings.pageOf(id);
        int spacing = page == BagSettings.PAGE_WAYPOINTS ? HUD_ROW_HEIGHT : ROW_HEIGHT;
        int y = panelY() + ROW_TOP + BagSettings.rowOf(id) * spacing;
        if (page == 2) {
            y += 10;
            if (id >= BagSettings.BUFF_RESISTANCE) y += 10;
            if (id >= BagSettings.MINE_LIGHT) y += 10;
        }
        if (page == BagSettings.PAGE_APPEARANCE) y += 5 + BagSettings.rowOf(id) * 7;
        return y;
    }

    private static String stateLabel(boolean enabled) {
        return I18n.format(enabled ? "elinarcurios.config.on" : "elinarcurios.config.off");
    }

    private void setExtraConfigOpen(final boolean open) {
        extraConfigOpen = open;
        resetHoneycombScroll();
        if (open) configPage = 1;
        cancelValueEditor();
        refreshConfigVisibility();
        refreshExtraConfig();
    }

    /** Shows the current page's controls and all category buttons. */
    private void refreshConfigVisibility() {
        for (Object o : buttonList) {
            final GuiButton b = (GuiButton) o;
            if (b.id == BTN_BIND_AE) {
                b.visible = extraConfigOpen && configPage == BagSettings.PAGE_EFFECTS;
            } else if (b.id == BTN_EXTRA_DONE) {
                b.visible = extraConfigOpen;
            } else if (b.id >= BTN_EXTRA_PAGE_BASE) {
                b.visible = extraConfigOpen;
                if (b instanceof BackpackButton) {
                    ((BackpackButton) b).selected = b.id - BTN_EXTRA_PAGE_BASE == configPage;
                }
            } else if (b.id >= BTN_EXTRA_BASE) {
                final int settingId = (b.id - BTN_EXTRA_BASE) / BUTTONS_PER_SETTING;
                b.visible = extraConfigOpen && BagSettings.pageOf(settingId) == configPage
                    && BagSettings.visibleForModel(getContainer().getBagStack(), settingId)
                    && BackpackBuffHandler.isAvailable(settingId);
            } else {
                b.visible = !extraConfigOpen;
            }
        }
    }

    /** Re-reads the bag NBT and refreshes the toggle labels (state packet / page refresh). */
    public void refreshExtraConfig() {
        if (extraConfigOpen && configPage == BagSettings.PAGE_APPEARANCE) refreshConfigVisibility();
        ItemStack bag = getContainer().getBagStack();
        if (!BagSettings.manualCurvature(bag)) {
            if (dragSetting == BagSettings.HUD_CURVATURE) dragSetting = -1;
            if (valueEditorId == BagSettings.HUD_CURVATURE) cancelValueEditor();
        }
        for (Object o : buttonList) {
            final GuiButton b = (GuiButton) o;
            if (b.id < BTN_EXTRA_BASE || b.id >= BTN_EXTRA_PAGE_BASE) continue;
            final int settingId = (b.id - BTN_EXTRA_BASE) / BUTTONS_PER_SETTING;
            if (settingId < 0 || settingId >= BagSettings.COUNT) continue;
            if (b instanceof BackpackButton && BagSettings.isChoice(settingId)) {
                int choice = (b.id - BTN_EXTRA_BASE) % BUTTONS_PER_SETTING;
                ((BackpackButton) b).selected = BagSettings.getFloat(bag, settingId) == choice;
            } else if (b instanceof BackpackButton && BagSettings.isBoolean(settingId)) {
                b.enabled = BagSettings.editable(bag, settingId);
                boolean enabled = BagSettings.getBoolean(bag, settingId);
                ((BackpackButton) b).selected = enabled;
                b.displayString = stateLabel(enabled);
            }
        }
    }

    // ---------------------------------------------------------------- numeric value editor

    private int valueBoxX(int id) {
        return panelX() + (id == BagSettings.HUD_CURVATURE ? 362 : 342);
    }

    /**
     * Row whose value label is under the mouse, or -1. Clicking the value field lets the player type
     * an exact number (the +/- buttons stay for small adjustments; 65535 would otherwise be 65535
     * clicks).
     */
    private int valueSettingAt(final int mouseX, final int mouseY) {
        for (int id = 0; id < BagSettings.COUNT; id++) {
            if (BagSettings.pageOf(id) != configPage || id == BagSettings.HUD_RANGE
                || id == BagSettings.HUD_COLOR
                || BagSettings.isChoice(id)
                || BagSettings.isBoolean(id)
                || !BackpackBuffHandler.isAvailable(id)) continue;
            if (mouseX >= valueBoxX(id) && mouseX < valueBoxX(id) + VALUE_BOX_WIDTH
                && mouseY >= rowY(id)
                && mouseY < rowY(id) + 12
                && BagSettings.editable(getContainer().getBagStack(), id)) return id;
        }
        return -1;
    }

    private void beginValueEdit(final int settingId) {
        final float value = BagSettings.getFloat(getContainer().getBagStack(), settingId);
        final String text = BagSettings.pageOf(settingId) == 1 ? String.format(java.util.Locale.ROOT, "%.1f", value)
            : Integer.toString(Math.round(value));
        valueEditor = new GuiTextField(
            fontRendererObj,
            valueBoxX(settingId) + 2,
            rowY(settingId) + 2,
            VALUE_BOX_WIDTH - 4,
            9);
        valueEditor.setMaxStringLength(7);
        valueEditor.setEnableBackgroundDrawing(false);
        valueEditor.setTextColor(BackpackButton.INK);
        valueEditor.setText(text);
        valueEditor.setCursorPositionEnd();
        valueEditor.setSelectionPos(0);
        valueEditor.setFocused(true);
        valueEditorId = settingId;
    }

    private void cancelValueEditor() {
        valueEditor = null;
        valueEditorId = -1;
    }

    /** Parses the typed value, writes it to the bag NBT and syncs it to the server. */
    private void commitValueEditor() {
        if (valueEditor == null || valueEditorId < 0) return;
        final int settingId = valueEditorId;
        final String text = valueEditor.getText()
            .trim();
        float value;
        try {
            value = BagSettings.pageOf(settingId) == 1 ? Float.parseFloat(text) : Integer.parseInt(text);
        } catch (final NumberFormatException invalid) {
            cancelValueEditor();
            return;
        }
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            cancelValueEditor();
            return;
        }
        cancelValueEditor();
        storeSetting(settingId, value);
    }

    private boolean isMouseOverValueEditor(final int mouseX, final int mouseY) {
        return valueEditor != null && mouseX >= valueEditor.xPosition
            && mouseX < valueEditor.xPosition + valueEditor.width
            && mouseY >= valueEditor.yPosition
            && mouseY < valueEditor.yPosition + valueEditor.height;
    }

    private void handleExtraConfigButton(final int local) {
        cancelValueEditor();
        final int settingId = local / BUTTONS_PER_SETTING;
        final int action = local % BUTTONS_PER_SETTING;
        if (settingId < 0 || settingId >= BagSettings.COUNT) return;
        final ItemStack bag = getContainer().getBagStack();
        if (!ItemInfiniteBackpack.isInfiniteBackpack(bag)) return;

        final float current = BagSettings.getFloat(bag, settingId);
        final float next;
        if (BagSettings.isChoice(settingId)) {
            next = action;
        } else if (BagSettings.isBoolean(settingId)) {
            next = current != 0F ? 0F : 1F;
        } else {
            final float step = BagSettings.step(settingId)
                * (isShiftKeyDown() && settingId != BagSettings.HUD_RANGE ? 10F : 1F);
            next = action == 1 ? current + step : current - step;
        }
        storeSetting(settingId, next);
    }

    private void storeSetting(int settingId, float value) {
        final ItemStack bag = getContainer().getBagStack();
        if (!ItemInfiniteBackpack.isInfiniteBackpack(bag)) return;
        final float stored = BagSettings.set(bag, settingId, value);
        ElinarCurios.networkWrapper.sendToServer(new SetBagSettingPacket.Message(settingId, stored));
        refreshExtraConfig();
    }

    private ContainerInfiniteBackpack getContainer() {
        return (ContainerInfiniteBackpack) inventorySlots;
    }

    public void refreshBuffButtons() {
        final boolean[] flags = ItemInfiniteBackpack.getBuffFlags(getContainer().getBagStack());
        for (Object entry : buttonList) {
            if (!(entry instanceof BackpackButton)) continue;
            BackpackButton button = (BackpackButton) entry;
            if (button.id >= 1 && button.id <= flags.length) {
                button.selected = flags[button.id - 1];
                button.displayString = stateLabel(button.selected);
            }
        }
    }

    @Override
    protected void actionPerformed(final GuiButton button) {
        if (!button.enabled) return;
        quickDeposit.reset();
        if (button.id == 0) {
            if (fromWearing) confirmingUnequip = true;
            else changeWearState(EquipUnequipBagPacket.EQUIP);
        } else if (button.id == BTN_EXTRA_CONFIG) {
            setExtraConfigOpen(true);
        } else if (button.id == BTN_BIND_AE) {
            aeFeedbackTicks = 0;
            selectedButton = null;
            WaypointWorldPicker.INSTANCE.beginBinding(mc, this);
        } else if (button.id == BTN_EXTRA_DONE) {
            setExtraConfigOpen(false);
        } else if (button.id >= BTN_EXTRA_PAGE_BASE) {
            cancelValueEditor();
            resetHoneycombScroll();
            configPage = button.id - BTN_EXTRA_PAGE_BASE;
            refreshConfigVisibility();
            refreshExtraConfig();
        } else if (button.id >= BTN_EXTRA_BASE) {
            handleExtraConfigButton(button.id - BTN_EXTRA_BASE);
        } else if (button.id >= 1 && button.id <= ItemInfiniteBackpack.BUFF_KEYS.length) {
            ElinarCurios.networkWrapper.sendToServer(new ToggleBuffPacket.Message((byte) (button.id - 1)));
        } else if (button.id >= 100 && button.id < 100 + ItemInfiniteBackpack.PAGE_COUNT) {
            ElinarCurios.networkWrapper.sendToServer(new SwitchPagePacket.Message((byte) (button.id - 100)));
        }
    }

    private void changeWearState(byte action) {
        ElinarCurios.networkWrapper.sendToServer(new EquipUnequipBagPacket.Message(action));
        mc.thePlayer.closeScreen();
    }

    /** Called when the server confirms a page switch: highlight the new active tab. */
    public void refreshPageButtons(final int page) {
        for (Object o : buttonList) {
            if (o instanceof BackpackButton) {
                final BackpackButton b = (BackpackButton) o;
                if (b.id >= 100 && b.id < 100 + ItemInfiniteBackpack.PAGE_COUNT) {
                    b.selected = b.id - 100 == page;
                }
            }
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(final float par1, final int par2, final int par3) {
        BackpackButton.background(mc, BackpackButton.INVENTORY, guiLeft, guiTop, xSize, ySize);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(final int mouseX, final int mouseY) {
        fontRendererObj.drawString(I18n.format("container.infiniteBackpack"), 40, EAR_HEIGHT + 10, BackpackButton.INK);
        fontRendererObj.drawString(ui("storage"), 10, EAR_HEIGHT + 28, BackpackButton.MUTED);
        fontRendererObj.drawString("27 × 9", 452, EAR_HEIGHT + 28, BackpackButton.MUTED);
        fontRendererObj.drawString(I18n.format("container.inventory"), 170, EAR_HEIGHT + 209, BackpackButton.INK);
        fontRendererObj.drawString(ui(fromWearing ? "equipment" : "notWorn"), 65, EAR_HEIGHT + 232, BackpackButton.INK);
        if (!fromWearing) {
            fontRendererObj.drawString(ui("held"), 65, EAR_HEIGHT + 246, BackpackButton.MUTED);
            fontRendererObj.drawString(ui("whenWorn"), 362, EAR_HEIGHT + 214, BackpackButton.MUTED);
        }
        for (int i = 0; i < ItemInfiniteBackpack.BUFF_KEYS.length; i++) {
            fontRendererObj.drawString(
                I18n.format(ItemInfiniteBackpack.BUFF_LANG_KEYS[i]),
                362,
                EAR_HEIGHT + 233 + i * 26,
                BackpackButton.INK);
        }
    }

    private float screenScale() {
        int w = extraConfigOpen ? PANEL_WIDTH : xSize;
        int h = extraConfigOpen ? PANEL_HEIGHT : ySize;
        return Math.min(1F, Math.min((float) width / w, (float) height / h));
    }

    private int localPosition(int position, int extent) {
        return (int) Math.floor((position - extent / 2F) / screenScale() + extent / 2F);
    }

    @Override
    public void drawScreen(final int mouseX, final int mouseY, final float partialTick) {
        drawDefaultBackground();
        final float scale = screenScale();
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(width * (1 - scale) / 2, height * (1 - scale) / 2, 0);
            GL11.glScalef(scale, scale, 1);
            final int x = localPosition(mouseX, width);
            final int y = localPosition(mouseY, height);
            if (extraConfigOpen) drawExtraConfigScreen(x, y);
            else if (confirmingUnequip) {
                drawInventoryScreen(-10000, -10000, partialTick);
                drawUnequipConfirmation(x, y);
            } else drawInventoryScreen(x, y, partialTick);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void drawUnequipConfirmation(int mouseX, int mouseY) {
        int x = (width - CONFIRM_WIDTH) / 2;
        int y = (height - CONFIRM_HEIGHT) / 2;
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        drawRect(guiLeft, guiTop + EAR_HEIGHT, guiLeft + xSize, guiTop + ySize, 0xB01E2A37);
        BackpackButton.background(mc, BackpackButton.UNEQUIP, x, y, CONFIRM_WIDTH, CONFIRM_HEIGHT);
        String question = ui("farewell");
        fontRendererObj
            .drawString(question, x + 145 - fontRendererObj.getStringWidth(question) / 2, y + 28, BackpackButton.INK);
        keepWearing.drawButton(mc, mouseX, mouseY);
        confirmUnequip.drawButton(mc, mouseX, mouseY);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private void drawInventoryScreen(int mouseX, int mouseY, float partialTick) {
        GL11.glDisable(GL11.GL_LIGHTING);
        drawGuiContainerBackgroundLayer(partialTick, mouseX, mouseY);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (Object aButtonList : buttonList) ((GuiButton) aButtonList).drawButton(mc, mouseX, mouseY);
        for (Object aLabelList : labelList) ((GuiLabel) aLabelList).func_146159_a(mc, mouseX, mouseY);
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glPushMatrix();
        GL11.glTranslatef((float) guiLeft, (float) guiTop, 0.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        Slot theSlot = null;
        short short1 = 240;
        short short2 = 240;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, short1, short2);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int k1;

        for (int i1 = 0; i1 < inventorySlots.inventorySlots.size(); ++i1) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(i1);
            drawSlot(slot);

            if (isMouseOverSlot(slot, mouseX, mouseY) && slot.func_111238_b()) {
                theSlot = slot;
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                int j1 = slot.xDisplayPosition;
                k1 = slot.yDisplayPosition;
                GL11.glColorMask(true, true, true, false);
                drawGradientRect(j1, k1, j1 + 16, k1 + 16, BackpackButton.SLOT_HOVER, BackpackButton.SLOT_HOVER);
                GL11.glColorMask(true, true, true, true);
                GL11.glEnable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            }
        }

        // Forge: Force lighting to be disabled as there are some issue where lighting would
        // incorrectly be applied based on items that are in the inventory.
        GL11.glDisable(GL11.GL_LIGHTING);
        drawGuiContainerForegroundLayer(mouseX, mouseY);
        GL11.glEnable(GL11.GL_LIGHTING);
        InventoryPlayer inventoryplayer = mc.thePlayer.inventory;
        ItemStack itemstack = draggedStack == null ? inventoryplayer.getItemStack() : draggedStack;

        if (itemstack != null) {
            byte b0 = 8;
            k1 = draggedStack == null ? 8 : 16;
            String s = null;

            if (draggedStack != null && isRightMouseClick) {
                itemstack = itemstack.copy();
                itemstack.stackSize = MathHelper.ceiling_float_int((float) itemstack.stackSize / 2.0F);
            } else if (field_147007_t && field_147008_s.size() > 1) {
                itemstack = itemstack.copy();
                itemstack.stackSize = field_146996_I;

                if (itemstack.stackSize == 0) {
                    s = EnumChatFormatting.YELLOW + "0";
                }
            }

            drawItemStack(itemstack, mouseX - guiLeft - b0, mouseY - guiTop - k1, s);
        }

        if (returningStack != null) {
            float f1 = (float) (Minecraft.getSystemTime() - returningStackTime) / 100.0F;

            if (f1 >= 1.0F) {
                f1 = 1.0F;
                returningStack = null;
            }

            k1 = returningStackDestSlot.xDisplayPosition - field_147011_y;
            int j2 = returningStackDestSlot.yDisplayPosition - field_147010_z;
            int l1 = field_147011_y + (int) ((float) k1 * f1);
            int i2 = field_147010_z + (int) ((float) j2 * f1);
            drawItemStack(returningStack, l1, i2, null);
        }

        GL11.glPopMatrix();

        if (inventoryplayer.getItemStack() == null && theSlot != null && theSlot.getHasStack()) {
            ItemStack itemstack1 = theSlot.getStack();
            renderToolTip(itemstack1, mouseX, mouseY);
        }

        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.enableStandardItemLighting();
    }

    private String valueLabel(final int id, final float value) {
        if (id == BagSettings.HUD_TRANSPARENCY || id == BagSettings.HUD_CURVATURE) return Math.round(value) + "%";
        if (id == BagSettings.HUD_RANGE) {
            int range = BagSettings.hudRange(value);
            return range == Integer.MAX_VALUE ? I18n.format("elinarcurios.config.unlimited") : Integer.toString(range);
        }
        if (id == BagSettings.ITEM_MAGNET_RADIUS && value == 0F) return stateLabel(false);
        if (BagSettings.pageOf(id) == 1) return String.format(java.util.Locale.ROOT, "%.1f", value);
        return Integer.toString(Math.round(value));
    }

    private void drawExtraConfigScreen(final int mouseX, final int mouseY) {
        final int x = panelX();
        final int y = panelY();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        BackpackButton.background(mc, BackpackButton.SETTINGS, x, y, PANEL_WIDTH, PANEL_HEIGHT);
        fontRendererObj.drawString(I18n.format("elinarcurios.config.title"), x + 40, y + 10, BackpackButton.INK);
        fontRendererObj.drawString(ui("categories"), x + 17, y + 37, BackpackButton.MUTED);
        fontRendererObj.drawString(ui("category." + configPage), x + 115, y + 35, BackpackButton.INK);
        fontRendererObj
            .drawString("0" + configPage + " / 0" + CONFIG_PAGE_SLOTS, x + 366, y + 35, BackpackButton.MUTED);
        if (configPage == 2) {
            drawGroupTitle(BagSettings.HEALTH_BONUS, "health");
            drawGroupTitle(BagSettings.BUFF_RESISTANCE, "buffs");
            drawGroupTitle(BagSettings.MINE_LIGHT, "lighting");
        }
        drawConfigButtons(mouseX, mouseY, true);
        if (configPage != BagSettings.PAGE_WAYPOINTS) {
            drawConfigRows(mouseX, mouseY);
            return;
        }

        // Keep the preview, title and category tabs stationary while the rows scroll.
        int contentY = hudContentY(mouseY);
        drawHoneycombPreview(getContainer().getBagStack(), mouseX, contentY);
        drawHudScrollBar(mouseX, mouseY);
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        float panelScale = screenScale();
        float origin = height * (1 - panelScale) / 2;
        int top = Math.round((origin + (y + HUD_TOP) * panelScale) * scale);
        int bottom = Math.round((origin + (y + HUD_BOTTOM) * panelScale) * scale);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(0, mc.displayHeight - bottom, mc.displayWidth, bottom - top);
            GL11.glTranslatef(0, -hudScroll, 0);
            drawConfigRows(mouseX, contentY);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawConfigRows(int mouseX, int mouseY) {
        int x = panelX(), y = panelY();
        final ItemStack bag = getContainer().getBagStack();
        for (int id = 0; id < BagSettings.COUNT; id++) {
            if (BagSettings.pageOf(id) != configPage || !BackpackBuffHandler.isAvailable(id)
                || !BagSettings.visibleForModel(bag, id)) continue;
            int row = rowY(id);
            boolean editable = BagSettings.editable(bag, id);
            // Curvature shares its label and row background with the Auto / Manual buttons.
            if (id != BagSettings.HUD_CURVATURE) {
                drawRect(
                    x + 114,
                    row - 1,
                    x + 407,
                    row + 12,
                    (BagSettings.rowOf(id) % 2 == 0) ? 0xFF384C5F : 0xFF3D5164);
                int ink = editable ? BackpackButton.INK : 0x96A6B4;
                fontRendererObj.drawString(I18n.format(BagSettings.LANG_KEYS[id]), x + 119, row + 2, ink);
            }
            if (id == BagSettings.HUD_COLOR) {
                drawHoneycombOptions(bag, mouseX, mouseY);
            } else if (!BagSettings.isBoolean(id) && !BagSettings.isChoice(id)) {
                int left = valueBoxX(id);
                float value;
                if (id == BagSettings.HUD_CURVATURE || id == BagSettings.HUD_TRANSPARENCY) {
                    value = id == BagSettings.HUD_CURVATURE ? (float) (curvature(bag) * 100) : transparency(bag);
                    drawHudSlider(id, value, editable);
                } else {
                    value = BagSettings.getFloat(bag, id);
                }
                if (editable) {
                    drawRect(
                        left,
                        row,
                        left + VALUE_BOX_WIDTH,
                        row + 12,
                        id == valueEditorId ? 0xFFCC91A9 : 0xFF70879A);
                    drawRect(left + 1, row + 1, left + VALUE_BOX_WIDTH - 1, row + 11, 0xFF2E4051);
                }
                if (id != valueEditorId) {
                    String label = valueLabel(id, value);
                    fontRendererObj.drawString(
                        label,
                        left + (VALUE_BOX_WIDTH - fontRendererObj.getStringWidth(label)) / 2,
                        row + 2,
                        BackpackButton.INK);
                }
            }
        }
        if (configPage == BagSettings.PAGE_EFFECTS) {
            int row = rowY(BagSettings.AE_PICKUP) + ROW_HEIGHT;
            drawRect(x + 114, row - 1, x + 407, row + 12, 0xFF384C5F);
            fontRendererObj.drawString(ui("ae.station"), x + 119, row + 2, BackpackButton.INK);
            Long key = BagSettings.aeKey(bag);
            String label = key == null ? ui("ae.unbound") : "Key " + key;
            fontRendererObj.drawString(
                label,
                x + 345 - fontRendererObj.getStringWidth(label),
                row + 2,
                key == null ? BackpackButton.MUTED : 0xB0EBD4);
            if (aeFeedbackTicks > 0) {
                fontRendererObj.drawSplitString(
                    I18n.format("elinarcurios.ae." + aeFeedback),
                    x + 119,
                    row + 19,
                    280,
                    "bound".equals(aeFeedback) ? 0xB0EBD4 : 0xFFD09D);
            }
        }
        if (configPage == BagSettings.PAGE_PROTECTION) {
            // Read-only status, deliberately outside the setting and packet ID space.
            int row = rowY(BagSettings.BLOCK_CLEAR) + ROW_HEIGHT;
            drawRect(x + 114, row - 1, x + 407, row + 12, 0xFF3D5164);
            fontRendererObj.drawString(ui("keepBag"), x + 119, row + 2, BackpackButton.INK);
            String always = ui("alwaysOn");
            int left = x + 400 - fontRendererObj.getStringWidth(always);
            int lock = 0xFFB0DBC9;
            drawRect(left - 11, row + 5, left - 4, row + 10, lock);
            drawRect(left - 10, row + 2, left - 5, row + 5, lock);
            drawRect(left - 9, row + 3, left - 6, row + 5, 0xFF3D5164);
            fontRendererObj.drawString(always, left, row + 2, lock);
        }
        if (configPage == BagSettings.PAGE_APPEARANCE) {
            fontRendererObj.drawSplitString(ui("outfit.hint"), x + 119, y + 128, 280, BackpackButton.MUTED);
        }
        if (valueEditor != null) valueEditor.drawTextBox();
        drawConfigButtons(mouseX, mouseY, false);
    }

    private void drawConfigButtons(int mouseX, int mouseY, boolean fixed) {
        for (Object o : buttonList) {
            final GuiButton button = (GuiButton) o;
            if (!button.visible || fixed != (button.id == BTN_EXTRA_DONE || button.id >= BTN_EXTRA_PAGE_BASE)) continue;
            button.drawButton(mc, mouseX, mouseY);
        }
    }

    private void resetHoneycombScroll() {
        hudScroll = 0;
        hudThumbGrab = dragSetting = -1;
    }

    private int hudScrollLimit() {
        int end = rowY(BagSettings.HUD_COLOR) + PALETTE_OFFSET + 2 * SWATCH_HEIGHT;
        return Math.max(0, end - panelY() - HUD_BOTTOM);
    }

    private int hudContentY(int mouseY) {
        int y = mouseY - panelY();
        return y >= HUD_TOP && y < HUD_BOTTOM ? mouseY + hudScroll : -10000;
    }

    private int hudThumbHeight() {
        return Math.max(12, HUD_TRACK_HEIGHT * HUD_TRACK_HEIGHT / (HUD_TRACK_HEIGHT + hudScrollLimit()));
    }

    private int hudThumbY() {
        int travel = HUD_TRACK_HEIGHT - hudThumbHeight();
        return panelY() + HUD_TOP + Math.round(travel * (float) hudScroll / hudScrollLimit());
    }

    private boolean overHudTrack(int mouseX, int mouseY) {
        int x = mouseX - panelX() - HUD_TRACK_X;
        int y = mouseY - panelY();
        return x >= 0 && x < 8 && y >= HUD_TOP && y < HUD_BOTTOM && hudScrollLimit() > 0;
    }

    private void drawHudScrollBar(int mouseX, int mouseY) {
        if (hudScrollLimit() == 0) return;
        int x = panelX() + HUD_TRACK_X, top = panelY() + HUD_TOP;
        int thumb = hudThumbY(), end = thumb + hudThumbHeight();
        boolean active = hudThumbGrab >= 0 || overHudTrack(mouseX, mouseY);
        drawRect(x, top, x + 7, top + HUD_TRACK_HEIGHT, 0xFF203143);
        drawRect(x + 1, thumb + 1, x + 6, end - 1, active ? 0xFFE1AAC6 : 0xFF70879A);
        int mid = (thumb + end) / 2;
        for (int i = -2; i <= 2; i += 2) drawRect(x + 2, mid + i, x + 5, mid + i + 1, 0xFFE7EDF0);
    }

    private void dragHudThumb(int mouseY) {
        float t = (float) (mouseY - panelY() - HUD_TOP - hudThumbGrab) / (HUD_TRACK_HEIGHT - hudThumbHeight());
        hudScroll = Math.round(Math.max(0, Math.min(1, t)) * hudScrollLimit());
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (!extraConfigOpen || configPage != BagSettings.PAGE_WAYPOINTS || hudThumbGrab >= 0 || dragSetting >= 0)
            return;
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = localPosition(Mouse.getEventX() * width / mc.displayWidth, width) - panelX();
        int y = localPosition(height - 1 - Mouse.getEventY() * height / mc.displayHeight, height) - panelY();
        if (x >= 114 && x < HUD_TRACK_X + 8 && y >= HUD_TOP && y < HUD_PREVIEW_TOP + HUD_PREVIEW_HEIGHT) {
            hudScroll = Math.max(0, Math.min(hudScrollLimit(), hudScroll - Integer.signum(wheel) * SWATCH_HEIGHT));
        }
    }

    private int transparency(ItemStack bag) {
        return dragSetting == BagSettings.HUD_TRANSPARENCY ? dragValue
            : (int) BagSettings.getFloat(bag, BagSettings.HUD_TRANSPARENCY);
    }

    private double curvature(ItemStack bag) {
        return dragSetting == BagSettings.HUD_CURVATURE ? dragValue / 100.0
            : HoneycombStyle.curvature(bag, mc.gameSettings.fovSetting);
    }

    private int sliderX(int id) {
        return panelX() + (id == BagSettings.HUD_CURVATURE ? 257 : 216);
    }

    private int sliderValue(int id, int mouseX) {
        int offset = Math.max(0, Math.min(SLIDER_WIDTH, mouseX - sliderX(id)));
        return Math.round(offset * BagSettings.maxValue(id) / SLIDER_WIDTH);
    }

    private boolean beginHudDrag(int id, int mouseX, int mouseY) {
        int x = mouseX - sliderX(id), y = mouseY - rowY(id);
        if (x < -3 || x > SLIDER_WIDTH + 3
            || y < 0
            || y >= 12
            || !BagSettings.editable(getContainer().getBagStack(), id)) return false;
        dragSetting = id;
        dragValue = sliderValue(id, mouseX);
        return true;
    }

    private void drawHudSlider(int id, float value, boolean editable) {
        int start = sliderX(id), y = rowY(id) + 6;
        int thumb = start + Math.round(value * SLIDER_WIDTH / BagSettings.maxValue(id));
        drawRect(start - 1, y - 2, start + SLIDER_WIDTH + 2, y + 2, 0xFF203143);
        drawRect(start, y - 1, thumb + 1, y + 1, editable ? 0xFFE1AAC6 : 0xFF80CEDD);
        if (!editable) return;
        drawRect(thumb - 3, y - 5, thumb + 4, y + 5, 0xFF243447);
        drawRect(thumb - 2, y - 4, thumb + 3, y + 4, dragSetting == id ? 0xFFFFC6DC : 0xFFE7EDF0);
    }

    private int swatchAt(int mouseX, int mouseY) {
        int x = mouseX - panelX() - PALETTE_X;
        int y = mouseY - rowY(BagSettings.HUD_COLOR) - PALETTE_OFFSET;
        if (x < 0 || x >= SWATCH_COLUMNS * SWATCH_WIDTH || y < 0 || y >= 2 * SWATCH_HEIGHT) return -1;
        return x / SWATCH_WIDTH + y / SWATCH_HEIGHT * SWATCH_COLUMNS;
    }

    private boolean clickHoneycombOptions(int mouseX, int mouseY) {
        if (configPage != BagSettings.PAGE_WAYPOINTS) return false;
        if (beginHudDrag(BagSettings.HUD_CURVATURE, mouseX, mouseY)
            || beginHudDrag(BagSettings.HUD_TRANSPARENCY, mouseX, mouseY)) return true;
        int color = swatchAt(mouseX, mouseY);
        if (color < 0) return false;
        storeSetting(BagSettings.HUD_COLOR, color);
        return true;
    }

    private void drawHoneycombOptions(ItemStack bag, int mouseX, int mouseY) {
        int x = panelX(), row = rowY(BagSettings.HUD_COLOR);
        int selected = (int) BagSettings.getFloat(bag, BagSettings.HUD_COLOR);
        int hover = swatchAt(mouseX, mouseY);
        HoneycombStyle style = HoneycombStyle.get(hover < 0 ? selected : hover);
        String name = style.label();
        fontRendererObj.drawString(name, x + 402 - fontRendererObj.getStringWidth(name), row + 2, BackpackButton.INK);

        for (int i = 0; i <= BagSettings.maxValue(BagSettings.HUD_COLOR); i++) {
            int left = x + PALETTE_X + i % SWATCH_COLUMNS * SWATCH_WIDTH + 1;
            int top = row + PALETTE_OFFSET + i / SWATCH_COLUMNS * SWATCH_HEIGHT + 1;
            int right = left + SWATCH_WIDTH - 2, bottom = top + SWATCH_HEIGHT - 2;
            int edge = i == selected ? 0xFFFFFFFF : i == hover ? 0xFFE1AAC6 : 0xFF637C90;
            drawRect(left, top, right, bottom, edge);
            drawRect(left + 1, top + 1, right - 1, bottom - 1, 0xFF203143);
            drawRect(left + 2, top + 2, right - 2, bottom - 2, 0xFF000000 | HoneycombStyle.get(i).accent);
            if (i == selected) {
                drawRect(right - 10, top + 2, right - 2, top + 10, 0xFF203143);
                drawRect(right - 9, top + 6, right - 8, top + 7, 0xFFFFFFFF);
                for (int j = 0; j < 4; j++)
                    drawRect(right - 8 + j, top + 7 - j, right - 7 + j, top + 8 - j, 0xFFFFFFFF);
            }
        }
    }

    private void drawHoneycombPreview(ItemStack bag, int mouseX, int mouseY) {
        int x = panelX(), top = panelY() + HUD_PREVIEW_TOP;
        int hover = swatchAt(mouseX, mouseY);
        int selected = (int) BagSettings.getFloat(bag, BagSettings.HUD_COLOR);
        HoneycombStyle style = HoneycombStyle.get(hover < 0 ? selected : hover);
        drawRect(x + 114, top, x + 407, top + HUD_PREVIEW_HEIGHT, 0xFF384C5F);
        fontRendererObj.drawString(ui("hudPreview"), x + 119, top + 8, BackpackButton.INK);
        fontRendererObj.drawString(ui("hudOpaque"), x + 119, top + 26, BackpackButton.MUTED);
        fontRendererObj.drawString(ui("hudClear"), x + 119, top + 40, BackpackButton.MUTED);
        drawRect(x + 227, top, x + 407, top + HUD_PREVIEW_HEIGHT, 0xFF536779);
        for (int j = 0; j < 5; j++) {
            for (int i = j % 2; i < 15; i += 2) {
                int a = x + 227 + i * 12, b = top + j * 12;
                drawRect(a, b, a + 12, b + 12, 0xFF46596C);
            }
        }
        style.preview(x + 317, top + HUD_PREVIEW_HEIGHT / 2, transparency(bag), curvature(bag));
    }

    private void drawGroupTitle(int id, String key) {
        int x = panelX() + 115;
        int y = rowY(id) - 10;
        String label = ui(key);
        fontRendererObj.drawString(label, x, y, BackpackButton.MUTED);
        drawRect(x + fontRendererObj.getStringWidth(label) + 6, y + 4, panelX() + 406, y + 5, 0xFF637C90);
    }

    public void showAeFeedback(String result) {
        aeFeedback = result;
        aeFeedbackTicks = 100;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (aeFeedbackTicks > 0) aeFeedbackTicks--;
        if (extraConfigOpen) {
            refreshExtraConfig();
            if (valueEditor != null) valueEditor.updateCursorCounter();
        }
    }

    @Override
    public void onGuiClosed() {
        cancelValueEditor();
        if (!WaypointWorldPicker.INSTANCE.isBinding(this)) super.onGuiClosed();
    }

    @Override
    protected void keyTyped(final char typedChar, final int keyCode) {
        if (confirmingUnequip) {
            if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN
                || keyCode == Keyboard.KEY_NUMPADENTER) {
                confirmingUnequip = false;
            }
            return;
        }
        if (extraConfigOpen) {
            if (valueEditor != null) {
                if (keyCode == Keyboard.KEY_RETURN) {
                    commitValueEditor();
                } else if (keyCode == Keyboard.KEY_ESCAPE) {
                    cancelValueEditor();
                } else {
                    valueEditor.textboxKeyTyped(typedChar, keyCode);
                }
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                setExtraConfigOpen(false);
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void drawItemStack(ItemStack p_146982_1_, int p_146982_2_, int p_146982_3_, String p_146982_4_) {
        GL11.glTranslatef(0.0F, 0.0F, 32.0F);
        zLevel = 200.0F;
        renderItemInfinity.zLevel = 200.0F;
        FontRenderer font = null;
        if (p_146982_1_ != null) font = p_146982_1_.getItem()
            .getFontRenderer(p_146982_1_);
        if (font == null) font = fontRendererObj;
        renderItemInfinity
            .renderItemAndEffectIntoGUI(font, mc.getTextureManager(), p_146982_1_, p_146982_2_, p_146982_3_);
        renderItemInfinity.renderItemOverlayIntoGUI(
            font,
            mc.getTextureManager(),
            p_146982_1_,
            p_146982_2_,
            p_146982_3_ - (draggedStack == null ? 0 : 8),
            p_146982_4_);
        zLevel = 0.0F;
        renderItemInfinity.zLevel = 0.0F;
    }

    private void drawSlot(final Slot slot) {
        int i = slot.xDisplayPosition;
        int j = slot.yDisplayPosition;
        ItemStack itemstack = slot.getStack();
        boolean flag = false;
        boolean flag1 = slot == clickedSlot && draggedStack != null && !isRightMouseClick;
        ItemStack itemstack1 = mc.thePlayer.inventory.getItemStack();
        String s = null;

        if (slot == clickedSlot && draggedStack != null && isRightMouseClick && itemstack != null) {
            itemstack = itemstack.copy();
            itemstack.stackSize /= 2;
        } else if (field_147007_t && field_147008_s.contains(slot) && itemstack1 != null) {
            if (field_147008_s.size() == 1) {
                return;
            }

            if (Container.func_94527_a(slot, itemstack1, true) && inventorySlots.canDragIntoSlot(slot)) {
                itemstack = itemstack1.copy();
                flag = true;
                Container.func_94525_a(
                    field_147008_s,
                    field_146987_F,
                    itemstack,
                    slot.getStack() == null ? 0 : slot.getStack().stackSize);

                if (itemstack.stackSize > itemstack.getMaxStackSize()) {
                    s = EnumChatFormatting.YELLOW + "" + itemstack.getMaxStackSize();
                    itemstack.stackSize = itemstack.getMaxStackSize();
                }

                if (itemstack.stackSize > slot.getSlotStackLimit()) {
                    s = EnumChatFormatting.YELLOW + "" + slot.getSlotStackLimit();
                    itemstack.stackSize = slot.getSlotStackLimit();
                }
            } else {
                field_147008_s.remove(slot);
                func_146980_g();
            }
        }

        zLevel = 100.0F;
        renderItemInfinity.zLevel = 100.0F;

        if (itemstack == null) {
            IIcon iicon = slot.getBackgroundIconIndex();

            if (iicon != null) {
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_BLEND); // Forge: Blending needs to be enabled for
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationItemsTexture);
                drawTexturedModelRectFromIcon(i, j, iicon, 16, 16);
                GL11.glDisable(GL11.GL_BLEND); // Forge: And clean that up
                GL11.glEnable(GL11.GL_LIGHTING);
                flag1 = true;
            }
        }

        if (!flag1) {
            if (flag) {
                drawRect(i, j, i + 16, j + 16, BackpackButton.SLOT_HOVER);
            }

            GL11.glEnable(GL11.GL_DEPTH_TEST);
            if (slot.inventory instanceof InventoryInfiniteBackpack) {
                renderItemInfinity.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), itemstack, i, j);
                renderItemInfinity
                    .renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), itemstack, i, j, s);
            } else {
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), itemstack, i, j);
                itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), itemstack, i, j, s);
            }
        }
        renderItemInfinity.zLevel = 0.0F;
        zLevel = 0.0F;
    }

    private void func_146980_g() {
        ItemStack itemstack = mc.thePlayer.inventory.getItemStack();

        if (itemstack != null && field_147007_t) {
            field_146996_I = itemstack.stackSize;
            ItemStack itemstack1;
            int i;

            for (Iterator iterator = field_147008_s.iterator(); iterator
                .hasNext(); field_146996_I -= itemstack1.stackSize - i) {
                Slot slot = (Slot) iterator.next();
                itemstack1 = itemstack.copy();
                i = slot.getStack() == null ? 0 : slot.getStack().stackSize;
                Container.func_94525_a(field_147008_s, field_146987_F, itemstack1, i);

                if (itemstack1.stackSize > itemstack1.getMaxStackSize())
                    itemstack1.stackSize = itemstack1.getMaxStackSize();

                if (itemstack1.stackSize > slot.getSlotStackLimit()) itemstack1.stackSize = slot.getSlotStackLimit();
            }
        }
    }

    /**
     * Returns the slot at the given coordinates or null if there is none.
     */
    private Slot getSlotAtPosition(int p_146975_1_, int p_146975_2_) {
        for (int k = 0; k < inventorySlots.inventorySlots.size(); ++k) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(k);

            if (isMouseOverSlot(slot, p_146975_1_, p_146975_2_)) {
                return slot;
            }
        }

        return null;
    }

    /**
     * Called when the mouse is clicked.
     */
    protected void mouseClicked(int p_73864_1_, int p_73864_2_, int p_73864_3_) {
        p_73864_1_ = localPosition(p_73864_1_, width);
        p_73864_2_ = localPosition(p_73864_2_, height);
        if (confirmingUnequip) {
            if (p_73864_3_ != 0) return;
            if (keepWearing.mousePressed(mc, p_73864_1_, p_73864_2_)) {
                keepWearing.func_146113_a(mc.getSoundHandler());
                selectedButton = keepWearing;
                confirmingUnequip = false;
            } else if (confirmUnequip.mousePressed(mc, p_73864_1_, p_73864_2_)) {
                confirmUnequip.func_146113_a(mc.getSoundHandler());
                changeWearState(EquipUnequipBagPacket.UNEQUIP);
            }
            return;
        }
        if (extraConfigOpen) {
            if (p_73864_3_ == 0) {
                if (configPage == BagSettings.PAGE_WAYPOINTS && p_73864_1_ >= panelX() + 114
                    && p_73864_2_ >= panelY() + 26) {
                    if (overHudTrack(p_73864_1_, p_73864_2_)) {
                        int offset = p_73864_2_ - hudThumbY();
                        hudThumbGrab = offset >= 0 && offset < hudThumbHeight() ? offset : hudThumbHeight() / 2;
                        dragHudThumb(p_73864_2_);
                        return;
                    }
                    p_73864_2_ = hudContentY(p_73864_2_);
                }
                if (valueEditor != null) {
                    if (isMouseOverValueEditor(p_73864_1_, p_73864_2_)) {
                        valueEditor.mouseClicked(p_73864_1_, p_73864_2_, p_73864_3_);
                        return;
                    }
                    commitValueEditor();
                }
                if (clickHoneycombOptions(p_73864_1_, p_73864_2_)) return;
                final int valueId = valueSettingAt(p_73864_1_, p_73864_2_);
                if (valueId >= 0) {
                    beginValueEdit(valueId);
                    return;
                }
                for (int i = 0; i < this.buttonList.size(); ++i) {
                    final GuiButton guibutton = (GuiButton) this.buttonList.get(i);
                    if (!guibutton.visible) continue;
                    if (guibutton.mousePressed(this.mc, p_73864_1_, p_73864_2_)) {
                        this.selectedButton = guibutton;
                        guibutton.func_146113_a(this.mc.getSoundHandler());
                        this.actionPerformed(guibutton);
                        return;
                    }
                }
            }
            return;
        }
        if (p_73864_3_ == 0) {
            for (int l = 0; l < this.buttonList.size(); ++l) {
                GuiButton guibutton = (GuiButton) this.buttonList.get(l);

                if (guibutton.mousePressed(this.mc, p_73864_1_, p_73864_2_)) {
                    GuiScreenEvent.ActionPerformedEvent.Pre event = new GuiScreenEvent.ActionPerformedEvent.Pre(
                        this,
                        guibutton,
                        this.buttonList);
                    if (MinecraftForge.EVENT_BUS.post(event)) return;
                    this.selectedButton = event.button;
                    event.button.func_146113_a(this.mc.getSoundHandler());
                    this.actionPerformed(event.button);
                    if (this.equals(this.mc.currentScreen)) MinecraftForge.EVENT_BUS
                        .post(new GuiScreenEvent.ActionPerformedEvent.Post(this, event.button, this.buttonList));
                    return;
                }
            }
        }
        boolean flag = p_73864_3_ == mc.gameSettings.keyBindPickBlock.getKeyCode() + 100;
        Slot slot = getSlotAtPosition(p_73864_1_, p_73864_2_);
        if (quickDeposit.press(slot, p_73864_1_, p_73864_2_, p_73864_3_)) {
            field_146997_J = 0L;
            field_146993_M = false;
            return;
        }
        long l = Minecraft.getSystemTime();
        field_146993_M = field_146998_K == slot && l - field_146997_J < 250L && field_146992_L == p_73864_3_;
        field_146995_H = false;

        if (p_73864_3_ == 0 || p_73864_3_ == 1 || flag) {
            int i1 = guiLeft;
            int j1 = guiTop;
            boolean flag1 = p_73864_1_ < i1 || p_73864_2_ < j1 || p_73864_1_ >= i1 + xSize || p_73864_2_ >= j1 + ySize;
            int k1 = -1;

            if (slot != null) {
                k1 = slot.slotNumber;
            }

            if (flag1) {
                k1 = -999;
            }

            if (mc.gameSettings.touchscreen && flag1 && mc.thePlayer.inventory.getItemStack() == null) {
                mc.displayGuiScreen(null);
                return;
            }

            if (k1 != -1) {
                if (mc.gameSettings.touchscreen) {
                    if (slot != null && slot.getHasStack()) {
                        clickedSlot = slot;
                        draggedStack = null;
                        isRightMouseClick = p_73864_3_ == 1;
                    } else {
                        clickedSlot = null;
                    }
                } else if (!field_147007_t) {
                    if (mc.thePlayer.inventory.getItemStack() == null) {
                        if (p_73864_3_ == mc.gameSettings.keyBindPickBlock.getKeyCode() + 100) {
                            handleMouseClick(slot, k1, p_73864_3_, 3);
                        } else {
                            boolean flag2 = k1 != -999 && (Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54));
                            byte b0 = 0;

                            if (flag2) {
                                field_146994_N = slot.getHasStack() ? slot.getStack() : null;
                                b0 = 1;
                            } else if (k1 == -999) {
                                b0 = 4;
                            }

                            handleMouseClick(slot, k1, p_73864_3_, b0);
                        }

                        field_146995_H = true;
                    } else {
                        field_147007_t = true;
                        field_146988_G = p_73864_3_;
                        field_147008_s.clear();

                        if (p_73864_3_ == 0) {
                            field_146987_F = 0;
                        } else if (p_73864_3_ == 1) {
                            field_146987_F = 1;
                        }
                    }
                }
            }
        }

        field_146998_K = slot;
        field_146997_J = l;
        field_146992_L = p_73864_3_;
    }

    /**
     * Called when a mouse button is pressed and the mouse is moved around. Parameters are : mouseX, mouseY,
     * lastButtonClicked & timeSinceMouseClick.
     */
    @SuppressWarnings("unchecked")
    protected void mouseClickMove(int p_146273_1_, int p_146273_2_, int p_146273_3_, long p_146273_4_) {
        p_146273_1_ = localPosition(p_146273_1_, width);
        p_146273_2_ = localPosition(p_146273_2_, height);
        if (dragSetting >= 0 && p_146273_3_ == 0) dragValue = sliderValue(dragSetting, p_146273_1_);
        if (hudThumbGrab >= 0 && p_146273_3_ == 0) dragHudThumb(p_146273_2_);
        if (extraConfigOpen || confirmingUnequip) return;
        if (quickDeposit.move(p_146273_1_, p_146273_2_, p_146273_3_)) return;
        Slot slot = getSlotAtPosition(p_146273_1_, p_146273_2_);
        ItemStack itemstack = mc.thePlayer.inventory.getItemStack();

        if (clickedSlot != null && mc.gameSettings.touchscreen) {
            if (p_146273_3_ == 0 || p_146273_3_ == 1) {
                if (draggedStack == null) {
                    if (slot != clickedSlot) {
                        draggedStack = clickedSlot.getStack()
                            .copy();
                    }
                } else if (draggedStack.stackSize > 1 && slot != null
                    && Container.func_94527_a(slot, draggedStack, false)) {
                        long i1 = Minecraft.getSystemTime();

                        if (field_146985_D == slot) {
                            if (i1 - field_146986_E > 500L) {
                                handleMouseClick(clickedSlot, clickedSlot.slotNumber, 0, 0);
                                handleMouseClick(slot, slot.slotNumber, 1, 0);
                                handleMouseClick(clickedSlot, clickedSlot.slotNumber, 0, 0);
                                field_146986_E = i1 + 750L;
                                --draggedStack.stackSize;
                            }
                        } else {
                            field_146985_D = slot;
                            field_146986_E = i1;
                        }
                    }
            }
        } else if (field_147007_t && slot != null
            && itemstack != null
            && itemstack.stackSize > field_147008_s.size()
            && Container.func_94527_a(slot, itemstack, true)
            && slot.isItemValid(itemstack)
            && inventorySlots.canDragIntoSlot(slot)) {
                field_147008_s.add(slot);
                func_146980_g();
            }
    }

    @Override
    protected void handleMouseClick(final Slot slot, int slotNumber, final int mouseButton, final int modifier) {
        if (slot != null) slotNumber = slot.slotNumber;
        final short nextTransactionID = mc.thePlayer.openContainer.getNextTransactionID(mc.thePlayer.inventory);
        final ItemStack itemStack = mc.thePlayer.openContainer
            .slotClick(slotNumber, mouseButton, modifier, mc.thePlayer);
        ElinarCurios.networkWrapper.sendToServer(
            new InfiniteBagClick(
                inventorySlots.windowId,
                slotNumber,
                mouseButton,
                modifier,
                itemStack,
                nextTransactionID));
    }

    @Override
    protected void mouseMovedOrUp(int p_146286_1_, int p_146286_2_, int p_146286_3_) {
        p_146286_1_ = localPosition(p_146286_1_, width);
        p_146286_2_ = localPosition(p_146286_2_, height);
        if (hudThumbGrab >= 0 && p_146286_3_ == 0) {
            dragHudThumb(p_146286_2_);
            hudThumbGrab = -1;
            return;
        }
        if (dragSetting >= 0 && p_146286_3_ == 0) {
            // Preview locally while dragging. Send just the final value to the server.
            int id = dragSetting;
            dragSetting = -1;
            if (BagSettings.editable(getContainer().getBagStack(), id)) storeSetting(id, sliderValue(id, p_146286_1_));
            return;
        }
        if (extraConfigOpen || confirmingUnequip) {
            if (selectedButton != null && p_146286_3_ == 0) {
                selectedButton.mouseReleased(p_146286_1_, p_146286_2_);
                selectedButton = null;
            }
            return;
        }
        if (selectedButton != null && p_146286_3_ == 0) {
            selectedButton.mouseReleased(p_146286_1_, p_146286_2_);
            selectedButton = null;
            return;
        }
        if (quickDeposit.release(p_146286_1_, p_146286_2_, p_146286_3_)) return;
        Slot slot = getSlotAtPosition(p_146286_1_, p_146286_2_);
        int l = guiLeft;
        int i1 = guiTop;
        boolean flag = p_146286_1_ < l || p_146286_2_ < i1 || p_146286_1_ >= l + xSize || p_146286_2_ >= i1 + ySize;
        int j1 = -1;

        if (slot != null) {
            j1 = slot.slotNumber;
        }

        if (flag) {
            j1 = -999;
        }

        Slot slot1;
        Iterator iterator;

        if (field_146993_M && slot != null && p_146286_3_ == 0 && inventorySlots.func_94530_a(null, slot)) {
            if (isShiftKeyDown()) {
                if (slot.inventory != null && field_146994_N != null) {
                    iterator = inventorySlots.inventorySlots.iterator();

                    while (iterator.hasNext()) {
                        slot1 = (Slot) iterator.next();

                        if (slot1 != null && slot1.canTakeStack(mc.thePlayer)
                            && slot1.getHasStack()
                            && slot1.inventory == slot.inventory
                            && Container.func_94527_a(slot1, field_146994_N, true)) {
                            handleMouseClick(slot1, slot1.slotNumber, p_146286_3_, 1);
                        }
                    }
                }
            } else {
                handleMouseClick(slot, j1, p_146286_3_, 6);
            }

            field_146993_M = false;
            field_146997_J = 0L;
        } else {
            if (field_147007_t && field_146988_G != p_146286_3_) {
                field_147007_t = false;
                field_147008_s.clear();
                field_146995_H = true;
                return;
            }

            if (field_146995_H) {
                field_146995_H = false;
                return;
            }

            boolean flag1;

            if (clickedSlot != null && mc.gameSettings.touchscreen) {
                if (p_146286_3_ == 0 || p_146286_3_ == 1) {
                    if (draggedStack == null && slot != clickedSlot) {
                        draggedStack = clickedSlot.getStack();
                    }

                    flag1 = Container.func_94527_a(slot, draggedStack, false);

                    if (j1 != -1 && draggedStack != null && flag1) {
                        handleMouseClick(clickedSlot, clickedSlot.slotNumber, p_146286_3_, 0);
                        handleMouseClick(slot, j1, 0, 0);

                        if (mc.thePlayer.inventory.getItemStack() != null) {
                            handleMouseClick(clickedSlot, clickedSlot.slotNumber, p_146286_3_, 0);
                            field_147011_y = p_146286_1_ - l;
                            field_147010_z = p_146286_2_ - i1;
                            returningStackDestSlot = clickedSlot;
                            returningStack = draggedStack;
                            returningStackTime = Minecraft.getSystemTime();
                        } else {
                            returningStack = null;
                        }
                    } else if (draggedStack != null) {
                        field_147011_y = p_146286_1_ - l;
                        field_147010_z = p_146286_2_ - i1;
                        returningStackDestSlot = clickedSlot;
                        returningStack = draggedStack;
                        returningStackTime = Minecraft.getSystemTime();
                    }

                    draggedStack = null;
                    clickedSlot = null;
                }
            } else if (field_147007_t && !field_147008_s.isEmpty()) {
                handleMouseClick(null, -999, Container.func_94534_d(0, field_146987_F), 5);
                iterator = field_147008_s.iterator();

                while (iterator.hasNext()) {
                    slot1 = (Slot) iterator.next();
                    handleMouseClick(slot1, slot1.slotNumber, Container.func_94534_d(1, field_146987_F), 5);
                }

                handleMouseClick(null, -999, Container.func_94534_d(2, field_146987_F), 5);
            } else if (mc.thePlayer.inventory.getItemStack() != null) {
                if (p_146286_3_ == mc.gameSettings.keyBindPickBlock.getKeyCode() + 100) {
                    handleMouseClick(slot, j1, p_146286_3_, 3);
                } else {
                    flag1 = j1 != -999 && (Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54));

                    if (flag1) {
                        field_146994_N = slot != null && slot.getHasStack() ? slot.getStack() : null;
                    }

                    handleMouseClick(slot, j1, p_146286_3_, flag1 ? 1 : 0);
                }
            }
        }

        if (mc.thePlayer.inventory.getItemStack() == null) {
            field_146997_J = 0L;
        }

        field_147007_t = false;
    }

    private boolean isMouseOverSlot(Slot p_146981_1_, int p_146981_2_, int p_146981_3_) {
        return func_146978_c(
            p_146981_1_.xDisplayPosition,
            p_146981_1_.yDisplayPosition,
            16,
            16,
            p_146981_2_,
            p_146981_3_);
    }

}
