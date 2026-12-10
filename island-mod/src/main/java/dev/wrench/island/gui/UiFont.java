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
    public static void draw(DrawContext ctx, TextRenderer renderer, String value, int x, int y, int color, boolean shadow) {
        Text text = Text.literal(value).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(IDS[selected])));
        ctx.drawText(renderer, text, x, y, color, shadow);
    }
}
