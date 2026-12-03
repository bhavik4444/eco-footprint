package com.ecofootprint.service;

import java.util.LinkedHashMap;
import java.util.Map;

/** A suggestion, with how much CO2 it would save per day if followed. */
public record Tip(String title, String detail, double savingKg) implements Comparable<Tip> {

    @Override
    public int compareTo(Tip o) {
        return Double.compare(o.savingKg, savingKg);   // biggest saving first
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", title);
        m.put("detail", detail);
        m.put("savingKg", Math.round(savingKg * 100.0) / 100.0);
        return m;
    }
}
