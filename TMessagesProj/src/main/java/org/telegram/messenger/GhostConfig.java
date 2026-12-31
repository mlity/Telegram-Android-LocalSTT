package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

public final class GhostConfig {
    private static final String PREFS_NAME = "ghost_local_stt_config";

    public static final String KEY_ENABLE_LOCAL_STT = "enable_local_stt";
    public static final String KEY_ALLOW_PROTECTED_SAVE_FORWARD = "allow_protected_save_forward";
    public static final String KEY_UNLOCK_TTL_PHOTOS = "unlock_ttl_photos";
    public static final String KEY_GHOST_HIDE_ONLINE = "ghost_hide_online";
    public static final String KEY_GHOST_READ_ON_SEND = "ghost_read_on_send";
    public static final String KEY_GHOST_HIDE_TYPING = "ghost_hide_typing";
    public static final String KEY_GHOST_HIDE_VOICE_READ = "ghost_hide_voice_read";
    public static final String KEY_GHOST_HIDE_STORY_VIEW = "ghost_hide_story_view";

    private GhostConfig() {
    }

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return null;
        }
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static boolean getBool(String key, boolean defValue) {
        SharedPreferences p = prefs();
        return p != null ? p.getBoolean(key, defValue) : defValue;
    }

    public static void setBool(String key, boolean value) {
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().putBoolean(key, value).apply();
        }
    }

    public static boolean enableLocalStt() {
        return getBool(KEY_ENABLE_LOCAL_STT, true);
    }

    public static boolean allowProtectedSaveForward() {
        return getBool(KEY_ALLOW_PROTECTED_SAVE_FORWARD, true);
    }

    public static boolean unlockTtlPhotos() {
        return getBool(KEY_UNLOCK_TTL_PHOTOS, true);
    }

    public static boolean ghostHideOnline() {
        return getBool(KEY_GHOST_HIDE_ONLINE, true);
    }

    public static boolean ghostReadOnSend() {
        return getBool(KEY_GHOST_READ_ON_SEND, true);
    }

    public static boolean ghostHideTyping() {
        return getBool(KEY_GHOST_HIDE_TYPING, true);
    }

    public static boolean ghostHideVoiceRead() {
        return getBool(KEY_GHOST_HIDE_VOICE_READ, false);
    }

    public static boolean ghostHideStoryView() {
        return getBool(KEY_GHOST_HIDE_STORY_VIEW, false);
    }
}
