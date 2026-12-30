/*
 * Copyright (C) 2026 The Resurrected Remix Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.homepage;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.R;
import com.android.settingslib.drawer.Tile;

/**
 * NX809J-only homepage presentation, not a hardware controller. The built-in
 * RedMagic Control and optional, separately installed Toolbox open their own
 * activities. No new packages, permissions or calls into either backend.
 */
final class Nx809jRedMagicControlEntry {
    private static final String TAG = "Nx809jHardwareEntry";
    static final String CONTROL_PACKAGE = "com.nubia.rmcontrol";
    static final String TOOLBOX_PACKAGE = "com.elitedarkkaiser.redmagic";
    private static final ComponentName CONTROL = new ComponentName(
            CONTROL_PACKAGE, CONTROL_PACKAGE + ".SettingsActivity");
    private static final ComponentName TOOLBOX = new ComponentName(
            TOOLBOX_PACKAGE, TOOLBOX_PACKAGE + ".RomSettingsEntry");
    // Older Toolbox releases can still be opened here, but retain their launcher icon.
    private static final ComponentName LEGACY_TOOLBOX = new ComponentName(
            TOOLBOX_PACKAGE, TOOLBOX_PACKAGE + ".MainActivity");
    private static final String META_SUMMARY = "com.android.settings.summary";
    private static final String META_ICON = "com.android.settings.icon";
    private static final String CATEGORY = "top_level_rmcontrol_category";
    private static final String KEY = "nx809j_hardware_entries";

    private Nx809jRedMagicControlEntry() {}

    static boolean isNx809j() {
        return isSupportedDevice(Build.DEVICE);
    }

    static boolean isSupportedDevice(String device) {
        return "NX809J".equalsIgnoreCase(device);
    }

    static boolean isManagedPackage(String name) {
        return CONTROL_PACKAGE.equals(name) || TOOLBOX_PACKAGE.equals(name);
    }

    private static ActivityInfo resolve(Activity host, ComponentName component, boolean systemOnly) {
        if (!isNx809j()) return null;
        final PackageManager pm = host.getPackageManager();
        try {
            final ActivityInfo info = pm.getActivityInfo(component, PackageManager.GET_META_DATA);
            // getActivityInfo normally excludes disabled overrides; also recheck flags and
            // permissions to keep a card from becoming an unusable navigation destination.
            final boolean permitted = info.permission == null || info.permission.isEmpty()
                    || host.checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED;
            return isLaunchable(info, systemOnly, permitted) ? info : null;
        } catch (PackageManager.NameNotFoundException | SecurityException ignored) {
            return null;
        }
    }

