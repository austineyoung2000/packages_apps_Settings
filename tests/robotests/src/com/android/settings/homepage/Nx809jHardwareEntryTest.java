/*
 * Copyright (C) 2026 The Resurrected Remix Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.homepage;

import static com.google.common.truth.Truth.assertThat;

import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class Nx809jHardwareEntryTest {
    private static ActivityInfo activity(boolean system) {
        final ActivityInfo info = new ActivityInfo();
        info.exported = true;
        info.enabled = true;
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.enabled = true;
        if (system) info.applicationInfo.flags = ApplicationInfo.FLAG_SYSTEM;
        return info;
    }

    @Test
    public void deviceGate_isExactAndDoesNotAffectOtherDevices() {
        assertThat(Nx809jRedMagicControlEntry.isSupportedDevice("NX809J")).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isSupportedDevice("nx809j")).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isSupportedDevice("blazer")).isFalse();
        assertThat(Nx809jRedMagicControlEntry.isSupportedDevice("dodge")).isFalse();
        assertThat(Nx809jRedMagicControlEntry.isSupportedDevice(null)).isFalse();
    }

    @Test
    public void onlyBuiltInControlMustBeSystem_toolboxMayBeNormallyInstalled() {
        final ActivityInfo stock = activity(true);
        final ActivityInfo user = activity(false);
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(stock, true, true)).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(user, false, true)).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(user, true, true)).isFalse();
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(user, false, false)).isFalse();
        user.exported = false;
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(user, false, true)).isFalse();
        user.exported = true;
        user.applicationInfo.enabled = false;
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(user, false, true)).isFalse();
        assertThat(Nx809jRedMagicControlEntry.isLaunchable(null, false, true)).isFalse();
    }

    @Test
    public void bothPackagesPair_otherwiseSingleOrAbsent() {
        final ActivityInfo nativeControl = activity(true);
        final ActivityInfo toolbox = activity(false);
        assertThat(Nx809jRedMagicControlEntry.usePairedCards(nativeControl, toolbox)).isTrue();
        assertThat(Nx809jRedMagicControlEntry.usePairedCards(nativeControl, null)).isFalse();
        assertThat(Nx809jRedMagicControlEntry.usePairedCards(null, toolbox)).isFalse();
        assertThat(Nx809jRedMagicControlEntry.usePairedCards(null, null)).isFalse();
    }

    @Test
    public void packageEventsAreScoped() {
        assertThat(Nx809jRedMagicControlEntry.isManagedPackage("com.nubia.rmcontrol")).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isManagedPackage("com.elitedarkkaiser.redmagic")).isTrue();
        assertThat(Nx809jRedMagicControlEntry.isManagedPackage("com.oneplus.settings")).isFalse();
        assertThat(Nx809jRedMagicControlEntry.isManagedPackage(null)).isFalse();
    }
}
