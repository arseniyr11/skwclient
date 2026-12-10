package dev.wrench.island.module;

public abstract class Setting {
    public final String name;
    private Runnable listener;

    protected Setting(String name) { this.name = name; }

    public Setting onChange(Runnable r) { this.listener = r; return this; }
    protected void fire() { if (listener != null) listener.run(); }
    public abstract String display();
}
