/*
 * Copyright (C) 2026 The Resurrected Remix Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.display;

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.view.Display;

import com.android.settings.core.BasePreferenceController;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.NavigableMap;

@RunWith(RobolectricTestRunner.class)
public class Nx809jRefreshRatePreferenceControllerTest {
    private static Display.Mode mode(int id, int width, int height, float rate) {
        return new Display.Mode(id, width, height, rate);
    }

    private static Display display() {
        final Display display = mock(Display.class);
        final Display.Mode active = mode(1, 1216, 2688, 144.00002f);
        when(display.getMode()).thenReturn(active);
        when(display.getSupportedModes()).thenReturn(new Display.Mode[] {
                mode(0, 1216, 2688, 60.000004f),
                active,
                mode(2, 1216, 2688, 120.00001f),
                mode(3, 1216, 2688, 90f),
                mode(4, 1216, 2688, 144f),
                mode(5, 1216, 2688, 72f),
                mode(6, 1080, 2400, 120f)
        });
        return display;
    }

    @Test
    public void collectRates_usesActualPhysicalModesAndDeduplicates() {
        final NavigableMap<Integer, Float> rates =
                Nx809jRefreshRatePreferenceController.collectRates(display());
        assertThat(rates.keySet()).containsExactly(60, 90, 120, 144).inOrder();
        assertThat(rates.get(144)).isEqualTo(144.00002f);
        assertThat(rates.get(120)).isEqualTo(120.00001f);
    }

    @Test
    public void selection_autoFixedAndMixedRemainDistinct() {
        final NavigableMap<Integer, Float> rates =
                Nx809jRefreshRatePreferenceController.collectRates(display());
        assertThat(Nx809jRefreshRatePreferenceController.selectedValue(rates, 0f, 144f))
                .isEqualTo("auto");
        assertThat(Nx809jRefreshRatePreferenceController.selectedValue(
                rates, 0f, Float.POSITIVE_INFINITY)).isEqualTo("auto");
        for (int hz : rates.keySet()) {
            assertThat(Nx809jRefreshRatePreferenceController.selectedValue(rates, hz, hz))
                    .isEqualTo(Integer.toString(hz));
        }
        assertThat(Nx809jRefreshRatePreferenceController.selectedValue(rates, 60f, 120f))
                .isNull();
    }

    @Test
    public void availability_requiresFeatureAndMultiplePhysicalModes() {
        final Context context = mock(Context.class);
        final PackageManager pm = mock(PackageManager.class);
        final DisplayManager dm = mock(DisplayManager.class);
        when(context.getPackageManager()).thenReturn(pm);
        when(context.getSystemService(DisplayManager.class)).thenReturn(dm);
        final Display supportedDisplay = display();
        when(dm.getDisplay(Display.DEFAULT_DISPLAY)).thenReturn(supportedDisplay);
        final Nx809jRefreshRatePreferenceController controller =
                new Nx809jRefreshRatePreferenceController(context, "nx809j_refresh_rate");

        assertThat(controller.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE);
        when(pm.hasSystemFeature(Nx809jRefreshRatePreferenceController.FEATURE))
                .thenReturn(true);
        assertThat(controller.getAvailabilityStatus()).isEqualTo(BasePreferenceController.AVAILABLE);
        when(dm.getDisplay(Display.DEFAULT_DISPLAY)).thenReturn(null);
        assertThat(controller.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE);
    }
}
