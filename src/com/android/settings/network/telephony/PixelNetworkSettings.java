// SPDX-License-Identifier: Apache-2.0
package com.android.settings.network.telephony;

import static android.telephony.CarrierConfigManager.*;

import android.app.AlertDialog;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.os.UserManager;
import android.telephony.AccessNetworkConstants;
import android.telephony.CarrierConfigManager;
import android.telephony.NetworkRegistrationInfo;
import android.telephony.ServiceState;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import android.telephony.ims.ImsException;
import android.telephony.ims.ImsManager;
import android.telephony.ims.ImsMmTelManager;
import android.telephony.ims.ImsReasonInfo;
import android.telephony.ims.ImsRegistrationAttributes;
import android.telephony.ims.ImsStateCallback;
import android.telephony.ims.RegistrationManager;
import android.telephony.ims.feature.MmTelFeature.MmTelCapabilities;
import android.util.Log;
import android.widget.Toast;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.SwitchPreferenceCompat;

import com.android.internal.util.RrPixelDevice;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.core.SubSettingLauncher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Subscription diagnostics. CarrierConfig tests are deliberately volatile and debug-only. */
public final class PixelNetworkSettings extends SettingsPreferenceFragment {
    private static final String TAG = "PixelNetworkSettings";
    private static final String SUB = "subscription";
    private static final String SLOT = "slot";
    private static final String[] KEYS = {
        KEY_CARRIER_VOLTE_AVAILABLE_BOOL, KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL,
        KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL, KEY_HIDE_ENHANCED_4G_LTE_BOOL,
        KEY_EDITABLE_ENHANCED_4G_LTE_BOOL, KEY_ENHANCED_4G_LTE_ON_BY_DEFAULT_BOOL,
        KEY_EDITABLE_WFC_MODE_BOOL, KEY_EDITABLE_WFC_ROAMING_MODE_BOOL,
        KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, KEY_CARRIER_WFC_SUPPORTS_WIFI_ONLY_BOOL,
        KEY_CARRIER_VT_AVAILABLE_BOOL, KEY_VONR_ENABLED_BOOL, KEY_VONR_SETTING_VISIBILITY_BOOL
    };

    private static final int[][] NR_POLICIES = {
        {CARRIER_NR_AVAILABILITY_SA, CARRIER_NR_AVAILABILITY_NSA},
        {CARRIER_NR_AVAILABILITY_SA}, {CARRIER_NR_AVAILABILITY_NSA}, {}
    };

