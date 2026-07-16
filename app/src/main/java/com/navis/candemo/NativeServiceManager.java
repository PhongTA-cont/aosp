package com.navis.candemo;

import android.os.IBinder;

final class NativeServiceManager {
    static {
        System.loadLibrary("navis_can_binder");
    }

    private NativeServiceManager() {
    }

    static native IBinder waitForService(String serviceName);
}
