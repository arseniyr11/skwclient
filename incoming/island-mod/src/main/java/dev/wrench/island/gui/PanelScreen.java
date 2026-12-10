package dev.wrench.island.gui;

import dev.wrench.island.IslandMod;
import dev.wrench.island.module.AimAssist;
import dev.wrench.island.module.AutoClutch;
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
    private static final int BG = 0xE90B0D12, SIDE_BG = 0xFF11141B, CARD = 0xE91A1D26, SEL = 0xFF252A35;
    private static final int TEXT = 0xFFF0F1F5, DIM = 0xFFB2B7C3, ON = 0xFFE7E9EF, OFF = 0xFF4A505D;
    private static final int KNOB = 0xFF17191F, TRACK = 0xFF343945, LINE = 0xFF303541;
    private static final int HEAD_H = 34, PAD = 8, GAP = 7;
    private static final int CARD_HEAD = 18, ROW_BOOL = 14, ROW_NUM = 22, CARD_PAD = 5;
    private static final int K_MODULE = 0, K_SETTING = 1, K_CAT = 2, K_SWITCH = 3, K_FONT = 4, K_HELP = 5;

    private enum Cat {
        COMBAT("Combat"), MOVE("Movement"), RENDER("Visuals"), PLAYER("Player"), UTILITY("Utility");
        final String title;
        Cat(String title) { this.title = title; }
    }

    private record Hit(int x0, int y0, int x1, int y1, int kind, Module module, Setting setting, Cat cat) {
        boolean in(int x, int y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    private record Place(Module module, int col, int y, int h) {}

    private static Cat lastCat = Cat.COMBAT;

    private final List<Hit> hits = new ArrayList<>();
    private Cat cat = lastCat;
    private float scroll;
    private long lastNs;
    private boolean lastL, lastTab;
    private NumSetting dragging;
    private int dragX0, dragX1;
    private boolean switchRequested;
    private float openProgress;
    private float helpAlpha;
    private Module helpTarget;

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
        if (m instanceof Freecam || m instanceof Sprint || m instanceof NoSlow || m instanceof SafeWalk || m instanceof Step || m instanceof AutoClutch) return Cat.MOVE;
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
        if (m instanceof AutoTool) return "Auto Tool";
        if (m instanceof FastPlace) return "Fast Place";
        if (m instanceof AntiAfk) return "Anti AFK";
        if (m instanceof Arrows) return "Projectile Preview";
        if (m.name.equalsIgnoreCase("XRay")) return "XRay";
        return m.name;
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

        int w = width, h = height;
        int pw = Math.min(840, Math.round(w * 0.84f)), ph = Math.min(440, Math.round(h * 0.80f));
        openProgress = Math.min(1f, openProgress + dt * 3.8f);
        float easedOpen = 1f - (float)Math.pow(1f - openProgress, 3);
        int px = (w - pw) / 2, py = (h - ph) / 2 + Math.round((1f - easedOpen) * 18f);
        int cols = 5, colW = (pw - PAD * 2 - GAP * 4) / 5;
        int cy0 = py + HEAD_H + 20, cy1 = py + ph - PAD, viewH = cy1 - cy0;
        List<Place> places = new ArrayList<>();
        int[] heights = new int[5];
        Cat[] categories = Cat.values();
        for (int c = 0; c < 5; c++) for (Module m : IslandMod.MODULES.all) if (catOf(m) == categories[c]) {
            int ch = cardH(m); places.add(new Place(m, c, heights[c], ch)); heights[c] += ch + GAP;
        }
        int total = 0; for (int v : heights) total = Math.max(total, v - GAP);
        float maxScroll = Math.max(0, total - viewH); scroll = Math.max(0, Math.min(maxScroll, scroll));
        hits.clear();
        ctx.fill(0, 0, w, h, 0x58050A16);
        Draw.roundRect(ctx, px - 1, py - 1, pw + 2, ph + 2, 13, Draw.argb(0x35, 0xFFFFFF));
        Draw.roundRect(ctx, px, py, pw, ph, 12, 0xE9111319);
        UiFont.draw(ctx, textRenderer, "WRENCH", px + PAD + 2, py + 9, TEXT, false);
        UiFont.draw(ctx, textRenderer, "CLIENT", px + PAD + 57, py + 9, DIM, false);

        String fontText = "FONT  " + UiFont.label();
        int fontW = textRenderer.getWidth(fontText) + 18, fontX = px + pw - fontW - 84;
        Draw.roundRect(ctx, fontX, py + 7, fontW, 20, 8, 0xFF242A35);
        UiFont.draw(ctx, textRenderer, fontText, fontX + 9, py + 13, TEXT, false);
        hits.add(new Hit(fontX, py + 7, fontX + fontW, py + 27, K_FONT, null, null, null));
        String sw = "ISLAND"; int swW = textRenderer.getWidth(sw) + 20, swX = px + pw - swW - 10;
        Draw.roundRect(ctx, swX, py + 7, swW, 20, 8, 0xFF303744);
        UiFont.draw(ctx, textRenderer, sw, swX + 10, py + 13, TEXT, false);
        hits.add(new Hit(swX, py + 7, swX + swW, py + 27, K_SWITCH, null, null, null));

        for (int c = 0; c < 5; c++) {
            int x = px + PAD + c * (colW + GAP);
            Draw.roundRect(ctx, x, py + HEAD_H, colW, 20, 7, 0xFF20242D);
            UiFont.draw(ctx, textRenderer, categories[c].title.toUpperCase(), x + 8, py + HEAD_H + 6, TEXT, false);
            int count = 0; for (Module m : IslandMod.MODULES.all) if (catOf(m) == categories[c]) count++;
            String n = Integer.toString(count);
            UiFont.draw(ctx, textRenderer, n, x + colW - 8 - textRenderer.getWidth(n), py + HEAD_H + 6, DIM, false);
        }

        ctx.enableScissor(px + PAD, cy0, px + pw - PAD, cy1);
        int sc = Math.round(scroll);
        for (Place place : places) {
            int x = px + PAD + place.col * (colW + GAP), y = cy0 + place.y - sc;
            if (y + place.h < cy0 || y > cy1) continue;
            Module m = place.module;
            Draw.roundRect(ctx, x, y, colW, place.h, 9, 0xE91B202A);
            UiFont.drawMarquee(ctx, textRenderer, shown(m), x + 9, y + 7, colW - 67, m.isEnabled() ? TEXT : DIM, false);
            Draw.circle(ctx, x + colW - 43, y + 11.5f, 6f, 0xFF596274);
            UiFont.draw(ctx, textRenderer, "?", x + colW - 45, y + 6, 0xFFF4F5F8, false);
            hits.add(new Hit(x + colW - 51, y + 1, x + colW - 35, y + CARD_HEAD - 1, K_HELP, m, null, null));
            toggleSwitch(ctx, x + colW - 27, y + 6, 21, 11, m.isEnabled());
            ctx.fill(x + 8, y + CARD_HEAD - 1, x + colW - 8, y + CARD_HEAD, LINE);
            addHit(x, y, x + colW, y + CARD_HEAD, cy0, cy1, K_MODULE, m, null);
            int ry = y + CARD_HEAD + 3;
            for (Setting setting : m.settings) {
                int rh = rowH(setting), sx0 = x + 8, sx1 = x + colW - 8;
                String label = setting.name;
                if (setting instanceof BoolSetting bs) {
                    UiFont.drawMarquee(ctx, textRenderer, label, sx0, ry + 3, colW - 39, bs.get() ? TEXT : DIM, false);
                    toggleSwitch(ctx, sx1 - 20, ry + 2, 20, 10, bs.get());
                } else if (setting instanceof ModeSetting ms) {
                    String value = ms.display(); int vw = textRenderer.getWidth(value);
                    UiFont.drawMarquee(ctx, textRenderer, label, sx0, ry + 3, colW - 24 - vw, DIM, false);
                    UiFont.draw(ctx, textRenderer, value, sx1 - vw, ry + 3, TEXT, false);
                } else if (setting instanceof NumSetting ns) {
                    String value = ns.display(); int vw = textRenderer.getWidth(value);
                    UiFont.drawMarquee(ctx, textRenderer, label, sx0, ry + 1, colW - 24 - vw, DIM, false);
                    UiFont.draw(ctx, textRenderer, value, sx1 - vw, ry + 1, TEXT, false);
                    int ty = ry + 14, fill = Math.round((sx1 - sx0) * (float) ns.fraction());
                    ctx.fill(sx0, ty, sx1, ty + 3, TRACK); ctx.fill(sx0, ty, sx0 + fill, ty + 3, ON);
                    Draw.circle(ctx, sx0 + fill, ty + 1.5f, 3.5f, ON);
                }
                addHit(sx0, ry - 1, sx1, ry + rh - 1, cy0, cy1, K_SETTING, m, setting);
                ry += rh;
            }
        }
        ctx.disableScissor();
        drawHelpTooltip(ctx, mx, my, dt);
        if (maxScroll > 0) {
            int barH = Math.max(18, Math.round(viewH * (viewH / (float) total)));
            int barY = cy0 + Math.round((viewH - barH) * (scroll / maxScroll));
            ctx.fill(px + pw - 5, barY, px + pw - 3, barY + barH, Draw.argb(0x70, 0xFFFFFF));
        }
    }


    private static String helpText(Module m) {
        if (m instanceof KillAura) return "Автоматически выбирает подходящую цель и атакует её. / Чит-функция: да — автоматизация боя.";
        if (m instanceof TriggerBot) return "Атакует цель, когда прицел наведен на неё. / Чит-функция: да — автоматизация атаки.";
        if (m instanceof AimAssist) return "Помогает наводить прицел на выбранную цель. / Чит-функция: да — преимущество в бою.";
        if (m instanceof Velocity) return "Настраивает реакцию на получаемое отбрасывание. / Чит-функция: да — меняет механику боя.";
        if (m instanceof Freecam) return "Позволяет осматривать мир отдельно от персонажа. / Чит-функция: да — даёт дополнительный обзор.";
        if (m instanceof Sprint) return "Автоматически поддерживает бег при заданных условиях. / Чит-функция: зависит от правил сервера.";
        if (m instanceof NoSlow) return "Уменьшает замедление от некоторых действий. / Чит-функция: да — меняет стандартное поведение.";
        if (m instanceof SafeWalk) return "Помогает не сойти с края блока при движении. / Чит-функция: зависит от правил сервера.";
        if (m instanceof Step) return "Изменяет высоту шага при перемещении. / Чит-функция: да — меняет механику движения.";
        if (m instanceof AutoClutch) return "Пытается выбрать блок и поставить его при падении. / Чит-функция: да — автоматизирует действие игрока.";
        if (m instanceof AutoTool) return "Выбирает подходящий инструмент для блока или существа. / Чит-функция: зависит от правил сервера.";
        if (m instanceof FastPlace) return "Ускоряет использование предметов там, где это разрешено игрой. / Чит-функция: зависит от сервера.";
        if (m instanceof AntiAfk) return "Выполняет заданные действия, чтобы персонаж не считался бездействующим. / Чит-функция: автоматизация, проверь правила сервера.";
        if (m instanceof Arrows) return "Показывает направление и прогноз полёта снарядов. / Чит-функция: визуальное преимущество.";
        if (m.name.equalsIgnoreCase("XRay")) return "Подсвечивает выбранные блоки сквозь другие блоки. / Чит-функция: да — скрытая информация о мире.";
        return "Описание этой функции ещё не добавлено. / Статус: уточняется.";
    }

    private void drawHelpTooltip(DrawContext ctx, int mx, int my, float dt) {
        Module hovered = null;
        for (Hit h : hits) if (h.kind == K_HELP && h.in(mx, my)) { hovered = h.module; break; }
        if (hovered != helpTarget) {
            helpTarget = hovered;
            if (hovered != null) helpAlpha = 0f;
        }
        float target = hovered == null ? 0f : 1f;
        helpAlpha += (target - helpAlpha) * Math.min(1f, dt * 10f);
        if (helpAlpha < 0.02f || helpTarget == null) return;

        String[] parts = helpText(helpTarget).split(" / ", 2);
        int tw = 208, th = 62;
        int tx = Math.min(width - tw - 8, mx + 14);
        int ty = Math.min(height - th - 8, my + 14);
        int alpha = Math.round(238 * helpAlpha);
        int panel = (alpha << 24) | 0x10141D;
        int edge = (Math.round(115 * helpAlpha) << 24) | 0x8293B3;
        Draw.roundRect(ctx, tx, ty, tw, th, 8, edge);
        Draw.roundRect(ctx, tx + 1, ty + 1, tw - 2, th - 2, 7, panel);
        int title = (Math.round(255 * helpAlpha) << 24) | 0xF0F2F7;
        int body = (Math.round(225 * helpAlpha) << 24) | 0xC5CAD5;
        UiFont.draw(ctx, textRenderer, shown(helpTarget), tx + 9, ty + 7, title, false);
        UiFont.draw(ctx, textRenderer, textRenderer.trimToWidth(parts[0], tw - 18), tx + 9, ty + 23, body, false);
        String status = parts.length > 1 ? parts[1] : "";
        UiFont.draw(ctx, textRenderer, textRenderer.trimToWidth(status, tw - 18), tx + 9, ty + 39, body, false);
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
