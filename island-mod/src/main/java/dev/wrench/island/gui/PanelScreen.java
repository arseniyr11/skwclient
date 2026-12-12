package dev.wrench.island.gui;

import dev.wrench.island.IslandMod;
import dev.wrench.island.module.AimAssist;
import dev.wrench.island.module.AutoClutch;
import dev.wrench.island.module.AutoBridge;
import dev.wrench.island.module.Arrows;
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
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Panel menu: five separate columns of module cards on a transparent background (no panel, no blur, no dimming). Everything is rendered in real pixels with
 * anti-aliased rounded shapes, so it looks identical at any GUI scale. Left click toggles / changes a row,
 * right click cycles a mode backwards, wheel scrolls the column under the cursor, Tab switches to the island.
 */
public final class PanelScreen extends Screen {
    private static final float DW = 1000f, LINE = 14f, HEAD = 34f, PADX = 11f, TS = 0.92f, TK = 1.15f;
    private static final int ACCENT = 0x6EA8FF, TEXT = 0xFFF3F5FA, DIM = 0xFFA9B0C0; // TEXT/DIM need the FF alpha byte or UiFont skips them
    private static final int K_MODULE = 0, K_SETTING = 1, K_FONT = 2, K_LANG = 3, K_SWITCH = 4, K_HELP = 5, K_FONTITEM = 6, K_POWER = 7, K_BIND = 8;

    private enum Cat {
        COMBAT("Combat", "Бой"), MOVE("Movement", "Движение"), RENDER("Visuals", "Визуал"), PLAYER("Player", "Игрок"), UTILITY("Utility", "Утилиты");
        final String en, ru;
        Cat(String en, String ru) { this.en = en; this.ru = ru; }
    }

    private record Hit(int x0, int y0, int x1, int y1, int kind, Module module, Setting setting, int idx) {
        boolean in(int x, int y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }
    private record Row(Setting setting, int y, int h, List<String> lines, String value) {}
    private record Card(Module module, int col, int y, int h, List<Row> rows, float expanded) {}

    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> topHits = new ArrayList<>();
    private final Map<Object, Float> anim = new IdentityHashMap<>();
    private final Map<Module, Boolean> expanded = new IdentityHashMap<>();
    private final Map<Module, Float> expandProgress = new IdentityHashMap<>();
    private Module bindingModule;
    private final boolean[] keyWasDown = new boolean[GLFW.GLFW_KEY_LAST + 1];
    private final float[] scroll = new float[5], scrollTo = new float[5], maxScroll = new float[5];
    private final int[] colX = new int[5];
    private int colW, viewTop, viewBottom;

    private TextRenderer tr;
    private int fi, fbW, fbH, mx, my;
    private double g = 1.0;
    private float U = 1f;
    private long lastNs;
    private boolean lastL, lastR, lastTab;
    private NumSetting dragging;
    private int dragX0, dragX1;
    private boolean switchRequested, fontOpen;
    private float openProgress, helpAlpha;
    private float powerT = IslandMod.power ? 1f : 0f;
    private Module helpTarget;

    public PanelScreen() {
        super(Text.empty());
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        lastL = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        lastR = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        lastTab = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++)
            keyWasDown[key] = GLFW.glfwGetKey(win, key) == GLFW.GLFW_PRESS;
    }

    @Override public boolean shouldPause() { return false; }

