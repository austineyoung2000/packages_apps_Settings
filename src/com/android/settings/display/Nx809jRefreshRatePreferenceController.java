/*
 * Copyright (C) 2026 The Resurrected Remix Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.display;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Explicit refresh-rate controls for the RedMagic 11 Pro's native SM8850 panel. */
public class Nx809jRefreshRatePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {
    static final String FEATURE = "com.resurrectedremix.feature.nx809j_refresh_rate";
    static final String AUTO = "auto";
    static final float TOLERANCE = 0.05f;
    private static final String TAG = "Nx809jRefreshRate";

    public Nx809jRefreshRatePreferenceController(Context context, String key) {
        super(context, key);
    }

    private NavigableMap<Integer, Float> getRates() {
        final PackageManager pm = mContext.getPackageManager();
        if (pm == null || !pm.hasSystemFeature(FEATURE)) {
            return new TreeMap<>();
        }
        final DisplayManager dm = mContext.getSystemService(DisplayManager.class);
        return collectRates(dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY));
    }

    /** Only actual physical modes of the current built-in resolution, not render-rate divisors. */
    static NavigableMap<Integer, Float> collectRates(Display display) {
        final NavigableMap<Integer, Float> rates = new TreeMap<>();
        if (display == null || display.getMode() == null) return rates;
        final Display.Mode active = display.getMode();
        for (Display.Mode mode : display.getSupportedModes()) {
            if (mode.getPhysicalWidth() != active.getPhysicalWidth()
                    || mode.getPhysicalHeight() != active.getPhysicalHeight()) continue;
            final float hz = mode.getRefreshRate();
            final int rounded = Math.round(hz);
            if ((rounded == 60 || rounded == 90 || rounded == 120 || rounded == 144)
                    && Float.isFinite(hz) && Math.abs(hz - rounded) <= TOLERANCE) {
                // Prefer the highest real rate when the panel lists duplicate modes.
                // Retain the actual float: 144.00002 is not exactly 144.
                rates.merge(rounded, hz, Math::max);
            }
        }
        return rates;
    }

    @Override
    public int getAvailabilityStatus() {
        return getRates().size() > 1 ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        final Preference preference = screen.findPreference(getPreferenceKey());
        if (preference != null) updateState(preference);
    }

    private static boolean near(float first, float second) {
        return Float.isFinite(first) && Float.isFinite(second)
                && Math.abs(first - second) <= TOLERANCE;
    }

    static String selectedValue(NavigableMap<Integer, Float> rates, float min, float peak) {
        if (rates.isEmpty()) return null;
        final float max = rates.lastEntry().getValue();
        if (min == Float.POSITIVE_INFINITY) min = max;
        if (peak == Float.POSITIVE_INFINITY) peak = max;
        if (near(min, 0f) && near(peak, max)) return AUTO;
        for (var entry : rates.entrySet()) {
            if (near(min, entry.getValue()) && near(peak, entry.getValue())) {
                return Integer.toString(entry.getKey());
            }
        }
        // Do not falsely label a mixed min/max written elsewhere as a fixed mode or Auto.
        return null;
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        if (!(preference instanceof ListPreference list)) return;
        final NavigableMap<Integer, Float> rates = getRates();
        if (rates.size() < 2) return;
        final List<String> labels = new ArrayList<>();
        final List<String> values = new ArrayList<>();
        labels.add(mContext.getString(R.string.nx809j_refresh_rate_auto, rates.lastKey()));
        values.add(AUTO);
        for (int rate : rates.keySet()) {
            labels.add(mContext.getString(R.string.nx809j_refresh_rate_hz, rate));
            values.add(Integer.toString(rate));
        }
        list.setEntries(labels.toArray(new CharSequence[0]));
        list.setEntryValues(values.toArray(new CharSequence[0]));
        final ContentResolver cr = mContext.getContentResolver();
        final float min = Settings.System.getFloat(cr, Settings.System.MIN_REFRESH_RATE, 0f);
        final float peak = Settings.System.getFloat(cr, Settings.System.PEAK_REFRESH_RATE,
                rates.lastEntry().getValue());
        final String selected = selectedValue(rates, min, peak);
        list.setValue(selected);
        final int index = selected == null ? -1 : values.indexOf(selected);
        list.setSummary(index < 0 ? mContext.getString(R.string.nx809j_refresh_rate_custom)
                : labels.get(index));
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        final NavigableMap<Integer, Float> rates = getRates();
        if (rates.size() < 2 || !(newValue instanceof String value)) return false;

        // Auto leaves the minimum unconstrained and caps at the real maximum physical mode.
        // Fixed choices request both the minimum render rate and peak physical rate.
        final float min;
        final float peak;
        if (AUTO.equals(value)) {
            min = 0f;
            peak = rates.lastEntry().getValue();
        } else {
            final Float rate;
            try {
                rate = rates.get(Integer.parseInt(value));
            } catch (NumberFormatException invalid) {
                return false;
            }
            if (rate == null) return false;
            min = rate;
            peak = rate;
        }

        final ContentResolver cr = mContext.getContentResolver();
        final float oldPeak = Settings.System.getFloat(cr, Settings.System.PEAK_REFRESH_RATE,
                rates.lastEntry().getValue());
        final String first = min > oldPeak
                ? Settings.System.PEAK_REFRESH_RATE : Settings.System.MIN_REFRESH_RATE;
        final String second = first.equals(Settings.System.MIN_REFRESH_RATE)
                ? Settings.System.PEAK_REFRESH_RATE : Settings.System.MIN_REFRESH_RATE;
        final float firstValue = first.equals(Settings.System.MIN_REFRESH_RATE) ? min : peak;
        final float secondValue = second.equals(Settings.System.MIN_REFRESH_RATE) ? min : peak;
        // Avoid a transient min > peak when moving upward; lower min first when moving downward.
        // Preserve the exact original setting (including an absent key) for best-effort rollback.
        final String oldFirst = Settings.System.getString(cr, first);
        try {
            if (!Settings.System.putFloat(cr, first, firstValue)) return false;
            if (!Settings.System.putFloat(cr, second, secondValue)) {
                Settings.System.putString(cr, first, oldFirst);
                return false;
            }
        } catch (RuntimeException error) {
            try {
                Settings.System.putString(cr, first, oldFirst);
            } catch (RuntimeException rollbackError) {
                Log.w(TAG, "Could not restore refresh-rate setting", rollbackError);
            }
            Log.w(TAG, "Unable to set refresh-rate preference", error);
            return false;
        }
        updateState(preference);
        return true;
    }
}
