package dev.wrench.island.gui;

import dev.wrench.island.IslandMod;
import dev.wrench.island.module.AimAssist;
import dev.wrench.island.module.AntiAfk;
import dev.wrench.island.module.AutoTool;
import dev.wrench.island.module.BoolSetting;
import dev.wrench.island.module.FastPlace;
import dev.wrench.island.module.Freecam;
import dev.wrench.island.module.KillAura;
import dev.wrench.island.module.Module;
import dev.wrench.island.module.ModeSetting;
import dev.wrench.island.module.NoSlow;
import dev.wrench.island.module.NumSetting;
import dev.wrench.island.module.SafeWalk;
import dev.wrench.island.module.Setting;
import dev.wrench.island.module.Sprint;
import dev.wrench.island.module.Step;
import dev.wrench.island.module.TriggerBot;
import dev.wrench.island.module.Velocity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Panel menu: category sidebar on the left, module cards in columns on the right (like a classic client GUI).
 * Left click on a card header toggles the module, left click on a row changes the setting (sliders drag).
 * Wheel or Up/Down scrolls, Tab switches back to the island, Esc and PgUp close.
 * Mouse buttons are polled through GLFW, same as IslandScreen, so no Screen mouse-event signatures are used.
 */
public final class PanelScreen extends Screen {
    private static final int BG = 0xF2101013, SIDE_BG = 0xFF151518, CARD = 0xFF1A1A1E, SEL = 0xFF27272D;
    private static final int TEXT = 0xFFE8E8EC, DIM = 0xFF8E8E98, ON = 0xFFF2F2F5, OFF = 0xFF3A3A40;
    private static final int KNOB = 0xFF101013, TRACK = 0xFF33333A, LINE = 0xFF2A2A30;
    private static final int SIDE_W = 92, HEAD_H = 26, PAD = 8, GAP = 6;
    private static final int CARD_HEAD = 20, ROW_BOOL = 15, ROW_NUM = 24, CARD_PAD = 6;
    private static final int K_MODULE = 0, K_SETTING = 1, K_CAT = 2, K_SWITCH = 3, K_FONT = 4;

    private enum Cat {
        ALL("Все"), COMBAT("Бой"), MOVE("Движение"), PLAYER("Игрок"), RENDER("Визуал");
        final String title;
        Cat(String title) { this.title = title; }
    }

    private record Hit(int x0, int y0, int x1, int y1, int kind, Module module, Setting setting, Cat cat) {
        boolean in(int x, int y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    private record Place(Module module, int col, int y, int h) {}

    private static Cat lastCat = Cat.ALL;

    private final List<Hit> hits = new ArrayList<>();
    private Cat cat = lastCat;
    private float scroll;
    private long lastNs;
    private boolean lastL, lastTab;
    private NumSetting dragging;
    private int dragX0, dragX1;
    private boolean switchRequested;

    public PanelScreen() {
        super(Text.empty());
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        lastL = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        lastTab = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;
    }

    @Override public boolean shouldPause() { return false; }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= (float) verticalAmount * 24f;
        return true;
    }

    private static Cat catOf(Module m) {
        if (m instanceof KillAura || m instanceof TriggerBot || m instanceof AimAssist || m instanceof Velocity) return Cat.COMBAT;
        if (m instanceof Freecam || m instanceof Sprint || m instanceof NoSlow || m instanceof SafeWalk || m instanceof Step) return Cat.MOVE;
        if (m instanceof AutoTool || m instanceof AntiAfk || m instanceof FastPlace) return Cat.PLAYER;
        return Cat.RENDER;
    }

    private static String shown(Module m) {
        return "XRay".equals(m.name) ? "Рентген" : m.name;
    }

    private static int rowH(Setting s) { return s instanceof NumSetting ? ROW_NUM : ROW_BOOL; }

    private static int cardH(Module m) {
        int h = CARD_HEAD + 3 + CARD_PAD;
        for (Setting s : m.settings) h += rowH(s);
        return h;
    }