    /** No vanilla blur and no darkening gradient behind the menu. */
    @Override public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) { }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollColumn(columnAt(mx), (float) -verticalAmount * 56f * U);
        return true;
    }

    private int columnAt(int x) {
        for (int c = 0; c < 5; c++) if (x < colX[c] + colW + 6 * U) return c;
        return 4;
    }

    private void scrollColumn(int c, float dy) {
        scrollTo[c] = Math.max(0f, Math.min(maxScroll[c], scrollTo[c] + dy));
    }

    private int s(float v) { return Math.round(v * U); }

    private static Cat catOf(Module m) {
        if (m instanceof KillAura || m instanceof TriggerBot || m instanceof AimAssist || m instanceof Velocity) return Cat.COMBAT;
        if (m instanceof Freecam || m instanceof Sprint || m instanceof NoSlow || m instanceof SafeWalk || m instanceof Step || m instanceof AutoClutch || m instanceof AutoBridge) return Cat.MOVE;
        if (m instanceof AutoTool || m instanceof FastPlace) return Cat.PLAYER;
        if (m instanceof AntiAfk) return Cat.UTILITY;
        if (m instanceof Arrows || m.name.equalsIgnoreCase("XRay")) return Cat.RENDER;
        return Cat.UTILITY;
    }

    private static String shown(Module m) {
        if (m instanceof KillAura) return "KillAura";
        if (m instanceof TriggerBot) return "TriggerBot";
        if (m instanceof AimAssist) return "Aim Assist";
        if (m instanceof Velocity) return "Velocity";
        if (m instanceof Freecam) return "Freecam";
        if (m instanceof Sprint) return "Sprint";
        if (m instanceof NoSlow) return "No Slow";
        if (m instanceof SafeWalk) return "Safe Walk";
        if (m instanceof Step) return "Step";
        if (m instanceof AutoClutch) return "Auto Clutch";
        if (m instanceof AutoBridge) return "AutoBridge";
        if (m instanceof AutoTool) return "Auto Tool";
        if (m instanceof FastPlace) return "Fast Place";
        if (m instanceof AntiAfk) return "Anti AFK";
        if (m instanceof Arrows) return "Trajectory";
        if (m.name.equalsIgnoreCase("XRay")) return "XRay";
        return m.name;
    }

    // ------------------------------------------------------------------ layout

    private Card buildCard(Module m, int col, int y) {
        float cwd = colW / U;
        List<Row> rows = new ArrayList<>();
        int cy = s(HEAD) + s(2);
        for (Setting st : m.settings) {
            String label = UiFont.tr(st.name);
            String value = null;
            float vw = 0f;
            if (st instanceof ModeSetting ms) { value = UiFont.tr(ms.display()); vw = UiFont.width(tr, fi, value) * TS + 20f; }
            else if (st instanceof NumSetting ns) { value = ns.display(); vw = UiFont.width(tr, fi, value) * TS + 4f; }
            float avail = st instanceof BoolSetting ? cwd - 2 * PADX - 40f : cwd - 2 * PADX - vw - 10f;
            List<String> lines = UiFont.wrap(tr, fi, label, Math.max(40f, avail) / TS, 3);
            float hd = st instanceof NumSetting ? lines.size() * LINE + 25f : Math.max(25f, lines.size() * LINE + 10f);
            int h = s(hd);
            rows.add(new Row(st, cy, h, lines, value));
            cy += h;
        }
        float progress = expandProgress.getOrDefault(m, 0f);
        int rowsHeight = Math.max(0, cy - s(HEAD) - s(2) + s(6));
        int total = s(HEAD) + Math.round(rowsHeight * progress);
        return new Card(m, col, y, total, rows, progress);
    }

    private float anim(Object key, boolean on, float dt) {
        Float v = anim.get(key);
        float t = on ? 1f : 0f;
        float cur = v == null ? t : v;
        cur += (t - cur) * Math.min(1f, dt * 16f);
        if (Math.abs(t - cur) < 0.004f) cur = t;
        anim.put(key, cur);
        return cur;
    }

    // ------------------------------------------------------------------ text helpers

    private void txt(DrawContext ctx, String str, float x, float cy, int color) { UiFont.drawCentered(ctx, tr, fi, str, x, cy, U, TS, color); }
    private float tw(String str) { return UiFont.width(tr, fi, str) * U * TS; }
    private void txtR(DrawContext ctx, String str, float xr, float cy, int color) { txt(ctx, str, xr - tw(str), cy, color); }
    private void txtC(DrawContext ctx, String str, float cx, float cy, int color) { txt(ctx, str, cx - tw(str) / 2f, cy, color); }

    // ------------------------------------------------------------------ render

    @Override
    public void render(DrawContext ctx, int mxGui, int myGui, float delta) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        Window win = this.client.getWindow();
        fbW = win.getFramebufferWidth();
        fbH = win.getFramebufferHeight();
        g = win.getScaleFactor();
        U = Math.max(0.5f, Math.min(1.5f, Math.min(fbW * 0.72f / DW, fbH / 860f)));
        tr = this.textRenderer;
        fi = UiFont.face();
        updateCursor(win);
        handleInput(dt);
        if (switchRequested) { IslandMod.switchStyle(this.client); return; }

        if (!IslandMod.power) fontOpen = false;
        powerT += ((IslandMod.power ? 1f : 0f) - powerT) * Math.min(1f, dt * 8f);
        if (Math.abs((IslandMod.power ? 1f : 0f) - powerT) < 0.01f) powerT = IslandMod.power ? 1f : 0f;
        openProgress = Math.min(1f, openProgress + dt * 4f);
        float e = 1f - (float) Math.pow(1f - openProgress, 3);
        int pw = s(DW);
        int px0 = (fbW - pw) / 2, py0 = s(12) + Math.round((1f - e) * s(16));
        int pad = s(4), gap = s(10);
        colW = (pw - 4 * gap) / 5;
        int gx0 = px0 + (pw - (5 * colW + 4 * gap)) / 2;
        for (int c = 0; c < 5; c++) colX[c] = gx0 + c * (colW + gap);
        int hy = py0 + s(16);
        int catY = py0 + s(38), catH = s(28);
        viewTop = catY + catH + s(8);
        viewBottom = fbH - s(12);
        int viewH = Math.max(1, viewBottom - viewTop);
        int th = Math.max(1, Math.round(U * 0.8f));

        Cat[] cats = Cat.values();
        for (Module module : IslandMod.MODULES.all) {
            float current = expandProgress.getOrDefault(module, 0f);
            float target = Boolean.TRUE.equals(expanded.get(module)) ? 1f : 0f;
            current += (target - current) * Math.min(1f, dt * 13f);
            if (Math.abs(target - current) < 0.003f) current = target;
            expandProgress.put(module, current);
        }
        List<Card> cards = new ArrayList<>();
        int[] colH = new int[5];
        int[] count = new int[5];
        for (int c = 0; c < 5; c++) for (Module m : IslandMod.MODULES.all) if (catOf(m) == cats[c]) {
            Card cd = buildCard(m, c, colH[c]);
            cards.add(cd);
            colH[c] += cd.h + s(8);
            count[c]++;
        }
        for (int c = 0; c < 5; c++) {
            int total = Math.max(0, colH[c] - s(8));
            maxScroll[c] = Math.max(0, total - viewH);
            scrollTo[c] = Math.max(0f, Math.min(maxScroll[c], scrollTo[c]));
            scroll[c] += (scrollTo[c] - scroll[c]) * Math.min(1f, dt * 16f);
            if (Math.abs(scrollTo[c] - scroll[c]) < 0.3f) scroll[c] = scrollTo[c];
        }

        hits.clear();
        topHits.clear();
        Gfx.alpha = e;
        Gfx.begin(ctx, g);

        // header: title + power switch on a small dark pill, language / font / island chips on the right
        int chipH = s(28), chipY = hy - chipH / 2, right = px0 + pw - pad;
        String offTxt = UiFont.en ? "OFF" : "ВЫКЛ", onTxt = UiFont.en ? "ON" : "ВКЛ";
        int titleW = Math.round((UiFont.width(tr, fi, "WRENCH") + UiFont.width(tr, fi, "CLIENT")) * U * TK);
        int pbw = s(46) + Math.round(tw(offTxt)), pbx = px0 + pad + s(4) + titleW + s(40);
        Gfx.rr(ctx, px0 + pad - s(6), chipY - s(4), pbx + pbw + s(8) - (px0 + pad - s(6)), chipH + s(8), (chipH + s(8)) / 2f, Gfx.c(0xA0, 0x0B0D13));
        UiFont.drawCentered(ctx, tr, fi, "WRENCH", px0 + pad + s(4), hy, U, TK, TEXT);
        UiFont.drawCentered(ctx, tr, fi, "CLIENT", px0 + pad + s(4) + UiFont.width(tr, fi, "WRENCH") * U * TK + s(10), hy, U, TK, DIM);

        String island = "ISLAND", fontTxt = "FONT  " + UiFont.faceName(fi), lang = UiFont.en ? "EN" : "RU";
        int w1 = Math.round(tw(island)) + s(26), w2 = Math.round(tw(fontTxt)) + s(26), w3 = Math.round(tw("RU")) + s(26);
        int x1 = right - w1, x2 = x1 - s(8) - w2, x3 = x2 - s(8) - w3;
        chip(ctx, x1, chipY, w1, chipH, island, K_SWITCH, false);
        chip(ctx, x2, chipY, w2, chipH, fontTxt, K_FONT, fontOpen);
        chip(ctx, x3, chipY, w3, chipH, lang, K_LANG, false);

        // column headers
        for (int c = 0; c < 5; c++) {
            int x = colX[c];
            Gfx.rr(ctx, x, catY, colW, catH, s(12), Gfx.c(0xC0, 0x0E1118));
            Gfx.ring(ctx, x, catY, colW, catH, s(12), th, Gfx.c(0x26, 0xFFFFFF));
            txt(ctx, (UiFont.en ? cats[c].en : cats[c].ru).toUpperCase(), x + s(12), catY + catH / 2f, TEXT);
            String n = Integer.toString(count[c]);
            int bw = Math.round(tw(n)) + s(12), bh = s(17);
            int bx = x + colW - s(8) - bw, by = catY + (catH - bh) / 2;
            Gfx.rr(ctx, bx, by, bw, bh, bh / 2f, Gfx.c(0x40, ACCENT));
            txtC(ctx, n, bx + bw / 2f, by + bh / 2f, 0xFFDCE8FF);
        }

        // cards
        for (int c = 0; c < 5; c++) {
            Gfx.clip(ctx, colX[c] - s(2), viewTop, colX[c] + colW + s(2), viewBottom);
            int sc = Math.round(scroll[c]);
            for (Card cd : cards) {
                if (cd.col != c) continue;
                int y = viewTop + cd.y - sc;
                if (y + cd.h < viewTop || y > viewBottom) continue;
                drawCard(ctx, cd, colX[c], y, dt, th);
            }
            Gfx.unclip(ctx);
            if (maxScroll[c] > 0) {
                int total = Math.round(maxScroll[c]) + viewH;
                int barH = Math.max(s(26), Math.round(viewH * (viewH / (float) total)));
                int barY = viewTop + Math.round((viewH - barH) * (scroll[c] / maxScroll[c]));
                Gfx.rr(ctx, colX[c] + colW - s(6), barY, Math.max(2, s(3)), barH, s(1.5f), Gfx.c(0x70, 0xFFFFFF));
            }
        }

        drawHelp(ctx, dt, th);
        if (fontOpen) drawFontMenu(ctx, x2, chipY + chipH + s(6), th);
        if (bindingModule != null) drawBindPrompt(ctx, th);

        // master switch: when off, the columns are dimmed and locked
        if (powerT < 0.995f) Gfx.rr(ctx, gx0 - s(4), catY - s(4), 5 * colW + 4 * gap + s(8), viewBottom - catY + s(4), s(14), Gfx.c(Math.round(120 * (1f - powerT)), 0x06070B));
        boolean pHover = mx >= pbx && mx < pbx + pbw && my >= chipY && my < chipY + chipH;
        Gfx.rr(ctx, pbx, chipY, pbw, chipH, chipH / 2f, Gfx.lerp(Gfx.c(pHover ? 0xD0 : 0xB8, 0x1A1E28), Gfx.c(pHover ? 0xD8 : 0xC8, 0x1B4D33), powerT));
        Gfx.ring(ctx, pbx, chipY, pbw, chipH, chipH / 2f, th, Gfx.lerp(Gfx.c(0x30, 0xFFFFFF), Gfx.c(0x90, 0x4ADE80), powerT));
        float dotX = pbx + s(17), dotY = chipY + chipH / 2f;
        Gfx.disc(ctx, dotX, dotY, s(8), Gfx.c(Math.round(0x40 * powerT), 0x4ADE80));
        Gfx.disc(ctx, dotX, dotY, s(5), Gfx.lerp(0xFF7A8294, 0xFF4ADE80, powerT));
        txt(ctx, IslandMod.power ? onTxt : offTxt, pbx + s(30), dotY, Gfx.lerp(0xFFB8BFCE, 0xFFE9FFF1, powerT));
        hits.add(new Hit(pbx, chipY, pbx + pbw, chipY + chipH, K_POWER, null, null, 0));
        Gfx.end(ctx);
        Gfx.alpha = 1f;
    }

    private void chip(DrawContext ctx, int x, int y, int w, int h, String label, int kind, boolean active) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        int th = Math.max(1, Math.round(U * 0.8f));
        Gfx.rr(ctx, x, y, w, h, h / 2f, active ? Gfx.c(0xD0, 0x24365A) : Gfx.c(hover ? 0xD0 : 0xB8, hover ? 0x262C3A : 0x141821));
        Gfx.ring(ctx, x, y, w, h, h / 2f, th, Gfx.c(0x2A, 0xFFFFFF));
        txtC(ctx, label, x + w / 2f, y + h / 2f, TEXT);
        hits.add(new Hit(x, y, x + w, y + h, kind, null, null, 0));
    }

    private void toggle(DrawContext ctx, int x, int y, int w, int h, float t) {
        Gfx.rr(ctx, x, y, w, h, h / 2f, Gfx.lerp(0xFF3A4150, 0xFF000000 | ACCENT, t));
        float r = h / 2f - s(2.5f), cx = x + h / 2f + (w - h) * t, cy = y + h / 2f;
        Gfx.disc(ctx, cx, cy + Math.max(1, U * 0.6f), r + 1f, Gfx.c(0x30, 0x000000));
        Gfx.disc(ctx, cx, cy, r, 0xFFFFFFFF);
    }

    private void addHit(int x0, int y0, int x1, int y1, int kind, Module m, Setting st, int idx) {
        int a = Math.max(y0, viewTop), b = Math.min(y1, viewBottom);
        if (b <= a) return;
        hits.add(new Hit(x0, a, x1, b, kind, m, st, idx));
    }

    private void drawCard(DrawContext ctx, Card cd, int x, int y, float dt, int th) {
        Module m = cd.module;
        float t = anim(m, m.isEnabled(), dt);
        int headH = s(HEAD), px = s(PADX);
        boolean headHover = mx >= x && mx < x + colW && my >= Math.max(y, viewTop) && my < Math.min(y + headH, viewBottom);
        int fillRgb = Gfx.lerp(0xFF11141C, 0xFF1A2B4D, t) & 0xFFFFFF;
        int fillA = Math.round(0xB4 + 0x0C * t + (headHover ? 14 : 0));
        Gfx.rr(ctx, x, y, colW, cd.h, s(13), Gfx.c(fillA, fillRgb));
        Gfx.ring(ctx, x, y, colW, cd.h, s(13), th, Gfx.lerp(Gfx.c(0x24, 0xFFFFFF), Gfx.c(0x90, ACCENT), t));

        int cyH = y + headH / 2;
        int tw = s(30), thh = s(17), tx = x + colW - px - tw;
        int bindW = s(26), bindH = s(20), bindX = tx - bindW - s(7);
        int hr = s(7), hcx = bindX - s(10) - hr;
        String arrow = cd.expanded > 0.5f ? "⌃" : "⌄";
        txt(ctx, arrow, x + px, cyH, 0xFF8FB8FF);
        txt(ctx, UiFont.wrap(tr, fi, shown(m), (hcx - hr - s(8) - (x + px + s(12))) / U / TS, 1).get(0), x + px + s(12), cyH, Gfx.lerp(0xFFB8BFCE, 0xFFFFFFFF, t));
        boolean waitingForKey = bindingModule == m;
        Gfx.rr(ctx, bindX, cyH - bindH / 2, bindW, bindH, s(5), Gfx.c(waitingForKey ? 0xD8 : 0xA8, waitingForKey ? 0x24365A : 0x202633));
        Gfx.ring(ctx, bindX, cyH - bindH / 2, bindW, bindH, s(5), Math.max(1, s(0.8f)), Gfx.c(waitingForKey ? 0xC0 : 0x40, waitingForKey ? ACCENT : 0xFFFFFF));
        txtC(ctx, waitingForKey ? "…" : keyLabel(m.keyCode), bindX + bindW / 2f, cyH, waitingForKey ? 0xFFFFFFFF : 0xFFDCE8FF);
        boolean helpHover = (mx - hcx) * (mx - hcx) + (my - cyH) * (my - cyH) <= (hr + s(2)) * (hr + s(2)) && my >= viewTop && my < viewBottom;
        Gfx.disc(ctx, hcx, cyH, hr, Gfx.c(helpHover ? 0x44 : 0x26, 0xFFFFFF));
        txtC(ctx, "?", hcx, cyH, 0xFFF4F6FA);
        toggle(ctx, tx, cyH - thh / 2, tw, thh, t);
        addHit(bindX, y, bindX + bindW, y + headH, K_BIND, m, null, 0);
        addHit(hcx - hr - s(3), y, hcx + hr + s(3), y + headH, K_HELP, m, null, 0);
        addHit(x, y, x + colW, y + headH, K_MODULE, m, null, 0);
        if (cd.rows.isEmpty() || cd.expanded < 0.01f) return;
        Gfx.fill(ctx, x + px, y + headH, x + colW - px, y + headH + th, Gfx.c(0x1E, 0xFFFFFF));
        Gfx.clip(ctx, x + px, y + headH, x + colW - px, y + cd.h);

        int kr = s(6);
        for (Row row : cd.rows) {
            int ry = y + row.y, rh = row.h;
            if (ry + rh < viewTop || ry > viewBottom || ry >= y + cd.h) continue;
            Setting st = row.setting;
            boolean hov = mx >= x && mx < x + colW && my >= Math.max(ry, viewTop) && my < Math.min(ry + rh, viewBottom);
            if (hov) Gfx.rr(ctx, x + s(5), ry, colW - s(10), rh, s(9), Gfx.c(0x16, 0xFFFFFF));
            int n = row.lines.size(), rx0 = x + px, rx1 = x + colW - px;
            float lineH = LINE * U;
            if (st instanceof NumSetting ns) {
                float ty = ry + s(6) + lineH / 2f;
                for (String line : row.lines) { txt(ctx, line, rx0, ty, DIM); ty += lineH; }
                txtR(ctx, row.value, rx1, ry + s(6) + lineH / 2f, 0xFFDCE8FF);
                int trY = ry + rh - s(11), trH = Math.max(3, s(4));
                int ta = rx0 + kr, tb = rx1 - kr;
                int fx = ta + Math.round((tb - ta) * (float) ns.fraction());
                Gfx.rr(ctx, ta - kr, trY - trH / 2, tb - ta + 2 * kr, trH, trH / 2f, Gfx.c(0x2C, 0xFFFFFF));
                Gfx.rr(ctx, ta - kr, trY - trH / 2, fx - ta + kr, trH, trH / 2f, Gfx.c(0xFF, ACCENT));
                Gfx.disc(ctx, fx, trY + 1, kr + 1.5f, Gfx.c(0x40, 0x000000));
                Gfx.disc(ctx, fx, trY, kr, 0xFFFFFFFF);
            } else {
                float ty = ry + rh / 2f - n * lineH / 2f + lineH / 2f;
                if (st instanceof BoolSetting bs) {
                    float bt = anim(bs, bs.get(), dt);
                    int col = Gfx.lerp(0xFFA0A8B8, 0xFFF1F4FA, bt);
                    for (String line : row.lines) { txt(ctx, line, rx0, ty, col); ty += lineH; }
                    toggle(ctx, rx1 - s(26), ry + rh / 2 - s(7), s(26), s(15), bt);
                } else if (st instanceof ModeSetting) {
                    for (String line : row.lines) { txt(ctx, line, rx0, ty, DIM); ty += lineH; }
                    int cw = Math.round(tw(row.value)) + s(18), ch = s(20);
                    int cx0 = rx1 - cw, cy0 = ry + rh / 2 - ch / 2;
                    Gfx.rr(ctx, cx0, cy0, cw, ch, ch / 2f, Gfx.c(0x30, ACCENT));
                    txtC(ctx, row.value, cx0 + cw / 2f, cy0 + ch / 2f, 0xFFDCE8FF);
                }
            }
            addHit(x + s(4), ry, x + colW - s(4), Math.min(ry + rh, y + cd.h), K_SETTING, m, st, 0);
        }
        Gfx.unclip(ctx);
    }

    private String keyLabel(int keyCode) {
        if (keyCode < 0) return "⌨";
        String name = GLFW.glfwGetKeyName(keyCode, 0);
        if (name != null && !name.isBlank()) return name.toUpperCase();
        if (keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25)
            return "F" + (keyCode - GLFW.GLFW_KEY_F1 + 1);
        return switch (keyCode) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_ENTER -> "ENTER";
            case GLFW.GLFW_KEY_BACKSPACE -> "BKSP";
            case GLFW.GLFW_KEY_DELETE -> "DEL";
            case GLFW.GLFW_KEY_INSERT -> "INS";
            case GLFW.GLFW_KEY_HOME -> "HOME";
            case GLFW.GLFW_KEY_END -> "END";
            case GLFW.GLFW_KEY_PAGE_UP -> "PGUP";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PGDN";
            case GLFW.GLFW_KEY_UP -> "↑";
            case GLFW.GLFW_KEY_DOWN -> "↓";
            case GLFW.GLFW_KEY_LEFT -> "←";
            case GLFW.GLFW_KEY_RIGHT -> "→";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "L-SHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "R-SHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "L-CTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "R-CTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "L-ALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "R-ALT";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            default -> "K" + keyCode;
        };
    }

    private void drawBindPrompt(DrawContext ctx, int th) {
        String prompt = (UiFont.en ? "Press a key to bind toggle: " : "Нажмите клавишу для вкл./выкл.: ") + shown(bindingModule);
        int w = Math.min(fbW - s(24), Math.round(tw(prompt)) + s(34));
        int h = s(34), x = (fbW - w) / 2, y = fbH - s(58);
        Gfx.rr(ctx, x, y, w, h, h / 2f, Gfx.c(0xF0, 0x141821));
        Gfx.ring(ctx, x, y, w, h, h / 2f, th, Gfx.c(0x70, ACCENT));
        txtC(ctx, prompt, x + w / 2f, y + h / 2f, TEXT);
    }

    // ------------------------------------------------------------------ overlays

    private static String helpText(Module m, boolean en) {
        String ru, e;
        if (m instanceof KillAura) { ru = "Автоматически выбирает подходящую цель и атакует её. / Чит-функция: автоматизация боя."; e = "Picks a fitting target and attacks it automatically. / Cheat: combat automation."; }
        else if (m instanceof TriggerBot) { ru = "Атакует цель, когда прицел наведен на неё. / Чит-функция: автоматизация атаки."; e = "Attacks when your crosshair is on a target. / Cheat: attack automation."; }
        else if (m instanceof AimAssist) { ru = "Помогает наводить прицел на выбранную цель. / Чит-функция: преимущество в бою."; e = "Helps you aim at the selected target. / Cheat: combat advantage."; }
        else if (m instanceof Velocity) { ru = "Настраивает реакцию на получаемое отбрасывание. / Чит-функция: меняет механику боя."; e = "Adjusts how knockback affects you. / Cheat: changes combat mechanics."; }
        else if (m instanceof Freecam) { ru = "Позволяет осматривать мир отдельно от персонажа. / Чит-функция: дополнительный обзор."; e = "Lets the camera fly apart from your character. / Cheat: extra view."; }
        else if (m instanceof Sprint) { ru = "Автоматически поддерживает бег при заданных условиях. / Зависит от правил сервера."; e = "Keeps sprinting under the chosen conditions. / Depends on server rules."; }
        else if (m instanceof NoSlow) { ru = "Уменьшает замедление от некоторых действий. / Чит-функция: меняет стандартное поведение."; e = "Reduces slowdown from some actions. / Cheat: changes vanilla behavior."; }
        else if (m instanceof SafeWalk) { ru = "Помогает не сойти с края блока при движении. / Зависит от правил сервера."; e = "Stops you from walking off block edges. / Depends on server rules."; }
        else if (m instanceof Step) { ru = "Изменяет высоту шага при перемещении. / Чит-функция: меняет механику движения."; e = "Changes how high you can step. / Cheat: changes movement."; }
        else if (m instanceof AutoClutch) { ru = "Пытается выбрать блок и поставить его при падении. / Чит-функция: автоматизирует действие."; e = "Tries to place a block when you fall. / Cheat: automates an action."; }
        else if (m instanceof AutoBridge) { ru = "Автоматически идёт и ставит блоки. В режиме «Диагональ» держи камеру под углом: модуль чередует две оси постановки, не дёргая A/D. / Автоматизация строительства: проверь правила сервера."; e = "Moves and places blocks. In Diagonal mode, aim the camera diagonally: placement alternates between both axes without zigzagging A/D. / Building automation: check server rules."; }
        else if (m instanceof AutoTool) { ru = "Выбирает подходящий инструмент для блока или существа. / Зависит от правил сервера."; e = "Picks the right tool for a block or entity. / Depends on server rules."; }
        else if (m instanceof FastPlace) { ru = "Ускоряет использование предметов там, где это разрешено игрой. / Зависит от сервера."; e = "Speeds up item use where the game allows it. / Depends on the server."; }
        else if (m instanceof AntiAfk) { ru = "Выполняет заданные действия, чтобы персонаж не считался бездействующим. / Проверь правила сервера."; e = "Performs actions so you are not counted as idle. / Check server rules."; }
        else if (m instanceof Arrows) { ru = "Показывает направление и прогноз полёта снарядов. / Чит-функция: визуальное преимущество."; e = "Shows the flight path of projectiles. / Cheat: visual advantage."; }
        else if (m.name.equalsIgnoreCase("XRay")) { ru = "Подсвечивает выбранные блоки сквозь другие блоки. / Чит-функция: скрытая информация о мире."; e = "Highlights chosen blocks through walls. / Cheat: hidden world info."; }
        else { ru = "Описание ещё не добавлено. / Статус: уточняется."; e = "No description yet. / Status: unknown."; }
        return en ? e : ru;
    }

    private void drawHelp(DrawContext ctx, float dt, int th) {
        Module hovered = null;
        if (!fontOpen && IslandMod.power) for (Hit h : hits) if (h.kind == K_HELP && h.in(mx, my)) { hovered = h.module; break; }
        if (hovered != helpTarget) { helpTarget = hovered; if (hovered != null) helpAlpha = 0f; }
        helpAlpha += ((hovered == null ? 0f : 1f) - helpAlpha) * Math.min(1f, dt * 12f);
        if (helpAlpha < 0.03f || helpTarget == null) return;
        String[] parts = helpText(helpTarget, UiFont.en).split(" / ", 2);
        float inner = 250f;
        List<String> body = UiFont.wrap(tr, fi, parts[0], inner / TS, 4);
        List<String> status = UiFont.wrap(tr, fi, parts.length > 1 ? parts[1] : "", inner / TS, 2);
        float hd = 12f + LINE + 6f + body.size() * LINE + 6f + status.size() * LINE + 12f;
        int w = s(inner + 28f), h = s(hd);
        int x = Math.min(fbW - w - s(10), mx + s(18)), y = Math.min(fbH - h - s(10), my + s(18));
        float old = Gfx.alpha;
        Gfx.alpha = old * helpAlpha;
        Gfx.ring(ctx, x - s(3), y - s(3), w + s(6), h + s(6), s(15), s(3), Gfx.c(0x14, 0x000000));
        Gfx.rr(ctx, x, y, w, h, s(12), Gfx.c(0xF0, 0x141821));
        Gfx.ring(ctx, x, y, w, h, s(12), th, Gfx.c(0x38, 0xFFFFFF));
        float ty = y + s(12) + LINE * U / 2f;
        txt(ctx, shown(helpTarget), x + s(14), ty, TEXT);
        ty += (LINE + 6f) * U;
        for (String l : body) { txt(ctx, l, x + s(14), ty, 0xFFC5CBD8); ty += LINE * U; }
        ty += 6f * U;
        for (String l : status) { txt(ctx, l, x + s(14), ty, 0xFF8FB8FF); ty += LINE * U; }
        Gfx.alpha = old;
    }

    private void drawFontMenu(DrawContext ctx, int x, int y, int th) {
        int n = UiFont.faceCount(), itemH = s(28), pad = s(8), w = s(236), h = n * itemH + 2 * pad;
        x = Math.min(x, fbW - w - s(8));
        Gfx.ring(ctx, x - s(4), y - s(4), w + s(8), h + s(8), s(18), s(4), Gfx.c(0x16, 0x000000));
        Gfx.rr(ctx, x, y, w, h, s(14), Gfx.c(0xF4, 0x141821));
        Gfx.ring(ctx, x, y, w, h, s(14), th, Gfx.c(0x3A, 0xFFFFFF));
        for (int i = 0; i < n; i++) {
            int iy = y + pad + i * itemH;
            boolean hov = mx >= x && mx < x + w && my >= iy && my < iy + itemH;
            boolean sel = i == fi;
            if (hov || sel) Gfx.rr(ctx, x + s(6), iy + s(1), w - s(12), itemH - s(2), s(9), Gfx.c(sel ? 0x30 : 0x1A, sel ? ACCENT : 0xFFFFFF));
            UiFont.drawCentered(ctx, tr, i, UiFont.faceName(i), x + s(16), iy + itemH / 2f, U, 1f, sel ? 0xFFFFFFFF : 0xFFD7DCE8);
            String sample = "Aa Яя";
            float sw = UiFont.width(tr, i, sample) * U;
            UiFont.drawCentered(ctx, tr, i, sample, x + w - s(16) - sw, iy + itemH / 2f, U, 1f, 0xFF8FB8FF);
            topHits.add(new Hit(x, iy, x + w, iy + itemH, K_FONTITEM, null, null, i));
        }
        topHits.add(new Hit(x, y, x + w, y + h, -1, null, null, 0));
    }

    // ------------------------------------------------------------------ input

    private void updateCursor(Window win) {
        double[] xs = new double[1], ys = new double[1];
        GLFW.glfwGetCursorPos(win.getHandle(), xs, ys);
        double rx = win.getWidth() > 0 ? (double) fbW / win.getWidth() : 1.0;
        double ry = win.getHeight() > 0 ? (double) fbH / win.getHeight() : 1.0;
        mx = (int) Math.round(xs[0] * rx);
        my = (int) Math.round(ys[0] * ry);
    }

    private void handleInput(float dt) {
        long win = this.client.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean tab = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS;
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
            boolean keyDown = GLFW.glfwGetKey(win, key) == GLFW.GLFW_PRESS;
            if (bindingModule != null && keyDown && !keyWasDown[key]) {
                if (key == GLFW.GLFW_KEY_ESCAPE) bindingModule = null;
                else if (key == GLFW.GLFW_KEY_PAGE_UP) { /* reserved for opening the menu */ }
                else {
                    bindingModule.keyCode = key;
                    bindingModule = null;
                }
            }
            keyWasDown[key] = keyDown;
        }
        boolean up = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_UP) == GLFW.GLFW_PRESS;
        boolean down = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_DOWN) == GLFW.GLFW_PRESS;
        if (up != down) { int c = columnAt(mx); scroll[c] = scrollTo[c] = Math.max(0f, Math.min(maxScroll[c], scrollTo[c] + (down ? 1 : -1) * 420f * U * dt)); }
        if (tab && !lastTab) switchRequested = true;
        if (l && !lastL) leftDown();
        if (r && !lastR) rightDown();
        if (l && dragging != null) drag();
        if (!l) dragging = null;
        lastL = l; lastR = r; lastTab = tab;
    }

    private void leftDown() {
        if (fontOpen) {
            for (Hit h : topHits) if (h.in(mx, my) && h.kind == K_FONTITEM) { UiFont.setFace(h.idx); fontOpen = false; return; }
            boolean inside = false;
            for (Hit h : topHits) if (h.kind == -1 && h.in(mx, my)) inside = true;
            if (!inside) fontOpen = false;
            return;
        }
        for (Hit h : hits) {
            if (!h.in(mx, my)) continue;
            if (!IslandMod.power && h.kind != K_POWER) continue;
            switch (h.kind) {
                case K_POWER -> IslandMod.setPower(!IslandMod.power);
                case K_BIND -> bindingModule = h.module;
                case K_SWITCH -> switchRequested = true;
                case K_FONT -> fontOpen = true;
                case K_LANG -> UiFont.en = !UiFont.en;
                case K_MODULE -> h.module.toggle();
                case K_HELP -> { }
                default -> {
                    if (h.setting instanceof BoolSetting b) b.toggle();
                    else if (h.setting instanceof ModeSetting ms) ms.cycle();
                    else if (h.setting instanceof NumSetting n) {
                        dragging = n;
                        dragX0 = h.x0 + s(8) + s(6);
                        dragX1 = h.x1 - s(8) - s(6);
                        drag();
                    }
                }
            }
            return;
        }
    }

    private void rightDown() {
        if (!IslandMod.power) return;
        if (fontOpen) { fontOpen = false; return; }
        for (Hit h : hits) {
            if (!h.in(mx, my)) continue;
            if (h.kind == K_MODULE) {
                expanded.put(h.module, !Boolean.TRUE.equals(expanded.get(h.module)));
                return;
            }
            if (h.setting instanceof ModeSetting ms) { ms.set(ms.get() - 1); return; }
            return;
        }
    }

    private void drag() {
        if (dragging == null || dragX1 <= dragX0) return;
        float f = Math.max(0f, Math.min(1f, (mx - dragX0) / (float) (dragX1 - dragX0)));
        dragging.set(dragging.min + f * (dragging.max - dragging.min));
    }
}