    static boolean isLaunchable(ActivityInfo info, boolean systemOnly, boolean permitted) {
        return info != null && info.enabled && info.exported && info.applicationInfo != null
                && info.applicationInfo.enabled && permitted
                && (!systemOnly || (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
    }

    private static ActivityInfo control(Activity host) {
        return resolve(host, CONTROL, true);
    }

    private static ActivityInfo toolbox(Activity host) {
        final ActivityInfo entry = resolve(host, TOOLBOX, false);
        return entry != null ? entry : resolve(host, LEGACY_TOOLBOX, false);
    }

    /** Only the Expressive V2 header contains the actual Remixer anchor. */
    private static LinearLayout anchorParent(Activity host) {
        final View anchor = host.findViewById(R.id.rr_remixer_card);
        if (anchor != null && anchor.getParent() instanceof LinearLayout parent
                && parent.getOrientation() == LinearLayout.VERTICAL) {
            return parent;
        }
        return null;
    }

    /** Header path: place directly beneath the actual Remixer bar. */
    static void install(Activity host) {
        if (!isNx809j()) return;
        final LinearLayout parent = anchorParent(host);
        if (parent == null) return;
        LinearLayout row = parent.findViewById(R.id.nx809j_redmagic_control_entry);
        if (control(host) == null && toolbox(host) == null) {
            if (row != null) parent.removeView(row);
            return;
        }
        if (row == null) {
            row = (LinearLayout) LayoutInflater.from(host).inflate(
                    R.layout.nx809j_redmagic_control_entry, parent, false);
            parent.addView(row, parent.indexOfChild(host.findViewById(R.id.rr_remixer_card)) + 1);
        }
        bind(host, row);
    }

    /**
     * Classic, Original, V1 and desktop use the pre-existing Remixer-adjacent
     * preference category. Also provide a fallback if the V2 anchor is absent.
     */
    static void installPreference(Activity host, PreferenceScreen screen) {
        if (host == null || screen == null || !isNx809j()) return;
        final Preference old = screen.findPreference(KEY);
        final Preference groupItem = screen.findPreference(CATEGORY);
        final PreferenceGroup group = groupItem instanceof PreferenceGroup
                ? (PreferenceGroup) groupItem : screen;
        final boolean show = anchorParent(host) == null
                && (control(host) != null || toolbox(host) != null);
        if (!show) {
            if (old != null) group.removePreference(old);
            if (group != screen && group.getPreferenceCount() == 0) group.setVisible(false);
            return;
        }
        if (old instanceof EntryPreference entry) {
            entry.refresh();
        } else {
            final EntryPreference entry = new EntryPreference(host);
            entry.setKey(KEY);
            entry.setOrder(-135);
            group.addPreference(entry);
        }
        if (group != screen) group.setVisible(true);
    }

    private static final class EntryPreference extends Preference {
        private final Activity mHost;
        EntryPreference(Activity host) {
            super(host);
            mHost = host;
            setLayoutResource(R.layout.nx809j_redmagic_control_entry);
            setPersistent(false);
            setSelectable(false);
            setIconSpaceReserved(false);
        }
        @Override
        public void onBindViewHolder(PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);
            final LinearLayout row = (LinearLayout) holder.itemView;
            row.setBackground(null);
            row.setClickable(false);
            row.setFocusable(false);
            bind(mHost, row);
        }
        void refresh() {
            notifyChanged();
        }
    }

    private static void bind(Activity host, LinearLayout row) {
        final ActivityInfo nativeInfo = control(host);
        final ActivityInfo toolboxInfo = toolbox(host);
        final boolean paired = usePairedCards(nativeInfo, toolboxInfo);
        row.removeAllViews();
        if (nativeInfo != null) addCard(host, row, nativeInfo, false, paired, false);
        if (toolboxInfo != null) addCard(host, row, toolboxInfo, true, paired, paired);
        row.setVisibility(row.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    static boolean usePairedCards(ActivityInfo control, ActivityInfo toolbox) {
        return control != null && toolbox != null;
    }

    private static void addCard(Activity host, LinearLayout row, ActivityInfo info,
            boolean isToolbox, boolean paired, boolean trailing) {
        final View card = LayoutInflater.from(host).inflate(
                R.layout.nx809j_hardware_homepage_card, row, false);
        // Width is shared equally, height follows the taller card (including large fonts).
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, paired ? ViewGroup.LayoutParams.MATCH_PARENT
                        : ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (trailing) params.setMarginStart(dp(host, 12));
        row.addView(card, params);

        final LinearLayout content = card.findViewById(R.id.nx809j_hardware_card_content);
        final LinearLayout labels = card.findViewById(R.id.nx809j_hardware_card_labels);
        if (paired) {
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.TOP | Gravity.START);
            content.setMinimumHeight(dp(host, 132));
            final LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = dp(host, 14);
            labels.setLayoutParams(labelParams);
        }

        final PackageManager pm = host.getPackageManager();
        final CharSequence title = isToolbox
                ? host.getText(R.string.nx809j_toolbox_title) : info.loadLabel(pm);
        CharSequence summary = isToolbox
                ? host.getText(paired ? R.string.nx809j_toolbox_summary_compact
                        : R.string.nx809j_toolbox_summary)
                : paired ? host.getText(R.string.nx809j_control_summary_compact) : null;
        Drawable icon = isToolbox ? host.getDrawable(R.drawable.ic_nx809j_toolbox) : null;
        if (!isToolbox && info.metaData != null) {
            try {
                final Resources res = pm.getResourcesForApplication(info.applicationInfo);
                final int summaryId = info.metaData.getInt(META_SUMMARY);
                final int iconId = info.metaData.getInt(META_ICON);
                if (!paired && summaryId != 0) summary = res.getText(summaryId);
                if (iconId != 0) icon = pm.getDrawable(info.packageName, iconId, info.applicationInfo);
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
                Log.w(TAG, "RedMagic Control presentation resources unavailable", e);
            }
        }
        if (icon == null) icon = info.loadIcon(pm);
        applyAccentCard(host, card);
        ((TextView) card.findViewById(R.id.nx809j_rmcontrol_title)).setText(title);
        final TextView subtitle = card.findViewById(R.id.nx809j_rmcontrol_summary);
        subtitle.setText(summary);
        subtitle.setVisibility(summary == null || summary.length() == 0 ? View.GONE : View.VISIBLE);
        ((ImageView) card.findViewById(R.id.nx809j_rmcontrol_icon)).setImageDrawable(icon);
        card.setContentDescription(summary == null || summary.length() == 0
                ? title : title + ", " + summary);
        card.setOnClickListener(v -> {
            // Re-resolve immediately before launch (e.g. an APK was just removed).
            final ActivityInfo current = isToolbox ? toolbox(host) : control(host);
            if (current != null) {
                try {
                    host.startActivity(new Intent().setComponent(
                            new ComponentName(current.packageName, current.name)));
                    return;
                } catch (ActivityNotFoundException | SecurityException e) {
                    Log.w(TAG, "Hardware settings activity unavailable", e);
                }
            }
            if (host instanceof SettingsHomepageActivity homepage) {
                homepage.refreshNx809jHardwareEntries();
            } else {
                bind(host, row);
            }
        });
    }

    private static int dp(Activity host, int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    /** RR HomepageHeaderView / HomepagePalette.bar(0): identical accent bar colors and shape. */
    private static void applyAccentCard(Activity host, View card) {
        final int top = host.getColor(android.R.color.system_accent1_900);
        final int mark = host.getColor(android.R.color.system_accent1_400);
        final int subtext = host.getColor(android.R.color.system_neutral2_200);
        final GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{top, 0xFF0C0C0C});
        background.setCornerRadius(dp(host, 28));
        background.setStroke(Math.max(1, dp(host, 1)), (mark & 0x00FFFFFF) | 0x40000000);
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1FFFFFFF), background, null));
        ((TextView) card.findViewById(R.id.nx809j_rmcontrol_title)).setTextColor(Color.WHITE);
        ((TextView) card.findViewById(R.id.nx809j_rmcontrol_summary)).setTextColor(subtext);
        ((ImageView) card.findViewById(R.id.nx809j_rmcontrol_icon))
                .setImageTintList(ColorStateList.valueOf(mark));
    }

    /** The replacement row owns only these exact entries; never suppress another OEM tile. */
    static boolean suppressDuplicate(Activity host, Tile tile) {
        if (!isNx809j() || host == null || tile == null || tile.getIntent() == null) return false;
        final ComponentName component = tile.getIntent().getComponent();
        return CONTROL.equals(component) || TOOLBOX.equals(component) || LEGACY_TOOLBOX.equals(component);
    }
}
