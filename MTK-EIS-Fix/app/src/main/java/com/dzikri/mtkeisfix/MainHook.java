package com.dzikri.mtkeisfix;

import android.hardware.camera2.CaptureRequest;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "[MTK-EIS-Fix] ";

    // Vendor Keys untuk MediaTek & Transsion (X6837 / Helio G99)
    private static final CaptureRequest.Key<int[]> KEY_MTK_EIS =
            new CaptureRequest.Key<>("com.mediatek.eisfeature.eismode", int[].class);

    private static final CaptureRequest.Key<int[]> KEY_TRANS_ANTIVIDEO =
            new CaptureRequest.Key<>("com.transsion.antivideoMode", int[].class);

    private static final CaptureRequest.Key<int[]> KEY_TRANS_DENOISE =
            new CaptureRequest.Key<>("com.transsion.denoiseMode", int[].class);

    private static final CaptureRequest.Key<int[]> KEY_MTK_3DNR =
            new CaptureRequest.Key<>("com.mediatek.nrfeature.3dnrmode", int[].class);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    CaptureRequest.Builder.class,
                    "build",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            CaptureRequest.Builder builder = (CaptureRequest.Builder) param.thisObject;
                            if (builder == null) return;

                            // 1. Standar Camera2 EIS
                            safeSet(builder, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON);

                            // 2. Vendor EIS MediaTek & Transsion
                            safeSet(builder, KEY_MTK_EIS, new int[]{1});
                            safeSet(builder, KEY_TRANS_ANTIVIDEO, new int[]{1});

                            // 3. Denoise Hardware (3DNR + Transsion Denoise)
                            safeSet(builder, KEY_MTK_3DNR, new int[]{1});
                            safeSet(builder, KEY_TRANS_DENOISE, new int[]{1});

                            // 4. Haluskan bintik semut & kurangi over-sharpening di video
                            safeSet(builder, CaptureRequest.NOISE_REDUCTION_MODE,
                                    CaptureRequest.NOISE_REDUCTION_MODE_FAST);
                            safeSet(builder, CaptureRequest.EDGE_MODE,
                                    CaptureRequest.EDGE_MODE_OFF);
                        }
                    }
            );
            XposedBridge.log(TAG + "Hook aktif di: " + lpparam.packageName);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Gagal hook di " + lpparam.packageName + ": " + t.getMessage());
        }
    }

    private <T> void safeSet(CaptureRequest.Builder builder, CaptureRequest.Key<T> key, T value) {
        try {
            builder.set(key, value);
        } catch (Throwable t) {
            // Abaikan jika perangkat/sesi tertentu menolak key ini agar tidak FC
        }
    }
}