    private int subId;
    private int slot;
    private CarrierConfigManager carrier;
    private Preference network;
    private Preference ims;
    private Preference policy;
    private PreferenceCategory tests;
    private AlertDialog dialog;
    private Monitor monitor;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static boolean available(Context context, int id) {
        UserManager users = context.getSystemService(UserManager.class);
        PackageManager pm = context.getPackageManager();
        if (!RrPixelDevice.supportsPortablePhoneFeatures(context) || !pm.hasSystemFeature(
                "org.resurrectedremix.feature.PIXEL_NETWORK")
                || !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS)
                || users == null || !users.isAdminUser()
                || users.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS)
                || !SubscriptionManager.isUsableSubscriptionId(id)) return false;
        try {
            return context.getSystemService(SubscriptionManager.class).isActiveSubscriptionId(id);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void open(Context context, int id) {
        if (!available(context, id)) return;
        Bundle args = new Bundle();
        args.putInt(SUB, id);
        args.putInt(SLOT, SubscriptionManager.getSlotIndex(id));
        new SubSettingLauncher(context).setDestination(PixelNetworkSettings.class.getName())
                .setArguments(args).setTitleRes(R.string.rr_net_title)
                .setSourceMetricsCategory(SettingsEnums.MOBILE_NETWORK).launch();
    }

    @Override public int getMetricsCategory() { return SettingsEnums.MOBILE_NETWORK; }
    @Override protected int getPreferenceScreenResId() { return R.xml.rr_pixel_network; }

    private boolean valid() {
        return isAdded() && slot >= 0 && available(requireContext(), subId)
                && SubscriptionManager.getSlotIndex(subId) == slot;
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        Bundle args = getArguments();
        subId = args == null ? -1 : args.getInt(SUB, -1);
        slot = args == null ? -1 : args.getInt(SLOT, -1);
        carrier = requireContext().getSystemService(CarrierConfigManager.class);
        network = findPreference("network");
        ims = findPreference("ims");
        ims.setOnPreferenceClickListener(p -> {
            if (monitor != null && valid()) restartMonitor();
            return true;
        });
        policy = findPreference("policy");
        policy.setOnPreferenceClickListener(p -> {
            if (!canChangeCarrierPolicy() || !valid() || monitor == null) return false;
            CharSequence[] labels = policyLabels();
            dialog = new AlertDialog.Builder(requireContext()).setTitle(policy.getTitle())
                    .setItems(labels, (d, which) -> {
                        PersistableBundle change = new PersistableBundle();
                        change.putIntArray(KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY,
                                NR_POLICIES[which].clone());
                        confirm(labels[which], change);
                    }).show();
            return true;
        });
        tests = findPreference("tests");
        tests.setVisible(canChangeCarrierPolicy());
        tests.setEnabled(false);
        for (String key : KEYS) {
            SwitchPreferenceCompat pref = findPreference(key);
            if (KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL.equals(key)) {
                pref.setSummary(R.string.rr_net_plus);
            }
            pref.setOnPreferenceChangeListener((p, value) -> {
                PersistableBundle change = new PersistableBundle();
                change.putBoolean(key, (Boolean) value ^ inverted(key));
                confirm(p.getTitle(), change);
                return false; // Display only the value reported back by telephony.
            });
        }
        findPreference("reset").setOnPreferenceClickListener(p -> {
            confirm(p.getTitle(), null);
            return true;
        });
    }

    // NX809J gets read-only diagnostics, never Pixel modem/carrier overrides.
    private static boolean canChangeCarrierPolicy() {
        return Build.IS_DEBUGGABLE && RrPixelDevice.isPhone();
    }

    private static boolean inverted(String key) {
        return KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL.equals(key)
                || KEY_HIDE_ENHANCED_4G_LTE_BOOL.equals(key);
    }

    @Override public void onStart() {
        super.onStart();
        if (!valid()) {
            finish();
            return;
        }
        restartMonitor();
    }

    private void restartMonitor() {
        Monitor old = monitor;
        monitor = null;
        if (old != null) old.stop();
        network.setSummary(R.string.rr_net_unknown);
        ims.setSummary(R.string.rr_net_unknown);
        monitor = new Monitor();
        monitor.start(requireContext());
        refresh();
    }

    @Override public void onStop() {
        handler.removeCallbacksAndMessages(null);
        if (dialog != null) dialog.dismiss();
        Monitor old = monitor;
        monitor = null;
        if (old != null) old.stop();
        super.onStop();
    }

    private CharSequence[] policyLabels() {
        return new CharSequence[] {getString(R.string.rr_net_both), getString(R.string.rr_net_sa),
                getString(R.string.rr_net_nsa), getString(R.string.rr_net_none)};
    }

    private PersistableBundle refresh() {
        if (monitor == null) return null;
        tests.setEnabled(false);
        policy.setSelectable(false);
        policy.setSummary(R.string.rr_net_unknown);
        if (!valid()) {
            finish();
            return null;
        }
        try {
            PersistableBundle config = carrier.getConfigForSubId(subId);
            if (!isConfigForIdentifiedCarrier(config)) return null;
            int[] modes = config.getIntArray(KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY);
            if (modes != null && (RrPixelDevice.supportsSmart5g()
                    || RrPixelDevice.isExperimentalNx809jDevice())) {
                for (int i = 0; i < NR_POLICIES.length; i++) {
                    if (sameModes(modes, NR_POLICIES[i])) {
                        policy.setSummary(policyLabels()[i]);
                        policy.setSelectable(canChangeCarrierPolicy());
                        break;
                    }
                }
            }
            for (String key : KEYS) {
                SwitchPreferenceCompat pref = findPreference(key);
                pref.setEnabled(config.containsKey(key));
                pref.setChecked(config.getBoolean(key) ^ inverted(key));
            }
            tests.setEnabled(canChangeCarrierPolicy());
            return config;
        } catch (RuntimeException e) {
            Log.w(TAG, "Carrier config unavailable", e);
            return null;
        }
    }

    private static boolean sameModes(int[] first, int[] second) {
        if (first == null || second == null) return false;
        int[] a = first.clone();
        int[] b = second.clone();
        Arrays.sort(a);
        Arrays.sort(b);
        return Arrays.equals(a, b);
    }

    private void confirm(CharSequence title, PersistableBundle change) {
        if (!canChangeCarrierPolicy() || !valid() || monitor == null) return;
        dialog = new AlertDialog.Builder(requireContext()).setTitle(title)
                .setMessage(change == null ? R.string.rr_net_reset_warning : R.string.rr_net_warning)
                .setNegativeButton(R.string.rr_net_cancel, null)
                .setPositiveButton(R.string.rr_net_apply, (d, button) -> apply(change)).show();
    }

    private static boolean matches(PersistableBundle config, PersistableBundle change) {
        if (config == null) return false;
        if (change == null) return true; // No API to enumerate cleared overrides.
        for (String key : change.keySet()) {
            if (!config.containsKey(key)) return false;
            if (KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY.equals(key)) {
                if (!sameModes(config.getIntArray(key), change.getIntArray(key))) return false;
            } else if (config.getBoolean(key) != change.getBoolean(key)) {
                return false;
            }
        }
        return true;
    }

    private void apply(PersistableBundle change) {
        if (!canChangeCarrierPolicy() || !isResumed() || refresh() == null) return;
        policy.setSelectable(false);
        tests.setEnabled(false);
        try {
            carrier.overrideConfig(subId, change, false);
            handler.postDelayed(() -> {
                PersistableBundle config = refresh();
                if (isAdded() && !matches(config, change)) {
                    Toast.makeText(requireContext(), R.string.rr_net_error, Toast.LENGTH_LONG).show();
                }
            }, 2000);
        } catch (RuntimeException e) {
            Log.w(TAG, "Carrier test rejected", e);
            Toast.makeText(requireContext(), R.string.rr_net_error, Toast.LENGTH_LONG).show();
            refresh();
        }
    }

    // One instance per visible session. Ignore queued callbacks from previous sessions.
    private final class Monitor extends TelephonyCallback
            implements TelephonyCallback.ServiceStateListener {
        private TelephonyManager phone;
        private ImsMmTelManager mmTel;
        private SubscriptionManager subscriptions;
        private boolean imsReady;
        private boolean registered;
        private MmTelCapabilities caps;

        private final CarrierConfigManager.CarrierConfigChangeListener changes =
                (index, id, carrierId, specificId) -> {
                    if (monitor == this && index == slot) refresh();
                };
        private final SubscriptionManager.OnSubscriptionsChangedListener sims =
                new SubscriptionManager.OnSubscriptionsChangedListener() {
                    @Override public void onSubscriptionsChanged() {
                        if (monitor == Monitor.this && !valid()) finish();
                    }
                };

        @Override public void onServiceStateChanged(ServiceState state) {
            if (monitor != this) return;
            NetworkRegistrationInfo data = state.getNetworkRegistrationInfo(
                    NetworkRegistrationInfo.DOMAIN_PS, AccessNetworkConstants.TRANSPORT_TYPE_WWAN);
            if (data == null || !data.isNetworkRegistered()) {
                network.setSummary(R.string.rr_net_no_service);
                return;
            }
            int type = data.getAccessNetworkTechnology();
            if (type == TelephonyManager.NETWORK_TYPE_NR) {
                network.setSummary("5G SA");
            } else if (type == TelephonyManager.NETWORK_TYPE_LTE
                    || type == TelephonyManager.NETWORK_TYPE_LTE_CA) {
                network.setSummary(state.getNrState() == NetworkRegistrationInfo.NR_STATE_CONNECTED
                        ? "5G NSA" : (state.isUsingCarrierAggregation()
                        || type == TelephonyManager.NETWORK_TYPE_LTE_CA ? "4G+" : "4G"));
            } else {
                network.setSummary(TelephonyManager.getNetworkTypeName(type));
            }
        }

        private final RegistrationManager.RegistrationCallback registration =
                new RegistrationManager.RegistrationCallback() {
                    @Override public void onRegistered(ImsRegistrationAttributes attrs) {
                        if (monitor != Monitor.this || !imsReady) return;
                        registered = true;
                        render();
                    }
                    @Override public void onRegistering(ImsRegistrationAttributes attrs) {
                        if (monitor != Monitor.this || !imsReady) return;
                        registered = false;
                        caps = null;
                        ims.setSummary(R.string.rr_net_pending);
                    }
                    @Override public void onUnregistered(ImsReasonInfo info) {
                        if (monitor != Monitor.this || !imsReady) return;
                        registered = false;
                        caps = null;
                        ims.setSummary(R.string.rr_net_off);
                    }
                };
        private final ImsMmTelManager.CapabilityCallback capabilities =
                new ImsMmTelManager.CapabilityCallback() {
                    @Override public void onCapabilitiesStatusChanged(MmTelCapabilities current) {
                        if (monitor != Monitor.this || !imsReady) return;
                        caps = current;
                        if (registered) render();
                    }
                };

        private void render() {
            List<String> features = new ArrayList<>();
            if (caps != null) {
                if (caps.isCapable(MmTelCapabilities.CAPABILITY_TYPE_VOICE)) {
                    features.add(getString(R.string.rr_net_voice));
                }
                if (caps.isCapable(MmTelCapabilities.CAPABILITY_TYPE_VIDEO)) {
                    features.add(getString(R.string.rr_net_video));
                }
                if (caps.isCapable(MmTelCapabilities.CAPABILITY_TYPE_SMS)) {
                    features.add(getString(R.string.rr_net_sms));
                }
            }
            ims.setSummary(getString(R.string.rr_net_on)
                    + (features.isEmpty() ? "" : " · " + String.join(", ", features)));
        }

        private final ImsStateCallback state = new ImsStateCallback() {
            @Override public void onAvailable() {
                if (monitor != Monitor.this || imsReady) return;
                imsReady = true;
                var executor = requireContext().getMainExecutor();
                try {
                    mmTel.registerImsRegistrationCallback(executor, registration);
                    mmTel.registerMmTelCapabilityCallback(executor, capabilities);
                } catch (ImsException | RuntimeException e) {
                    Log.w(TAG, "IMS callbacks unavailable", e);
                    disconnectIms();
                }
            }

            @Override public void onUnavailable(int reason) { disconnectIms(); }
            @Override public void onError() { disconnectIms(); }
        };

        private void disconnectIms() {
            if (!imsReady) return;
            imsReady = false;
            registered = false;
            caps = null;
            if (monitor == this) ims.setSummary(R.string.rr_net_unknown);
            release(() -> mmTel.unregisterImsRegistrationCallback(registration));
            release(() -> mmTel.unregisterMmTelCapabilityCallback(capabilities));
        }

        void start(Context context) {
            var executor = context.getMainExecutor();
            try {
                subscriptions = context.getSystemService(SubscriptionManager.class);
                subscriptions.addOnSubscriptionsChangedListener(executor, sims);
                phone = context.getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(subId);
                phone.registerTelephonyCallback(executor, this);
            } catch (RuntimeException e) {
                Log.w(TAG, "Network monitoring unavailable", e);
            }
            try {
                carrier.registerCarrierConfigChangeListener(executor, changes);
            } catch (RuntimeException e) {
                Log.w(TAG, "Carrier events unavailable", e);
            }
            try {
                mmTel = context.getSystemService(ImsManager.class).getImsMmTelManager(subId);
                mmTel.registerImsStateCallback(executor, state);
            } catch (ImsException | RuntimeException e) {
                Log.w(TAG, "IMS monitoring unavailable", e);
            }
        }

        void stop() {
            if (subscriptions != null) {
                release(() -> subscriptions.removeOnSubscriptionsChangedListener(sims));
            }
            if (phone != null) release(() -> phone.unregisterTelephonyCallback(this));
            if (carrier != null) release(() -> carrier.unregisterCarrierConfigChangeListener(changes));
            if (mmTel != null) {
                disconnectIms();
                release(() -> mmTel.unregisterImsStateCallback(state));
            }
        }

        private void release(Runnable task) {
            try {
                task.run();
            } catch (RuntimeException e) {
                Log.w(TAG, "Listener already disconnected", e);
            }
        }
    }
}
