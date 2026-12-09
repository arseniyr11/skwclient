package dev.wrench.island.module;

public final class ModeSetting extends Setting {
    public final String[] options;
    private volatile int index;

    public ModeSetting(String name, int def, String... options) {
        super(name);
        this.options = options;
        this.index = def;
    }

    public int get() { return index; }
    public void set(int i) {
        int c = Math.floorMod(i, options.length);
        if (c != index) { index = c; fire(); }
    }
    public void cycle() { set(index + 1); }
    @Override public String display() { return options[index]; }
}
