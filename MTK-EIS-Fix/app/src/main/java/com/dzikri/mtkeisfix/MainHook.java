package com.dzikri.mtkeisfix;

import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.SessionConfiguration;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "[MTK-EIS-Fix] ";
    private static final int QTI_EIS_MODE = 0x8008; // 32776

    private static final String[] EIS_VENDOR_KEYS = {
            "com.mediatek.eisfeature.eismode",
            "com.mediatek.eisfeature.previeweis",
            "com.transsion.antivideoMode",
            "com.transsion.enableEisEiqMode"
    };

    private static List<CaptureRequest.Key<Integer>> cachedKeys = null;

    @SuppressWarnings("unchecked")
    private static List<CaptureRequest.Key<Integer>> getVendorKeys() {
        if (cachedKeys != null) return cachedKeys;
        cachedKeys = new ArrayList<>();
        try {
            Constructor<CaptureRequest.Key> ctor =
                    CaptureRequest.Key.class.getDeclaredConstructor(String.class, Class.class);
            ctor.setAccessible(true);
            for (String name : EIS_VENDOR_KEYS) {
                cachedKeys.add((CaptureRequest.Key<Integer>) ctor.newInstance(name, Integer.class));
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Failed creating vendor keys: " + t.getMessage());
        }
        return cachedKeys;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam.packageName.equals("android") || lpparam.packageName.equals("com.android.systemui")) {
            return;
        }

        // 1. Intercept SessionConfiguration (mSessionType == 0x8008 -> 0)
        try {
            XposedHelpers.findAndHookMethod(
                    "android.hardware.camera2.impl.CameraDeviceImpl",
                    lpparam.classLoader,
                    "createCaptureSession",
                    SessionConfiguration.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SessionConfiguration config = (SessionConfiguration) param.args[0];
                            if (config != null && config.getSessionType() == QTI_EIS_MODE) {
                                XposedHelpers.setIntField(config, "mSessionType", 0);
                                XposedBridge.log(TAG + "Rewrote SessionConfiguration 0x8008 -> 0 in " + lpparam.packageName);
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Hook createCaptureSession(SessionConfiguration) failed: " + t.getMessage());
        }

        // 2. Fallback untuk API lama / configureStreamsChecked(List, List, int operatingMode, ...)
        try {
            XposedHelpers.findAndHookMethod(
                    "android.hardware.camera2.impl.CameraDeviceImpl",
                    lpparam.classLoader,
                    "configureStreamsChecked",
                    "android.hardware.camera2.params.InputConfiguration",
                    List.class,
                    int.class,
                    CaptureRequest.class,
                    long.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            int opMode = (int) param.args[2];
                            if (opMode == QTI_EIS_MODE) {
                                param.args[2] = 0;
                                XposedBridge.log(TAG + "Rewrote configureStreamsChecked 0x8008 -> 0 in " + lpparam.packageName);
                            }
                        }
                    }
            );
        } catch (Throwable ignored) {
            // Signature berbeda pada beberapa versi ROM, cukup andalkan hook SessionConfiguration
        }

        // 3. Suntikkan Vendor Tag EIS saat CaptureRequest.Builder.build() dipanggil untuk video
        try {
            XposedHelpers.findAndHookMethod(
                    CaptureRequest.Builder.class,
                    "build",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            CaptureRequest.Builder builder = (CaptureRequest.Builder) param.thisObject;
                            Integer intent = builder.get(CaptureRequest.CONTROL_CAPTURE_INTENT);
                            Integer stab = builder.get(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE);

                            boolean isVideo = (intent != null && intent == CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD)
                                    || (stab != null && stab == CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON);

                            if (!isVideo) return;

                            for (CaptureRequest.Key<Integer> key : getVendorKeys()) {
                                try {
                                    builder.set(key, 1);
                                } catch (Throwable ignored) {
                                    // Abaikan jika tag tidak didukung pada lensa tertentu
                                }
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Hook CaptureRequest.Builder.build failed: " + t.getMessage());
        }
    }
}
