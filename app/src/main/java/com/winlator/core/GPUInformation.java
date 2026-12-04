package com.winlator.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.opengl.EGL14;
import android.util.Log;

import androidx.collection.ArrayMap;
import androidx.preference.PreferenceManager;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

public abstract class GPUInformation {
    private static final String TAG = "GPUInformation";

    private static ArrayMap<String, String> emptyGPUInformation() {
        ArrayMap<String, String> gpuInfo = new ArrayMap<>();
        gpuInfo.put("renderer", "");
        gpuInfo.put("vendor", "");
        gpuInfo.put("version", "");
        return gpuInfo;
    }

    private static ArrayMap<String, String> loadGPUInformation(Context context) {
        final ArrayMap<String, String> gpuInfo = emptyGPUInformation();
        final CountDownLatch completed = new CountDownLatch(1);

        (new Thread(() -> {
            EGL10 egl = null;
            EGLDisplay eglDisplay = EGL10.EGL_NO_DISPLAY;
            EGLContext eglContext = EGL10.EGL_NO_CONTEXT;
            boolean initialized = false;
            try {
                int[] attribList = new int[] {
                    EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                    EGL10.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_RED_SIZE, 8,
                    EGL10.EGL_GREEN_SIZE, 8,
                    EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_ALPHA_SIZE, 0,
                    EGL10.EGL_NONE
                };
                EGLConfig[] configs = new EGLConfig[1];
                int[] configCounts = new int[1];

                egl = (EGL10)EGLContext.getEGL();
                eglDisplay = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);
                if (eglDisplay == null || eglDisplay == EGL10.EGL_NO_DISPLAY) {
                    throw new IllegalStateException("Unable to get EGL display");
                }

                int[] version = new int[2];
                if (!egl.eglInitialize(eglDisplay, version)) {
                    throw new IllegalStateException("Unable to initialize EGL");
                }
                initialized = true;
                if (!egl.eglChooseConfig(eglDisplay, attribList, configs, 1, configCounts) || configCounts[0] == 0) {
                    throw new IllegalStateException("No compatible EGL configuration");
                }

                attribList = new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE};
                eglContext = egl.eglCreateContext(eglDisplay, configs[0], EGL10.EGL_NO_CONTEXT, attribList);
                if (eglContext == null || eglContext == EGL10.EGL_NO_CONTEXT) {
                    throw new IllegalStateException("Unable to create EGL context");
                }
                if (!egl.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, eglContext)) {
                    throw new IllegalStateException("Unable to activate EGL context");
                }

                GL10 gl = (GL10)eglContext.getGL();
                String gpuRenderer = Objects.toString(gl.glGetString(GL10.GL_RENDERER), "");
                String gpuVendor = Objects.toString(gl.glGetString(GL10.GL_VENDOR), "");
                String gpuVersion = Objects.toString(gl.glGetString(GL10.GL_VERSION), "");

                gpuInfo.put("renderer", gpuRenderer);
                gpuInfo.put("vendor", gpuVendor);
                gpuInfo.put("version", gpuVersion);

                final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
                preferences.edit()
                    .putString("gpu_renderer", gpuRenderer)
                    .putString("gpu_vendor", gpuVendor)
                    .putString("gpu_version", gpuVersion)
                    .apply();
            }
            catch (RuntimeException e) {
                Log.e(TAG, "Unable to detect graphics device", e);
            }
            finally {
                if (egl != null && eglDisplay != null && eglDisplay != EGL10.EGL_NO_DISPLAY) {
                    if (eglContext != null && eglContext != EGL10.EGL_NO_CONTEXT) {
                        egl.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT);
                        egl.eglDestroyContext(eglDisplay, eglContext);
                    }
                    if (initialized) egl.eglTerminate(eglDisplay);
                }
                completed.countDown();
            }
        })).start();

        try {
            if (!completed.await(2, TimeUnit.SECONDS)) {
                Log.e(TAG, "Timed out while detecting graphics device");
                return emptyGPUInformation();
            }
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.w(TAG, "Interrupted while detecting graphics device", e);
            return emptyGPUInformation();
        }
        return gpuInfo;
    }

    public static String getRenderer(Context context) {
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String value = preferences.getString("gpu_renderer", "");
        if (!value.isEmpty()) return value;

        ArrayMap<String, String> gpuInfo = loadGPUInformation(context);
        return gpuInfo.get("renderer");
    }

    public static String getVendor(Context context) {
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String value = preferences.getString("gpu_vendor", "");
        if (!value.isEmpty()) return value;

        ArrayMap<String, String> gpuInfo = loadGPUInformation(context);
        return gpuInfo.get("vendor");
    }

    public static String getVersion(Context context) {
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String value = preferences.getString("gpu_version", "");
        if (!value.isEmpty()) return value;

        ArrayMap<String, String> gpuInfo = loadGPUInformation(context);
        return gpuInfo.get("version");
    }

    public static boolean isAdreno6xx(Context context) {
        return getRenderer(context).toLowerCase(Locale.ENGLISH).matches(".*adreno[^6]+6[0-9]{2}.*");
    }

    public static String getDefaultGraphicsDriver(Context context) {
        return isAdreno6xx(context) ? "turnip" : "virgl";
    }
}
