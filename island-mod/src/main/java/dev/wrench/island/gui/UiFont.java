package dev.wrench.island.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Selectable Minecraft font faces used by both client menus. */
public final class UiFont {
    private static final String[] NAMES = {"Default", "Uniform", "Alt"};
    private static final Identifier[] IDS = {
        Identifier.of("minecraft", "default"),
        Identifier.of("minecraft", "uniform"),
        Identifier.of("minecraft", "alt")
    };
    private static int selected;

    private UiFont() {}

    public static int selected() { return selected; }
    public static void set(int value) { selected = Math.floorMod(value, IDS.length); }
    public static void cycle() { set(selected + 1); }
    public static String label() { return NAMES[selected]; }
    public static String english(String value) {
        if (value == null) return "";
        return switch (value) {
            case "Дистанция" -> "Distance";
            case "Радиус" -> "Radius";
            case "Скорость" -> "Speed";
            case "Задержка" -> "Delay";
            case "Режим" -> "Mode";
            case "Игроки" -> "Players";
            case "Цель" -> "Target";
            case "Проверка стен" -> "Wall check";
            case "Автоматически" -> "Automatic";
            case "Включено" -> "Enabled";
            case "Выключено" -> "Disabled";
            default -> value;
        };
    }

    /** Slowly scrolls labels that do not fit their UI cell. */
    public static void drawMarquee(DrawContext ctx, TextRenderer renderer, String value, int x, int y,
                                   int maxWidth, int color, boolean shadow) {
        if (value == null || value.isEmpty() || maxWidth <= 0) return;
        String text = english(value);
        int width = renderer.getWidth(text);
        if (width <= maxWidth) {
            draw(ctx, renderer, text, x, y, color, shadow);
            return;
        }
        ctx.enableScissor(x, y, x + maxWidth, y + 12);
        float travel = width + 28f;
        float offset = (System.nanoTime() / 1_000_000_000.0f * 22f) % travel;
        int start = x - Math.round(offset);
        draw(ctx, renderer, text, start, y, color, shadow);
        draw(ctx, renderer, text, start + width + 28, y, color, shadow);
        ctx.disableScissor();
    }

    public static void draw(DrawContext ctx, TextRenderer renderer, String value, int x, int y, int color, boolean shadow) {
        Text text = Text.literal(value).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(IDS[selected])));
        ctx.drawText(renderer, text, x, y, color, shadow);
    }
}