    private void toggleSwitch(DrawContext ctx, int x, int y, int w, int h, boolean on) {
        Draw.roundRect(ctx, x, y, w, h, h / 2, on ? ON : OFF);
        int r = h / 2 - 2;
        Draw.circle(ctx, on ? x + w - h / 2f : x + h / 2f, y + h / 2f, r, on ? KNOB : 0xFFB0B0B8);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;

        handleInput(mx, my, dt);
        if (switchRequested) { IslandMod.switchStyle(this.client); return; }

        int w = this.width, h = this.height;
        int pw = Math.min(560, w - 16), ph = Math.min(300, h - 16);
        int px = (w - pw) / 2, py = (h - ph) / 2;
        int cx0 = px + SIDE_W + PAD, cx1 = px + pw - PAD;
        int cy0 = py + HEAD_H, cy1 = py + ph - PAD;
        int cols = (cx1 - cx0) >= 330 ? 3 : 2;
        int colW = (cx1 - cx0 - (cols - 1) * GAP) / cols;

        // masonry layout: each card goes to the shortest column
        List<Place> places = new ArrayList<>();
        int[] colH = new int[cols];
        for (Module m : IslandMod.MODULES.all) {
            if (cat != Cat.ALL && catOf(m) != cat) continue;
            int c = 0;
            for (int i = 1; i < cols; i++) if (colH[i] < colH[c]) c = i;
            int ch = cardH(m);
            places.add(new Place(m, c, colH[c], ch));
            colH[c] += ch + GAP;
        }
        int total = 0;
        for (int v : colH) total = Math.max(total, v - GAP);
        int viewH = cy1 - cy0;
        float maxScroll = Math.max(0, total - viewH);
        scroll = Math.max(0f, Math.min(maxScroll, scroll));

        hits.clear();
        ctx.fill(0, 0, w, h, 0x70000000);
        Draw.roundRect(ctx, px - 1, py - 1, pw + 2, ph + 2, 11, Draw.argb(0x30, 0xFFFFFF));
        Draw.roundRect(ctx, px, py, pw, ph, 10, BG);

        // sidebar
        Draw.roundRect(ctx, px + 4, py + 4, SIDE_W - 4, ph - 8, 8, SIDE_BG);
        UiFont.draw(ctx, this.textRenderer, "Wrench", px + 14, py + 11, TEXT, false);
        UiFont.draw(ctx, this.textRenderer, "Категории", px + 14, py + 28, DIM, false);
        Cat[] cats = Cat.values();
        for (int i = 0; i < cats.length; i++) {
            Cat c = cats[i];
            int ry = py + 41 + i * 18;
            if (c == cat) Draw.roundRect(ctx, px + 8, ry - 2, SIDE_W - 12, 16, 6, SEL);
            UiFont.draw(ctx, this.textRenderer, c.title, px + 15, ry + 2, c == cat ? TEXT : DIM, false);
            int n = 0;
            for (Module m : IslandMod.MODULES.all) if (c == Cat.ALL || catOf(m) == c) n++;
            String ns = Integer.toString(n);
            UiFont.draw(ctx, this.textRenderer, ns, px + SIDE_W - 12 - this.textRenderer.getWidth(ns), ry + 2, DIM, false);
            hits.add(new Hit(px + 8, ry - 2, px + SIDE_W - 4, ry + 14, K_CAT, null, null, c));
        }
        UiFont.draw(ctx, this.textRenderer, "Tab - остров", px + 14, py + ph - 18, DIM, false);
        String fontText = "Font: " + UiFont.label();
        UiFont.draw(ctx, this.textRenderer, fontText, px + 14, py + ph - 37, DIM, false);
        hits.add(new Hit(px + 8, py + ph - 42, px + SIDE_W - 4, py + ph - 24, K_FONT, null, null, null));

        // header
        UiFont.draw(ctx, this.textRenderer, cat.title, cx0, py + 10, TEXT, false);
        String sw = "Остров";
        int swW = this.textRenderer.getWidth(sw) + 14, swX = cx1 - swW, swY = py + 6;
        Draw.roundRect(ctx, swX, swY, swW, 14, 7, SEL);
        UiFont.draw(ctx, this.textRenderer, sw, swX + 7, swY + 3, TEXT, false);
        hits.add(new Hit(swX, swY, swX + swW, swY + 14, K_SWITCH, null, null, null));

        // cards
        ctx.enableScissor(cx0, cy0, cx1, cy1);
        int sc = Math.round(scroll);
        for (Place p : places) {
            int x = cx0 + p.col * (colW + GAP);
            int y = cy0 + p.y - sc;
            if (y + p.h < cy0 || y > cy1) continue;
            Module m = p.module;
            Draw.roundRect(ctx, x, y, colW, p.h, 6, CARD);
            String title = this.textRenderer.trimToWidth(shown(m), colW - 44);
            UiFont.draw(ctx, this.textRenderer, title, x + 7, y + 6, m.isEnabled() ? TEXT : DIM, false);
            toggleSwitch(ctx, x + colW - 28, y + 5, 22, 11, m.isEnabled());
            ctx.fill(x + 6, y + CARD_HEAD - 1, x + colW - 6, y + CARD_HEAD, LINE);
            addHit(x, y, x + colW, y + CARD_HEAD, cy0, cy1, K_MODULE, m, null);

            int ry = y + CARD_HEAD + 3;
            for (Setting s : m.settings) {
                int rh = rowH(s);
                int sx0 = x + 7, sx1 = x + colW - 7;
                if (s instanceof BoolSetting b) {
                    UiFont.draw(ctx, this.textRenderer, this.textRenderer.trimToWidth(s.name, colW - 40), sx0, ry + 3, b.get() ? TEXT : DIM, false);
                    toggleSwitch(ctx, sx1 - 20, ry + 2, 20, 10, b.get());
                } else if (s instanceof ModeSetting ms) {
                    String v = ms.display();
                    int vw = this.textRenderer.getWidth(v);
                    UiFont.draw(ctx, this.textRenderer, this.textRenderer.trimToWidth(s.name, colW - 24 - vw), sx0, ry + 3, DIM, false);
                    UiFont.draw(ctx, this.textRenderer, v, sx1 - vw, ry + 3, TEXT, false);
                } else if (s instanceof NumSetting n) {
                    String v = n.display();
                    int vw = this.textRenderer.getWidth(v);
                    UiFont.draw(ctx, this.textRenderer, this.textRenderer.trimToWidth(s.name, colW - 24 - vw), sx0, ry + 1, DIM, false);
                    UiFont.draw(ctx, this.textRenderer, v, sx1 - vw, ry + 1, TEXT, false);
                    int ty = ry + 14;
                    int fill = Math.round((sx1 - sx0) * (float) n.fraction());
                    ctx.fill(sx0, ty, sx1, ty + 3, TRACK);
                    ctx.fill(sx0, ty, sx0 + fill, ty + 3, ON);
                    Draw.circle(ctx, sx0 + fill, ty + 1.5f, 3.5f, ON);
                }
                addHit(sx0, ry - 1, sx1, ry + rh - 1, cy0, cy1, K_SETTING, m, s);
                ry += rh;
            }
        }
        ctx.disableScissor();

        if (maxScroll > 0) {
            int trackH = viewH;
            int barH = Math.max(14, Math.round(trackH * (viewH / (float) total)));
            int barY = cy0 + Math.round((trackH - barH) * (scroll / maxScroll));
            ctx.fill(px + pw - 5, barY, px + pw - 3, barY + barH, Draw.argb(0x70, 0xFFFFFF));
        }
    }

