package dev.wrench.island.gui;

import dev.wrench.island.IslandMod;
import dev.wrench.island.module.BoolSetting;
import dev.wrench.island.module.Module;
import dev.wrench.island.module.ModeSetting;
import dev.wrench.island.module.NumSetting;
import dev.wrench.island.module.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Dynamic-Island style menu at the bottom of the screen. Left click on a chip toggles the module,
 * right click on a chip opens its settings. Mouse buttons are polled through GLFW so this class does
 * not depend on the Screen mouse-event signatures.
 */
public final class IslandScreen extends Screen {
    private static final int ACCENT = 0x30D158, GRAY = 0x2C2C2E, CELL = 0x1C1C1E, TRACK = 0x3A3A3C;
    private static final int BASE_H = 46, CHIP_H = 22, ROW_H = 22, CELL_H = 20, PAD = 14, GAP = 8;

    private record Hit(int x0, int y0, int x1, int y1, Module module, Setting setting) {
        boolean in(int x, int y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    private static final class Drop {
        float x, y, vy, grow;
        boolean falling;
    }

    private final List<Hit> hits = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private final Random rng = new Random();
    private final long startNs = System.nanoTime();
    private Module open, shown;
    private float panelH, nextDrop = 2.5f;
    private long lastNs;
    private boolean lastL, lastR;
    private NumSetting dragging;
    private Hit dragHit;
    private int fontX0, fontY0, fontX1, fontY1;

    public IslandScreen() {
        super(Text.empty());
        // Take the current button state so the click that switched menus is not replayed here.
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        lastL = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        lastR = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    @Override public boolean shouldPause() { return false; }

    private static int colsFor(Module m) {
        return m != null && m.settings.size() > 12 ? 3 : 2;
    }

    private static String displayName(Module module) {
        return "XRay".equals(module.name) ? "Рентген" : module.name;
    }

    private static float edge(int x, float t, float melt) {
        return melt * (3.2f + 2.4f * (float) Math.sin(x * 0.12 + t * 2.4) + 1.4f * (float) Math.sin(x * 0.047 - t * 1.5));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        float t = (now - startNs) / 1.0e9f;

        handleMouse(mx, my);

        List<Module> mods = IslandMod.MODULES.all;
        int w = this.width, h = this.height;
        int iw = Math.min(436, w - 20);
        int x0 = (w - iw) / 2, x1 = x0 + iw;
        int y1 = h - 54;
        if (open != null) shown = open;
        int cols = colsFor(shown);
        int colW = (iw - 2 * PAD - (cols - 1) * GAP) / cols;
        int openRows = open == null ? 0 : (open.settings.size() + cols - 1) / cols;
        float targetH = open == null ? 0 : openRows * ROW_H + 12;
        panelH += (targetH - panelH) * Math.min(1f, dt * 14f);
        if (open == null && panelH < 0.5f) { panelH = 0; shown = null; }

        int chipsPerRow = Math.max(3, (iw - 2 * PAD + GAP) / 70);
        int chipRows = (mods.size() + chipsPerRow - 1) / chipsPerRow;
        int baseH = 24 + chipRows * CHIP_H + (chipRows - 1) * 6;
        int H = baseH + Math.round(panelH);
        int y0 = y1 - H;
        int r = Math.min(23, H / 2);
        float melt = 0.7f + 0.3f * (float) Math.sin(t * 0.6);

        hits.clear();

        // body
        Draw.roundRect(ctx, x0 - 1, y0 - 1, iw + 2, H + 2, r + 1, Draw.argb(0x38, 0xFFFFFF));
        Draw.roundRect(ctx, x0, y0, iw, H, r, 0xFF000000);

        // melting wave strip along the bottom edge
        for (int x = x0 + r; x < x1 - r; x++) {
            int e = Math.round(edge(x, t, melt));
            if (e > 0) {
                ctx.fill(x, y1 - 3, x + 1, y1 + e, 0xFF000000);
                ctx.fill(x, y1 + e, x + 1, y1 + e + 1, Draw.argb(0x44, 0xFFFFFF));
            }
        }

        // view switch pill above the island
        String sw = "Панель";
        int swW = this.textRenderer.getWidth(sw) + 14, swX = x1 - swW - 4, swY = y0 - 18;
        Draw.roundRect(ctx, swX, swY, swW, 14, 7, 0xFF000000 | GRAY);
        UiFont.draw(ctx, this.textRenderer, sw, swX + 7, swY + 3, 0xFFC7C7CC, false);
        hits.add(new Hit(swX, swY, swX + swW, swY + 14, null, null));
        String fontLabel = "Font: " + UiFont.label();
        int fontW = this.textRenderer.getWidth(fontLabel) + 14;
        fontX0 = swX - fontW - 6; fontY0 = swY; fontX1 = swX - 6; fontY1 = swY + 14;
        Draw.roundRect(ctx, fontX0, fontY0, fontW, 14, 7, 0xFF000000 | GRAY);
        UiFont.draw(ctx, this.textRenderer, fontLabel, fontX0 + 7, fontY0 + 3, 0xFFC7C7CC, false);

        // settings panel
        int panelBottom = y1 - baseH;
        if (shown != null && panelH > 1f) {
            ctx.enableScissor(x0, y0 + 4, x1, panelBottom + 2);
            boolean clickable = open == shown && panelH > targetH * 0.9f;
            for (int i = 0; i < shown.settings.size(); i++) {
                Setting s = shown.settings.get(i);
                int cx0 = x0 + PAD + (i % cols) * (colW + GAP);
                int cy0 = y0 + 10 + (i / cols) * ROW_H;
                Draw.roundRect(ctx, cx0, cy0, colW, CELL_H, 6, 0xFF000000 | CELL);
                UiFont.draw(ctx, this.textRenderer, s.name, cx0 + 6, cy0 + (s instanceof NumSetting ? 3 : 6), 0xFFEBEBF5, false);
                if (s instanceof BoolSetting b) {
                    int sx = cx0 + colW - 32, sy = cy0 + 3;
                    Draw.roundRect(ctx, sx, sy, 26, 14, 7, 0xFF000000 | (b.get() ? ACCENT : TRACK));
                    Draw.circle(ctx, b.get() ? sx + 19 : sx + 7, sy + 7, 5f, 0xFFFFFFFF);
                } else if (s instanceof ModeSetting ms) {
                    String v = ms.display();
                    UiFont.draw(ctx, this.textRenderer, v, cx0 + colW - 6 - this.textRenderer.getWidth(v), cy0 + 6, 0xFF30D158, false);
                } else if (s instanceof NumSetting n) {
                    String v = n.display();
                    UiFont.draw(ctx, this.textRenderer, v, cx0 + colW - 6 - this.textRenderer.getWidth(v), cy0 + 3, 0xFFFFFFFF, false);
                    int tx0 = cx0 + 6, tx1 = cx0 + colW - 6, ty = cy0 + CELL_H - 5;
                    ctx.fill(tx0, ty, tx1, ty + 2, 0xFF000000 | TRACK);
                    ctx.fill(tx0, ty, tx0 + Math.round((tx1 - tx0) * (float) n.fraction()), ty + 2, 0xFF000000 | ACCENT);
                }
                if (clickable) hits.add(new Hit(cx0, cy0, cx0 + colW, cy0 + CELL_H, shown, s));
            }
            ctx.disableScissor();
        }

        // module chips, several rows when there are many modules
        int n = mods.size();
        int chipW = (iw - 2 * PAD - (chipsPerRow - 1) * GAP) / chipsPerRow;
        int chipTop = y1 - baseH + 12;
        for (int i = 0; i < n; i++) {
            Module m = mods.get(i);
            int cx0 = x0 + PAD + (i % chipsPerRow) * (chipW + GAP);
            int chipY = chipTop + (i / chipsPerRow) * (CHIP_H + 6);
            if (m == open) Draw.roundRect(ctx, cx0 - 1, chipY - 1, chipW + 2, CHIP_H + 2, 12, Draw.argb(0x90, 0xFFFFFF));
            Draw.roundRect(ctx, cx0, chipY, chipW, CHIP_H, 11, 0xFF000000 | (m.isEnabled() ? ACCENT : GRAY));
            String label = this.textRenderer.trimToWidth(displayName(m), chipW - 8);
            int tw = this.textRenderer.getWidth(label);
            UiFont.draw(ctx, this.textRenderer, label, cx0 + (chipW - tw) / 2, chipY + 7, m.isEnabled() ? 0xFFFFFFFF : 0xFFC7C7CC, false);
            hits.add(new Hit(cx0, chipY, cx0 + chipW, chipY + CHIP_H, m, null));
        }

        renderDrops(ctx, dt, t, melt, x0, x1, y1, r, iw, h);
    }

    private void renderDrops(DrawContext ctx, float dt, float t, float melt, int x0, int x1, int y1, int r, int iw, int h) {
        nextDrop -= dt;
        if (nextDrop <= 0 && drops.size() < 3 && iw - 2 * r - 24 > 1) {
            Drop d = new Drop();
            d.x = x0 + r + 12 + rng.nextInt(iw - 2 * r - 24);
            drops.add(d);
            nextDrop = 3.5f + rng.nextFloat() * 4.5f;
        }
        for (Iterator<Drop> it = drops.iterator(); it.hasNext(); ) {
            Drop d = it.next();
            if (!d.falling) {
                d.grow += dt;
                float e = edge((int) d.x, t, melt);
                float rad = Math.min(3.2f, d.grow * 3.2f);
                float cy = y1 + e + rad * 0.9f;
                ctx.fill((int) d.x - 1, Math.round(y1 + e - 1), (int) d.x + 1, Math.round(cy), 0xFF000000);
                Draw.circle(ctx, d.x, cy, rad + 1f, Draw.argb(0x38, 0xFFFFFF));
                Draw.circle(ctx, d.x, cy, rad, 0xFF000000);
                d.y = cy;
                if (d.grow >= 1.1f) { d.falling = true; d.vy = 20f; }
            } else {
                d.vy += 520f * dt;
                d.y += d.vy * dt;
                float fade = Math.max(0f, 1f - (d.y - y1) / Math.max(1f, (h - y1) * 1.6f));
                int a = Math.round(255 * fade);
                int tail = Math.min(10, Math.round(d.vy * 0.03f));
                ctx.fill((int) d.x - 1, Math.round(d.y) - tail, (int) d.x + 1, Math.round(d.y), Draw.argb(a / 2, 0x000000));
                Draw.circle(ctx, d.x, d.y, 4f, Draw.argb(a / 4, 0xFFFFFF));
                Draw.circle(ctx, d.x, d.y, 3f, Draw.argb(a, 0x000000));
                if (d.y > h + 6) it.remove();
            }
        }
    }

    private void handleMouse(int mx, int my) {
        long win = this.client.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (l && !lastL) leftDown(mx, my);
        if (l && dragging != null) drag(mx);
        if (!l) { dragging = null; dragHit = null; }
        if (r && !lastR) rightDown(mx, my);
        lastL = l;
        lastR = r;
    }

    private void leftDown(int mx, int my) {
        if (mx >= fontX0 && mx < fontX1 && my >= fontY0 && my < fontY1) { UiFont.cycle(); return; }
        for (Hit h : hits) {
            if (!h.in(mx, my)) continue;
            if (h.module == null) { IslandMod.switchStyle(this.client); return; }
            if (h.setting == null) h.module.toggle();
            else if (h.setting instanceof BoolSetting b) b.toggle();
            else if (h.setting instanceof ModeSetting ms) ms.cycle();
            else if (h.setting instanceof NumSetting n) { dragging = n; dragHit = h; drag(mx); }
            return;
        }
    }

    private void drag(int mx) {
        if (dragging == null || dragHit == null) return;
        float f = (mx - (dragHit.x0 + 6)) / (float) (dragHit.x1 - dragHit.x0 - 12);
        f = Math.max(0f, Math.min(1f, f));
        dragging.set(dragging.min + f * (dragging.max - dragging.min));
    }

    private void rightDown(int mx, int my) {
        for (Hit h : hits) {
            if (h.in(mx, my) && h.module != null && h.setting == null) {
                open = (open == h.module) ? null : h.module;
                return;
            }
        }
    }
}
