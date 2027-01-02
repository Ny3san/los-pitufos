package dev.pitufos.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class NumberSetting extends Setting<Double> {
    public final double min, max, step;
    public String suffix = "";
    private boolean whole;

    public NumberSetting(String name, double def, double min, double max, double step) {
        super(name, def);
        this.min = min; this.max = max; this.step = step;
    }

    /** For a count, a slot and whatever else has no use for a fraction. */
    public NumberSetting whole() { whole = true; return this; }
    public NumberSetting suffix(String s) { this.suffix = s; return this; }
    public double dbl() { return value; }
    public float flt() { return value.floatValue(); }
    public int intValue() { return (int) Math.round(value); }

    /** The exact number, as typed: only the slider keeps to {@link #step}. */
    @Override public void set(Double v) {
        double c = Math.max(min, Math.min(max, v));
        // avoid 0.30000000000000004 style noise
        value = whole ? Math.round(c) : Math.round(c * 10000.0) / 10000.0;
    }

    /** Position of the value in [0,1]. */
    public double progress() { return (value - min) / (max - min); }
    public void setProgress(double p) {
        double v = min + (max - min) * Math.max(0, Math.min(1, p));
        set(step > 0 ? Math.round(v / step) * step : v);
    }

    public String digits() { return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString(); }

    public String display() { return digits() + suffix; }

    public boolean parse(String text) {
        if (!text.matches("-?(?:\\d+[.,]?\\d*|[.,]\\d+)")) return false;
        double number = Double.parseDouble(text.replace(',', '.'));
        if (!Double.isFinite(number)) return false;
        set(number);
        return true;
    }

    @Override public JsonElement save() { return new JsonPrimitive(value); }
    @Override public void load(JsonElement e) { if (e != null && e.isJsonPrimitive()) set(e.getAsDouble()); }
}
