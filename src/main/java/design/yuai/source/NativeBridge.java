package design.yuai.source;

/**
 * Low-level JNI bridge to the Rust `yuai_jni` shared library (libyuai_jni.so / .dylib / .dll).
 * Zero Android or UI toolkit dependencies — works on Android (API 24+) and server/desktop JVMs.
 */
public final class NativeBridge {
    private static volatile boolean loaded = false;

    private NativeBridge() {}

    public static void ensureLoaded() {
        if (!loaded) {
            synchronized (NativeBridge.class) {
                if (!loaded) {
                    System.loadLibrary("yuai_jni");
                    loaded = true;
                }
            }
        }
    }

    public static native byte[] compile(byte[] sourceUtf8);

    public static native long vmInitWithTarget(
            byte[] bundleBytes,
            String routeJson,
            String targetJson,
            String[] outBatchJson
    );

    public static native long vmRestore(byte[] bundleBytes, byte[] snapshotBytes);

    public static native String vmDispatch(long handle, String inputJson);

    public static native String vmSetTarget(long handle, String targetJson);

    public static native String vmTreeJson(long handle);

    public static native String vmStatsJson(long handle);

    public static native byte[] vmSnapshot(long handle);

    public static native void vmFree(long handle);

    public static native byte[] snapshotSign(byte[] snapshotBytes, byte[] secretBytes);

    public static native byte[] snapshotVerify(byte[] signedBytes, byte[] secretBytes);
}
