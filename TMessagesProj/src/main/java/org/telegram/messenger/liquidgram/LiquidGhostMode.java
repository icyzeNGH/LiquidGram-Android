package org.telegram.messenger.liquidgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.messenger.MessagesController;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ghost Mode: blocks outgoing read receipts, typing indicators, online updates and story views
 * inside ConnectionsManager.sendRequestInternal (using the same safe cancellation path as pre-hooks).
 * Local UI still clears unread badges locally; the server simply never receives the receipt.
 */
public final class LiquidGhostMode {

    private static final AtomicLong sessionBlocked = new AtomicLong(0);
    private static Field offlineField;

    private LiquidGhostMode() {
    }

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences("liquidgram_prefs", Context.MODE_PRIVATE) : null;
    }

    private static boolean getBool(String key, boolean def) {
        try {
            SharedPreferences p = prefs();
            return p != null ? p.getBoolean(key, def) : def;
        } catch (Throwable e) {
            return def;
        }
    }

    public static boolean isEnabled() {
        return getBool("ghost_mode", false);
    }

    public static boolean isBlockRead() {
        return getBool("ghost_block_read", true);
    }

    public static boolean isBlockTyping() {
        return getBool("ghost_block_typing", true);
    }

    public static boolean isBlockOnline() {
        return getBool("ghost_block_online", true);
    }

    public static boolean isBlockStories() {
        return getBool("ghost_block_stories", true);
    }

    public static long getSessionBlockedCount() {
        return sessionBlocked.get();
    }

    public static void setEnabled(boolean enabled) {
        try {
            SharedPreferences p = prefs();
            if (p != null) {
                p.edit().putBoolean("ghost_mode", enabled).apply();
            }
        } catch (Throwable ignored) {
        }
        if (!enabled) {
            restoreOnlineStatus();
        }
        showToast(enabled ? "Режим призрака включён" : "Режим призрака выключен — вы снова онлайн");
        LiquidGramConfig.get().notifyListeners();
    }

    public static void setOption(String key, boolean value) {
        try {
            SharedPreferences p = prefs();
            if (p != null) {
                p.edit().putBoolean(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
        if (!isEnabled() && value && key.equals("ghost_block_online")) {
            return;
        }
        if (key.equals("ghost_block_online") && isEnabled()) {
            if (!value) {
                restoreOnlineStatus();
            }
        }
        LiquidGramConfig.get().notifyListeners();
    }

    private static void restoreOnlineStatus() {
        try {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (!UserConfig.getInstance(a).isClientActivated()) {
                    continue;
                }
                org.telegram.tgnet.TLMethod<?> req = null;
                for (String clsName : new String[]{"org.telegram.tgnet.tl.TLMethod_account_updateStatus", "org.telegram.tgnet.TLMethod_account_updateStatus", "org.telegram.tgnet.tl.TL_account$updateStatus"}) {
                    try {
                        Class<?> c = Class.forName(clsName);
                        req = (org.telegram.tgnet.TLMethod<?>) c.getDeclaredConstructor().newInstance();
                        break;
                    } catch (Throwable ignored) { }
                }
                if (req == null) continue;
                try { req.getClass().getField("offline").setBoolean(req, false); } catch (Throwable ignored) { }
                try {
                    ConnectionsManager.getInstance(a).sendRequest(req, null, 0, ConnectionsManager.ConnectionTypeGeneric);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void showToast(String text) {
        try {
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.post(() -> {
                try {
                    Context ctx = ApplicationLoader.applicationContext;
                    if (ctx != null) {
                        Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean block(long count) {
        sessionBlocked.incrementAndGet();
        return true;
    }

    public static boolean shouldBlockRequest(TLObject object) {
        if (object == null || !isEnabled()) {
            return false;
        }
        try {
            final String name = object.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("readhistory") || name.contains("readmessagecontents")) {
                return isBlockRead() && block(1);
            }
            if (name.contains("readstories")) {
                return isBlockStories() && block(1);
            }
            if (name.contains("settyping")) {
                if (!isBlockTyping()) return false;
                try {
                    Field f = object.getClass().getField("action");
                    Object action = f.get(object);
                    String an = action == null ? "" : action.getClass().getSimpleName();
                    return (an.toLowerCase(java.util.Locale.ROOT).contains("typing")) && block(1);
                } catch (Throwable ignored) {
                    return block(1);
                }
            }
            if (name.contains("updatestatus") && (object.getClass().getName().contains("account") || name.contains("tlmethod"))) {
                if (!isBlockOnline()) return false;
                if (offlineField == null) offlineField = object.getClass().getField("offline");
                boolean offline = offlineField.getBoolean(object);
                return !offline && block(1);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
