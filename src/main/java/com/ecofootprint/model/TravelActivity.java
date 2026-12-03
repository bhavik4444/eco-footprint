package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * [Unit II - Single inheritance] TravelActivity IS-A Activity.
 * Car, bus, metro, bike, etc. are all "distance x factor", so the parent's
 * calculateEmission() is used as-is. Only describe() is customised.
 */
public class TravelActivity extends Activity {

    public TravelActivity(String username, LocalDate date, String mode, double km)
            throws InvalidActivityException {
        super(username, date, mode, km);    // [super keyword] runs Activity's constructor + validation
    }

    @Override
    public Category getCategory() {
        return Category.TRAVEL;
    }

    /** True for zero-emission modes like cycling or walking. */
    public boolean isZeroEmission() {
        return factor.kgPerUnit() == 0.0;
    }

    @Override
    public String describe() {
        return isZeroEmission()
                ? "Travelled " + trim(quantity) + " km by " + factor.label() + " (zero emission!)"
                : "Travelled " + trim(quantity) + " km by " + factor.label();
    }
}
