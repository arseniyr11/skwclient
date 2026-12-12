package dev.wrench.island.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
            case "Дистанция", "Дистанция до блоков", "Дистанция до сущностей" -> "Distance";
            case "Радиус" -> "Radius";
            case "Скорость", "Скорость поворота" -> "Speed";
            case "Задержка", "Задержка реакции" -> "Delay";
            case "Режим" -> "Mode";
            case "Игроки" -> "Players";
            case "Цель" -> "Target";
            case "Проверка стен", "Сквозь стены" -> "Wall check";
            case "Автоматически" -> "Automatic";
            case "Включено", "ВКЛ" -> "ON";
            case "Выключено", "ВЫКЛ" -> "OFF";
            case "Только при ЛКМ" -> "Only while LMB";
            case "Только оружие" -> "Weapons only";
            case "Враждебные" -> "Hostile mobs";
            case "Мирные и NPC" -> "Passive mobs & NPCs";
            case "Невидимые" -> "Invisible";
            case "Не трогать союзников" -> "Ignore teammates";
            case "Фиксировать цель" -> "Lock target";
            case "Наводить по вертикали" -> "Vertical aim";
            case "Стоп на хитбоксе" -> "Stop at hitbox";
            case "Дрожание точки" -> "Aim jitter";
            case "Точка" -> "Point";
            case "Угол обзора" -> "FOV";
            case "Поворот к цели" -> "Rotate to target";
            case "Перезарядка" -> "Cooldown";
            case "Профиль" -> "Profile";
            case "Промахи, %" -> "Miss chance, %";
            case "Мин. интервал, сек" -> "Min interval, sec";
            case "Макс. интервал, сек" -> "Max interval, sec";
            case "Стиль" -> "Style";
            case "Задержка постановки, тики" -> "Place delay, ticks";
            case "Смена стороны A/D, тики" -> "A/D switch, ticks";
            case "Блоков на одну ось" -> "Blocks per axis";
            case "Ниндзя: приседание, тики" -> "Ninja sneak, ticks";
            case "Прыжок через N блоков" -> "Jump every N blocks";
            case "Автобег" -> "Auto sprint";
            case "Прямо" -> "Forward";
            case "Ниндзя" -> "Ninja";
            case "Диагональ" -> "Diagonal";
            case "Назад" -> "Backward";
            case "Прыжок" -> "Jump";
            case "Поворот" -> "Turn";
            case "Шаг вперёд-назад" -> "Forward/back step";
            case "Взмах руки" -> "Swing hand";
            case "Угол поворота" -> "Turn angle";
            case "Учитывать движение" -> "Predict movement";
            case "Хитбоксы" -> "Hitboxes";
            case "Заливка грани" -> "Face fill";
            case "Дальность прогноза" -> "Prediction range";
            case "Жемчуг и бросаемые" -> "Pearls & throwables";
            case "Толщина линии" -> "Line width";
            case "Инструмент для блоков" -> "Tools for blocks";
            case "Оружие против существ" -> "Weapon vs entities";
            case "Приоритет оружия" -> "Weapon priority";
            case "Возвращать слот" -> "Restore slot";
            case "Задержка возврата, тики" -> "Restore delay, ticks";
            case "Только в выживании" -> "Survival only";
            case "Беречь почти сломанные" -> "Protect low durability";
            case "Мин. прочность" -> "Min durability";
            case "Не менять при использовании" -> "Don't switch while using";
            case "Интервал, тики" -> "Interval, ticks";
            case "Только блоки" -> "Blocks only";
            case "Взаимодействие" -> "Interaction";
            case "Ограничить дистанцию" -> "Limit distance";
            case "Остаток замедления, %" -> "Slowdown retained, %";
            case "Допустимое падение" -> "Allowed drop";
            case "Упреждение" -> "Lookahead";
            case "Не при прыжке" -> "Not while jumping";
            case "Только при движении назад" -> "Only while moving back";
            case "Не бежать при еде и щите" -> "No sprint while using item";
            case "Только на земле" -> "Ground only";
            case "Не бежать в приседе" -> "No sprint while sneaking";
            case "Высота" -> "Height";
            case "Не в приседе" -> "Not while sneaking";
            case "Не трогать питомцев" -> "Ignore pets";
            case "Не атаковать со щитом" -> "Don't attack shield users";
            case "Учитывать неуязвимость" -> "Respect invulnerability";
            case "Удерживать ЛКМ" -> "Hold LMB";
            case "Критические удары" -> "Critical hits";
            case "Ожидание крита" -> "Wait for critical";
            case "Разброс перезарядки" -> "Cooldown randomization";
            case "Пауза между ударами" -> "Attack pause";
            case "Мин. реакция" -> "Min reaction";
            case "Макс. реакция" -> "Max reaction";
            case "Не бить воздух" -> "Don't hit air";
            case "Обход ловушек" -> "Avoid traps";
            case "Мин. возраст цели, тики" -> "Min target age, ticks";
            case "Горизонталь, %" -> "Horizontal, %";
            case "Вертикаль, %" -> "Vertical, %";
            case "Шанс срабатывания, %" -> "Activation chance, %";
            case "Только при уроне" -> "Only when damaged";
            case "Меч" -> "Sword";
            case "Топор" -> "Axe";
            case "Свои" -> "Custom";
            case "Мягкий" -> "Soft";
            case "Средний" -> "Medium";
            case "Строгий" -> "Strict";
            case "Грудь" -> "Chest";
            case "Голова" -> "Head";
            case "Ближайшая" -> "Nearest";
            default -> value;
        };
    }

    // ---------------------------------------------------------------- panel fonts (smooth TTF + vanilla)

    /** Panel language: false = Russian labels, true = English labels. */
    public static boolean en;
    /** Manual vertical calibration for TTF faces, in font units (config key ui.texty). */
    public static float textDy;

    private record Face(String name, Identifier id, float size, float scale, boolean ttf) {}

    private static Face ttf(String name, String file, float size) {
        return new Face(name, Identifier.of("wrenchisland", file), size, 1f, true);
    }

    private static final Face[] FACES = {
        ttf("Inter", "inter", 12f), ttf("Manrope", "manrope", 12f), ttf("Golos Text", "golos", 12f),
        ttf("Onest", "onest", 12f), ttf("Montserrat", "montserrat", 11f), ttf("Nunito", "nunito", 12.5f),
        ttf("Rubik", "rubik", 12f), ttf("Comfortaa", "comfortaa", 11.5f), ttf("Exo 2", "exo2", 12.5f),
        ttf("Ubuntu", "ubuntu", 12.5f), ttf("JetBrains Mono", "jetbrains", 11f), ttf("Roboto", "roboto", 12.5f),
        new Face("Minecraft", Identifier.of("minecraft", "default"), 9f, 1.35f, false),
        new Face("Unifont", Identifier.of("minecraft", "uniform"), 9f, 1.2f, false)
    };
    private static final Style[] STYLES = new Style[FACES.length];
    static {
        for (int i = 0; i < FACES.length; i++) STYLES[i] = Style.EMPTY.withFont(new StyleSpriteSource.Font(FACES[i].id()));
    }
    private static int face;
    private static final Map<String, List<String>> WRAP = new HashMap<>();

    public static int face() { return face; }
    public static void setFace(int i) { face = Math.floorMod(i, FACES.length); }
    public static int faceCount() { return FACES.length; }
    public static String faceName(int i) { return FACES[Math.floorMod(i, FACES.length)].name(); }
    public static int faceByName(String name) {
        for (int i = 0; i < FACES.length; i++) if (FACES[i].name().equals(name)) return i;
        return -1;
    }

    /** Label in the current panel language. */
    public static String tr(String value) { return en ? english(value) : value; }

    private static Text textOf(int fi, String s) { return Text.literal(s).setStyle(STYLES[fi]); }

    /** Width in design units (what the layout works in). */
    public static float width(TextRenderer r, int fi, String s) {
        if (s == null || s.isEmpty()) return 0f;
        return r.getWidth(textOf(fi, s)) * FACES[fi].scale();
    }

    /**
     * Draws text with its vertical middle (of capital letters) at centerY. All coordinates are physical pixels,
     * u is pixels per design unit, k an extra size multiplier.
     */
    static void drawCentered(DrawContext ctx, TextRenderer r, int fi, String s, float x, float centerY, float u, float k, int color) {
        if (s == null || s.isEmpty()) return;
        int a = Math.round(((color >>> 24) & 255) * Gfx.alpha);
        if (a < 6) return;
        color = (a << 24) | (color & 0xFFFFFF);
        Face f = FACES[fi];
        float m = u * f.scale() * k;
        float cap = f.ttf() ? 7f - 0.36f * f.size() + textDy : 3.5f;
        int px = Math.round(x), py = Math.round(centerY - cap * m);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((float) px, (float) py);
        ctx.getMatrices().scale(m, m);
        ctx.drawText(r, textOf(fi, s), 0, 0, color, false);
        ctx.getMatrices().popMatrix();
    }

    /** Word wrap to at most maxLines lines of maxW design units; the last line is cut with "..." if needed. */
    public static List<String> wrap(TextRenderer r, int fi, String text, float maxW, int maxLines) {
        String key = fi + "|" + Math.round(maxW) + "|" + maxLines + "|" + text;
        List<String> cached = WRAP.get(key);
        if (cached != null) return cached;
        if (WRAP.size() > 4000) WRAP.clear();
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.split(" ")) {
            String cand = cur.length() == 0 ? w : cur + " " + w;
            if (width(r, fi, cand) <= maxW) { cur.setLength(0); cur.append(cand); continue; }
            if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
            String rest = w;
            while (rest.length() > 1 && width(r, fi, rest) > maxW) {
                int n = rest.length();
                while (n > 1 && width(r, fi, rest.substring(0, n)) > maxW) n--;
                out.add(rest.substring(0, n));
                rest = rest.substring(n);
            }
            cur.append(rest);
        }
        if (cur.length() > 0) out.add(cur.toString());
        if (out.isEmpty()) out.add("");
        if (out.size() > maxLines) {
            List<String> cut = new ArrayList<>(out.subList(0, maxLines));
            String last = cut.get(maxLines - 1);
            while (last.length() > 1 && width(r, fi, last + "...") > maxW) last = last.substring(0, last.length() - 1);
            cut.set(maxLines - 1, last + "...");
            out = cut;
        }
        WRAP.put(key, out);
        return out;
    }

    /** Slowly scrolls labels that do not fit their UI cell. */
    public static void drawMarquee(DrawContext ctx, TextRenderer renderer, String value, int x, int y,
                                   int maxWidth, int color, boolean shadow) {
        if (value == null || value.isEmpty() || maxWidth <= 0) return;
        String text = value;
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
