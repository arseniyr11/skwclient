package dev.wrench.island;

import dev.wrench.island.module.BoolSetting;
import dev.wrench.island.module.Freecam;
import dev.wrench.island.module.ModeSetting;
import dev.wrench.island.module.Module;
import dev.wrench.island.module.ModuleManager;
import dev.wrench.island.module.NumSetting;
import dev.wrench.island.module.Setting;
import dev.wrench.island.gui.UiFont;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Saves every setting, the enabled state of each module and the menu style to config/wrench-island.cfg
 * (UTF-8, one "Module/Setting=value" per line). Enabled states are applied on the first tick inside a world;
 * nothing is saved before that, so a start in the main menu can never overwrite the stored states.
 * Freecam is never restored as enabled.
 */
final class Config {
    private static final int SAVE_EVERY_TICKS = 100;
    private static final String HEADER = "# Wrench Island settings. Edit while the game is closed.";

    private static final Map<String, String> pendingEnabled = new HashMap<>();
    private static String lastSaved = "";
    private static int ticks;
    private static boolean enabledApplied;
    private static boolean modernUiConfig;

    private Config() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("wrench-island.cfg");
    }

    /** Reads the file and applies the settings. Enabled states wait for the first world tick. */
    static void load(ModuleManager mm) {
        Path f = file();
        if (!Files.isRegularFile(f)) return;
        List<String> lines;
        try {
            lines = Files.readAllLines(f, StandardCharsets.UTF_8);
        } catch (IOException e) {
            IslandMod.LOG.error("could not read {}", f, e);
            return;
        }
        modernUiConfig = false;
        for (String line : lines) {
            int eq = line.indexOf('=');
            if (line.isBlank() || line.startsWith("#") || eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            try {
                apply(mm, key, val);
            } catch (RuntimeException ex) {
                IslandMod.LOG.warn("ignored config line '{}': {}", line, ex.toString());
            }
        }
        if (!modernUiConfig) IslandMod.panelStyle = true; // migrate old configs to the panel-first UI
        lastSaved = serialize(mm);
    }

    private static void apply(ModuleManager mm, String key, String val) {
        if (key.equals("ui.version")) { modernUiConfig = Integer.parseInt(val) >= 2; return; }
        if (key.equals("ui.panel")) { IslandMod.panelStyle = Boolean.parseBoolean(val); return; }
        if (key.equals("ui.font")) { UiFont.set(Integer.parseInt(val)); return; }
        if (key.equals("ui.face")) { int fi = UiFont.faceByName(val); if (fi >= 0) UiFont.setFace(fi); return; }
        if (key.equals("ui.power")) { IslandMod.power = !val.equals("false"); return; }
        if (key.equals("ui.lang")) { UiFont.en = val.equals("en"); return; }
        if (key.equals("ui.texty")) { UiFont.textDy = Float.parseFloat(val); return; }
        int slash = key.indexOf('/');
        String moduleName = slash < 0 ? key : key.substring(0, slash);
        Module m = find(mm, moduleName);
        if (m == null) return;
        if (slash >= 0 && key.substring(slash + 1).equals("key")) {
            int code = Integer.parseInt(val);
            m.keyCode = code >= -1 && code <= 348 ? code : -1;
            return;
        }
        if (slash < 0 || key.substring(slash + 1).equals("enabled")) { pendingEnabled.put(m.name, val); return; }
        String settingName = key.substring(slash + 1);
        for (Setting s : m.settings) {
            if (!s.name.equals(settingName)) continue;
            if (s instanceof BoolSetting b) b.set(Boolean.parseBoolean(val));
            else if (s instanceof NumSetting n) {
                double d = Double.parseDouble(val);
                if (Double.isFinite(d)) n.set(d);
            } else if (s instanceof ModeSetting ms) {
                for (int i = 0; i < ms.options.length; i++) if (ms.options[i].equals(val)) ms.set(i);
            }
            return;
        }
    }

    private static Module find(ModuleManager mm, String name) {
        for (Module m : mm.all) if (m.name.equals(name)) return m;
        return null;
    }

    static String serialize(ModuleManager mm) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        sb.append("ui.version=2").append('\n');
        sb.append("ui.panel=").append(IslandMod.panelStyle).append('\n');
        sb.append("ui.font=").append(UiFont.selected()).append('\n');
        sb.append("ui.face=").append(UiFont.faceName(UiFont.face())).append('\n');
        sb.append("ui.power=").append(IslandMod.power).append('\n');
        sb.append("ui.lang=").append(UiFont.en ? "en" : "ru").append('\n');
        sb.append("ui.texty=").append(UiFont.textDy).append('\n');
        for (Module m : mm.all) {
            sb.append(m.name).append("/key=").append(m.keyCode).append('\n');
            if (!(m instanceof Freecam)) sb.append(m.name).append("/enabled=").append(IslandMod.power ? m.isEnabled() : IslandMod.saved.contains(m)).append('\n');
            for (Setting s : m.settings) {
                sb.append(m.name).append('/').append(s.name).append('=');
                if (s instanceof BoolSetting b) sb.append(b.get());
                else if (s instanceof NumSetting n) sb.append(String.format(Locale.ROOT, "%s", n.get()));
                else if (s instanceof ModeSetting ms) sb.append(ms.display());
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** Applies stored enabled states once inside a world, then saves when something changed (every few seconds). */
    static void tick(MinecraftClient mc, ModuleManager mm) {
        if (!enabledApplied) {
            if (mc.player == null || mc.world == null) return;
            enabledApplied = true;
            for (Module m : mm.all) {
                if (m instanceof Freecam) continue;
                String v = pendingEnabled.get(m.name);
                if (v == null) continue;
                boolean want = Boolean.parseBoolean(v);
                if (IslandMod.power) m.setEnabled(want);
                else if (want) IslandMod.saved.add(m);
            }
            pendingEnabled.clear();
            return;
        }
        if (++ticks % SAVE_EVERY_TICKS == 0) save(mm);
    }

    static void save(ModuleManager mm) {
        if (!enabledApplied) return;
        String text = serialize(mm);
        if (text.equals(lastSaved)) return;
        Path f = file();
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            }
            lastSaved = text;
        } catch (IOException e) {
            IslandMod.LOG.error("could not save {}", f, e);
        }
    }
}
