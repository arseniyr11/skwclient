package dev.wrench.island.module;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
    public final String name;
    public final List<Setting> settings = new ArrayList<>();
    private volatile boolean enabled;
    /** GLFW keyboard key used to toggle this module; -1 means unbound. */
    public int keyCode = -1;

    protected Module(String name) { this.name = name; }

    protected final <T extends Setting> T add(T s) { settings.add(s); return s; }

    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean v) {
        if (v == enabled) return;
        enabled = v;
        if (v) onEnable(); else onDisable();
    }

    public void toggle() { setEnabled(!enabled); }

    protected void onEnable() {}
    protected void onDisable() {}
    public void onTick(MinecraftClient mc) {}
    public void onNoWorld(MinecraftClient mc) {}
}
