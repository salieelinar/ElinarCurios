package elinarcurios.gui;

import static elinarcurios.gui.MinerDisplay.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.drawable.GuiDraw;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;
import elinarcurios.gui.InfMinerGui.Board;
import elinarcurios.gui.InfMinerGui.Pool;
import elinarcurios.machine.MinerTerminal;
import elinarcurios.machine.MinerTerminal.Entry;

@SideOnly(Side.CLIENT)
final class MinerRenderer {

    private static final ResourceLocation ATLAS = new ResourceLocation(
        Reference.MOD_ID,
        "textures/gui/mining_plant.png");
    private static final int WHITE = 0xEEF7FF, STEEL = 0xA8C2D9, GOLD = 0xFFCD77, ICE = 0x65DEFA, GREEN = 0x6DE9BA;
    private static final String GLYPHS = "0123456789.,:kMGTPE%/+|-<";
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Tessellator t = Tessellator.instance;

    void draw(Board b, int w, int h, int mx, int my) {
        if (w <= 0 || h <= 0) return;
        MinerTerminal d = b.data;
        Entry hover = b.overBag(mx, my) ? null : b.at(mx, my);
        Entry detail = hover == null ? b.selected[b.page] : hover;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glScalef(w / (float) W, h / (float) H, 1);
            begin();
            sprite(0, 0, W, H, 0, 0);
            if (b.page == 1) {
                sprite(480, 242, 1306, 78, 0, 1200);
                sprite(480, 336, 1306, 72, 0, 1280);
            }
            sprite(1375, 255, 128, 52, b.bag ? 642 : 500, 1360);
            if (d.mode >= 1 && d.mode <= 3) sprite(64 + (d.mode - 1) * 128, 735, 118, 99, (d.mode - 1) * 128, 1360);
            if (!d.enabled) sprite(1672, 72, 98, 98, 384, 1360);
            int status = d.running ? GREEN : d.enabled ? GOLD : STEEL;
            rect(1403, 60, 12, 12, status, 255);
            if (b.edit != 0) rect(131, b.edit == 1 ? 380 : 507, 239, 60, GOLD, 41);
            for (int i = 0; i < 2; i++) {
                String s = b.edit == i + 1 ? b.input + "|"
                    : b.numbers.number(i == 0 ? d.configuredOre : d.configuredFluid);
                num(s, 250, 410 + i * 127, 37, 215, .5f, i == 0 ? GOLD : ICE);
            }
            int pct = d.capacity <= 0 ? 0 : (int) (Math.min(d.capacity, d.stored) * 100 / d.capacity);
            num(d.running ? timer(d.remaining) : "--:--", 434, 918, 29, 190, 1, GOLD);
            num(b.numbers.number(d.running ? d.power : 0), 370, 996, 27, 207, 1, ICE);
            num(pct + "%", 434, 1053, 25, 128, 1, GREEN);
            num(b.numbers.number(d.capacity), 394, 1118, 21, 265, 1, WHITE);
            for (int i = 0; i < 37; i++) {
                float fill = Math.min(1, pct * .37f - i);
                if (fill > 0) rect(70 + i * 365f / 37, 1081, fill * 6.86f, 9, i < 19 ? ICE : GREEN, 225);
            }
            for (int side = 0; side < 2; side++) pool(b, side, detail);
            if (detail != null) {
                int accent = detail.isFluid() ? ICE : GOLD;
                rect(481, 1054, 4, 79, accent, 255);
                num(b.numbers.estimate(detail.rate, b.displayPeriod(), false), 795, 1111, 29, 251, 0, accent);
                num(b.numbers.number(detail.amount), 1084, 1111, 29, 364, 0, WHITE);
                num(b.numbers.number((long) Math.floor(detail.rate * d.seconds)), 1486, 1111, 29, 282, 0, WHITE);
            }
            t.draw();
            drawIcons(b, detail, w / (float) W);
            begin();
            for (int side = 0; side < 2; side++) {
                Pool pool = b.pages[b.page][side];
                for (int k = 0; k < 81 && pool.row * 9 + k < pool.entries.size(); k++) {
                    int i = pool.row * 9 + k;
                    int x = LEFT[side] + k % 9 * PITCH + 60;
                    int y = TOP + k / 9 * PITCH + 52;
                    String count = pool.labels.get(i);
                    num(count, x + 2, y + 2, 20, 56, 1, 0x02070E);
                    num(count, x, y, 20, 56, 1, pool.entries.get(i) == detail ? side == 0 ? GOLD : ICE : WHITE);
                }
            }
            if (b.bag) {
                float dx = W / (float) w, dy = H / (float) h;
                rect(W - 180 * dx, H - 119 * dy, 170 * dx, 84 * dy, 0x6585A0, 255);
                rect(W - 179 * dx, H - 118 * dy, 168 * dx, 82 * dy, 0x102134, 255);
            }
            if (mx >= 1350 && mx <= 1640 && my >= 95 && my <= 210) {
                rect(670, 52, 704, 140, 0x456583, 255);
                rect(672, 54, 700, 136, 0x081725, 255);
            }
            t.draw();
            labels(b, detail, status, mx, my);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static int estimateEnd(int side, Period period) {
        return (side == 0 ? 1032 : 1684) - (period.unit.length() - 1) * 22;
    }

    private void pool(Board b, int side, Entry detail) {
        Pool pool = b.pages[b.page][side];
        int n = pool.entries.size();
        int accent = side == 0 ? GOLD : ICE;
        if (b.page == 1) {
            num(pool.total, side == 0 ? 1066 : 1717, 375, 29, 300, 1, accent);
        } else {
            // The atlas includes the per-second units. Cover them with the same header background.
            if (b.period != Period.SECOND) sprite(LEFT[side] + 532, 354, 84, 42, LEFT[side] + 300, 354);
            int end = estimateEnd(side, b.period);
            num(pool.total, end, 375, 29, end - LEFT[side] - ESTIMATE_START, 1, accent);
        }
        for (int k = 0; k < 81 && pool.row * 9 + k < n; k++) {
            int x = LEFT[side] + k % 9 * PITCH;
            int y = TOP + k / 9 * PITCH;
            boolean hit = pool.entries.get(pool.row * 9 + k) == detail;
            if (hit) rect(x, y, 65, 65, accent, 255);
            rect(x + 2, y + 2, 61, 61, hit ? side == 0 ? 0x564128 : 0x154259 : 0x192F45, 255);
        }
        if (rows(n) == 0) return;
        int x = LEFT[side] + 602;
        int y = thumbY(n, pool.row);
        int height = thumb(n);
        rect(x - 2, 412, 20, 598, 0x3D5368, 255);
        rect(x - 1, 413, 18, 596, 0x06121C, 255);
        rect(x + 1, y, 14, height, accent, 235);
        for (int i = -1; i <= 1; i++) rect(x + 4, y + height / 2f + i * 6, 8, 2, 0x142437, 215);
        for (int i = 0; i < 6; i++) {
            rect(x + 7 - i, 421 + i, 2 + 2 * i, 1, STEEL, 255);
            rect(x + 7 - i, 1001 - i, 2 + 2 * i, 1, STEEL, 255);
        }
    }

    private void labels(Board b, Entry detail, int status, int mx, int my) {
        MinerTerminal d = b.data;
        String account = !d.accountName.isEmpty() ? d.accountName
            : d.account.isEmpty() ? "未绑定" : d.account.substring(0, 8);
        text(d.running ? "运行中" : d.enabled ? "待机" : "已停机", 1433, 65, 31, 182, status);
        text(d.connected ? "AE 已连接" : "AE 未连接", 1433, 113, 24, 183, d.connected ? WHITE : STEEL);
        text(d.aeName.isEmpty() ? "电网 · " + account : "AE · " + d.aeName, 1397, 164, 20, 224, STEEL);
        if (!d.aeName.isEmpty()) text("电网 · " + account, 1397, 193, 18, 225, STEEL);
        if (mx >= 1350 && mx <= 1640 && my >= 95 && my <= 210) {
            text("无线电网 · " + account, 695, 79, 21, 656, GOLD);
            text(d.account, 695, 106, 21, 656, WHITE);
            text(
                !d.connected ? "AE 未连接" : d.aeName.isEmpty() ? "AE 没有可识别的安全终端主人" : "AE 安全终端 · " + d.aeName,
                695,
                137,
                21,
                656,
                ICE);
            text(d.aeUuid, 695, 165, 21, 656, WHITE);
        }
        String hint;
        if (b.page == 1) {
            hint = detail != null && detail.isFluid() ? "持容器点击装液 · Shift 批量" : "左键整组 · 右键半组 · Shift 入包";
        } else {
            String interval = b.period == Period.MONTH ? "每月（30 天）" : "每" + b.period.unit;
            hint = overEstimate(b.page, mx, my) ? interval + "产出 · 点击切换周期" : "按当前并行估算" + interval + "产出";
        }
        text(hint, 1014, 282, 20, 345, STEEL);
        text((d.dimension == 0 ? "主世界  " : "") + "DIM " + d.dimension, 1576, 281, 22, 187, WHITE);
        String timing = d.mode == 1 ? "每秒结算并排队送入 AE"
            : d.mode == 2 ? "每秒产出，每 " + d.seconds + " 秒入队" : "每 " + d.seconds + " 秒结算并排队送入 AE";
        text(timing, 70, 863, 21, 365, STEEL);
        for (int i = 0; i < 2; i++) {
            text(b.pages[b.page][i].entries.size() + " 种", LEFT[i] + (b.page == 1 ? 177 : 152), 375, 20, 78, STEEL);
            if (b.page == 0 && b.period != Period.SECOND) {
                int x = estimateEnd(i, b.period) + 12;
                String unit = (i == 0 ? "块/" : "mB/") + b.period.unit;
                text(unit, x, 375, 21, LEFT[i] + 610 - x, i == 0 ? 0xDFC197 : 0x94CBE0);
            }
        }
        if (detail == null) {
            text(b.page == 1 ? "暂无库存" : "当前维度没有可采资源", 590, 1095, 22, 175, STEEL);
            return;
        }
        String unit = detail.isFluid() ? "mB" : "块";
        String name = detail.isFluid() ? detail.fluid.getLocalizedName(new FluidStack(detail.fluid, 1))
            : detail.icon == null ? "?" : detail.icon.getDisplayName();
        text(name, 593, 1080, 25, 165, detail.isFluid() ? ICE : GOLD);
        text(detail.isFluid() ? "流体" : "矿石", 594, 1117, 18, 160, STEEL);
        text("预估产出 · " + unit + "/" + b.displayPeriod().unit, 795, 1073, 19, 245, STEEL);
        text("当前库存 · " + unit, 1084, 1073, 19, 330, STEEL);
        text("每批预估 · " + unit, 1486, 1073, 19, 275, STEEL);
    }

    private void drawIcons(Board b, Entry detail, float boardScale) {
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushMatrix();
        try {
            // The board scales X/Y only. Restore a uniform model view before positioning the two GUI lights.
            GL11.glScalef(1, 1, boardScale);
            GL11.glEnable(GL11.GL_NORMALIZE);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            for (int i = 0; i < 2; i++) {
                Pool pool = b.pages[b.page][i];
                for (int k = 0; k < 81 && pool.row * 9 + k < pool.entries.size(); k++) {
                    icon(pool.entries.get(pool.row * 9 + k), LEFT[i] + k % 9 * PITCH + 11, TOP + k / 9 * PITCH + 3, 42);
                }
            }
            if (detail != null) icon(detail, 506, 1063, 62);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
        }
    }

    private void icon(Entry e, int x, int y, int size) {
        GL11.glColor4f(1, 1, 1, 1);
        if (!e.isFluid()) {
            if (e.icon == null) return;
            GL11.glPushMatrix();
            try {
                GL11.glTranslatef(x, y, 0);
                float scale = size / 16f;
                GL11.glScalef(scale, scale, scale);
                // Set up lighting and rescale normals for each stack, including after fluid draws.
                GuiDraw.drawItem(e.icon, 0, 0, 16, 16, 0);
            } finally {
                GL11.glPopMatrix();
            }
            return;
        }
        IIcon icon = e.fluid.getIcon();
        if (icon == null) icon = e.fluid.getStillIcon();
        if (icon == null) return;
        GL11.glDisable(GL11.GL_LIGHTING);
        mc.getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        t.startDrawingQuads();
        t.setColorOpaque_I(e.fluid.getColor());
        t.addVertexWithUV(x, y + size, 1, icon.getMinU(), icon.getMaxV());
        t.addVertexWithUV(x + size, y + size, 1, icon.getMaxU(), icon.getMaxV());
        t.addVertexWithUV(x + size, y, 1, icon.getMaxU(), icon.getMinV());
        t.addVertexWithUV(x, y, 1, icon.getMinU(), icon.getMinV());
        t.draw();
        GL11.glEnable(GL11.GL_LIGHTING);
    }

    private void text(String value, int x, int y, int size, int limit, int color) {
        if (value == null || value.isEmpty()) return;
        FontRenderer font = mc.fontRenderer;
        float scale = Math.min(size / 8f, limit / (float) Math.max(1, font.getStringWidth(value)));
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y - scale * 4, 0);
        GL11.glScalef(scale, scale, 1);
        font.drawString(value, 0, 0, color);
        GL11.glPopMatrix();
    }

