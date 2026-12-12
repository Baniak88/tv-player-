package pl.tvplayer;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Hardware tuning chosen by the installed build, not guessed from the device name.
 * Only the separate Mi Box build declares a profile in its manifest; every other build keeps the defaults.
 */
final class DeviceProfile {
    static final String KEY="pl.tvplayer.device_profile", MI_BOX_S="mibox_s";
    private static volatile String cached;
    private DeviceProfile() {}
    static String name(Context context) {
        String value=cached;
        if(value!=null) return value;
        value="";
        try {
            Context app=context.getApplicationContext()!=null?context.getApplicationContext():context;
            Bundle meta=app.getPackageManager().getApplicationInfo(app.getPackageName(),PackageManager.GET_META_DATA).metaData;
            if(meta!=null && meta.getString(KEY)!=null) value=meta.getString(KEY);
        } catch(PackageManager.NameNotFoundException | RuntimeException ignored) {}
        cached=value; return value;
    }
    /** Xiaomi Mi Box S (MDZ-22-AB): Amlogic S905X, 2 GB RAM, 32-bit Android TV 9. */
    static boolean miBox(Context context) { return MI_BOX_S.equals(name(context)); }
    /** Player buffer is kept on the Java heap; the 32-bit Mi Box heap is shared with artwork and large catalogues. */
    static int targetBufferBytes(Context context) { return miBox(context)?20*1024*1024:32*1024*1024; }
    static int artworkMemoryKb(Context context,long maxHeapBytes) {
        int upper=miBox(context)?16384:32768;
        return (int)Math.max(8192,Math.min(upper,maxHeapBytes/1024/8));
    }
    static int artworkThreads(Context context) { return miBox(context)?3:4; }
    static long artworkDiskBytes(Context context) { return (miBox(context)?48L:80L)*1024*1024; }
    /** HDMI refresh-rate matching is offered only where the build was prepared and documented for it. */
    static boolean refreshMatchingAvailable(Context context) { return miBox(context); }
    static boolean refreshMatching(Context context) {
        return refreshMatchingAvailable(context) && context.getSharedPreferences("device-display",Context.MODE_PRIVATE).getBoolean("match_refresh",true);
    }
    static void refreshMatching(Context context,boolean enabled) {
        context.getSharedPreferences("device-display",Context.MODE_PRIVATE).edit().putBoolean("match_refresh",enabled).apply();
    }
}
