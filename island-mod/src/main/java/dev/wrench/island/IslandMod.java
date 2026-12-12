package dev.wrench.island;

import dev.wrench.island.gui.IslandScreen;
import dev.wrench.island.gui.PanelScreen;
import dev.wrench.island.module.Freecam;
import dev.wrench.island.module.Module;
import dev.wrench.island.module.ModuleManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class IslandMod implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("wrench-island");
    public static final ModuleManager MODULES = new ModuleManager();
    /** false = Dynamic Island, true = panel with categories. Kept until the game is closed. */
    static boolean panelStyle = true;
    private static boolean pageUpWasDown;
    private static final boolean[] keyWasDown = new boolean[GLFW.GLFW_KEY_LAST + 1];
    /** Master switch: when false every module is off and the menus are locked. */
    public static boolean power = true;
    /** Modules that were enabled when the master switch was turned off (restored on turn-on). */
    public static final java.util.Set<Module> saved = new java.util.HashSet<>();

    public static void setPower(boolean on) {
        if (on == power) return;
        power = on;
        if (!on) {
            saved.clear();
            for (Module m : MODULES.all) if (m.isEnabled()) { saved.add(m); m.setEnabled(false); }
        } else {
            for (Module m : saved) if (!(m instanceof Freecam)) m.setEnabled(true);
            saved.clear();
        }
    }

    @Override
    public void onInitializeClient() {
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            MODULES.freecam.beforeTick(mc);
            MODULES.beforeTick(mc);
        });
        ClientTickEvents.END_CLIENT_TICK.register(IslandMod::tick);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(ctx -> MODULES.arrows.renderWorld(ctx));
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Config.save(MODULES));
        Config.load(MODULES);
    }

    public static boolean isMenu(Screen s) {
        return s instanceof IslandScreen || s instanceof PanelScreen;
    }

    public static Screen newMenu() {
        return panelStyle ? new PanelScreen() : new IslandScreen();
    }

    public static void switchStyle(MinecraftClient mc) {
        panelStyle = !panelStyle;
        mc.setScreen(newMenu());
    }

    private static void handleModuleKeybinds(MinecraftClient mc) {
        long window = mc.getWindow().getHandle();
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
            boolean pressed = GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
            boolean justPressed = pressed && !keyWasDown[key];
            keyWasDown[key] = pressed;
            if (!justPressed || mc.currentScreen != null || !power || key == GLFW.GLFW_KEY_PAGE_UP) continue;
            for (Module module : MODULES.all) {
                if (module.keyCode == key) module.toggle();
            }
        }
    }

    private static void tick(MinecraftClient mc) {
        if (mc.getWindow() == null) return;
        boolean down = GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_PAGE_UP) == GLFW.GLFW_PRESS;
        if (down && !pageUpWasDown) {
            if (isMenu(mc.currentScreen)) mc.setScreen(null);
            else if (mc.currentScreen == null && mc.player != null) mc.setScreen(newMenu());
        }
        pageUpWasDown = down;
        handleModuleKeybinds(mc);
        MODULES.tick(mc);
        Config.tick(mc, MODULES);
    }
}
