package com.dzikri.mtkeisfix;

import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.SessionConfiguration;
import android.os.Build;

import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "[MtkCamOpt-v3] ";

    // Sakelar fitur utama (aktif default)
    private static final boolean ENABLE_EIS = true;
    private static final boolean ENABLE_ISP_QUALITY = true;
    private static final boolean ENABLE_3DNR = true;
    private static final boolean ENABLE_STD_HQ_FILTERS = true;

    // Workaround khusus XOS 17 Camera port (Infinix X6837 Android 17):
    // Di hasil tes, layar hijau hilang begitu pipeline EIS/streaming aktif.
    // Flag ini memaksa pipeline EIS/previeweis aktif pada semua request preview & video.
    private static final boolean FORCE_XOS_STREAMING_FIX = true;

    // Fitur eksperimental (default false supaya aman dari crash / green screen capture)
    private static final boolean ENABLE_HDR_MODE = false;
    private static final boolean ENABLE_MFB_MODE = false;

    // Vendor tag dari dumpsys Infinix Hot 40 Pro (X6837)
    private static final String KEY_MTK_EIS_MODE = "com.mediatek.eisfeature.eismode";
    private static final String KEY_MTK_PREVIEW_EIS = "com.mediatek.eisfeature.previeweis";
    private static final String KEY_TRANSSION_EIS_EIQ = "com.transsion.enableEisEiqMode";

    private static final String KEY_TRANSSION_ENHANCE_IQ = "com.transsion.enhanceImageQuality";
    private static final String KEY_MTK_HQ_YUV = "com.mediatek.control.capture.highQualityYuv";
    private static final String KEY_MTK_3DNR = "com.mediatek.3dnrfeature.3dnrmode";
    private static final String KEY_MTK_MFB = "com.mediatek.mfnrfeature.mfbmode";
    private static final String KEY_MTK_HDR_MODE = "com.mediatek.hdrfeature.hdrMode";

    private static final String KEY_TRANSSION_ANTIVIDEO = "com.transsion.antivideoMode";
    private static final int QTI_EIS_MODE = 0x8008;

    private static boolean loggedOnce = false;

    private static CaptureRequest.Key<int[]> keyIntArr(String name) {
        try {
            return new CaptureRequest.Key<>(name, int[].class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static CaptureRequest.Key<Integer> keyInt(String name) {
        try {
            return new CaptureRequest.Key<>(name, Integer.class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static final CaptureRequest.Key<int[]> EIS_MODE_ARR = keyIntArr(KEY_MTK_EIS_MODE);
    private static final CaptureRequest.Key<Integer> EIS_MODE_INT = keyInt(KEY_MTK_EIS_MODE);

    private static final CaptureRequest.Key<int[]> PREVIEW_EIS_ARR = keyIntArr(KEY_MTK_PREVIEW_EIS);
    private static final CaptureRequest.Key<Integer> PREVIEW_EIS_INT = keyInt(KEY_MTK_PREVIEW_EIS);

    private static final CaptureRequest.Key<int[]> TRANSSION_EIQ_ARR = keyIntArr(KEY_TRANSSION_EIS_EIQ);
    private static final CaptureRequest.Key<Integer> TRANSSION_EIQ_INT = keyInt(KEY_TRANSSION_EIS_EIQ);

    private static final CaptureRequest.Key<int[]> ANTIVIDEO_ARR = keyIntArr(KEY_TRANSSION_ANTIVIDEO);
    private static final CaptureRequest.Key<Integer> ANTIVIDEO_INT = keyInt(KEY_TRANSSION_ANTIVIDEO);

    private static final CaptureRequest.Key<int[]> ENHANCE_IQ_ARR = keyIntArr(KEY_TRANSSION_ENHANCE_IQ);
    private static final CaptureRequest.Key<Integer> ENHANCE_IQ_INT = keyInt(KEY_TRANSSION_ENHANCE_IQ);

    private static final CaptureRequest.Key<int[]> HQ_YUV_ARR = keyIntArr(KEY_MTK_HQ_YUV);
    private static final CaptureRequest.Key<Integer> HQ_YUV_INT = keyInt(KEY_MTK_HQ_YUV);

    private static final CaptureRequest.Key<int[]> NR3D_ARR = keyIntArr(KEY_MTK_3DNR);
    private static final CaptureRequest.Key<Integer> NR3D_INT = keyInt(KEY_MTK_3DNR);

    private static final CaptureRequest.Key<int[]> MFB_ARR = keyIntArr(KEY_MTK_MFB);
    private static final CaptureRequest.Key<Integer> MFB_INT = keyInt(KEY_MTK_MFB);

    private static final CaptureRequest.Key<int[]> HDR_ARR = keyIntArr(KEY_MTK_HDR_MODE);
    private static final CaptureRequest.Key<Integer> HDR_INT = keyInt(KEY_MTK_HDR_MODE);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if ("android".equals(lpparam.packageName)
                || "com.android.systemui".equals(lpparam.packageName)) return;

        final boolean isTranssionCam = lpparam.packageName != null
            && (lpparam.packageName.contains("transsion")
                || lpparam.packageName.contains("infinix")
                || lpparam.packageName.contains("xos"));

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


        try {
            XposedHelpers.findAndHookMethod(
                CaptureRequest.Builder.class,
                "build",
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        CaptureRequest.Builder builder = (CaptureRequest.Builder) param.thisObject;
                        if (builder == null) return;

                        // Untuk port XOS Camera, hindari paksa EDGE/NR jika memicu konflik stride YUV,
                        // namun tetap aktifkan di GCam / Open Camera / Aperture.
                        if (ENABLE_STD_HQ_FILTERS && !isTranssionCam) {
                            try {
                                builder.set(
                                    CaptureRequest.EDGE_MODE,
                                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                                );
                            } catch (Throwable ignored) {}
                            try {
                                builder.set(
                                    CaptureRequest.NOISE_REDUCTION_MODE,
                                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                                );
                            } catch (Throwable ignored) {}
                        }

                        if (ENABLE_EIS || (FORCE_XOS_STREAMING_FIX && isTranssionCam)) {
                            try {
                                builder.set(
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                                );
                            } catch (Throwable ignored) {}

                            setVendorTagSafe(builder, EIS_MODE_ARR, EIS_MODE_INT, KEY_MTK_EIS_MODE, 1);
                            setVendorTagSafe(builder, PREVIEW_EIS_ARR, PREVIEW_EIS_INT, KEY_MTK_PREVIEW_EIS, 1);
                            setVendorTagSafe(builder, TRANSSION_EIQ_ARR, TRANSSION_EIQ_INT, KEY_TRANSSION_EIS_EIQ, 1);
                            setVendorTagSafe(builder, ANTIVIDEO_ARR, ANTIVIDEO_INT, KEY_TRANSSION_ANTIVIDEO, 1);
                        }

                        // Pada XOS Camera, jangan paksa highQualityYuv agar buffer ZSL tidak memicu layar hijau.
                        if (ENABLE_ISP_QUALITY && !isTranssionCam) {
                            setVendorTagSafe(builder, ENHANCE_IQ_ARR, ENHANCE_IQ_INT, KEY_TRANSSION_ENHANCE_IQ, 1);
                            setVendorTagSafe(builder, HQ_YUV_ARR, HQ_YUV_INT, KEY_MTK_HQ_YUV, 1);
                        }

                        if (ENABLE_3DNR) {
                            setVendorTagSafe(builder, NR3D_ARR, NR3D_INT, KEY_MTK_3DNR, 1);
                        }

                        if (ENABLE_MFB_MODE && !isTranssionCam) {
                            setVendorTagSafe(builder, MFB_ARR, MFB_INT, KEY_MTK_MFB, 1);
                        }

                        if (ENABLE_HDR_MODE && !isTranssionCam) {
                            setVendorTagSafe(builder, HDR_ARR, HDR_INT, KEY_MTK_HDR_MODE, 1);
                        }

                        if (!loggedOnce) {
                            loggedOnce = true;
                            XposedBridge.log(TAG + "Hook aktif di: " + lpparam.packageName +
                                " | transsionCam=" + isTranssionCam +
                                " | SDK " + Build.VERSION.SDK_INT);
                        }
                    }
                }
            );
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Gagal hook di " + lpparam.packageName + ": " + t.getMessage());
        }
    }

    private static void setVendorTagSafe(
            CaptureRequest.Builder builder,
            CaptureRequest.Key<int[]> arrKey,
            CaptureRequest.Key<Integer> intKey,
            String name,
            int value
    ) {
        try {
            if (arrKey != null) {
                builder.set(arrKey, new int[]{value});
                return;
            }
        } catch (Throwable ignored) {}

        try {
            if (intKey != null) {
                builder.set(intKey, value);
            }
        } catch (Throwable t) {
            if (!loggedOnce) {
                XposedBridge.log(TAG + "Gagal set " + name + ": " + t.getMessage());
            }
        }
    }
}
