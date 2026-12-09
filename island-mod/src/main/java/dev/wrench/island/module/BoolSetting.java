package dev.wrench.island.module;

public final class BoolSetting extends Setting {
    private volatile boolean value;

    public BoolSetting(String name, boolean def) { super(name); this.value = def; }

    public boolean get() { return value; }
    public void set(boolean v) { if (v != value) { value = v; fire(); } }
    public void toggle() { set(!value); }
    @Override public String display() { return value ? "ВКЛ" : "ВЫКЛ"; }
}
