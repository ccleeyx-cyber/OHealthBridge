package dev.ohealth.bridge.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

/** 只公开相机功能的已保存状态，写入仅由模块界面完成。 */
public final class CameraSettingsProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!"get".equals(method) || !isTrustedCaller()) return null;
        Bundle result = new Bundle();
        result.putBoolean("enabled", getContext().getSharedPreferences(CameraSettings.PREFS, 0)
                .getBoolean("enabled", false));
        result.putBoolean("fluid_enabled", getContext().getSharedPreferences(CameraSettings.PREFS, 0)
                .getBoolean("fluid_enabled", false));
        result.putBoolean("audio_bridge_enabled", getContext().getSharedPreferences(CameraSettings.PREFS, 0)
                .getBoolean("audio_bridge_enabled", false));
        result.putBoolean("audio_prefer_phone_enabled", getContext().getSharedPreferences(CameraSettings.PREFS, 0)
                .getBoolean("audio_prefer_phone_enabled", false));
        result.putBoolean("watch_card_enabled", getContext().getSharedPreferences(CameraSettings.PREFS, 0)
                .getBoolean("watch_card_enabled", false));
        return result;
    }

    private boolean isTrustedCaller() {
        try {
            int uid = Binder.getCallingUid();
            String[] packages = getContext().getPackageManager().getPackagesForUid(uid);
            if (packages == null) return false;
            for (String pkg : packages) {
                if ("com.heytap.health".equals(pkg)
                        || "com.android.camera".equals(pkg)
                        || "com.autonavi.minimap".equals(pkg)
                        || "com.baidu.BaiduMap".equals(pkg)
                        || "com.android.incallui".equals(pkg)
                        || "com.milink.service".equals(pkg)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection,
                                String[] selectionArgs) { return 0; }
}
