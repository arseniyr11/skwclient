package dev.wrench.island;

import dev.wrench.island.gui.IslandScreen;
import dev.wrench.island.module.ModuleManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class IslandMod implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("wrench-island");
    public static final ModuleManager MODULES = new ModuleManager();
    private static boolean pageUpWasDown;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.START_CLIENT_TICK.register(mc -> MODULES.freecam.beforeTick(mc));
        ClientTickEvents.END_CLIENT_TICK.register(IslandMod::tick);
        HudRenderCallback.EVENT.register((ctx, tickCounter) -> MODULES.arrows.render(MinecraftClient.getInstance(), ctx));
    }

    private static void tick(MinecraftClient mc) {
        if (mc.getWindow() == null) return;
        boolean down = GLFW.glfwGetKey(mc.getWindow().getHandle(), GLFW.GLFW_KEY_PAGE_UP) == GLFW.GLFW_PRESS;
        if (down && !pageUpWasDown) {
            if (mc.currentScreen instanceof IslandScreen) mc.setScreen(null);
            else if (mc.currentScreen == null && mc.player != null) mc.setScreen(new IslandScreen());
        }
        pageUpWasDown = down;
        MODULES.tick(mc);
    }
}
