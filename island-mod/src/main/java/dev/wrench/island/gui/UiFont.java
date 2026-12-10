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