    private void begin() {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager()
            .bindTexture(ATLAS);
        t.startDrawingQuads();
    }

    private void num(String value, float x, float y, float size, float limit, float align, int color) {
        float advance = Math.min(size * .555f, limit / Math.max(1, value.length()));
        x -= value.length() * advance * align;
        float scale = advance / 23;
        for (int i = 0; i < value.length(); i++) {
            int glyph = GLYPHS.indexOf(value.charAt(i));
            if (glyph >= 0)
                quad(x - 4.5f * scale, y - 24 * scale, 32 * scale, 48 * scale, glyph * 32, 1480, 32, 48, color, 255);
            x += advance;
        }
    }

    private void sprite(int x, int y, int w, int h, int u, int v) {
        quad(x, y, w, h, u, v, w, h, 0xFFFFFF, 255);
    }

    private void rect(float x, float y, float w, float h, int color, int alpha) {
        quad(x, y, w, h, 833, 1481, 1, 1, color, alpha);
    }

    private void quad(float x, float y, float w, float h, int u, int v, int tw, int th, int color, int alpha) {
        t.setColorRGBA_I(color, alpha);
        t.addVertexWithUV(x, y + h, 0, u / 2048f, (v + th) / 1536f);
        t.addVertexWithUV(x + w, y + h, 0, (u + tw) / 2048f, (v + th) / 1536f);
        t.addVertexWithUV(x + w, y, 0, (u + tw) / 2048f, v / 1536f);
        t.addVertexWithUV(x, y, 0, u / 2048f, v / 1536f);
    }
}
