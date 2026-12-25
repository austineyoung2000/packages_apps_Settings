/*
 * Copyright (C) 2026 Resurrected RemixOS
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.display;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.IDisplayManager;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ServiceManager;
import android.util.Log;
import android.view.Display;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.android.settings.R;

/** Native Settings confirmation; the independent deadline belongs to system_server. */
public final class Nx809jResolutionDialog extends DialogFragment {
    static final String TAG = "Nx809jResolutionDialog";
    static final int LOW_WIDTH = 1064;
    static final int LOW_HEIGHT = 2352;
    static final int NATIVE_WIDTH = 1216;
    static final int NATIVE_HEIGHT = 2688;
    private static final String TOKEN = "trial_token";
    private static final String STARTED = "trial_started";
    // A process-owned Binder survives Activity recreation but not Settings process death.
    private static final Binder OWNER = new Binder();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private long mToken;
    private boolean mStarted;

    static boolean enabled(Context context) {
        return context != null && "NX809J".equalsIgnoreCase(Build.DEVICE)
                && context.getResources().getBoolean(
                        com.android.internal.R.bool.config_nx809jGuardedResolution);
    }

    private static IDisplayManager service() {
        return IDisplayManager.Stub.asInterface(ServiceManager.getService(Context.DISPLAY_SERVICE));
    }

    static boolean restoreNative() {
        try {
            IDisplayManager dm = service();
            return dm != null && dm.restoreNx809jNativeResolution();
        } catch (Exception e) {
            Log.w(TAG, "Native resolution request failed", e);
            return false;
        }
    }

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        setCancelable(false);
        if (saved != null) {
            mToken = saved.getLong(TOKEN);
            mStarted = saved.getBoolean(STARTED);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle saved) {
        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.nx809j_resolution_confirm_title)
                .setMessage(R.string.nx809j_resolution_applying)
                .setPositiveButton(R.string.nx809j_resolution_keep, null)
                .setNegativeButton(R.string.nx809j_resolution_revert, null)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.setCanceledOnTouchOutside(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> finish(true));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> finish(false));
        // Post only after the native confirmation window has been created.
        mHandler.post(mTick);
    }

    @Override
    public void onStop() {
        mHandler.removeCallbacks(mTick);
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        out.putLong(TOKEN, mToken);
        out.putBoolean(STARTED, mStarted);
        super.onSaveInstanceState(out);
    }

    private boolean actualLowMode() {
        DisplayManager dm = requireContext().getSystemService(DisplayManager.class);
        Display display = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
        Display.Mode mode = display == null ? null : display.getMode();
        return mode != null && mode.getPhysicalWidth() == LOW_WIDTH
                && mode.getPhysicalHeight() == LOW_HEIGHT;
    }

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            if (!isAdded() || getDialog() == null) return;
            try {
                IDisplayManager dm = service();
                if (!enabled(requireContext()) || dm == null) {
                    failed();
                    return;
                }
                if (!mStarted) {
                    mStarted = true;
                    mToken = dm.beginNx809jResolutionTrial(OWNER);
                }
                if (mToken == 0) {
                    failed();
                    return;
                }
                long remaining = dm.getNx809jResolutionTrialRemaining(mToken);
                if (remaining <= 0) {
                    dismissAllowingStateLoss();
                    return;
                }
                AlertDialog dialog = (AlertDialog) requireDialog();
                boolean active = actualLowMode();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(active);
                int seconds = (int) ((remaining + 999) / 1000);
                dialog.setMessage(getString(active
                        ? R.string.nx809j_resolution_countdown
                        : R.string.nx809j_resolution_waiting, seconds));
                mHandler.postDelayed(this, 250);
            } catch (Exception e) {
                Log.w(TAG, "Guarded resolution session unavailable", e);
                failed();
            }
        }
    };

    private void finish(boolean keep) {
        try {
            IDisplayManager dm = service();
            if (dm == null) { failed(); return; }
            boolean accepted = keep
                    ? dm.confirmNx809jResolutionTrial(mToken)
                    : dm.revertNx809jResolutionTrial(mToken);
            if (accepted || !keep) {
                dismissAllowingStateLoss();
            } else {
                Toast.makeText(requireContext(), R.string.nx809j_resolution_unavailable,
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.w(TAG, "Resolution confirmation failed", e);
            failed();
        }
    }

    private void failed() {
        if (isAdded()) {
            Toast.makeText(requireContext(), R.string.nx809j_resolution_unavailable,
                    Toast.LENGTH_SHORT).show();
        }
        // The system watchdog still owns any already-armed trial.
        dismissAllowingStateLoss();
    }
}
