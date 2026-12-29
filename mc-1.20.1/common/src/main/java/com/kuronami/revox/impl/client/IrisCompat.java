package com.kuronami.revox.impl.client;

import java.lang.reflect.Method;

/**
 * Cached reflection bridge to {@code net.irisshaders.iris.api.v0.IrisApi}.
 */
public final class IrisCompat {

    private static final String IRIS_API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";
    private static final Object INIT_LOCK = new Object();

    private static volatile boolean initialized;
    private static volatile Object apiInstance;
    private static volatile Method shaderPackInUseMethod;
    private static volatile Method renderingShadowPassMethod;

    private IrisCompat() {
    }

    private static void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (INIT_LOCK) {
            if (initialized) {
                return;
            }
            try {
                Class<?> apiClass = Class.forName(IRIS_API_CLASS);
                Method getInstance = apiClass.getMethod("getInstance");
                Object instance = getInstance.invoke(null);
                if (instance != null) {
                    shaderPackInUseMethod = apiClass.getMethod("isShaderPackInUse");
                    renderingShadowPassMethod = apiClass.getMethod("isRenderingShadowPass");
                    apiInstance = instance;
                }
            } catch (Throwable ignored) {
                apiInstance = null;
                shaderPackInUseMethod = null;
                renderingShadowPassMethod = null;
            } finally {
                initialized = true;
            }
        }
    }

    /**
     * Returns {@code true} when Iris/Oculus is installed and a shader pack is active.
     */
    public static boolean isShaderPackInUse() {
        ensureInitialized();
        Object instance = apiInstance;
        Method method = shaderPackInUseMethod;
        if (instance == null || method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(instance));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Returns {@code true} when Iris/Oculus is currently rendering the shadow pass.
     */
    public static boolean isRenderingShadowPass() {
        ensureInitialized();
        Object instance = apiInstance;
        Method method = renderingShadowPassMethod;
        if (instance == null || method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(instance));
        } catch (Throwable ignored) {
            return false;
        }
    }
}
