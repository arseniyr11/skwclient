package dev.wrench.island.module;

import java.util.Locale;

public final class NumSetting extends Setting {
    public final double min, max, step;
    private volatile double value;

    public NumSetting(String name, double def, double min, double max, double step) {
        super(name);
        this.min = min; this.max = max; this.step = step;
        this.value = def;
    }

    public double get() { return value; }

    public void set(double v) {
        double c = Math.max(min, Math.min(max, v));
        c = Math.round((c - min) / step) * step + min;
        c = Math.max(min, Math.min(max, c));
        c = Math.round(c * 1000.0) / 1000.0;
        if (c != value) { value = c; fire(); }
    }

    public double fraction() { return (value - min) / (max - min); }

    @Override public String display() {
        return step >= 1.0 ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, "%.2f", value);
    }
}
