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
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.android.settings.R;
import com.android.settingslib.drawer.Tile;

/**
 * Standalone NX809J hardware entry owned by Settings. The V2 Settings header has
 * its Remixer shortcut above the category grid; insert our own row immediately
 * after that shortcut. Other homepage layouts use the normal Settings tile with
 * its own key. No generic OEM device tile, hardware code or Remixer changes.
 */
final class Nx809jRedMagicControlEntry {
    private static final String TAG = "Nx809jRmControlEntry";
    private static final ComponentName COMPONENT = new ComponentName(
            "com.nubia.rmcontrol", "com.nubia.rmcontrol.SettingsActivity");
    private static final String META_SUMMARY = "com.android.settings.summary";
    private static final String META_ICON = "com.android.settings.icon";

    private Nx809jRedMagicControlEntry() {}

    private static boolean isNx809j() {
        return "NX809J".equalsIgnoreCase(Build.DEVICE);
    }

    private static ActivityInfo resolve(Activity host) {
        if (!isNx809j()) return null;
        try {
            final ActivityInfo info = host.getPackageManager().getActivityInfo(
                    COMPONENT, PackageManager.GET_META_DATA);
            if (!info.enabled || !info.exported || !info.applicationInfo.enabled
                    || (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                return null;
            }
            return info;
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    static void install(Activity host) {
        if (!isNx809j()) return;
        final View existing = host.findViewById(R.id.nx809j_redmagic_control_entry);
        final View anchor = host.findViewById(R.id.rr_remixer_card);
        final ActivityInfo info = resolve(host);
        if (info == null || anchor == null
                || !(anchor.getParent() instanceof LinearLayout parent)
                || parent.getOrientation() != LinearLayout.VERTICAL) {
            if (existing != null && existing.getParent() instanceof ViewGroup g) {
                g.removeView(existing);
            }
            return;
        }

        final PackageManager pm = host.getPackageManager();
        final CharSequence title = info.loadLabel(pm);
        CharSequence summary = null;
        Drawable icon = null;
        if (info.metaData != null) {
            try {
                final Resources appResources = pm.getResourcesForApplication(info.applicationInfo);
                final int summaryId = info.metaData.getInt(META_SUMMARY);
                final int iconId = info.metaData.getInt(META_ICON);
                if (summaryId != 0) summary = appResources.getText(summaryId);
                if (iconId != 0) icon = pm.getDrawable(info.packageName, iconId, info.applicationInfo);
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
                Log.w(TAG, "RedMagicControl presentation resources unavailable", e);
            }
        }
        if (icon == null) icon = info.loadIcon(pm);

        final View row;
        if (existing != null) {
            row = existing;
        } else {
            row = LayoutInflater.from(host).inflate(R.layout.nx809j_redmagic_control_entry,
                    parent, false);
            parent.addView(row, parent.indexOfChild(anchor) + 1);
        }
        applyAccentCard(host, row);
        ((TextView) row.findViewById(R.id.nx809j_rmcontrol_title)).setText(title);
        final TextView subtitle = row.findViewById(R.id.nx809j_rmcontrol_summary);
        subtitle.setText(summary);
        subtitle.setVisibility(summary == null || summary.length() == 0 ? View.GONE : View.VISIBLE);
        ((ImageView) row.findViewById(R.id.nx809j_rmcontrol_icon)).setImageDrawable(icon);
        row.setContentDescription(summary == null || summary.length() == 0
                ? title : title + ", " + summary);
        row.setOnClickListener(v -> {
            if (resolve(host) == null) {
                row.setVisibility(View.GONE);
                return;
            }
            try {
                host.startActivity(new Intent().setComponent(COMPONENT));
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w(TAG, "RedMagicControl activity unavailable", e);
                row.setVisibility(View.GONE);
            }
        });
        row.setVisibility(View.VISIBLE);
    }

    /**
     * Match RR's standalone homepage bar palette using the current system accent,
     * not a neutral Material surface. Keep this presentation owned by Settings.
     */
    private static void applyAccentCard(Activity host, View row) {
        final int top = host.getColor(android.R.color.system_accent1_900);
        final int mark = host.getColor(android.R.color.system_accent1_400);
        final int subtext = host.getColor(android.R.color.system_neutral2_200);
        final float density = host.getResources().getDisplayMetrics().density;
        final GradientDrawable card = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{top, 0xFF0C0C0C});
        card.setCornerRadius(28 * density);
        card.setStroke(Math.max(1, Math.round(density)), (mark & 0x00FFFFFF) | 0x40000000);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1FFFFFFF), card, null));
        ((TextView) row.findViewById(R.id.nx809j_rmcontrol_title)).setTextColor(Color.WHITE);
        ((TextView) row.findViewById(R.id.nx809j_rmcontrol_summary)).setTextColor(subtext);
        ((ImageView) row.findViewById(R.id.nx809j_rmcontrol_icon))
                .setImageTintList(ColorStateList.valueOf(mark));
    }

    /** V2 owns the independent row above; prevent only its exact duplicate tile. */
    static boolean suppressDuplicate(Activity host, Tile tile) {
        if (!isNx809j() || host == null || tile == null || tile.getIntent() == null
                || !COMPONENT.equals(tile.getIntent().getComponent())) {
            return false;
        }
        final View row = host.findViewById(R.id.nx809j_redmagic_control_entry);
        return row != null && row.getVisibility() == View.VISIBLE;
    }
}
