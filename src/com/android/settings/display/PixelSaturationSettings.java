/*
 * SPDX-FileCopyrightText: The Evolution X Project
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 *
 * PixelParts saturation controls adapted to RR Settings and its Colors preview.
 */
package com.android.settings.display;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings.Secure;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.viewpager.widget.ViewPager;

import com.android.internal.util.RrPixelDevice;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settingslib.widget.LayoutPreference;
import com.android.settingslib.widget.SliderPreference;

import java.util.ArrayList;

public final class PixelSaturationSettings extends SettingsPreferenceFragment {
    private static final String KEY = "rr_pixel_saturation";
    private static final String PAGE = "rr_saturation_page";
    private static final int DEFAULT = 100;

    private SliderPreference mSlider;
    private Preference mReset;
    private int mPage;

    private static boolean available(Context context) {
        return RrPixelDevice.supportsPortableFeatures(context) && context.getPackageManager().hasSystemFeature(
                "org.resurrectedremix.feature.PIXEL_SATURATION");
    }

    private static int read(Context context) {
        return Math.max(0, Math.min(200, Secure.getInt(context.getContentResolver(), KEY, DEFAULT)));
    }

    public static void updateEntry(PreferenceGroup colors) {
        if (colors == null) return;
        Context context = colors.getContext();
        Preference row = colors.findPreference(KEY);
        if (!available(context)) {
            if (row != null) colors.removePreference(row);
            return;
        }
        if (row == null) {
            row = new Preference(context);
            row.setKey(KEY);
            row.setPersistent(false);
            row.setTitle(R.string.rr_saturation_title);
            row.setFragment(PixelSaturationSettings.class.getName());
            colors.addPreference(row);
        }
        row.setSummary(context.getString(R.string.rr_saturation_percent, read(context)));
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DISPLAY;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.rr_pixel_saturation;
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!available(requireContext())) {
            getPreferenceScreen().removeAll();
            finish();
            return;
        }
        mSlider = findPreference(KEY);
        mReset = findPreference("rr_saturation_reset");
        mSlider.setUpdatesContinuously(true);
        mSlider.setLabelFormater(value -> getString(R.string.rr_saturation_percent, (int) value));
        mSlider.setOnPreferenceChangeListener((pref, value) -> save((Integer) value));
        mReset.setOnPreferenceClickListener(pref -> {
            if (save(DEFAULT)) mSlider.setValue(DEFAULT);
            return true;
        });
        if (state != null) mPage = state.getInt(PAGE, 0);
        bindPreview(findPreference("rr_saturation_preview"));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mSlider == null) return;
        int level = read(requireContext());
        mSlider.setValue(level);
        updateValue(level);
    }

    private boolean save(int level) {
        if (!available(requireContext()) || !Secure.putInt(getContentResolver(), KEY, level)) {
            Toast.makeText(requireContext(), R.string.rr_saturation_error, Toast.LENGTH_SHORT).show();
            return false;
        }
        updateValue(level);
        return true;
    }

    private void updateValue(int level) {
        mReset.setSummary(getString(R.string.rr_saturation_current, level));
        mReset.setEnabled(level != DEFAULT);
    }

    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(PAGE, mPage);
    }

    private void bindPreview(LayoutPreference preview) {
        ViewPager pager = preview.findViewById(R.id.viewpager);
        View previous = preview.findViewById(R.id.arrow_previous);
        View next = preview.findViewById(R.id.arrow_next);
        LinearLayout dots = preview.findViewById(R.id.viewGroup);
        int[] layouts = {R.layout.color_mode_view1, R.layout.color_mode_view2,
                R.layout.color_mode_view3};
        ArrayList<View> pages = new ArrayList<>();
        int size = Math.round(6 * getResources().getDisplayMetrics().density);
        for (int layout : layouts) {
            pages.add(getLayoutInflater().inflate(layout, pager, false));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(size / 2, 0, size / 2, 0);
            dots.addView(new ImageView(requireContext()), params);
        }
        pager.setAdapter(new ColorModePreferenceFragment.ColorPagerAdapter(pages));
        previous.setOnClickListener(v -> pager.setCurrentItem(pager.getCurrentItem() - 1));
        next.setOnClickListener(v -> pager.setCurrentItem(pager.getCurrentItem() + 1));
        ViewPager.SimpleOnPageChangeListener listener = new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                mPage = position;
                previous.setVisibility(position == 0 ? View.INVISIBLE : View.VISIBLE);
                next.setVisibility(position == pages.size() - 1 ? View.INVISIBLE : View.VISIBLE);
                pager.setContentDescription(getString(R.string.rr_saturation_page,
                        position + 1, pages.size()));
                for (int i = 0; i < dots.getChildCount(); i++) {
                    dots.getChildAt(i).setBackgroundResource(i == position
                            ? R.drawable.ic_color_page_indicator_focused
                            : R.drawable.ic_color_page_indicator_unfocused);
                }
            }
        };
        pager.addOnPageChangeListener(listener);
        pager.setCurrentItem(mPage, false);
        listener.onPageSelected(pager.getCurrentItem());
    }
}
