// SPDX-License-Identifier: Apache-2.0
package com.android.settings.network;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.UserManager;
import android.provider.Settings;

import com.android.internal.util.RrPixelDevice;
import com.android.settings.core.TogglePreferenceController;

/** Device-wide display preferences. These never change carrier or modem settings. */
public final class PixelIndicatorPreferenceController extends TogglePreferenceController {
    public PixelIndicatorPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        PackageManager pm = mContext.getPackageManager();
        return RrPixelDevice.supportsPortablePhoneFeatures(mContext)
                && pm.hasSystemFeature("org.resurrectedremix.feature.PIXEL_INDICATORS")
                && pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
                && mContext.getSystemService(UserManager.class).isAdminUser()
                ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public boolean isChecked() {
        return Settings.Global.getInt(mContext.getContentResolver(), getPreferenceKey(), 0) == 1;
    }

    @Override
    public boolean setChecked(boolean enabled) {
        return getAvailabilityStatus() == AVAILABLE && Settings.Global.putInt(
                mContext.getContentResolver(), getPreferenceKey(), enabled ? 1 : 0);
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return NO_RES;
    }
}