    /** Registers a hit rectangle clipped to the visible area; rows scrolled out of view get none. */
    private void addHit(int x0, int y0, int x1, int y1, int viewTop, int viewBottom, int kind, Module m, Setting s) {
        int a = Math.max(y0, viewTop), b = Math.min(y1, viewBottom);
        if (b <= a) return;
        hits.add(new Hit(x0, a, x1, b, kind, m, s, null));
    }

    private void handleInput(int mx, int my, float dt) {
        long win = this.client.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean tab = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;
        boolean up = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_UP) == GLFW.GLFW_PRESS;
        boolean down = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_DOWN) == GLFW.GLFW_PRESS;

        if (up != down) scroll += (down ? 1 : -1) * 240f * dt;
        if (tab && !lastTab) switchRequested = true;
        if (l && !lastL) leftDown(mx, my);
        if (l && dragging != null) drag(mx);
        if (!l) dragging = null;
        lastL = l;
        lastTab = tab;
    }

    private void leftDown(int mx, int my) {
        for (Hit h : hits) {
            if (!h.in(mx, my)) continue;
            switch (h.kind) {
                case K_CAT -> { cat = h.cat; lastCat = h.cat; scroll = 0f; }
                case K_SWITCH -> switchRequested = true;
                case K_FONT -> UiFont.cycle();
                case K_MODULE -> h.module.toggle();
                default -> {
                    if (h.setting instanceof BoolSetting b) b.toggle();
                    else if (h.setting instanceof ModeSetting ms) ms.cycle();
                    else if (h.setting instanceof NumSetting n) { dragging = n; dragX0 = h.x0; dragX1 = h.x1; drag(mx); }
                }
            }
            return;
        }
    }

    private void drag(int mx) {
        if (dragging == null || dragX1 <= dragX0) return;
        float f = Math.max(0f, Math.min(1f, (mx - dragX0) / (float) (dragX1 - dragX0)));
        dragging.set(dragging.min + f * (dragging.max - dragging.min));
    }
}
