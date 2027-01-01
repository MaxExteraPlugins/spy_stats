package com.exteraplugins.spy_stats;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stats;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.UserCell;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Charts.BaseChartView;
import org.telegram.ui.Charts.view_data.ChartHeaderView;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.StatisticActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class Main {
    private static volatile java.lang.reflect.Method sMcGetChat;
    private static volatile java.lang.reflect.Method sMcGetChatFull;
    private static volatile java.lang.reflect.Method sMcGetInputChannel;
    private static volatile java.lang.reflect.Method sMcGetInputPeer;
    private static Object getChatCompat(MessagesController mc, long id) {
        if (mc == null) return null;
        try {
            if (sMcGetChat == null) sMcGetChat = MessagesController.class.getMethod("getChat", Long.class);
            return sMcGetChat.invoke(mc, Long.valueOf(id));
        } catch (Throwable ignored) {}
        return null;
    }
    private static Object getChatFullCompat(MessagesController mc, long id) {
        if (mc == null) return null;
        try {
            if (sMcGetChatFull == null) sMcGetChatFull = MessagesController.class.getMethod("getChatFull", long.class);
            return sMcGetChatFull.invoke(mc, Long.valueOf(id));
        } catch (Throwable ignored) {}
        return null;
    }
    private static Object getInputChannelCompat(MessagesController mc, long id) {
        if (mc == null) return null;
        try {
            if (sMcGetInputChannel == null) sMcGetInputChannel = MessagesController.class.getMethod("getInputChannel", long.class);
            return sMcGetInputChannel.invoke(mc, Long.valueOf(id));
        } catch (Throwable ignored) {}
        return null;
    }
    private static Object getInputPeerCompat(MessagesController mc, long did) {
        if (mc == null) return null;
        try {
            if (sMcGetInputPeer == null) sMcGetInputPeer = MessagesController.class.getMethod("getInputPeer", long.class);
            return sMcGetInputPeer.invoke(mc, Long.valueOf(did));
        } catch (Throwable ignored) {}
        return null;
    }
    private static final String TAG = "SpyStats";
    public static final int VERSION_CODE = 23;
    public static final String VERSION = "1.1.6";

    private static final String PREFS_NAME = "spy_stats_prefs";
    private static final int SPY_STATS_MENU_ID = 987651;
    private static final int ACTION_REFRESH = 1;
    private static final int ACTION_EXPORT = 2;
    private static final long PASSIVE_SNAPSHOT_COOLDOWN_MS = 30L * 60L * 1000L;
    private static final long AUTO_SYNC_COOLDOWN_MS = 6L * 60L * 60L * 1000L;
    private static final int MAX_SNAPSHOTS = 730;
    private static final int MAX_STORED_POSTS = 10000;
    private static final int RECENT_POSTS_DISPLAY_LIMIT = 6;
    private static final int BATCH_SIZE = 100;
    private static final long BATCH_DELAY_MS = 180L;
    private static final int[] HISTORY_LIMIT_VALUES = new int[] { 50, 100, 200, 500, 1000, 2000, 0 };
    private static final long BG_SNAPSHOT_CHANNEL_DELAY_MS = 1500L;

    private static final String[] CHART_COLOR_KEYS = new String[] {
        "blue#3391D4",
        "green#52B440",
        "orange#E9833C",
        "red#E55052",
        "purple#9A77F5",
        "cyan#45B8D0"
    };

    private static volatile boolean hooksInstalled = false;
    private static volatile boolean cfgEnabled = true;
    private static volatile int cfgFirstScanLimit = 500;
    private static volatile int cfgActivePostsDays = 7; // 0 = all
    private static volatile int cfgGroupFirstDays = 30;
    private static volatile int cfgGroupMonitorDays = 7;
    private static volatile boolean cfgBgTracking = false;
    private static volatile long cfgBgSnapshotIntervalMs = 3L * 60L * 60L * 1000L;
    private static volatile boolean cfgHideUnavailable = false;
    private static volatile boolean cfgEnableChannels = true;
    private static volatile boolean cfgEnableGroups = true;
    private static volatile int cfgTargetMode = 0; // 0 = exclude selected, 1 = only selected
    private static volatile Set<Long> cfgTargetIds = Collections.emptySet();
    private static volatile String cfgLang = "ru";
    private static volatile boolean scanAllRunning = false;
    private static volatile boolean scanAllCancel = false;
    private static volatile int scanAllDone = 0;
    private static volatile int scanAllTotal = 0;
    private static volatile String scanAllCurrentTitle = "";
    private static volatile int scanAllCurrentPosts = 0;
    private static AlertDialog activeScanDialog;
    private static TextView activeScanCounter;
    private static TextView activeScanTitle;
    private static TextView activeScanPosts;
    private static ProgressBar activeScanBar;
    private static final Handler bgHandler = new Handler(Looper.getMainLooper());
    private static volatile boolean bgTickRunning = false;
    private static final Runnable bgSnapshotRunnable = new Runnable() {
        @Override
        public void run() {
            if (!cfgEnabled || !cfgBgTracking) return;
            runBgSnapshotTick();
        }
    };

    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<String, Long> lastPassiveSnapMs = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, ChannelStore> storeCache = new ConcurrentHashMap<>();
    private static final Set<Class<?>> hookedClickClasses = Collections.synchronizedSet(new HashSet<Class<?>>());
    private static final Map<Object, WeakReference<ProfileActivity>> clickToProfile =
            Collections.synchronizedMap(new WeakHashMap<Object, WeakReference<ProfileActivity>>());

    private static volatile Field fChatId;
    private static volatile Field fTopicId;
    private static volatile Field fChatInfo;
    private static volatile Field fOtherItem;
    private static volatile Field fCurrentAccount;

    public static void load() {
        pyFlushConfig();
        installHooks();
        Log.d(TAG, "DEX module loaded v" + VERSION);
    }

    public static void pyFlushConfig() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return;
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            cfgEnabled = sp.getBoolean("enabled", true);
            cfgFirstScanLimit = sp.getInt("first_scan_limit", 500);
            if (cfgFirstScanLimit < 0) cfgFirstScanLimit = 0;
            cfgActivePostsDays = sp.getInt("active_posts_days", 7);
            if (cfgActivePostsDays < 0) cfgActivePostsDays = 0;
            cfgGroupFirstDays = sp.getInt("group_first_days", 30);
            if (cfgGroupFirstDays < 1) cfgGroupFirstDays = 7;
            cfgGroupMonitorDays = sp.getInt("group_monitor_days", 7);
            if (cfgGroupMonitorDays < 1) cfgGroupMonitorDays = 1;
            cfgBgTracking = sp.getBoolean("bg_tracking", false);
            int intervalMin = sp.getInt("bg_snapshot_interval_min", 180);
            if (intervalMin < 15) intervalMin = 15;
            cfgBgSnapshotIntervalMs = intervalMin * 60L * 1000L;
            cfgHideUnavailable = sp.getBoolean("hide_unavailable", false);
            cfgEnableChannels = sp.getBoolean("enable_channels", true);
            cfgEnableGroups = sp.getBoolean("enable_groups", true);
            cfgTargetMode = sp.getInt("target_mode", 0);
            String rawIds = sp.getString("target_channel_ids", "");
            Set<Long> parsed = new HashSet<>();
            if (!TextUtils.isEmpty(rawIds)) {
                for (String part : rawIds.split(",")) {
                    try {
                        long v = Long.parseLong(part.trim());
                        if (v > 0) parsed.add(v);
                    } catch (Throwable ignore) {}
                }
            }
            cfgTargetIds = parsed;
            cfgLang = sp.getString("lang", detectLang());
            rescheduleBgSnapshots();
        } catch (Throwable t) {
            Log.e(TAG, "pyFlushConfig failed", t);
        }
    }

    public static void pyClearCache() {
        IO_EXEC.execute(() -> {
            try {
                File dir = getDataDir();
                if (dir != null && dir.exists()) {
                    File[] files = dir.listFiles();
                    if (files != null) {
                        for (File f : files) {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        }
                    }
                }
                lastPassiveSnapMs.clear();
                storeCache.clear();
            } catch (Throwable t) {
                Log.e(TAG, "pyClearCache failed", t);
            }
        });
    }

    private static boolean getBoolField(Object o, String name) {
        if (o == null) return false;
        Class<?> c = o.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getBoolean(o);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    private static String getStrField(Object o, String name) {
        if (o == null) return null;
        Object v = getObjField(o, name);
        return v instanceof String ? (String) v : null;
    }

    private static boolean chatIsChannelCompat(Object chat) {
        if (chat == null) return false;
        try {
            for (Method m : ChatObject.class.getMethods()) {
                if ("isChannel".equals(m.getName()) && m.getParameterTypes().length == 1
                        && java.lang.reflect.Modifier.isStatic(m.getModifiers())
                        && m.getParameterTypes()[0].isInstance(chat)) {
                    return Boolean.TRUE.equals(m.invoke(null, chat));
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static Object newTlCompat(String primary, String fallback) {
        for (String n : new String[]{primary, fallback}) {
            try {
                return Class.forName(n).getDeclaredConstructor().newInstance();
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static int sendRequestCompat(int account, Object req, RequestDelegate del) {
        try {
            ConnectionsManager cm = ConnectionsManager.getInstance(account);
            for (Method m : ConnectionsManager.class.getMethods()) {
                if ("sendRequest".equals(m.getName()) && m.getParameterTypes().length == 2
                        && m.getParameterTypes()[1] == RequestDelegate.class) {
                    Object res = m.invoke(cm, req, del);
                    if (res instanceof Integer) return ((Integer) res).intValue();
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "sendRequestCompat error", t);
        }
        return 0;
    }

    private static MessageObject newMessageObjectCompat(int account, Object msg, boolean genLayout, boolean checkMedia) {
        if (msg == null) return null;
        try {
            for (java.lang.reflect.Constructor<?> c : MessageObject.class.getConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length == 4 && pt[0] == int.class && pt[1].isInstance(msg)
                        && pt[2] == boolean.class && pt[3] == boolean.class) {
                    return (MessageObject) c.newInstance(Integer.valueOf(account), msg, Boolean.valueOf(genLayout), Boolean.valueOf(checkMedia));
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Object closestPhotoSizeCompat(ArrayList<?> list, int size) {
        if (list == null || list.isEmpty()) return null;
        try {
            for (Method m : FileLoader.class.getMethods()) {
                if ("getClosestPhotoSizeWithSize".equals(m.getName())
                        && m.getParameterTypes().length == 2 && m.getParameterTypes()[1] == int.class) {
                    return m.invoke(null, list, Integer.valueOf(size));
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static ImageLocation imageLocForObjCompat(Object size, Object parent) {
        if (size == null) return null;
        try {
            for (Method m : ImageLocation.class.getMethods()) {
                if ("getForObject".equals(m.getName()) && m.getParameterTypes().length == 2
                        && m.getParameterTypes()[0].isInstance(size)) {
                    return (ImageLocation) m.invoke(null, size, parent);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void setAvatarInfoCompat(AvatarDrawable ad, Object chat) {
        if (ad == null || chat == null) return;
        try {
            for (Method m : ad.getClass().getMethods()) {
                if ("setInfo".equals(m.getName()) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0].isInstance(chat)) {
                    m.invoke(ad, chat);
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static boolean isChatSupported(Object chat) {
        if (chat == null || !chatIsChannelCompat(chat)) return false;
        if (!getBoolField(chat, "megagroup")) return cfgEnableChannels;
        return cfgEnableGroups;
    }

    private static void openPluginSettingsScreen() {
        try {
            Class<?> cls = Class.forName("com.exteragram.messenger.plugins.PluginsController");
            Method m = cls.getMethod("openPluginSettings", String.class);
            m.invoke(null, "spy_stats");
        } catch (Throwable t) {
            Log.e(TAG, "openPluginSettingsScreen error", t);
        }
    }

    private static void rescheduleBgSnapshots() {
        bgHandler.removeCallbacks(bgSnapshotRunnable);
        if (!cfgEnabled || !cfgBgTracking) return;
        if (bgTickRunning) return;
        long delayMs = 2000L;
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                long lastTick = sp.getLong("last_bg_tick_ms", 0L);
                long elapsed = System.currentTimeMillis() - lastTick;
                if (lastTick > 0L && elapsed >= 0L && elapsed < cfgBgSnapshotIntervalMs) {
                    delayMs = cfgBgSnapshotIntervalMs - elapsed;
                }
            }
        } catch (Throwable ignore) {}
        bgHandler.postDelayed(bgSnapshotRunnable, Math.max(2000L, delayMs));
    }

    private static void markBgTickCompleted() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong("last_bg_tick_ms", System.currentTimeMillis())
                    .apply();
            }
        } catch (Throwable ignore) {}
    }

    private static void runBgSnapshotTick() {
        if (bgTickRunning || !cfgEnabled || !cfgBgTracking) {
            rescheduleBgSnapshots();
            return;
        }
        try {
            final int account = UserConfig.selectedAccount;
            ArrayList<?> dialogs = MessagesController.getInstance(account).getAllDialogs();
            final List<Long> channelIds = new ArrayList<>();
            if (dialogs != null) {
                for (Object d : dialogs) {
                    if (d == null) continue;
                    long did = getLongField(d, "id", 0L);
                    if (did >= 0) continue;
                    long cid = -did;
                    Object chat = getChatCompat(MessagesController.getInstance(account), cid);
                    if (!isChatSupported(chat)) continue;
                    if (!isChannelAllowed(cid)) continue;
                    channelIds.add(cid);
                }
            }
            if (channelIds.isEmpty()) {
                rescheduleBgSnapshots();
                return;
            }
            bgTickRunning = true;
            fetchBgSnapshotNext(account, channelIds, 0);
        } catch (Throwable t) {
            bgTickRunning = false;
            Log.e(TAG, "runBgSnapshotTick error", t);
            rescheduleBgSnapshots();
        }
    }

    private static void fetchBgSnapshotNext(final int account, final List<Long> ids, final int index) {
        if (!cfgEnabled || !cfgBgTracking || index >= ids.size()) {
            bgTickRunning = false;
            if (index >= ids.size() && index > 0) {
                markBgTickCompleted();
            }
            rescheduleBgSnapshots();
            return;
        }
        final long cid = ids.get(index);
        try {
            Object inputChannel = getInputChannelCompat(MessagesController.getInstance(account), cid);
            if (inputChannel == null) {
                bgHandler.postDelayed(() -> fetchBgSnapshotNext(account, ids, index + 1), 200L);
                return;
            }
            ClassLoader cl = TLRPC.class.getClassLoader();
            Object reqFull = newTlCompat("org.telegram.tlgen.TLMethod_channels_getFullChannel", "org.telegram.tgnet.TLRPC$TL_channels_getFullChannel");
            setObjField(reqFull, "channel", inputChannel);
            RequestDelegate del = (RequestDelegate) Proxy.newProxyInstance(
                RequestDelegate.class.getClassLoader(),
                new Class<?>[] { RequestDelegate.class },
                (proxy, method, args) -> {
                    if ("run".equals(method.getName()) && args != null && args.length >= 2) {
                        Object resp = args[0];
                        if (resp != null && resp.getClass().getName().endsWith("$TL_messages_chatFull")) {
                            int pc = getIntField(getObjField(resp, "full_chat"), "participants_count", 0);
                            if (pc > 0) {
                                final int count = pc;
                                IO_EXEC.execute(() -> {
                                    ChannelStore s = loadStore(account, cid);
                                    if (s.addSnapshot(System.currentTimeMillis() / 1000L, count)) {
                                        saveStore(account, cid, s);
                                    }
                                });
                            }
                        }
                        bgHandler.postDelayed(() -> fetchBgSnapshotNext(account, ids, index + 1), BG_SNAPSHOT_CHANNEL_DELAY_MS);
                    }
                    return null;
                }
            );
            sendRequestCompat(account, reqFull, del);
        } catch (Throwable t) {
            Log.e(TAG, "fetchBgSnapshotNext error", t);
            bgHandler.postDelayed(() -> fetchBgSnapshotNext(account, ids, index + 1), BG_SNAPSHOT_CHANNEL_DELAY_MS);
        }
    }

    private static boolean isChannelAllowed(long chatId) {
        if (chatId <= 0) return false;
        Set<Long> ids = cfgTargetIds;
        if (cfgTargetMode == 1) {
            return ids.contains(chatId);
        }
        return !ids.contains(chatId);
    }

    private static void saveTargetIds(Set<Long> ids) {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) return;
            StringBuilder sb = new StringBuilder();
            for (Long id : ids) {
                if (id == null || id <= 0) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("target_channel_ids", sb.toString())
                .apply();
            cfgTargetIds = new HashSet<>(ids);
        } catch (Throwable t) {
            Log.e(TAG, "saveTargetIds failed", t);
        }
    }

    public static String pyGetTargetCount() {
        return String.valueOf(cfgTargetIds.size());
    }

    public static String pyGetScanStatus() {
        if (!scanAllRunning) return "idle";
        return "running:" + scanAllDone + ":" + scanAllTotal;
    }

    public static void pyOpenChannelPicker() {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BaseFragment last = LaunchActivity.getLastFragment();
                if (last == null) return;
                last.presentFragment(new ChannelPickerActivity(UserConfig.selectedAccount));
            } catch (Throwable t) {
                Log.e(TAG, "pyOpenChannelPicker failed", t);
            }
        });
    }

    private static void updateScanDialogUI() {
        AndroidUtilities.runOnUIThread(() -> {
            if (activeScanDialog == null) return;
            try {
                int total = Math.max(1, scanAllTotal);
                int done = Math.min(scanAllDone, total);
                int pct = Math.round(done * 100f / total);
                if (activeScanCounter != null) {
                    activeScanCounter.setText(done + " / " + total + " (" + pct + "%)");
                }
                if (activeScanTitle != null) {
                    activeScanTitle.setText(!TextUtils.isEmpty(scanAllCurrentTitle)
                        ? scanAllCurrentTitle
                        : tr("Подготовка...", "Preparing..."));
                }
                if (activeScanPosts != null) {
                    activeScanPosts.setText(tr("Загружено постов: ", "Posts loaded: ") + scanAllCurrentPosts);
                }
                if (activeScanBar != null) {
                    activeScanBar.setMax(total);
                    activeScanBar.setProgress(done);
                }
            } catch (Throwable ignore) {}
        });
    }

    private static void showScanProgressDialog() {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BaseFragment last = LaunchActivity.getLastFragment();
                Context ctx = last != null ? last.getParentActivity() : null;
                if (ctx == null) return;

                if (activeScanDialog != null && activeScanDialog.isShowing()) {
                    updateScanDialogUI();
                    return;
                }

                LinearLayout box = new LinearLayout(ctx);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(6));

                activeScanTitle = new TextView(ctx);
                activeScanTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                activeScanTitle.setTypeface(AndroidUtilities.bold());
                activeScanTitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                activeScanTitle.setSingleLine(true);
                activeScanTitle.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(activeScanTitle, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

                activeScanCounter = new TextView(ctx);
                activeScanCounter.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                activeScanCounter.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
                box.addView(activeScanCounter, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));

                activeScanPosts = new TextView(ctx);
                activeScanPosts.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                activeScanPosts.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
                box.addView(activeScanPosts, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

                activeScanBar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
                activeScanBar.setMax(Math.max(1, scanAllTotal));
                activeScanBar.setProgress(scanAllDone);
                box.addView(activeScanBar, LayoutHelper.createLinear(-1, 6));

                AlertDialog.Builder b = new AlertDialog.Builder(ctx);
                b.setTitle(tr("Сканирование каналов", "Scanning channels"));
                b.setView(box);
                b.setPositiveButton(tr("Свернуть", "Minimize"), (d, w) -> {
                    // keep scanning in background
                });
                b.setNegativeButton(tr("Отмена", "Cancel"), (d, w) -> scanAllCancel = true);
                AlertDialog dlg = b.create();
                dlg.setOnDismissListener(d -> {
                    if (activeScanDialog == dlg) {
                        activeScanDialog = null;
                        activeScanCounter = null;
                        activeScanTitle = null;
                        activeScanPosts = null;
                        activeScanBar = null;
                    }
                });
                activeScanDialog = dlg;
                dlg.show();
                updateScanDialogUI();
            } catch (Throwable t) {
                Log.e(TAG, "showScanProgressDialog error", t);
            }
        });
    }

    public static void pyStartScanAll() {
        AndroidUtilities.runOnUIThread(() -> {
            if (scanAllRunning) {
                showScanProgressDialog();
                return;
            }
            try {
                final int account = UserConfig.selectedAccount;
                ArrayList<?> dialogs = MessagesController.getInstance(account).getAllDialogs();
                final List<Long> channelIds = new ArrayList<>();
                if (dialogs != null) {
                    for (Object d : dialogs) {
                        if (d == null) continue;
                        long did = getLongField(d, "id", 0L);
                        if (did >= 0) continue;
                        long cid = -did;
                    Object chat = getChatCompat(MessagesController.getInstance(account), cid);
                    if (!isChatSupported(chat)) continue;
                    if (!isChannelAllowed(cid)) continue;
                    channelIds.add(cid);
                    }
                }
                if (channelIds.isEmpty()) {
                    BaseFragment last = LaunchActivity.getLastFragment();
                    Context ctx = last != null ? last.getParentActivity() : null;
                    if (ctx != null) {
                        AlertDialog.Builder b = new AlertDialog.Builder(ctx);
                        b.setTitle(tr("Сканирование каналов", "Scanning channels"));
                        b.setMessage(tr("Нет подходящих каналов для сканирования.", "No matching channels to scan."));
                        b.setPositiveButton("OK", null);
                        b.create().show();
                    }
                    return;
                }

                scanAllRunning = true;
                scanAllCancel = false;
                scanAllDone = 0;
                scanAllTotal = channelIds.size();
                scanAllCurrentTitle = "";
                scanAllCurrentPosts = 0;

                showScanProgressDialog();
                scanNextChannel(account, channelIds, 0);
            } catch (Throwable t) {
                scanAllRunning = false;
                Log.e(TAG, "pyStartScanAll failed", t);
            }
        });
    }

    private static void scanNextChannel(final int account, final List<Long> ids, final int index) {
        if (scanAllCancel || index >= ids.size()) {
            final int finishedCount = index;
            final boolean cancelled = scanAllCancel;
            scanAllRunning = false;
            scanAllDone = finishedCount;
            AndroidUtilities.runOnUIThread(() -> {
                if (activeScanDialog != null) {
                    try { activeScanDialog.dismiss(); } catch (Throwable ignore) {}
                }
                try {
                    BaseFragment last = LaunchActivity.getLastFragment();
                    Context ctx = last != null ? last.getParentActivity() : null;
                    if (ctx != null) {
                        AlertDialog.Builder b = new AlertDialog.Builder(ctx);
                        b.setTitle(cancelled
                            ? tr("Сканирование отменено", "Scan cancelled")
                            : tr("Сканирование завершено", "Scan completed"));
                        b.setMessage(tr("Обработано каналов: ", "Channels processed: ") + finishedCount + " / " + ids.size());
                        b.setPositiveButton("OK", null);
                        b.create().show();
                    }
                } catch (Throwable ignore) {}
            });
            return;
        }
        final long cid = ids.get(index);
        scanAllDone = index;
        scanAllCurrentPosts = 0;
        Object chatObj = getChatCompat(MessagesController.getInstance(account), cid);
        scanAllCurrentTitle = chatObj != null ? getStrField(chatObj, "title") : ("#" + cid);
        updateScanDialogUI();
        try {
            Object inputChannel = getInputChannelCompat(MessagesController.getInstance(account), cid);
            Object inputPeer = getInputPeerCompat(MessagesController.getInstance(account), -cid);
            if (inputChannel == null || inputPeer == null) {
                AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 100L);
                return;
            }
            final int[] live = new int[] { 0 };
            if (chatObj != null) live[0] = getIntField(chatObj, "participants_count", 0);

            ClassLoader cl = TLRPC.class.getClassLoader();
            Object reqFull = newTlCompat("org.telegram.tlgen.TLMethod_channels_getFullChannel", "org.telegram.tgnet.TLRPC$TL_channels_getFullChannel");
            setObjField(reqFull, "channel", inputChannel);
            RequestDelegate del = (RequestDelegate) Proxy.newProxyInstance(
                RequestDelegate.class.getClassLoader(),
                new Class<?>[] { RequestDelegate.class },
                (proxy, method, args) -> {
                    if ("run".equals(method.getName()) && args != null && args.length >= 2) {
                        Object resp = args[0];
                        if (resp != null && resp.getClass().getName().endsWith("$TL_messages_chatFull")) {
                            int pc = getIntField(getObjField(resp, "full_chat"), "participants_count", 0);
                            if (pc > 0) live[0] = pc;
                        }
                        if (scanAllCancel) {
                            scanNextChannel(account, ids, index);
                            return null;
                        }
                        ChannelStore existing = loadStore(account, cid);
                        Object ch = getChatCompat(MessagesController.getInstance(account), cid);
                        if (ch != null && getBoolField(ch, "megagroup")) {
                            int days = existing.dailyMsgCounts.isEmpty() ? cfgGroupFirstDays : cfgGroupMonitorDays;
                            fetchGroupDailyCountsScan(account, cid, inputPeer, days, 0, live[0], new int[days + 1], ids, index);
                        } else if (existing.postsById.isEmpty()) {
                            fetchScanHistory(account, cid, inputPeer, 0, cfgFirstScanLimit, 0L, live[0], new ArrayList<PostRecord>(), ids, index);
                        } else {
                            long cutoff = cfgActivePostsDays > 0 ? (System.currentTimeMillis() / 1000L) - (cfgActivePostsDays * 86400L) : 0L;
                            fetchScanHistory(account, cid, inputPeer, 0, 0, cutoff, live[0], new ArrayList<PostRecord>(), ids, index);
                        }
                    }
                    return null;
                }
            );
            sendRequestCompat(account, reqFull, del);
        } catch (Throwable t) {
            Log.e(TAG, "scanNextChannel error", t);
            AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 300L);
        }
    }

    private static TLObject buildHistoryAtDateRequest(Object peer, int offsetDate) throws Exception {
        ClassLoader cl = TLRPC.class.getClassLoader();
        Object req = newTlCompat("org.telegram.tlgen.TLMethod_messages_getHistory", "org.telegram.tgnet.TLRPC$TL_messages_getHistory");
        setObjField(req, "peer", peer);
        setIntField(req, "offset_date", offsetDate);
        setIntField(req, "limit", 1);
        return (TLObject) req;
    }

    private static int extractFirstMsgId(Object resp) {
        if (resp == null) return -1;
        Object msgsObj = getObjField(resp, "messages");
        if (!(msgsObj instanceof List)) return -1;
        List<?> list = (List<?>) msgsObj;
        if (list.isEmpty()) return 0;
        Object first = list.get(0);
        return getIntField(first, "id", 0);
    }

    private static long startOfLocalDaySec(long timeSec) {
        return startOfLocalDayMs(timeSec) / 1000L;
    }

    // Fetch (totalDays + 1) midnight boundaries via getHistory(offset_date, limit=1).
    // For supergroups, message IDs are monotonic per channel, so boundary[i] - boundary[i+1]
    // gives the daily message volume in ~1 tiny request per day without scanning history.
    private static void fetchGroupDailyCountsScan(
            final int account, final long cid, final Object peer,
            final int totalDays, final int step, final int liveFollowers,
            final int[] boundaryIds, final List<Long> ids, final int index) {
        if (scanAllCancel) {
            scanNextChannel(account, ids, index);
            return;
        }
        final int needed = totalDays + 1;
        if (step >= needed) {
            final long todayStart = startOfLocalDaySec(System.currentTimeMillis() / 1000L);
            final Map<Long, Integer> daily = new HashMap<>();
            for (int d = 0; d < totalDays; d++) {
                int hi = boundaryIds[d];
                int lo = boundaryIds[d + 1];
                if (hi >= 0 && lo >= 0 && hi >= lo) {
                    long daySec = todayStart - (d * 86400L);
                    daily.put(daySec, hi - lo);
                }
            }
            IO_EXEC.execute(() -> {
                ChannelStore s = loadStore(account, cid);
                s.dailyMsgCounts.putAll(daily);
                if (liveFollowers > 0) s.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers);
                s.lastSyncMs = System.currentTimeMillis();
                saveStore(account, cid, s);
                AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 300L);
            });
            return;
        }
        try {
            final long todayStart = startOfLocalDaySec(System.currentTimeMillis() / 1000L);
            final int queryDate = step == 0
                ? (int) (System.currentTimeMillis() / 1000L + 60L)
                : (int) (todayStart - ((step - 1) * 86400L));
            TLObject req = buildHistoryAtDateRequest(peer, queryDate);
            RequestDelegate del = (RequestDelegate) Proxy.newProxyInstance(
                RequestDelegate.class.getClassLoader(),
                new Class<?>[] { RequestDelegate.class },
                (proxy, method, args) -> {
                    if (!"run".equals(method.getName()) || args == null || args.length < 2) return null;
                    Object resp = args[0];
                    Object err = args[1];
                    boundaryIds[step] = (err == null) ? extractFirstMsgId(resp) : -1;
                    scanAllCurrentPosts = Math.min(totalDays, step);
                    updateScanDialogUI();
                    AndroidUtilities.runOnUIThread(
                        () -> fetchGroupDailyCountsScan(account, cid, peer, totalDays, step + 1, liveFollowers, boundaryIds, ids, index),
                        100L
                    );
                    return null;
                }
            );
            sendRequestCompat(account, req, del);
        } catch (Throwable t) {
            Log.e(TAG, "fetchGroupDailyCountsScan error", t);
            AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 250L);
        }
    }

    private static void fetchScanHistory(
            final int account, final long cid, final Object peer, final int offsetId,
            final int target, final long cutoffSec, final int liveFollowers, final List<PostRecord> acc,
            final List<Long> ids, final int index) {
        if (scanAllCancel) {
            scanNextChannel(account, ids, index);
            return;
        }
        try {
            final boolean fetchAll = target <= 0;
            final int limit = fetchAll ? BATCH_SIZE : Math.min(BATCH_SIZE, Math.max(1, target - acc.size()));
            ClassLoader cl = TLRPC.class.getClassLoader();
            Object req = newTlCompat("org.telegram.tlgen.TLMethod_messages_getHistory", "org.telegram.tgnet.TLRPC$TL_messages_getHistory");
            setObjField(req, "peer", peer);
            setIntField(req, "offset_id", offsetId);
            setIntField(req, "limit", limit);
            RequestDelegate del = (RequestDelegate) Proxy.newProxyInstance(
                RequestDelegate.class.getClassLoader(),
                new Class<?>[] { RequestDelegate.class },
                (proxy, method, args) -> {
                    if (!"run".equals(method.getName()) || args == null || args.length < 2) return null;
                    Object resp = args[0];
                    Object err = args[1];
                    int minId = Integer.MAX_VALUE;
                    int count = 0;
                    boolean hitCutoff = false;
                    if (err == null && resp != null) {
                        Object msgsObj = getObjField(resp, "messages");
                        if (msgsObj instanceof List) {
                            List<?> messages = (List<?>) msgsObj;
                            count = messages.size();
                            for (Object msg : messages) {
                                if (msg == null) continue;
                                int id = getIntField(msg, "id", 0);
                                if (id > 0 && id < minId) minId = id;
                                if (msg.getClass().getName().endsWith("$TL_messageService")) continue;
                                int dSec = getIntField(msg, "date", 0);
                                if (cutoffSec > 0 && dSec > 0 && dSec < cutoffSec) {
                                    hitCutoff = true;
                                    continue;
                                }
                                PostRecord rec = new PostRecord();
                                rec.id = id;
                                rec.dateSec = dSec;
                                rec.views = Math.max(0, getIntField(msg, "views", 0));
                                rec.forwards = Math.max(0, getIntField(msg, "forwards", 0));
                                rec.groupedId = getLongField(msg, "grouped_id", 0L);
                                rec.text = makeSnippet(msg);
                                rec.mediaKind = extractMediaKind(msg);
                                Object resultsObj = getObjField(getObjField(msg, "reactions"), "results");
                                if (resultsObj instanceof List) {
                                    int total = 0;
                                    for (Object rc : (List<?>) resultsObj) {
                                        if (rc == null) continue;
                                        int cnt = getIntField(rc, "count", 0);
                                        if (cnt <= 0) continue;
                                        total += cnt;
                                        String key = extractReactionKey(getObjField(rc, "reaction"));
                                        if (key != null) {
                                            rec.reactions.put(key, (rec.reactions.containsKey(key) ? rec.reactions.get(key) : 0) + cnt);
                                        }
                                    }
                                    rec.reactionsTotal = total;
                                }
                                acc.add(rec);
                            }
                        }
                    }
                    scanAllCurrentPosts = acc.size();
                    updateScanDialogUI();
                    boolean done = err != null || count == 0 || hitCutoff || (!fetchAll && acc.size() >= target) || count < limit || minId <= 1 || minId == offsetId;
                    if (done) {
                        IO_EXEC.execute(() -> {
                            ChannelStore s = loadStore(account, cid);
                            for (PostRecord p : acc) s.postsById.put(p.id, p);
                            s.trimPosts();
                            if (liveFollowers > 0) s.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers);
                            s.lastSyncMs = System.currentTimeMillis();
                            saveStore(account, cid, s);
                            AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 350L);
                        });
                    } else {
                        final int nextOffset = minId;
                        AndroidUtilities.runOnUIThread(() -> fetchScanHistory(account, cid, peer, nextOffset, target, cutoffSec, liveFollowers, acc, ids, index), 200L);
                    }
                    return null;
                }
            );
            sendRequestCompat(account, req, del);
        } catch (Throwable t) {
            Log.e(TAG, "fetchScanHistory error", t);
            AndroidUtilities.runOnUIThread(() -> scanNextChannel(account, ids, index + 1), 300L);
        }
    }

    // ==================== Native Channels & Groups Picker ====================

    public static class ChannelPickerActivity extends BaseFragment {
        private static final int ACTION_DONE = 1;
        private static final int ACTION_SEARCH = 2;

        private final int account;
        private final List<Object> allChats = new ArrayList<>();
        private final List<Object> filteredChats = new ArrayList<>();
        private final Set<Long> selectedIds = new HashSet<>(cfgTargetIds);
        private PickerAdapter adapter;
        private String query = "";

        public ChannelPickerActivity(int account) {
            this.account = account;
            this.currentAccount = account;
        }

        @Override
        public View createView(Context context) {
            allChats.clear();
            ArrayList<?> dialogs = MessagesController.getInstance(account).getAllDialogs();
            Set<Long> seen = new HashSet<>();
            if (dialogs != null) {
                for (Object d : dialogs) {
                    if (d == null) continue;
                    long did = getLongField(d, "id", 0L);
                    if (did >= 0) continue; // exclude private chats & bots!
                    long cid = -did;
                    if (!seen.add(cid)) continue;
                    Object chat = getChatCompat(MessagesController.getInstance(account), cid);
                    if (chat != null) {
                        allChats.add(chat);
                    }
                }
            }
            Collections.sort(allChats, new Comparator<Object>() {
                @Override
                public int compare(Object a, Object b) {
                    long idA = getLongField(a, "id", 0L);
                    long idB = getLongField(b, "id", 0L);
                    boolean selA = selectedIds.contains(idA);
                    boolean selB = selectedIds.contains(idB);
                    if (selA != selB) return selA ? -1 : 1;
                    boolean scA = isChannelScanned(account, idA);
                    boolean scB = isChannelScanned(account, idB);
                    if (scA != scB) return scA ? -1 : 1;
                    int pcA = getIntField(a, "participants_count", 0);
                    int pcB = getIntField(b, "participants_count", 0);
                    return Integer.compare(pcB, pcA);
                }
            });
            applyFilter();

            actionBar.setBackButtonImage(resId("ic_ab_back", "drawable"));
            actionBar.setAllowOverlayTitle(true);
            actionBar.setTitle(tr("Каналы и группы", "Channels & groups"));
            actionBar.setSubtitle(tr("Выбрано: ", "Selected: ") + selectedIds.size());
            ActionBarMenu menu = actionBar.createMenu();
            ActionBarMenuItem searchItem = menu.addItem(ACTION_SEARCH, resId("ic_ab_search", "drawable")).setIsSearchField(true);
            searchItem.setSearchFieldHint(tr("Поиск...", "Search..."));
            searchItem.setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                @Override
                public void onTextChanged(EditText editText) {
                    query = editText != null ? editText.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
                    applyFilter();
                    if (adapter != null) adapter.notifyDataSetChanged();
                }

                @Override
                public void onSearchCollapse() {
                    query = "";
                    applyFilter();
                    if (adapter != null) adapter.notifyDataSetChanged();
                }
            });
            menu.addItem(ACTION_DONE, resId("ic_ab_done", "drawable"));
            actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == ACTION_DONE) {
                        saveTargetIds(selectedIds);
                        finishFragment();
                    }
                }
            });

            FrameLayout root = new FrameLayout(context);
            root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

            int bgCard = Theme.getColor(Theme.key_windowBackgroundWhite);
            FrameLayout card = new FrameLayout(context);
            applyCardStyle(card, 16);

            RecyclerListView list = new RecyclerListView(context);
            list.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
            list.setBackgroundColor(bgCard);
            list.setClipToPadding(false);
            adapter = new PickerAdapter(context);
            list.setAdapter(adapter);
            list.setOnItemClickListener((view, position) -> {
                if (position < 0 || position >= filteredChats.size()) return;
                Object chat = filteredChats.get(position);
                long cid = getLongField(chat, "id", 0L);
                if (cid <= 0) return;
                boolean checked;
                if (selectedIds.contains(cid)) {
                    selectedIds.remove(cid);
                    checked = false;
                } else {
                    selectedIds.add(cid);
                    checked = true;
                }
                if (view instanceof UserCell) {
                    ((UserCell) view).setChecked(checked, true);
                }
                actionBar.setSubtitle(tr("Выбрано: ", "Selected: ") + selectedIds.size());
            });
            card.addView(list, LayoutHelper.createFrame(-1, -2));

            FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
            cardLp.leftMargin = AndroidUtilities.dp(12);
            cardLp.rightMargin = AndroidUtilities.dp(12);
            cardLp.topMargin = AndroidUtilities.dp(12);
            cardLp.bottomMargin = AndroidUtilities.dp(16);
            root.addView(card, cardLp);
            fragmentView = root;
            return fragmentView;
        }

        private void applyFilter() {
            filteredChats.clear();
            for (Object chat : allChats) {
                if (TextUtils.isEmpty(query)) {
                    filteredChats.add(chat);
                    continue;
                }
                String title = getStrField(chat, "title") != null ? getStrField(chat, "title").toLowerCase(Locale.ROOT) : "";
                String uname = getStrField(chat, "username") != null ? getStrField(chat, "username").toLowerCase(Locale.ROOT) : "";
                if (title.contains(query) || uname.contains(query)) {
                    filteredChats.add(chat);
                }
            }
        }

        private class PickerAdapter extends RecyclerListView.SelectionAdapter {
            private final Context ctx;

            PickerAdapter(Context ctx) {
                this.ctx = ctx;
            }

            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return true;
            }

            @Override
            public int getItemCount() {
                return filteredChats.size();
            }

            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                UserCell cell = new UserCell(ctx, 6, 1, false);
                cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                cell.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RecyclerListView.Holder(cell);
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                Object chat = filteredChats.get(position);
                long cid = getLongField(chat, "id", 0L);
                UserCell cell = (UserCell) holder.itemView;
                boolean isBroadcast = chatIsChannelCompat(chat) && !getBoolField(chat, "megagroup");
                int pc = getIntField(chat, "participants_count", 0);
                String status = isBroadcast ? tr("Канал", "Channel") : tr("Группа", "Group");
                if (pc > 0) {
                    status = status + " · " + AndroidUtilities.formatWholeNumber(pc, 0);
                }
                cell.setData(chat, getStrField(chat, "title") != null ? getStrField(chat, "title") : String.valueOf(cid), status, 0, position < filteredChats.size() - 1);
                cell.setChecked(selectedIds.contains(cid), false);
            }
        }
    }

    public static String pyGetCacheInfo() {
        try {
            File dir = getDataDir();
            if (dir == null || !dir.exists()) return "0:0";
            File[] files = dir.listFiles();
            if (files == null) return "0:0";
            int count = 0;
            long bytes = 0;
            for (File f : files) {
                if (f.isFile() && f.getName().endsWith(".json")) {
                    count++;
                    bytes += f.length();
                }
            }
            return count + ":" + bytes;
        } catch (Throwable t) {
            return "0:0";
        }
    }

    private static String detectLang() {
        try {
            String lang = LocaleController.getInstance().getCurrentLocale().getLanguage();
            if ("ru".equals(lang) || "be".equals(lang) || "uk".equals(lang) || "kk".equals(lang)) {
                return "ru";
            }
        } catch (Throwable ignore) {}
        return "en";
    }

    private static String tr(String ru, String en) {
        return "ru".equals(cfgLang) ? ru : en;
    }

    private static final Map<String, Integer> resIdCache = new ConcurrentHashMap<>();
    private static volatile boolean chartReflectReady = false;
    private static volatile Method mCreateViewData;
    private static volatile Constructor<?> cUniversalChartCell;
    private static volatile Method mUniversalChartCellSet;
    private static volatile Field fCvdIsEmpty;
    private static volatile Field fCvdChartData;
    private static volatile Field fCvdUseHourFormat;
    private static volatile Field fChartDataX;

    private static int resId(String name, String defType) {
        String key = defType + ":" + name;
        Integer cached = resIdCache.get(key);
        if (cached != null) return cached;
        int id = 0;
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                id = ctx.getResources().getIdentifier(name, defType, ctx.getPackageName());
            }
        } catch (Throwable ignore) {}
        resIdCache.put(key, id);
        return id;
    }

    private static String getHostString(String name, String fallback) {
        try {
            int id = resId(name, "string");
            if (id != 0) {
                String s = LocaleController.getString(id);
                if (!TextUtils.isEmpty(s)) return s;
            }
        } catch (Throwable ignore) {}
        return fallback;
    }

    private static Class<?> resolveTlClass(String primary, String fallback, ClassLoader cl) throws ClassNotFoundException {
        try {
            return Class.forName(primary, false, cl);
        } catch (ClassNotFoundException e) {
            return Class.forName(fallback, false, cl);
        }
    }

    private static void ensureChartReflection() {
        if (chartReflectReady) return;
        chartReflectReady = true;
        try {
            ClassLoader cl = StatisticActivity.class.getClassLoader();
            Class<?> cvdCls = Class.forName("org.telegram.ui.StatisticActivity$ChartViewData", false, cl);
            Class<?> uccCls = Class.forName("org.telegram.ui.StatisticActivity$UniversalChartCell", false, cl);
            Class<?> sharedUiCls = Class.forName("org.telegram.ui.Charts.BaseChartView$SharedUiComponents", false, cl);
            Class<?> statsGraphCls = resolveTlClass("org.telegram.tlgen.TLGen_StatsGraph", "org.telegram.tgnet.tl.TL_stats$StatsGraph", cl);
            Class<?> chartDataCls = Class.forName("org.telegram.ui.Charts.data.ChartData", false, cl);

            mCreateViewData = StatisticActivity.class.getDeclaredMethod("createViewData", statsGraphCls, String.class, int.class);
            mCreateViewData.setAccessible(true);

            cUniversalChartCell = uccCls.getDeclaredConstructor(Context.class, int.class, int.class, sharedUiCls, int.class);
            cUniversalChartCell.setAccessible(true);

            Class<?> callback0Cls = Class.forName("org.telegram.messenger.Utilities$Callback0Return", false, cl);
            mUniversalChartCellSet = uccCls.getDeclaredMethod("set", int.class, cvdCls, callback0Cls);
            mUniversalChartCellSet.setAccessible(true);

            fCvdIsEmpty = findField(cvdCls, "isEmpty");
            fCvdChartData = findField(cvdCls, "chartData");
            fCvdUseHourFormat = findField(cvdCls, "useHourFormat");
            fChartDataX = findField(chartDataCls, "x");
        } catch (Throwable t) {
            Log.e(TAG, "ensureChartReflection failed", t);
        }
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignore) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static void ensureProfileFields() {
        if (fChatId != null) return;
        fChatId = findField(ProfileActivity.class, "chatId");
        fTopicId = findField(ProfileActivity.class, "topicId");
        fChatInfo = findField(ProfileActivity.class, "chatInfo");
        fOtherItem = findField(ProfileActivity.class, "otherItem");
        fCurrentAccount = findField(BaseFragment.class, "currentAccount");
    }

    private static void installHooks() {
        if (hooksInstalled) return;
        hooksInstalled = true;
        try {
            Method createMenu = ProfileActivity.class.getDeclaredMethod("createActionBarMenu", boolean.class);
            createMenu.setAccessible(true);
            XposedBridge.hookMethod(createMenu, new XC_MethodHook() {
                @Override
                public void afterHookedMethod(MethodHookParam param) {
                    if (!cfgEnabled) return;
                    try {
                        handleProfileMenu((ProfileActivity) param.thisObject);
                    } catch (Throwable t) {
                        Log.e(TAG, "handleProfileMenu error", t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "installHooks failed", t);
        }
    }

    private static void handleProfileMenu(ProfileActivity profile) {
        ensureProfileFields();
        if (profile == null || fChatId == null || fOtherItem == null) return;
        try {
            long chatId = fChatId.getLong(profile);
            if (chatId <= 0) return;
            long topicId = fTopicId != null ? fTopicId.getLong(profile) : 0;
            if (topicId != 0) return;

            int account = fCurrentAccount != null ? fCurrentAccount.getInt(profile) : UserConfig.selectedAccount;
            Object chat = getChatCompat(MessagesController.getInstance(account), chatId);
            if (!isChatSupported(chat)) return;
            if (!isChannelAllowed(chatId)) return;

            Object chatInfo = fChatInfo != null ? fChatInfo.get(profile) : null;
            if (chatInfo == null) {
                chatInfo = getChatFullCompat(MessagesController.getInstance(account), chatId);
            }

            if (cfgBgTracking && chatInfo != null) {
                int pCount = getIntField(chatInfo, "participants_count", 0);
                if (pCount > 0) recordPassiveSnapshot(account, chatId, pCount);
            }

            boolean canViewNativeStats = chatInfo != null && getBoolField(chatInfo, "can_view_stats", false);

            ActionBarMenuItem otherItem = (ActionBarMenuItem) fOtherItem.get(profile);
            if (otherItem == null) return;

            if (!otherItem.hasSubItem(SPY_STATS_MENU_ID)) {
                String label = canViewNativeStats
                        ? tr("Статистика (Spy)", "Statistics (Spy)")
                        : getHostString("Statistics", tr("Статистика", "Statistics"));
                otherItem.addSubItem(SPY_STATS_MENU_ID, resId("msg_stats", "drawable"), label);
            }

            ActionBar ab = profile.getActionBar();
            if (ab != null) {
                Object listener = ab.getActionBarMenuOnItemClick();
                if (listener != null) {
                    clickToProfile.put(listener, new WeakReference<>(profile));
                    hookClickListenerOnce(listener.getClass());
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "handleProfileMenu inner error", t);
        }
    }

    private static void hookClickListenerOnce(Class<?> cls) {
        if (!hookedClickClasses.add(cls)) return;
        try {
            Method onClick = cls.getDeclaredMethod("onItemClick", int.class);
            onClick.setAccessible(true);
            XposedBridge.hookMethod(onClick, new XC_MethodHook() {
                @Override
                public void beforeHookedMethod(MethodHookParam param) {
                    int id = (Integer) param.args[0];
                    if (id != SPY_STATS_MENU_ID) return;
                    WeakReference<ProfileActivity> ref = clickToProfile.get(param.thisObject);
                    ProfileActivity profile = ref != null ? ref.get() : null;
                    if (profile == null) return;
                    try {
                        ensureProfileFields();
                        long chatId = fChatId.getLong(profile);
                        int account = fCurrentAccount != null ? fCurrentAccount.getInt(profile) : UserConfig.selectedAccount;
                        if (chatId > 0) {
                            param.setResult(null);
                            profile.presentFragment(new SpyStatisticActivity(chatId, account));
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "open SpyStatisticActivity error", t);
                    }
                }
            });
        } catch (Throwable t) {
            hookedClickClasses.remove(cls);
            Log.e(TAG, "hookClickListenerOnce error", t);
        }
    }

    private static void recordPassiveSnapshot(int account, long chatId, int followers) {
        if (followers <= 0) return;
        String key = account + "_" + chatId;
        long now = System.currentTimeMillis();
        Long prev = lastPassiveSnapMs.get(key);
        if (prev != null && (now - prev) < PASSIVE_SNAPSHOT_COOLDOWN_MS) return;
        lastPassiveSnapMs.put(key, now);
        IO_EXEC.execute(() -> {
            ChannelStore store = loadStore(account, chatId);
            if (store.addSnapshot(now / 1000L, followers)) {
                saveStore(account, chatId, store);
            }
        });
    }

    // ==================== Storage ====================

    private static File getDataDir() {
        File base = ApplicationLoader.getFilesDirFixed();
        if (base == null) return null;
        File dir = new File(base, "spy_stats");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File getChannelFile(int account, long chatId) {
        File dir = getDataDir();
        if (dir == null) return null;
        return new File(dir, "a" + account + "_c" + chatId + ".json");
    }

    private static boolean isChannelScanned(int account, long chatId) {
        if (storeCache.containsKey(account + "_" + chatId)) {
            ChannelStore cs = storeCache.get(account + "_" + chatId);
            if (cs != null && !cs.postsById.isEmpty()) return true;
        }
        File f = getChannelFile(account, chatId);
        return f != null && f.exists() && f.length() > 32;
    }

    private static class Snapshot {
        long timeSec;
        int followers;
        int joined;
        int left;
        boolean hasDelta;

        Snapshot(long timeSec, int followers) {
            this.timeSec = timeSec;
            this.followers = followers;
        }

        Snapshot(long timeSec, int followers, int joined, int left, boolean hasDelta) {
            this.timeSec = timeSec;
            this.followers = followers;
            this.joined = joined;
            this.left = left;
            this.hasDelta = hasDelta;
        }
    }

    private static class PostRecord {
        int id;
        long dateSec;
        int views;
        int forwards;
        int reactionsTotal;
        String text;
        String mediaKind; // "photo", "video", "media", "poll", or ""
        Map<String, Integer> reactions = new LinkedHashMap<>();
        long groupedId;
    }

    private static class ChannelStore {
        long lastSyncMs;
        final List<Snapshot> snapshots = new ArrayList<>();
        final Map<Integer, PostRecord> postsById = new HashMap<>();
        final Map<Long, Integer> dailyMsgCounts = new HashMap<>();

        boolean addSnapshot(long timeSec, int followers) {
            if (followers <= 0) return false;
            long dayBucket = startOfDayUtcSec(timeSec);
            if (!snapshots.isEmpty()) {
                Snapshot last = snapshots.get(snapshots.size() - 1);
                long lastDay = startOfDayUtcSec(last.timeSec);
                int diff = followers - last.followers;
                if (lastDay == dayBucket) {
                    if (diff == 0) return false;
                    if (diff > 0) {
                        last.joined += diff;
                    } else {
                        last.left += (-diff);
                    }
                    last.hasDelta = true;
                    last.timeSec = timeSec;
                    last.followers = followers;
                    return true;
                } else {
                    int j = diff > 0 ? diff : 0;
                    int l = diff < 0 ? -diff : 0;
                    snapshots.add(new Snapshot(timeSec, followers, j, l, true));
                    if (snapshots.size() > MAX_SNAPSHOTS) {
                        snapshots.remove(0);
                    }
                    return true;
                }
            }
            snapshots.add(new Snapshot(timeSec, followers, 0, 0, true));
            return true;
        }

        List<PostRecord> getSortedPosts() {
            List<PostRecord> list = new ArrayList<>(postsById.values());
            Collections.sort(list, new Comparator<PostRecord>() {
                @Override
                public int compare(PostRecord a, PostRecord b) {
                    return Integer.compare(b.id, a.id);
                }
            });
            return list;
        }

        void trimPosts() {
            if (postsById.size() <= MAX_STORED_POSTS) return;
            List<PostRecord> sorted = getSortedPosts();
            postsById.clear();
            for (int i = 0; i < MAX_STORED_POSTS && i < sorted.size(); i++) {
                PostRecord p = sorted.get(i);
                postsById.put(p.id, p);
            }
        }
    }

    private static ChannelStore loadStore(int account, long chatId) {
        String ckey = account + "_" + chatId;
        ChannelStore cached = storeCache.get(ckey);
        if (cached != null) return cached;
        ChannelStore store = new ChannelStore();
        File f = getChannelFile(account, chatId);
        if (f == null || !f.exists()) return store;
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            JSONObject obj = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            store.lastSyncMs = obj.optLong("last_sync_ms", 0);

            JSONArray snaps = obj.optJSONArray("snapshots");
            if (snaps != null) {
                for (int i = 0; i < snaps.length(); i++) {
                    JSONObject s = snaps.optJSONObject(i);
                    if (s == null) continue;
                    boolean hasD = s.has("j") || s.has("l");
                    store.snapshots.add(new Snapshot(
                        s.optLong("t"),
                        s.optInt("n"),
                        s.optInt("j", 0),
                        s.optInt("l", 0),
                        hasD
                    ));
                }
            }

            JSONArray posts = obj.optJSONArray("posts");
            if (posts != null) {
                for (int i = 0; i < posts.length(); i++) {
                    JSONObject p = posts.optJSONObject(i);
                    if (p == null) continue;
                    PostRecord r = new PostRecord();
                    r.id = p.optInt("id");
                    r.dateSec = p.optLong("d");
                    r.views = p.optInt("v");
                    r.forwards = p.optInt("f");
                    r.reactionsTotal = p.optInt("r");
                    r.text = p.optString("t", "");
                    r.mediaKind = p.optString("mk", "");
                    r.groupedId = p.optLong("g", 0);
                    JSONObject rx = p.optJSONObject("rx");
                    if (rx != null) {
                        Iterator<String> keys = rx.keys();
                        while (keys.hasNext()) {
                            String k = keys.next();
                            r.reactions.put(k, rx.optInt(k, 0));
                        }
                    }
                    if (r.id > 0) {
                        store.postsById.put(r.id, r);
                    }
                }
            }

            JSONObject dmc = obj.optJSONObject("dmc");
            if (dmc != null) {
                Iterator<String> keys = dmc.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    try {
                        long daySec = Long.parseLong(k);
                        store.dailyMsgCounts.put(daySec, dmc.optInt(k, 0));
                    } catch (Throwable ignore) {}
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "loadStore error", t);
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignore) {}
            }
        }
        if (!store.postsById.isEmpty() || !store.snapshots.isEmpty() || !store.dailyMsgCounts.isEmpty()) {
            storeCache.put(ckey, store);
        }
        return store;
    }

    private static void saveStore(int account, long chatId, ChannelStore store) {
        storeCache.put(account + "_" + chatId, store);
        File f = getChannelFile(account, chatId);
        if (f == null) return;
        FileOutputStream fos = null;
        try {
            JSONObject obj = new JSONObject();
            obj.put("last_sync_ms", store.lastSyncMs);

            JSONArray snaps = new JSONArray();
            for (Snapshot s : store.snapshots) {
                JSONObject o = new JSONObject();
                o.put("t", s.timeSec);
                o.put("n", s.followers);
                if (s.hasDelta || s.joined > 0 || s.left > 0) {
                    o.put("j", s.joined);
                    o.put("l", s.left);
                }
                snaps.put(o);
            }
            obj.put("snapshots", snaps);

            JSONArray posts = new JSONArray();
            List<PostRecord> sorted = store.getSortedPosts();
            int lim = Math.min(sorted.size(), MAX_STORED_POSTS);
            for (int i = 0; i < lim; i++) {
                PostRecord p = sorted.get(i);
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("d", p.dateSec);
                o.put("v", p.views);
                o.put("f", p.forwards);
                o.put("r", p.reactionsTotal);
                if (!TextUtils.isEmpty(p.text)) o.put("t", p.text);
                if (!TextUtils.isEmpty(p.mediaKind)) o.put("mk", p.mediaKind);
                if (p.groupedId != 0) o.put("g", p.groupedId);
                if (!p.reactions.isEmpty()) {
                    JSONObject rx = new JSONObject();
                    for (Map.Entry<String, Integer> e : p.reactions.entrySet()) {
                        rx.put(e.getKey(), e.getValue());
                    }
                    o.put("rx", rx);
                }
                posts.put(o);
            }
            obj.put("posts", posts);

            if (!store.dailyMsgCounts.isEmpty()) {
                JSONObject dmc = new JSONObject();
                for (Map.Entry<Long, Integer> e : store.dailyMsgCounts.entrySet()) {
                    dmc.put(String.valueOf(e.getKey()), e.getValue());
                }
                obj.put("dmc", dmc);
            }

            File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
            fos = new FileOutputStream(tmp);
            fos.write(obj.toString().getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.close();
            fos = null;
            if (!tmp.renameTo(f)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(f);
            }
        } catch (Throwable t) {
            Log.e(TAG, "saveStore error", t);
        } finally {
            if (fos != null) {
                try { fos.close(); } catch (Throwable ignore) {}
            }
        }
    }

    private static long startOfDayUtcSec(long timeSec) {
        return (timeSec / 86400L) * 86400L;
    }

    private static long startOfLocalDayMs(long timeSec) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timeSec * 1000L);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static final Map<String, Field> dynFieldCache = new ConcurrentHashMap<>();

    private static Field getDynField(Class<?> cls, String name) {
        String key = cls.getName() + "#" + name;
        Field f = dynFieldCache.get(key);
        if (f != null) return f;
        f = findField(cls, name);
        if (f != null) dynFieldCache.put(key, f);
        return f;
    }

    private static int getIntField(Object obj, String name, int def) {
        if (obj == null) return def;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return def;
        try { return f.getInt(obj); } catch (Throwable t) { return def; }
    }

    private static long getLongField(Object obj, String name, long def) {
        if (obj == null) return def;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return def;
        try { return f.getLong(obj); } catch (Throwable t) { return def; }
    }

    private static boolean getBoolField(Object obj, String name, boolean def) {
        if (obj == null) return def;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return def;
        try { return f.getBoolean(obj); } catch (Throwable t) { return def; }
    }

    private static Object getObjField(Object obj, String name) {
        if (obj == null) return null;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return null;
        try { return f.get(obj); } catch (Throwable t) { return null; }
    }

    private static void setObjField(Object obj, String name, Object val) {
        if (obj == null) return;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return;
        try { f.set(obj, val); } catch (Throwable ignore) {}
    }

    private static void setIntField(Object obj, String name, int val) {
        if (obj == null) return;
        Field f = getDynField(obj.getClass(), name);
        if (f == null) return;
        try { f.setInt(obj, val); } catch (Throwable ignore) {}
    }

    private static String extractReactionKey(Object r) {
        if (r == null) return null;
        String cn = r.getClass().getName();
        if (cn.endsWith("$TL_reactionEmoji")) {
            Object em = getObjField(r, "emoticon");
            return em instanceof String ? (String) em : null;
        }
        if (cn.endsWith("$TL_reactionCustomEmoji")) {
            return "★";
        }
        return null;
    }

    private static String extractMediaKind(Object msg) {
        Object media = getObjField(msg, "media");
        if (media == null) return "";
        String mn = media.getClass().getName();
        if (mn.endsWith("$TL_messageMediaPhoto")) return "photo";
        if (mn.endsWith("$TL_messageMediaDocument")) return "media";
        if (mn.endsWith("$TL_messageMediaPoll")) return "poll";
        return "other";
    }

    private static String formatAgeShort(long lastSyncMs) {
        if (lastSyncMs <= 0) return "";
        long diffSec = Math.max(0L, (System.currentTimeMillis() - lastSyncMs) / 1000L);
        if (diffSec < 60L) return "<1" + tr("м", "m");
        long min = diffSec / 60L;
        if (min < 60L) return min + tr("м", "m");
        long hrs = min / 60L;
        if (hrs < 24L) return hrs + tr("ч", "h");
        long days = hrs / 24L;
        return days + tr("д", "d");
    }

    private static String makeSnippet(Object msg) {
        Object msgObj = getObjField(msg, "message");
        String s = msgObj instanceof String ? (String) msgObj : null;
        if (TextUtils.isEmpty(s)) {
            Object media = getObjField(msg, "media");
            if (media != null) {
                String mn = media.getClass().getName();
                if (mn.endsWith("$TL_messageMediaPhoto")) {
                    return tr("Фото", "Photo");
                }
                if (mn.endsWith("$TL_messageMediaDocument")) {
                    return tr("Медиа", "Media");
                }
                if (mn.endsWith("$TL_messageMediaPoll")) {
                    return tr("Опрос", "Poll");
                }
                return tr("Вложение", "Attachment");
            }
            return tr("Пост", "Post");
        }
        s = s.replace('\n', ' ').replace('\r', ' ').trim();
        while (s.contains("  ")) {
            s = s.replace("  ", " ");
        }
        if (s.length() > 80) {
            s = s.substring(0, 77) + "...";
        }
        return s;
    }

    // ==================== Statistics Computation ====================

    private static class ComputedStats {
        long minDateMs;
        long maxDateMs;
        int followersCurrent;
        int followersPrev;
        boolean hasFollowersDelta;

        int avgViews;
        int avgViewsPrev;
        boolean hasViewsDelta;

        int avgShares;
        int avgSharesPrev;
        boolean hasSharesDelta;

        int avgReactions;
        int avgReactionsPrev;
        boolean hasReactionsDelta;

        int totalPostsAnalyzed;
        int messagesCur7d;
        int messagesPrev7d;
        boolean hasMessagesDelta;

        Object growthData;
        Object followersData;
        Object messagesPerDayData;
        Object topHoursData;
        Object interactionsData;
        Object reactionsByEmotionData;

        List<PostRecord> recentPosts = new ArrayList<>();
    }

    private static List<PostRecord> collapseAlbums(List<PostRecord> sortedDesc) {
        List<PostRecord> result = new ArrayList<>();
        Map<Long, PostRecord> seenGroups = new HashMap<>();
        for (PostRecord p : sortedDesc) {
            if (p.groupedId == 0) {
                result.add(p);
                continue;
            }
            PostRecord lead = seenGroups.get(p.groupedId);
            if (lead == null) {
                PostRecord copy = new PostRecord();
                copy.id = p.id;
                copy.dateSec = p.dateSec;
                copy.views = p.views;
                copy.forwards = p.forwards;
                copy.reactionsTotal = p.reactionsTotal;
                copy.text = p.text;
                copy.mediaKind = p.mediaKind;
                copy.groupedId = p.groupedId;
                copy.reactions.putAll(p.reactions);
                seenGroups.put(p.groupedId, copy);
                result.add(copy);
            } else {
                if (p.views > lead.views) lead.views = p.views;
                if (p.forwards > lead.forwards) lead.forwards = p.forwards;
                if (p.reactionsTotal > lead.reactionsTotal) {
                    lead.reactionsTotal = p.reactionsTotal;
                    lead.reactions.clear();
                    lead.reactions.putAll(p.reactions);
                }
                if (!TextUtils.isEmpty(p.text) && (TextUtils.isEmpty(lead.text) || isMediaFallback(lead.text))) {
                    lead.text = p.text;
                }
            }
        }
        return result;
    }

    private static boolean isMediaFallback(String s) {
        return "Фото".equals(s) || "Photo".equals(s) || "Медиа".equals(s) || "Media".equals(s)
                || "Вложение".equals(s) || "Attachment".equals(s) || "Пост".equals(s) || "Post".equals(s);
    }

    private static ComputedStats computeStats(ChannelStore store, int liveFollowers) {
        ComputedStats cs = new ComputedStats();
        List<PostRecord> all = collapseAlbums(store.getSortedPosts());
        cs.totalPostsAnalyzed = all.size();
        cs.recentPosts = all.size() > RECENT_POSTS_DISPLAY_LIMIT
                ? new ArrayList<>(all.subList(0, RECENT_POSTS_DISPLAY_LIMIT))
                : all;

        // Overview window: strictly the last 7 days (like native Telegram stats)
        long newestSecForWindow = !all.isEmpty() ? all.get(0).dateSec : (System.currentTimeMillis() / 1000L);
        long windowSec = 7L * 86400L;
        long curCut = newestSecForWindow - windowSec;
        long prevCut = curCut - windowSec;

        // Followers from snapshots / live (delta against ~7 days ago, or oldest snapshot if < 7 days tracked)
        if (!store.snapshots.isEmpty()) {
            Snapshot last = store.snapshots.get(store.snapshots.size() - 1);
            cs.followersCurrent = liveFollowers > 0 ? liveFollowers : last.followers;
            if (store.snapshots.size() >= 2) {
                Snapshot ref = store.snapshots.get(0);
                for (int i = store.snapshots.size() - 2; i >= 0; i--) {
                    Snapshot s = store.snapshots.get(i);
                    if (s.timeSec <= curCut) {
                        ref = s;
                        break;
                    }
                    ref = s;
                }
                cs.followersPrev = ref.followers;
                cs.hasFollowersDelta = true;
            }
        } else {
            cs.followersCurrent = liveFollowers;
        }

        if (!all.isEmpty()) {
            long newestSec = all.get(0).dateSec;
            long oldestSec = all.get(all.size() - 1).dateSec;
            cs.maxDateMs = newestSec * 1000L;
            cs.minDateMs = Math.max(curCut, oldestSec) * 1000L;

            long curV = 0, curF = 0, curR = 0;
            int curN = 0;
            long prevV = 0, prevF = 0, prevR = 0;
            int prevN = 0;
            for (PostRecord p : all) {
                if (p.dateSec >= curCut) {
                    curV += p.views;
                    curF += p.forwards;
                    curR += p.reactionsTotal;
                    curN++;
                } else if (p.dateSec >= prevCut) {
                    prevV += p.views;
                    prevF += p.forwards;
                    prevR += p.reactionsTotal;
                    prevN++;
                }
            }
            cs.messagesCur7d = curN;
            cs.messagesPrev7d = prevN;
            cs.hasMessagesDelta = prevN > 0;
            if (curN > 0) {
                cs.avgViews = (int) Math.round(curV / (double) curN);
                cs.avgShares = (int) Math.round(curF / (double) curN);
                cs.avgReactions = (int) Math.round(curR / (double) curN);
            }
            if (prevN > 0) {
                cs.avgViewsPrev = (int) Math.round(prevV / (double) prevN);
                cs.avgSharesPrev = (int) Math.round(prevF / (double) prevN);
                cs.avgReactionsPrev = (int) Math.round(prevR / (double) prevN);
                cs.hasViewsDelta = true;
                cs.hasSharesDelta = true;
                cs.hasReactionsDelta = true;
            }

            // Interactions graph (Views & Shares per day) + Messages per day + Reactions by emotion per day
            Map<Long, long[]> dayInteract = new LinkedHashMap<>();
            Map<Long, Long> dayMsgCount = new LinkedHashMap<>();
            Map<Long, Map<String, Long>> dayReactions = new LinkedHashMap<>();
            Map<String, Long> totalRx = new HashMap<>();

            // Sort ascending by date for charts
            List<PostRecord> asc = new ArrayList<>(all);
            Collections.reverse(asc);

            for (PostRecord p : asc) {
                long dayMs = startOfLocalDayMs(p.dateSec);
                long[] vf = dayInteract.get(dayMs);
                if (vf == null) {
                    vf = new long[2];
                    dayInteract.put(dayMs, vf);
                }
                vf[0] += p.views;
                vf[1] += p.forwards;
                dayMsgCount.put(dayMs, (dayMsgCount.containsKey(dayMs) ? dayMsgCount.get(dayMs) : 0L) + 1L);

                if (!p.reactions.isEmpty()) {
                    Map<String, Long> dm = dayReactions.get(dayMs);
                    if (dm == null) {
                        dm = new HashMap<>();
                        dayReactions.put(dayMs, dm);
                    }
                    for (Map.Entry<String, Integer> e : p.reactions.entrySet()) {
                        String emoji = e.getKey();
                        long cnt = e.getValue();
                        dm.put(emoji, (dm.containsKey(emoji) ? dm.get(emoji) : 0L) + cnt);
                        totalRx.put(emoji, (totalRx.containsKey(emoji) ? totalRx.get(emoji) : 0L) + cnt);
                    }
                }
            }

            // Build Interactions Chart (VIEW_TYPE_DOUBLE_LINEAR = 1)
            if (dayInteract.size() >= 2) {
                List<Long> days = new ArrayList<>(dayInteract.keySet());
                Collections.sort(days);
                long[] xs = new long[days.size()];
                long[] yViews = new long[days.size()];
                long[] yShares = new long[days.size()];
                for (int i = 0; i < days.size(); i++) {
                    xs[i] = days.get(i);
                    long[] vf = dayInteract.get(days.get(i));
                    yViews[i] = vf[0];
                    yShares[i] = vf[1];
                }
                String json = buildDoubleLineJson(
                    xs, yViews, yShares,
                    tr("Просмотры", "Views"),
                    tr("Репосты", "Shares")
                );
                cs.interactionsData = createChartViewData(
                    json,
                    getHostString("ViewsAndSharesChartTitle", tr("Взаимодействия", "Interactions")),
                    1
                );
            }

            // Build Messages per day chart (for groups)
            if (dayMsgCount.size() >= 2) {
                List<Long> mDays = new ArrayList<>(dayMsgCount.keySet());
                Collections.sort(mDays);
                long[] mx = new long[mDays.size()];
                long[] my = new long[mDays.size()];
                for (int i = 0; i < mDays.size(); i++) {
                    mx[i] = mDays.get(i);
                    my[i] = dayMsgCount.get(mDays.get(i));
                }
                cs.messagesPerDayData = createChartViewData(
                    buildSingleLineJson(mx, my, tr("Сообщения", "Messages"), "blue#3391D4"),
                    getHostString("MessagesChartTitle", tr("Сообщения в день", "Messages per day")),
                    0
                );
            }

            // Build Views by hour (VIEW_TYPE_LINEAR = 0, useHourFormat = true)
            long[] hourSum = new long[24];
            int[] hourCnt = new int[24];
            Calendar cal = Calendar.getInstance();
            for (PostRecord p : all) {
                cal.setTimeInMillis(p.dateSec * 1000L);
                int h = cal.get(Calendar.HOUR_OF_DAY);
                hourSum[h] += p.views;
                hourCnt[h]++;
            }
            int nonZeroHours = 0;
            long[] hx = new long[24];
            long[] hy = new long[24];
            for (int h = 0; h < 24; h++) {
                hx[h] = h;
                hy[h] = hourCnt[h] > 0 ? Math.round(hourSum[h] / (double) hourCnt[h]) : 0;
                if (hy[h] > 0) nonZeroHours++;
            }
            if (nonZeroHours >= 2) {
                String json = buildSingleLineJson(hx, hy, tr("Ср. просмотры", "Avg views"), "blue#3391D4");
                cs.topHoursData = createChartViewData(
                    json,
                    getHostString("TopHoursChartTitle", tr("Просмотры по часам", "Views by hour")),
                    0
                );
                if (cs.topHoursData != null && fCvdUseHourFormat != null) {
                    try { fCvdUseHourFormat.setBoolean(cs.topHoursData, true); } catch (Throwable ignore) {}
                }
            }

            // Build Reactions by emotion (VIEW_TYPE_STACKBAR = 2)
            // Group into standard Telegram sentiment buckets: Positive / Other / Negative
            if (!totalRx.isEmpty() && dayReactions.size() >= 2) {
                List<Long> rDays = new ArrayList<>(dayReactions.keySet());
                Collections.sort(rDays);
                long[] rxX = new long[rDays.size()];
                long[] yPos = new long[rDays.size()];
                long[] yOther = new long[rDays.size()];
                long[] yNeg = new long[rDays.size()];
                boolean hasAnyPos = false, hasAnyOther = false, hasAnyNeg = false;
                for (int i = 0; i < rDays.size(); i++) {
                    rxX[i] = rDays.get(i);
                    Map<String, Long> dm = dayReactions.get(rDays.get(i));
                    if (dm != null) {
                        for (Map.Entry<String, Long> e : dm.entrySet()) {
                            int bucket = classifyReactionSentiment(e.getKey());
                            long val = e.getValue();
                            if (bucket > 0) {
                                yPos[i] += val;
                                if (val > 0) hasAnyPos = true;
                            } else if (bucket < 0) {
                                yNeg[i] += val;
                                if (val > 0) hasAnyNeg = true;
                            } else {
                                yOther[i] += val;
                                if (val > 0) hasAnyOther = true;
                            }
                        }
                    }
                }
                List<String> bucketNames = new ArrayList<>();
                List<String> bucketColors = new ArrayList<>();
                List<long[]> bucketYs = new ArrayList<>();
                if (hasAnyPos) {
                    bucketNames.add(tr("Положительные", "Positive"));
                    bucketColors.add("green#52B440");
                    bucketYs.add(yPos);
                }
                if (hasAnyOther) {
                    bucketNames.add(tr("Другие", "Other"));
                    bucketColors.add("orange#E9833C");
                    bucketYs.add(yOther);
                }
                if (hasAnyNeg) {
                    bucketNames.add(tr("Отрицательные", "Negative"));
                    bucketColors.add("red#E55052");
                    bucketYs.add(yNeg);
                }
                if (!bucketNames.isEmpty()) {
                    long[][] rxYs = bucketYs.toArray(new long[0][]);
                    String json = buildStackBarJsonColored(rxX, bucketNames, bucketColors, rxYs);
                    cs.reactionsByEmotionData = createChartViewData(
                        json,
                        getHostString("ReactionsByEmotionChartTitle", tr("Реакции", "Reactions")),
                        2
                    );
                }
            }
        }

        // If group has fast dailyMsgCounts (from TL_messages_search), use them directly!
        if (!store.dailyMsgCounts.isEmpty()) {
            List<Long> mDays = new ArrayList<>(store.dailyMsgCounts.keySet());
            Collections.sort(mDays);
            long newestDay = mDays.get(mDays.size() - 1);
            long cur7Start = newestDay - 6L * 86400L;
            long prev7Start = cur7Start - 7L * 86400L;
            int curSum = 0, prevSum = 0;
            for (Long d : mDays) {
                int c = store.dailyMsgCounts.get(d);
                if (d >= cur7Start) curSum += c;
                else if (d >= prev7Start) prevSum += c;
            }
            cs.messagesCur7d = curSum;
            cs.messagesPrev7d = prevSum;
            cs.hasMessagesDelta = prevSum > 0;
            if (cs.maxDateMs == 0) {
                cs.maxDateMs = newestDay * 1000L;
                cs.minDateMs = Math.max(cur7Start, mDays.get(0)) * 1000L;
            }
            if (mDays.size() >= 2) {
                long[] mx = new long[mDays.size()];
                long[] my = new long[mDays.size()];
                for (int i = 0; i < mDays.size(); i++) {
                    mx[i] = mDays.get(i) * 1000L;
                    my[i] = store.dailyMsgCounts.get(mDays.get(i));
                }
                cs.messagesPerDayData = createChartViewData(
                    buildSingleLineJson(mx, my, tr("Сообщения", "Messages"), "blue#3391D4"),
                    getHostString("MessagesChartTitle", tr("Сообщения в день", "Messages per day")),
                    0
                );
            }
        }

        // Growth & Followers charts from snapshots
        if (store.snapshots.size() >= 2) {
            int n = store.snapshots.size();
            long[] gx = new long[n];
            long[] gy = new long[n];
            long[] joined = new long[n];
            long[] left = new long[n];
            for (int i = 0; i < n; i++) {
                Snapshot s = store.snapshots.get(i);
                gx[i] = s.timeSec * 1000L;
                gy[i] = s.followers;
                if (s.hasDelta || s.joined > 0 || s.left > 0) {
                    joined[i] = s.joined;
                    left[i] = s.left;
                } else if (i > 0) {
                    long diff = s.followers - store.snapshots.get(i - 1).followers;
                    if (diff >= 0) {
                        joined[i] = diff;
                        left[i] = 0;
                    } else {
                        joined[i] = 0;
                        left[i] = -diff;
                    }
                }
            }
            cs.growthData = createChartViewData(
                buildSingleLineJson(gx, gy, tr("Подписчики", "Followers"), "blue#3391D4"),
                getHostString("GrowthChartTitle", tr("Рост", "Growth")),
                0
            );
            cs.followersData = createChartViewData(
                buildTwoLineJson(
                    gx, joined, left,
                    tr("Подписались", "Joined"), "green#52B440",
                    tr("Отписались", "Left"), "red#E55052"
                ),
                getHostString("FollowersChartTitle", tr("Подписчики", "Followers")),
                0
            );
        }

        return cs;
    }

    private static Object createChartViewData(String json, String title, int graphType) {
        if (TextUtils.isEmpty(json)) return null;
        ensureChartReflection();
        if (mCreateViewData == null) return null;
        try {
            ClassLoader cl = StatisticActivity.class.getClassLoader();
            Class<?> graphCls = resolveTlClass("org.telegram.tlgen.TLGen_StatsGraph_statsGraph", "org.telegram.tgnet.tl.TL_stats$TL_statsGraph", cl);
            Object graph = graphCls.getDeclaredConstructor().newInstance();
            Class<?> djCls = null;
            try { djCls = Class.forName("org.telegram.tlgen.TLGen_DataJSON", false, cl); } catch (Throwable ignored) {}
            if (djCls == null) djCls = Class.forName("org.telegram.tgnet.TLRPC$TL_dataJSON", false, cl);
            Object dataJson = djCls.getDeclaredConstructor().newInstance();
            setObjField(dataJson, "data", json);
            setObjField(graph, "json", dataJson);
            Object data = mCreateViewData.invoke(null, graph, title, graphType);
            if (data == null) return null;
            if (fCvdIsEmpty != null && fCvdIsEmpty.getBoolean(data)) return null;
            if (fCvdChartData != null) {
                Object cd = fCvdChartData.get(data);
                if (cd == null) return null;
                if (fChartDataX != null) {
                    long[] x = (long[]) fChartDataX.get(cd);
                    if (x == null || x.length < 2) return null;
                }
            }
            return data;
        } catch (Throwable t) {
            Log.e(TAG, "createChartViewData error", t);
            return null;
        }
    }

    private static String buildSingleLineJson(long[] x, long[] y, String name, String colorKey) {
        try {
            JSONObject root = new JSONObject();
            JSONArray cols = new JSONArray();
            JSONArray colX = new JSONArray().put("x");
            JSONArray colY = new JSONArray().put("y0");
            for (int i = 0; i < x.length; i++) {
                colX.put(x[i]);
                colY.put(y[i]);
            }
            cols.put(colX).put(colY);
            root.put("columns", cols);
            root.put("types", new JSONObject().put("x", "x").put("y0", "line"));
            root.put("names", new JSONObject().put("y0", name));
            root.put("colors", new JSONObject().put("y0", colorKey));
            return root.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String buildTwoLineJson(long[] x, long[] y0, long[] y1, String n0, String c0, String n1, String c1) {
        try {
            JSONObject root = new JSONObject();
            JSONArray cols = new JSONArray();
            JSONArray colX = new JSONArray().put("x");
            JSONArray col0 = new JSONArray().put("y0");
            JSONArray col1 = new JSONArray().put("y1");
            for (int i = 0; i < x.length; i++) {
                colX.put(x[i]);
                col0.put(y0[i]);
                col1.put(y1[i]);
            }
            cols.put(colX).put(col0).put(col1);
            root.put("columns", cols);
            root.put("types", new JSONObject().put("x", "x").put("y0", "line").put("y1", "line"));
            root.put("names", new JSONObject().put("y0", n0).put("y1", n1));
            root.put("colors", new JSONObject().put("y0", c0).put("y1", c1));
            return root.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String buildDoubleLineJson(long[] x, long[] yViews, long[] yShares, String nViews, String nShares) {
        try {
            JSONObject root = new JSONObject();
            JSONArray cols = new JSONArray();
            JSONArray colX = new JSONArray().put("x");
            JSONArray col0 = new JSONArray().put("y0");
            JSONArray col1 = new JSONArray().put("y1");
            for (int i = 0; i < x.length; i++) {
                colX.put(x[i]);
                col0.put(yViews[i]);
                col1.put(yShares[i]);
            }
            cols.put(colX).put(col0).put(col1);
            root.put("columns", cols);
            root.put("types", new JSONObject().put("x", "x").put("y0", "line").put("y1", "line"));
            root.put("names", new JSONObject().put("y0", nViews).put("y1", nShares));
            root.put("colors", new JSONObject().put("y0", "blue#3391D4").put("y1", "golden#E5A93C"));
            root.put("y_scaled", true);
            return root.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int classifyReactionSentiment(String emoji) {
        if (TextUtils.isEmpty(emoji)) return 0;
        switch (emoji) {
            case "👍": case "❤": case "❤️": case "🔥": case "🎉": case "😁":
            case "😍": case "🥰": case "👏": case "🤩": case "💯": case "👌":
            case "❤‍🔥": case "❤️‍🔥": case "⚡": case "🏆": case "🙏": case "🤗":
            case "😘": case "😊": case "😇": case "🤝": case "🕊": case "🕊️":
            case "⭐": case "🌟": case "💎": case "🍾": case "😎": case "🫡":
            case "🥳": case "😂": case "🤣": case "🫶": case "💕": case "💖":
                return 1;
            case "👎": case "😢": case "😭": case "😡": case "🤬": case "🤮":
            case "💩": case "💔": case "😠": case "😞": case "😔": case "😫":
            case "😩": case "😒": case "🙄": case "😣": case "😖": case "😤":
            case "😨": case "😰": case "😱": case "🤢": case "🤡": case "🖕":
            case "👎🏻": case "👎🏼": case "👎🏽": case "👎🏾": case "👎🏿":
                return -1;
            default:
                return 0;
        }
    }

    private static String buildStackBarJsonColored(long[] x, List<String> names, List<String> colors, long[][] ys) {
        try {
            JSONObject root = new JSONObject();
            JSONArray cols = new JSONArray();
            JSONArray colX = new JSONArray().put("x");
            for (long v : x) colX.put(v);
            cols.put(colX);

            JSONObject types = new JSONObject().put("x", "x");
            JSONObject jNames = new JSONObject();
            JSONObject jColors = new JSONObject();
            for (int k = 0; k < names.size(); k++) {
                String id = "y" + k;
                JSONArray colY = new JSONArray().put(id);
                for (long v : ys[k]) colY.put(v);
                cols.put(colY);
                types.put(id, "bar");
                jNames.put(id, names.get(k));
                jColors.put(id, colors.get(k));
            }
            root.put("columns", cols);
            root.put("types", types);
            root.put("names", jNames);
            root.put("colors", jColors);
            root.put("stacked", true);
            return root.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static void ensureReadableChartColors(final Object chartCell) {
        final Runnable apply = () -> {
            try {
                Method recolor = chartCell.getClass().getMethod("recolor");
                recolor.invoke(chartCell);
            } catch (Throwable ignore) {}
            try {
                Object chartView = getObjField(chartCell, "chartView");
                if (chartView == null) return;
                int bg = Theme.getColor(Theme.key_windowBackgroundWhite);
                int fallback = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
                double bgLum = (0.299 * ((bg >> 16) & 0xFF) + 0.587 * ((bg >> 8) & 0xFF) + 0.114 * (bg & 0xFF)) / 255.0;
                String[] paintNames = new String[] { "signaturePaint", "signaturePaint2", "bottomSignaturePaint" };
                for (String pn : paintNames) {
                    Object pObj = getObjField(chartView, pn);
                    if (!(pObj instanceof android.graphics.Paint)) continue;
                    android.graphics.Paint paint = (android.graphics.Paint) pObj;
                    int c = paint.getColor();
                    int a = (c >> 24) & 0xFF;
                    double cLum = (0.299 * ((c >> 16) & 0xFF) + 0.587 * ((c >> 8) & 0xFF) + 0.114 * (c & 0xFF)) / 255.0;
                    if (a < 100 || Math.abs(cLum - bgLum) < 0.25) {
                        paint.setColor(fallback);
                        if (paint.getAlpha() < 180) paint.setAlpha(210);
                    }
                }
                Field fSigA = getDynField(chartView.getClass(), "signaturePaintAlpha");
                Field fBotA = getDynField(chartView.getClass(), "bottomSignaturePaintAlpha");
                Object spObj = getObjField(chartView, "signaturePaint");
                Object bpObj = getObjField(chartView, "bottomSignaturePaint");
                if (fSigA != null && spObj instanceof android.graphics.Paint) {
                    float a = ((android.graphics.Paint) spObj).getAlpha() / 255f;
                    if (a < 0.65f) fSigA.setFloat(chartView, 0.85f);
                }
                if (fBotA != null && bpObj instanceof android.graphics.Paint) {
                    float a = ((android.graphics.Paint) bpObj).getAlpha() / 255f;
                    if (a < 0.65f) fBotA.setFloat(chartView, 0.85f);
                }
                if (chartView instanceof View) {
                    ((View) chartView).invalidate();
                }
            } catch (Throwable t) {
                Log.e(TAG, "ensureReadableChartColors error", t);
            }
        };
        apply.run();
        if (chartCell instanceof View) {
            ((View) chartCell).post(apply);
        }
    }

    private static void selectFullChartRange(final Object chartCell) {
        final Runnable apply = () -> {
            try {
                Object chartView = getObjField(chartCell, "chartView");
                if (chartView == null) return;
                Object pickerDelegate = getObjField(chartView, "pickerDelegate");
                if (pickerDelegate != null) {
                    Field fStart = getDynField(pickerDelegate.getClass(), "pickerStart");
                    Field fEnd = getDynField(pickerDelegate.getClass(), "pickerEnd");
                    if (fStart != null) fStart.setFloat(pickerDelegate, 0f);
                    if (fEnd != null) fEnd.setFloat(pickerDelegate, 1f);
                }
                Method onChanged = chartView.getClass().getMethod("onPickerDataChanged", boolean.class, boolean.class, boolean.class);
                onChanged.invoke(chartView, true, true, true);
                if (chartView instanceof View) {
                    ((View) chartView).invalidate();
                }
            } catch (Throwable t) {
                Log.e(TAG, "selectFullChartRange error", t);
            }
        };
        apply.run();
        if (chartCell instanceof View) {
            ((View) chartCell).post(apply);
        }
    }

    private static ViewOutlineProvider createRoundedOutline(final int radiusPx) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        };
    }

    private static GradientDrawable createRoundedBg(int color, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(AndroidUtilities.dp(radiusDp));
        return gd;
    }

    private static void applyCardStyle(View v, int radiusDp) {
        v.setBackground(createRoundedBg(Theme.getColor(Theme.key_windowBackgroundWhite), radiusDp));
        v.setOutlineProvider(createRoundedOutline(AndroidUtilities.dp(radiusDp)));
        v.setClipToOutline(true);
    }

    private static FrameLayout wrapInCard(Context context, View inner, int radiusDp) {
        FrameLayout outer = new FrameLayout(context);
        outer.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        FrameLayout card = new FrameLayout(context);
        applyCardStyle(card, radiusDp);
        card.addView(inner, LayoutHelper.createFrame(-1, -2));
        outer.addView(card, LayoutHelper.createFrame(-1, -2));
        return outer;
    }

    // ==================== Native 1:1 Statistics Fragment ====================

    public static class SpyStatisticActivity extends BaseFragment {
        private final long chatId;
        private final int account;
        private RecyclerListView listView;
        private StatsAdapter adapter;
        private BaseChartView.SharedUiComponents sharedUi;
        private ComputedStats computed;
        private ChannelStore store;
        private boolean syncing;
        private boolean destroyed;
        private boolean isGroup;
        private int liveFollowers;
        private boolean lastHideUnavailable;
        private final List<Integer> activeReqIds = new ArrayList<>();
        private final Map<Integer, MessageObject> mediaObjects = Collections.synchronizedMap(new HashMap<Integer, MessageObject>());

        public SpyStatisticActivity(long chatId, int account) {
            this.chatId = chatId;
            this.account = account;
            this.currentAccount = account;
        }

        @Override
        public View createView(Context context) {
            sharedUi = new BaseChartView.SharedUiComponents();
            Object chat = getChatCompat(MessagesController.getInstance(account), chatId);
            isGroup = chat != null && getBoolField(chat, "megagroup");
            lastHideUnavailable = cfgHideUnavailable;
            Object chatFull = getChatFullCompat(MessagesController.getInstance(account), chatId);
            int cfCount = getIntField(chatFull, "participants_count", 0);
            if (cfCount > 0) {
                liveFollowers = cfCount;
            } else if (chat != null && getIntField(chat, "participants_count", 0) > 0) {
                liveFollowers = getIntField(chat, "participants_count", 0);
            }

            actionBar.setBackButtonImage(resId("ic_ab_back", "drawable"));
            actionBar.setAllowOverlayTitle(true);
            actionBar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
            actionBar.setCastShadows(false);
            actionBar.setTitleColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            actionBar.setItemsColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), false);
            actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_listSelector), false);
            actionBar.setTitle(chat != null ? getStrField(chat, "title") : getHostString("Statistics", tr("Статистика", "Statistics")));
            actionBar.setSubtitleColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));

            ActionBarMenu menu = actionBar.createMenu();
            menu.addItem(ACTION_EXPORT, resId("msg_share", "drawable"));
            menu.addItem(ACTION_REFRESH, resId("msg_retry", "drawable"));
            if (chat != null) {
                BackupImageView avatarView = new BackupImageView(context);
                avatarView.setRoundRadius(AndroidUtilities.dp(17));
                AvatarDrawable ad = new AvatarDrawable();
                setAvatarInfoCompat(ad, chat);
                avatarView.setForUserOrChat((TLObject) chat, ad);
                FrameLayout avWrap = new FrameLayout(context);
                avWrap.addView(avatarView, LayoutHelper.createFrame(34, 34, Gravity.CENTER));
                avWrap.setOnClickListener(v -> openPluginSettingsScreen());
                menu.addView(avWrap, LayoutHelper.createLinear(42, 48, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
            }
            actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == ACTION_REFRESH) {
                        if (!syncing) {
                            showRefreshDepthDialog();
                        }
                    } else if (id == ACTION_EXPORT) {
                        showExportDialog();
                    }
                }
            });

            FrameLayout root = new FrameLayout(context);
            root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

            // Instant render from in-memory cache (e.g. right after Scan All)
            ChannelStore memStore = storeCache.get(account + "_" + chatId);
            if (memStore != null && (!memStore.postsById.isEmpty() || !memStore.snapshots.isEmpty())) {
                store = memStore;
                computed = computeStats(memStore, liveFollowers);
            }

            listView = new RecyclerListView(context);
            listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
            listView.setVerticalScrollBarEnabled(false);
            listView.setClipToPadding(false);
            listView.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(24));
            adapter = new StatsAdapter(context, chat);
            listView.setAdapter(adapter);
            if (computed != null) {
                restoreSubtitle();
            }
            listView.setOnItemClickListener(new RecyclerListView.OnItemClickListener() {
                @Override
                public void onItemClick(View view, int position) {
                    if (computed == null || adapter == null) return;
                    if (position >= adapter.recentPostsStartRow && position <= adapter.recentPostsEndRow) {
                        int idx = position - adapter.recentPostsStartRow;
                        if (idx >= 0 && idx < computed.recentPosts.size()) {
                            PostRecord p = computed.recentPosts.get(idx);
                            Bundle args = new Bundle();
                            args.putLong("chat_id", chatId);
                            args.putInt("message_id", p.id);
                            presentFragment(new ChatActivity(args));
                        }
                    }
                }
            });

            root.addView(listView, LayoutHelper.createFrame(-1, -1));
            fragmentView = root;

            loadCachedAndMaybeSync();
            return fragmentView;
        }

        @Override
        public void onResume() {
            super.onResume();
            pyFlushConfig();
            if (lastHideUnavailable != cfgHideUnavailable) {
                lastHideUnavailable = cfgHideUnavailable;
                if (adapter != null) {
                    if (listView != null) {
                        listView.getRecycledViewPool().clear();
                    }
                    adapter.rebuildRows();
                    adapter.notifyDataSetChanged();
                    if (listView != null) {
                        listView.requestLayout();
                        listView.invalidate();
                    }
                }
            }
        }

        @Override
        public void onFragmentDestroy() {
            destroyed = true;
            for (Integer reqId : activeReqIds) {
                try {
                    ConnectionsManager.getInstance(account).cancelRequest(reqId, true);
                } catch (Throwable ignore) {}
            }
            activeReqIds.clear();
            super.onFragmentDestroy();
        }

        private void loadCachedAndMaybeSync() {
            IO_EXEC.execute(() -> {
                ChannelStore loaded = loadStore(account, chatId);
                if (liveFollowers > 0) {
                    if (loaded.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers)) {
                        saveStore(account, chatId, loaded);
                    }
                }
                ComputedStats cs = computeStats(loaded, liveFollowers);
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed) return;
                    store = loaded;
                    computed = cs;
                    if (listView != null) {
                        listView.getRecycledViewPool().clear();
                    }
                    adapter.rebuildRows();
                    adapter.notifyDataSetChanged();
                    if (listView != null) {
                        listView.requestLayout();
                        listView.invalidate();
                    }
                    restoreSubtitle();

                    boolean hasData = isGroup ? !loaded.dailyMsgCounts.isEmpty() : !loaded.postsById.isEmpty();
                    long age = System.currentTimeMillis() - loaded.lastSyncMs;
                    boolean stale = !hasData || loaded.lastSyncMs == 0 || age > AUTO_SYNC_COOLDOWN_MS;
                    if (stale) {
                        startSync();
                    } else if (!isGroup && !cs.recentPosts.isEmpty()) {
                        loadRecentMediaThumbs(cs.recentPosts);
                    }
                });
            });
        }

        private void loadRecentMediaThumbs(List<PostRecord> recent) {
            if (destroyed || recent == null || recent.isEmpty()) return;
            try {
                Object inputChannel = getInputChannelCompat(MessagesController.getInstance(account), chatId);
                if (inputChannel == null) return;
                ArrayList<Integer> ids = new ArrayList<>();
                for (PostRecord p : recent) {
                    if (p.id > 0 && !mediaObjects.containsKey(p.id)) {
                        ids.add(p.id);
                    }
                }
                if (ids.isEmpty()) return;
                ClassLoader cl = TLRPC.class.getClassLoader();
                Object req = newTlCompat("org.telegram.tlgen.TLMethod_channels_getMessages", "org.telegram.tgnet.TLRPC$TL_channels_getMessages");
                setObjField(req, "channel", inputChannel);
                setObjField(req, "id", ids);
                RequestDelegate del = makeDelegate((response, error) -> {
                    if (destroyed || error != null || response == null) return;
                    Object msgsObj = getObjField(response, "messages");
                    if (!(msgsObj instanceof List)) return;
                    boolean added = false;
                    for (Object msg : (List<?>) msgsObj) {
                        if (msg == null || !msg.getClass().getName().contains("Message")) continue;
                        int id = getIntField(msg, "id", 0);
                        if (id <= 0) continue;
                        try {
                            MessageObject mo = newMessageObjectCompat(account, msg, false, false); if (mo == null) continue;
                            try { mo.generateThumbs(false); } catch (Throwable ignore) {}
                            mediaObjects.put(id, mo);
                            added = true;
                        } catch (Throwable ignore) {}
                    }
                    if (added) {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (!destroyed && adapter != null) {
                                adapter.notifyDataSetChanged();
                            }
                        });
                    }
                });
                int reqId = sendRequestCompat(account, req, del);
                activeReqIds.add(reqId);
            } catch (Throwable t) {
                Log.e(TAG, "loadRecentMediaThumbs error", t);
            }
        }

        private void updateSubtitle(String text) {
            if (destroyed || actionBar == null) return;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || actionBar == null) return;
                actionBar.setSubtitle(text);
            });
        }

        private void restoreSubtitle() {
            if (isGroup) {
                String age = store != null ? formatAgeShort(store.lastSyncMs) : "";
                int days = store != null ? store.dailyMsgCounts.size() : 0;
                if (days > 0 && !TextUtils.isEmpty(age)) {
                    updateSubtitle(days + tr("д", "d") + " • " + age);
                } else if (days > 0) {
                    updateSubtitle(days + " " + tr("дней", "days"));
                } else {
                    updateSubtitle(null);
                }
                return;
            }
            if (computed != null && computed.totalPostsAnalyzed > 0) {
                String age = store != null ? formatAgeShort(store.lastSyncMs) : "";
                if (!TextUtils.isEmpty(age)) {
                    updateSubtitle(computed.totalPostsAnalyzed + " • " + age);
                } else {
                    String unit = isGroup ? tr("сообщ.", "msgs") : tr("постов", "posts");
                    updateSubtitle(computed.totalPostsAnalyzed + " " + unit);
                }
            } else {
                updateSubtitle(null);
            }
        }

        private void showExportDialog() {
            Context ctx = getParentActivity();
            if (ctx == null) return;
            CharSequence[] items = new CharSequence[] {
                tr("Скопировать сводку", "Copy summary"),
                tr("Сохранить CSV в Загрузки", "Save CSV to Downloads"),
                tr("Сохранить JSON в Загрузки", "Save JSON to Downloads")
            };
            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            b.setTitle(tr("Экспорт статистики", "Export statistics"));
            b.setItems(items, (dialog, which) -> {
                if (which == 0) {
                    copySummaryToClipboard(ctx);
                } else if (which == 1) {
                    exportToDownloads(ctx, false);
                } else if (which == 2) {
                    exportToDownloads(ctx, true);
                }
            });
            b.setNegativeButton(tr("Отмена", "Cancel"), null);
            showDialog(b.create());
        }

        private void copySummaryToClipboard(Context ctx) {
            try {
                Object chat = getChatCompat(MessagesController.getInstance(account), chatId);
                String title = chat != null ? getStrField(chat, "title") : ("#" + chatId);
                ComputedStats cs = computed;
                StringBuilder sb = new StringBuilder();
                sb.append(title).append("\n");
                if (cs != null) {
                    if (cs.followersCurrent > 0) {
                        sb.append(tr("Подписчики: ", "Followers: ")).append(cs.followersCurrent).append("\n");
                    }
                    sb.append(tr("Ср. просмотры: ", "Avg views: ")).append(cs.avgViews).append("\n");
                    sb.append(tr("Ср. репосты: ", "Avg shares: ")).append(cs.avgShares).append("\n");
                    sb.append(tr("Ср. реакции: ", "Avg reactions: ")).append(cs.avgReactions).append("\n");
                    if (cs.followersCurrent > 0 && cs.avgViews > 0) {
                        double err = cs.avgViews * 100.0 / cs.followersCurrent;
                        sb.append("ERR: ").append(String.format(Locale.ENGLISH, "%.1f%%", err)).append("\n");
                    }
                    if (cs.avgViews > 0) {
                        double er = (cs.avgReactions + cs.avgShares) * 100.0 / cs.avgViews;
                        sb.append("ER: ").append(String.format(Locale.ENGLISH, "%.2f%%", er)).append("\n");
                    }
                    sb.append(tr("Постов в анализе: ", "Posts analyzed: ")).append(cs.totalPostsAnalyzed);
                }
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("SpyStats", sb.toString()));
                }
                AlertDialog.Builder ok = new AlertDialog.Builder(ctx);
                ok.setTitle(tr("Скопировано", "Copied"));
                ok.setMessage(sb.toString());
                ok.setPositiveButton("OK", null);
                showDialog(ok.create());
            } catch (Throwable t) {
                Log.e(TAG, "copySummary error", t);
            }
        }

        private void exportToDownloads(final Context ctx, final boolean asJson) {
            IO_EXEC.execute(() -> {
                try {
                    ChannelStore s = store != null ? store : loadStore(account, chatId);
                    Object chat = getChatCompat(MessagesController.getInstance(account), chatId);
                    String safeTitle = (chat != null && !TextUtils.isEmpty(getStrField(chat, "username")))
                        ? getStrField(chat, "username") : ("channel_" + chatId);
                    String ext = asJson ? "json" : "csv";
                    String mime = asJson ? "application/json" : "text/csv";
                    String fileName = "spy_stats_" + safeTitle + "." + ext;

                    String content;
                    if (asJson) {
                        JSONObject root = new JSONObject();
                        root.put("chat_id", chatId);
                        root.put("title", chat != null ? getStrField(chat, "title") : "");
                        root.put("last_sync_ms", s.lastSyncMs);
                        JSONArray snaps = new JSONArray();
                        for (Snapshot sn : s.snapshots) {
                            snaps.put(new JSONObject().put("t", sn.timeSec).put("n", sn.followers).put("j", sn.joined).put("l", sn.left));
                        }
                        root.put("snapshots", snaps);
                        JSONArray posts = new JSONArray();
                        for (PostRecord p : s.getSortedPosts()) {
                            JSONObject o = new JSONObject()
                                .put("id", p.id).put("date", p.dateSec)
                                .put("views", p.views).put("forwards", p.forwards)
                                .put("reactions", p.reactionsTotal).put("text", p.text != null ? p.text : "");
                            posts.put(o);
                        }
                        root.put("posts", posts);
                        content = root.toString(2);
                    } else {
                        StringBuilder csv = new StringBuilder();
                        csv.append("id,date_sec,views,forwards,reactions,er_pct,text\n");
                        for (PostRecord p : s.getSortedPosts()) {
                            double er = p.views > 0 ? (p.reactionsTotal + p.forwards) * 100.0 / p.views : 0.0;
                            String txt = (p.text != null ? p.text : "").replace("\"", "\"\"");
                            csv.append(p.id).append(',').append(p.dateSec).append(',')
                               .append(p.views).append(',').append(p.forwards).append(',')
                               .append(p.reactionsTotal).append(',')
                               .append(String.format(Locale.ENGLISH, "%.2f", er)).append(',')
                               .append('"').append(txt).append('"').append('\n');
                        }
                        content = csv.toString();
                    }

                    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                    String savedPath = fileName;
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                        cv.put(MediaStore.Downloads.MIME_TYPE, mime);
                        cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri != null) {
                            OutputStream os = ctx.getContentResolver().openOutputStream(uri);
                            if (os != null) {
                                os.write(bytes);
                                os.flush();
                                os.close();
                            }
                            savedPath = "Downloads/" + fileName;
                        }
                    } else {
                        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
                            dir.mkdirs();
                        File out = new File(dir, fileName);
                        FileOutputStream fos = new FileOutputStream(out);
                        fos.write(bytes);
                        fos.flush();
                        fos.close();
                        savedPath = out.getAbsolutePath();
                    }

                    final String msgPath = savedPath;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (destroyed) return;
                        AlertDialog.Builder ok = new AlertDialog.Builder(ctx);
                        ok.setTitle(tr("Экспорт готов", "Export saved"));
                        ok.setMessage(msgPath);
                        ok.setPositiveButton("OK", null);
                        showDialog(ok.create());
                    });
                } catch (Throwable t) {
                    Log.e(TAG, "exportToDownloads error", t);
                }
            });
        }

        private interface DelegateCallback {
            void onResponse(Object response, Object error);
        }

        private RequestDelegate makeDelegate(final DelegateCallback cb) {
            try {
                return (RequestDelegate) Proxy.newProxyInstance(
                    RequestDelegate.class.getClassLoader(),
                    new Class<?>[] { RequestDelegate.class },
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            if ("run".equals(method.getName()) && args != null && args.length >= 2) {
                                cb.onResponse(args[0], args[1]);
                            }
                            return null;
                        }
                    }
                );
            } catch (Throwable t) {
                Log.e(TAG, "makeDelegate error", t);
                return null;
            }
        }

        private int getDefaultScanLimit() {
            boolean hasExisting = store != null && !store.postsById.isEmpty();
            return hasExisting ? 0 : cfgFirstScanLimit;
        }

        private long getDefaultCutoffSec() {
            boolean hasExisting = store != null && !store.postsById.isEmpty();
            if (!hasExisting || cfgActivePostsDays <= 0) return 0L;
            return (System.currentTimeMillis() / 1000L) - (cfgActivePostsDays * 86400L);
        }

        private void showRefreshDepthDialog() {
            Context ctx = getParentActivity();
            if (ctx == null) {
                startSync(getDefaultScanLimit(), getDefaultCutoffSec());
                return;
            }
            if (isGroup) {
                int[] dayVals = new int[] { 7, 14, 30, 60, 90 };
                CharSequence[] dayItems = new CharSequence[] {
                    tr("7 дней", "7 days"),
                    tr("14 дней", "14 days"),
                    tr("30 дней", "30 days"),
                    tr("60 дней", "60 days"),
                    tr("90 дней", "90 days")
                };
                AlertDialog.Builder gb = new AlertDialog.Builder(ctx);
                gb.setTitle(tr("Глубина мониторинга", "Monitoring depth"));
                gb.setItems(dayItems, (dialog, which) -> {
                    if (which >= 0 && which < dayVals.length) {
                        startSyncGroupDays(dayVals[which]);
                    }
                });
                gb.setNegativeButton(tr("Отмена", "Cancel"), null);
                showDialog(gb.create());
                return;
            }
            int activeLimit = getDefaultScanLimit();
            CharSequence[] rawItems = new CharSequence[] {
                tr("50 постов", "50 posts"),
                tr("100 постов", "100 posts"),
                tr("200 постов", "200 posts"),
                tr("500 постов", "500 posts"),
                tr("1 000 постов", "1,000 posts"),
                tr("2 000 постов", "2,000 posts"),
                tr("Все посты", "All posts")
            };
            CharSequence[] items = new CharSequence[rawItems.length];
            for (int i = 0; i < rawItems.length; i++) {
                items[i] = HISTORY_LIMIT_VALUES[i] == activeLimit
                    ? rawItems[i] + "  ✓"
                    : rawItems[i];
            }
            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            b.setTitle(tr("Глубина обновления", "Refresh depth"));
            b.setItems(items, (dialog, which) -> {
                if (which >= 0 && which < HISTORY_LIMIT_VALUES.length) {
                    int chosen = HISTORY_LIMIT_VALUES[which];
                    startSync(chosen, 0L);
                }
            });
            b.setNegativeButton(tr("Отмена", "Cancel"), null);
            showDialog(b.create());
        }

        private void startSyncGroupDays(final int days) {
            if (destroyed || syncing) return;
            try {
                Object inputChannel = getInputChannelCompat(MessagesController.getInstance(account), chatId);
                Object inputPeer = getInputPeerCompat(MessagesController.getInstance(account), -chatId);
                if (inputChannel == null || inputPeer == null) return;
                syncing = true;
                updateSubtitle(tr("Загрузка данных...", "Loading data..."));
                ClassLoader cl = TLRPC.class.getClassLoader();
                Object reqFull = newTlCompat("org.telegram.tlgen.TLMethod_channels_getFullChannel", "org.telegram.tgnet.TLRPC$TL_channels_getFullChannel");
                setObjField(reqFull, "channel", inputChannel);
                RequestDelegate del = makeDelegate((response, error) -> {
                    if (destroyed) return;
                    if (response != null && response.getClass().getName().endsWith("$TL_messages_chatFull")) {
                        Object fullChat = getObjField(response, "full_chat");
                        int pc = getIntField(fullChat, "participants_count", 0);
                        if (pc > 0) liveFollowers = pc;
                    }
                    fetchGroupDailyCountsUI(inputPeer, days, 0, new int[days + 1]);
                });
                int reqId = sendRequestCompat(account, reqFull, del);
                activeReqIds.add(reqId);
            } catch (Throwable t) {
                syncing = false;
                Log.e(TAG, "startSyncGroupDays error", t);
                restoreSubtitle();
            }
        }

        private void startSync() {
            startSync(getDefaultScanLimit(), getDefaultCutoffSec());
        }

        private void startSync(final int limitTarget, final long cutoffSec) {
            if (destroyed || syncing) return;
            try {
                Object inputChannel = getInputChannelCompat(MessagesController.getInstance(account), chatId);
                Object inputPeer = getInputPeerCompat(MessagesController.getInstance(account), -chatId);
                if (inputChannel == null || inputPeer == null) return;

                syncing = true;
                updateSubtitle(tr("Загрузка данных...", "Loading data..."));

                ClassLoader cl = TLRPC.class.getClassLoader();
                Object reqFull = newTlCompat("org.telegram.tlgen.TLMethod_channels_getFullChannel", "org.telegram.tgnet.TLRPC$TL_channels_getFullChannel");
                setObjField(reqFull, "channel", inputChannel);
                RequestDelegate del = makeDelegate((response, error) -> {
                    if (destroyed) return;
                    if (response != null && response.getClass().getName().endsWith("$TL_messages_chatFull")) {
                        Object fullChat = getObjField(response, "full_chat");
                        int pc = getIntField(fullChat, "participants_count", 0);
                        if (pc > 0) liveFollowers = pc;
                    }
                    if (isGroup) {
                        int days = (store == null || store.dailyMsgCounts.isEmpty()) ? cfgGroupFirstDays : cfgGroupMonitorDays;
                        fetchGroupDailyCountsUI(inputPeer, days, 0, new int[days + 1]);
                    } else {
                        final List<PostRecord> fetched = new ArrayList<>();
                        fetchHistoryBatch(inputPeer, 0, limitTarget, cutoffSec, fetched);
                    }
                });
                int reqId = sendRequestCompat(account, reqFull, del);
                activeReqIds.add(reqId);
            } catch (Throwable t) {
                syncing = false;
                Log.e(TAG, "startSync error", t);
                restoreSubtitle();
            }
        }

        private void fetchGroupDailyCountsUI(final Object peer, final int totalDays, final int step, final int[] boundaryIds) {
            if (destroyed) return;
            final int needed = totalDays + 1;
            if (step >= needed) {
                final long todayStart = startOfLocalDaySec(System.currentTimeMillis() / 1000L);
                final Map<Long, Integer> daily = new HashMap<>();
                for (int d = 0; d < totalDays; d++) {
                    int hi = boundaryIds[d];
                    int lo = boundaryIds[d + 1];
                    if (hi >= 0 && lo >= 0 && hi >= lo) {
                        long daySec = todayStart - (d * 86400L);
                        daily.put(daySec, hi - lo);
                    }
                }
                IO_EXEC.execute(() -> {
                    ChannelStore s = store != null ? store : loadStore(account, chatId);
                    s.dailyMsgCounts.putAll(daily);
                    if (liveFollowers > 0) s.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers);
                    s.lastSyncMs = System.currentTimeMillis();
                    saveStore(account, chatId, s);
                    final ComputedStats cs = computeStats(s, liveFollowers);
                    AndroidUtilities.runOnUIThread(() -> {
                        syncing = false;
                        if (destroyed) return;
                        store = s;
                        computed = cs;
                        if (listView != null) listView.getRecycledViewPool().clear();
                        adapter.rebuildRows();
                        adapter.notifyDataSetChanged();
                        restoreSubtitle();
                    });
                });
                return;
            }
            try {
                final long todayStart = startOfLocalDaySec(System.currentTimeMillis() / 1000L);
                final int queryDate = step == 0
                    ? (int) (System.currentTimeMillis() / 1000L + 60L)
                    : (int) (todayStart - ((step - 1) * 86400L));
                TLObject req = buildHistoryAtDateRequest(peer, queryDate);
                RequestDelegate del = makeDelegate((response, error) -> {
                    if (destroyed) return;
                    boundaryIds[step] = (error == null) ? extractFirstMsgId(response) : -1;
                    updateSubtitle(tr("Дней: ", "Days: ") + Math.min(totalDays, step) + " / " + totalDays);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!destroyed) fetchGroupDailyCountsUI(peer, totalDays, step + 1, boundaryIds);
                    }, 100L);
                });
                int reqId = sendRequestCompat(account, req, del);
                activeReqIds.add(reqId);
            } catch (Throwable t) {
                Log.e(TAG, "fetchGroupDailyCountsUI error", t);
                syncing = false;
                restoreSubtitle();
            }
        }

        private void fetchHistoryBatch(final Object peer, final int offsetId, final int target, final long cutoffSec, final List<PostRecord> acc) {
            if (destroyed) return;
            try {
                ClassLoader cl = TLRPC.class.getClassLoader();
                Object req = newTlCompat("org.telegram.tlgen.TLMethod_messages_getHistory", "org.telegram.tgnet.TLRPC$TL_messages_getHistory");
                final boolean fetchAll = target <= 0;
                final int limit = fetchAll ? BATCH_SIZE : Math.min(BATCH_SIZE, Math.max(1, target - acc.size()));
                setObjField(req, "peer", peer);
                setIntField(req, "offset_id", offsetId);
                setIntField(req, "limit", limit);

                RequestDelegate del = makeDelegate((response, error) -> {
                    if (destroyed) return;
                    if (error != null || response == null) {
                        finishSync(acc);
                        return;
                    }
                    Object msgsObj = getObjField(response, "messages");
                    if (!(msgsObj instanceof List)) {
                        finishSync(acc);
                        return;
                    }
                    List<?> messages = (List<?>) msgsObj;
                    if (messages.isEmpty()) {
                        finishSync(acc);
                        return;
                    }

                    int minId = Integer.MAX_VALUE;
                    boolean hitCutoff = false;
                    for (Object msg : messages) {
                        if (msg == null) continue;
                        int id = getIntField(msg, "id", 0);
                        if (id > 0 && id < minId) minId = id;
                        if (msg.getClass().getName().endsWith("$TL_messageService")) continue;
                        int dSec = getIntField(msg, "date", 0);
                        if (cutoffSec > 0 && dSec > 0 && dSec < cutoffSec) {
                            hitCutoff = true;
                            continue;
                        }

                        if (offsetId == 0 && mediaObjects.size() < 24 && (msg != null && msg.getClass().getName().contains("Message"))) {
                            try {
                                MessageObject mo = newMessageObjectCompat(account, msg, false, false); if (mo == null) continue;
                                try { mo.generateThumbs(false); } catch (Throwable ignore) {}
                                mediaObjects.put(id, mo);
                            } catch (Throwable ignore) {}
                        }

                        PostRecord rec = new PostRecord();
                        rec.id = id;
                        rec.dateSec = dSec;
                        rec.views = Math.max(0, getIntField(msg, "views", 0));
                        rec.forwards = Math.max(0, getIntField(msg, "forwards", 0));
                        rec.groupedId = getLongField(msg, "grouped_id", 0L);
                        rec.text = makeSnippet(msg);
                        rec.mediaKind = extractMediaKind(msg);

                        Object reactionsObj = getObjField(msg, "reactions");
                        Object resultsObj = getObjField(reactionsObj, "results");
                        if (resultsObj instanceof List) {
                            int total = 0;
                            for (Object rc : (List<?>) resultsObj) {
                                if (rc == null) continue;
                                int cnt = getIntField(rc, "count", 0);
                                if (cnt <= 0) continue;
                                total += cnt;
                                String key = extractReactionKey(getObjField(rc, "reaction"));
                                if (key != null) {
                                    rec.reactions.put(key, (rec.reactions.containsKey(key) ? rec.reactions.get(key) : 0) + cnt);
                                }
                            }
                            rec.reactionsTotal = total;
                        }
                        acc.add(rec);
                    }

                    updateSubtitle(fetchAll
                        ? tr("Загрузка: ", "Loading: ") + acc.size() + " / " + tr("все", "all")
                        : tr("Загрузка: ", "Loading: ") + acc.size() + " / " + target);

                    // Live incremental UI update only when screen has no cached data yet
                    // (so interacting with an already-rendered chart never resets/flickers under finger)
                    boolean hasRendered = computed != null && computed.totalPostsAnalyzed > 0;
                    if (!hasRendered && !acc.isEmpty() && offsetId == 0) {
                        final List<PostRecord> snapAcc = new ArrayList<>(acc);
                        IO_EXEC.execute(() -> {
                            if (destroyed) return;
                            ChannelStore tmp = new ChannelStore();
                            if (store != null) {
                                tmp.snapshots.addAll(store.snapshots);
                                tmp.postsById.putAll(store.postsById);
                                tmp.lastSyncMs = store.lastSyncMs;
                            }
                            for (PostRecord p : snapAcc) tmp.postsById.put(p.id, p);
                            if (liveFollowers > 0) tmp.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers);
                            final ComputedStats liveCs = computeStats(tmp, liveFollowers);
                            AndroidUtilities.runOnUIThread(() -> {
                                if (destroyed) return;
                                computed = liveCs;
                                if (listView != null) {
                                    listView.getRecycledViewPool().clear();
                                }
                                adapter.rebuildRows();
                                adapter.notifyDataSetChanged();
                            });
                        });
                    }

                    if (hitCutoff || (!fetchAll && acc.size() >= target) || messages.size() < limit || minId <= 1 || minId == offsetId) {
                        finishSync(acc);
                        return;
                    }

                    final int nextOffset = minId;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!destroyed) {
                            fetchHistoryBatch(peer, nextOffset, target, cutoffSec, acc);
                        }
                    }, BATCH_DELAY_MS);
                });
                int reqId = sendRequestCompat(account, req, del);
                activeReqIds.add(reqId);
            } catch (Throwable t) {
                Log.e(TAG, "fetchHistoryBatch error", t);
                finishSync(acc);
            }
        }

        private void finishSync(final List<PostRecord> fetched) {
            IO_EXEC.execute(() -> {
                ChannelStore s = store != null ? store : loadStore(account, chatId);
                for (PostRecord p : fetched) {
                    s.postsById.put(p.id, p);
                }
                s.trimPosts();
                if (liveFollowers > 0) {
                    s.addSnapshot(System.currentTimeMillis() / 1000L, liveFollowers);
                }
                s.lastSyncMs = System.currentTimeMillis();
                saveStore(account, chatId, s);
                final ComputedStats cs = computeStats(s, liveFollowers);
                AndroidUtilities.runOnUIThread(() -> {
                    syncing = false;
                    if (destroyed) return;
                    store = s;
                    computed = cs;
                    if (listView != null) {
                        listView.getRecycledViewPool().clear();
                    }
                    adapter.rebuildRows();
                    adapter.notifyDataSetChanged();
                    if (listView != null) {
                        listView.requestLayout();
                        listView.invalidate();
                    }
                    restoreSubtitle();
                });
            });
        }

        private class StatsAdapter extends RecyclerListView.SelectionAdapter {
            private static final int TYPE_OVERVIEW = 1;
            private static final int TYPE_CHART = 3;
            private static final int TYPE_CHART_DOUBLE = 4;
            private static final int TYPE_CHART_STACKBAR = 5;
            private static final int TYPE_EMPTY_SECTION = 6;
            private static final int TYPE_RECENT_CARD = 8;

            private final Context context;
            private final Object chat;
            private final List<Row> rows = new ArrayList<>();
            int recentPostsStartRow = -1;
            int recentPostsEndRow = -1;

            StatsAdapter(Context context, Object chat) {
                this.context = context;
                this.chat = chat;
                rebuildRows();
            }

            void rebuildRows() {
                rows.clear();
                recentPostsStartRow = -1;
                recentPostsEndRow = -1;

                ComputedStats cs = computed;

                // 1. Общая (Overview)
                rows.add(Row.simple(TYPE_OVERVIEW));

                if (isGroup) {
                    // For supergroups: strictly members growth + messages per day (no +/- joined/left chart)
                    if (cs != null && cs.growthData != null) {
                        rows.add(Row.chart(TYPE_CHART, cs.growthData));
                    } else {
                        rows.add(Row.empty(
                            getHostString("GrowthChartTitle", tr("Рост", "Growth")),
                            tr("Накапливается со временем", "Tracked over time")
                        ));
                    }

                    if (cs != null && cs.messagesPerDayData != null) {
                        rows.add(Row.chart(TYPE_CHART, cs.messagesPerDayData));
                    } else {
                        rows.add(Row.empty(
                            getHostString("MessagesChartTitle", tr("Сообщения в день", "Messages per day")),
                            tr("Нет данных", "No data")
                        ));
                    }
                    return;
                }

                // 2. Рост (Growth)
                if (cs != null && cs.growthData != null) {
                    rows.add(Row.chart(TYPE_CHART, cs.growthData));
                } else {
                    rows.add(Row.empty(
                        getHostString("GrowthChartTitle", tr("Рост", "Growth")),
                        tr("Накапливается со временем", "Tracked over time")
                    ));
                }

                // 3. Подписчики (Followers)
                if (cs != null && cs.followersData != null) {
                    rows.add(Row.chart(TYPE_CHART, cs.followersData));
                } else {
                    rows.add(Row.empty(
                        getHostString("FollowersChartTitle", tr("Подписчики", "Followers")),
                        tr("Накапливается со временем", "Tracked over time")
                    ));
                }

                // 4. Уведомления (Notifications — unavailable)
                if (!cfgHideUnavailable) {
                    rows.add(Row.empty(
                        getHostString("NotificationsChartTitle", tr("Уведомления", "Notifications")),
                        tr("Недоступно для чужих каналов", "Unavailable for other channels")
                    ));
                }

                // 5. Просмотры по часам (UTC)
                if (cs != null && cs.topHoursData != null) {
                    rows.add(Row.chart(TYPE_CHART, cs.topHoursData));
                } else {
                    rows.add(Row.empty(
                        getHostString("TopHoursChartTitle", tr("Просмотры по часам (UTC)", "Views by hour (UTC)")),
                        tr("Нет данных", "No data")
                    ));
                }

                // 6. Источники просмотров (unavailable)
                if (!cfgHideUnavailable) {
                    rows.add(Row.empty(
                        getHostString("ViewsBySourceChartTitle", tr("Источники просмотров", "Views by source")),
                        tr("Недоступно для чужих каналов", "Unavailable for other channels")
                    ));
                }

                // 7. Источники новых подписчиков (unavailable)
                if (!cfgHideUnavailable) {
                    rows.add(Row.empty(
                        getHostString("NewFollowersBySourceChartTitle", tr("Источники новых подписчиков", "New followers by source")),
                        tr("Недоступно для чужих каналов", "Unavailable for other channels")
                    ));
                }

                // 8. Языки (unavailable)
                if (!cfgHideUnavailable) {
                    rows.add(Row.empty(
                        getHostString("LanguagesChartTitle", tr("Языки", "Languages")),
                        tr("Недоступно для чужих каналов", "Unavailable for other channels")
                    ));
                }

                // 9. Просмотр и пересылка (Interactions — blue & golden)
                if (cs != null && cs.interactionsData != null) {
                    rows.add(Row.chart(TYPE_CHART_DOUBLE, cs.interactionsData));
                } else {
                    rows.add(Row.empty(
                        getHostString("ViewsAndSharesChartTitle", tr("Просмотр и пересылка", "Interactions")),
                        tr("Нет данных", "No data")
                    ));
                }

                // 10. Реакции (Positive / Other / Negative)
                if (cs != null && cs.reactionsByEmotionData != null) {
                    rows.add(Row.chart(TYPE_CHART_STACKBAR, cs.reactionsByEmotionData));
                } else {
                    rows.add(Row.empty(
                        getHostString("ReactionsByEmotionChartTitle", tr("Реакции", "Reactions")),
                        tr("Нет данных", "No data")
                    ));
                }

                // 11. Недавние посты (all posts inside ONE rounded card)
                if (cs != null && !cs.recentPosts.isEmpty()) {
                    rows.add(Row.simple(TYPE_RECENT_CARD));
                } else {
                    rows.add(Row.empty(
                        getHostString("RecentPostsCapitalize", tr("Недавние посты", "Recent posts")),
                        tr("Посты ещё не загружены", "No posts loaded yet")
                    ));
                }
            }

            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return false;
            }

            @Override
            public int getItemCount() {
                return rows.size();
            }

            @Override
            public int getItemViewType(int position) {
                return rows.get(position).type;
            }

            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                View v;
                if (viewType == TYPE_OVERVIEW) {
                    NativeOverviewCard card = new NativeOverviewCard(context);
                    v = wrapInCard(context, card, 16);
                    v.setTag(card);
                } else if (viewType == TYPE_CHART || viewType == TYPE_CHART_DOUBLE || viewType == TYPE_CHART_STACKBAR) {
                    int chartType = viewType == TYPE_CHART_DOUBLE ? 1 : (viewType == TYPE_CHART_STACKBAR ? 2 : 0);
                    ensureChartReflection();
                    View chartCell = null;
                    if (cUniversalChartCell != null) {
                        try {
                            chartCell = (View) cUniversalChartCell.newInstance(context, account, chartType, sharedUi, classGuid);
                            chartCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                        } catch (Throwable t) {
                            Log.e(TAG, "create UniversalChartCell error", t);
                        }
                    }
                    View inner = chartCell != null ? chartCell : new EmptyChartSectionView(context);
                    v = wrapInCard(context, inner, 16);
                    v.setTag(inner);
                } else if (viewType == TYPE_EMPTY_SECTION) {
                    EmptyChartSectionView empty = new EmptyChartSectionView(context);
                    v = wrapInCard(context, empty, 16);
                    v.setTag(empty);
                } else {
                    RecentPostsCard card = new RecentPostsCard(context, chat, post -> {
                        if (post == null) return;
                        MessageObject mo = mediaObjects.get(post.id);
                        presentFragment(new PostStatisticActivity(chatId, account, post, liveFollowers, mo));
                    });
                    v = wrapInCard(context, card, 16);
                    v.setTag(card);
                }
                v.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RecyclerListView.Holder(v);
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                Row row = rows.get(position);
                Object inner = holder.itemView.getTag();
                switch (row.type) {
                    case TYPE_OVERVIEW: {
                        if (inner instanceof NativeOverviewCard) {
                            ((NativeOverviewCard) inner).bind(computed, isGroup);
                        }
                        break;
                    }
                    case TYPE_CHART:
                    case TYPE_CHART_DOUBLE:
                    case TYPE_CHART_STACKBAR: {
                        if (mUniversalChartCellSet != null && inner != null && !(inner instanceof EmptyChartSectionView)) {
                            try {
                                mUniversalChartCellSet.invoke(inner, position, row.chartData, null);
                                ensureReadableChartColors(inner);
                                if (row.chartData != null && fCvdUseHourFormat != null && fCvdUseHourFormat.getBoolean(row.chartData)) {
                                    selectFullChartRange(inner);
                                }
                            } catch (Throwable t) {
                                Log.e(TAG, "bind UniversalChartCell error", t);
                            }
                        } else if (inner instanceof EmptyChartSectionView) {
                            ((EmptyChartSectionView) inner).bind(null, tr("Нет данных", "No data"));
                        }
                        break;
                    }
                    case TYPE_EMPTY_SECTION: {
                        if (inner instanceof EmptyChartSectionView) {
                            ((EmptyChartSectionView) inner).bind(row.title, row.subtitle);
                        }
                        break;
                    }
                    case TYPE_RECENT_CARD: {
                        if (inner instanceof RecentPostsCard) {
                            ((RecentPostsCard) inner).bind(
                                computed != null ? computed.recentPosts : Collections.<PostRecord>emptyList(),
                                mediaObjects
                            );
                        }
                        break;
                    }
                }
            }
        }
    }

    private static class Row {
        int type;
        Object chartData;
        String title;
        String subtitle;
        PostRecord post;

        static Row simple(int type) {
            Row r = new Row();
            r.type = type;
            return r;
        }

        static Row chart(int type, Object data) {
            Row r = new Row();
            r.type = type;
            r.chartData = data;
            return r;
        }

        static Row empty(String title, String subtitle) {
            Row r = new Row();
            r.type = StatsAdapter_TYPE_EMPTY;
            r.title = title;
            r.subtitle = subtitle;
            return r;
        }

        static Row post(PostRecord post) {
            Row r = new Row();
            r.type = StatsAdapter_TYPE_POST;
            r.post = post;
            return r;
        }
    }

    private static final int StatsAdapter_TYPE_EMPTY = 6;
    private static final int StatsAdapter_TYPE_POST = 8;

    private static class NativeOverviewCard extends LinearLayout {
        private final ChartHeaderView header;
        private final TextView[] primary = new TextView[5];
        private final TextView[] secondary = new TextView[5];
        private final TextView[] title = new TextView[5];

        NativeOverviewCard(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

            header = new ChartHeaderView(context);
            header.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(10));
            addView(header, LayoutHelper.createLinear(-1, -2));

            LinearLayout grid = new LinearLayout(context);
            grid.setOrientation(VERTICAL);
            grid.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(2), AndroidUtilities.dp(16), AndroidUtilities.dp(4));

            for (int r = 0; r < 3; r++) {
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(HORIZONTAL);
                for (int c = 0; c < 2; c++) {
                    int idx = r * 2 + c;
                    if (idx >= 5) {
                        row.addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));
                        continue;
                    }
                    LinearLayout cell = new LinearLayout(context);
                    cell.setOrientation(VERTICAL);

                    LinearLayout top = new LinearLayout(context);
                    top.setOrientation(HORIZONTAL);

                    primary[idx] = new TextView(context);
                    primary[idx].setTypeface(AndroidUtilities.bold());
                    primary[idx].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
                    primary[idx].setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));

                    secondary[idx] = new TextView(context);
                    secondary[idx].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    secondary[idx].setPadding(AndroidUtilities.dp(4), 0, 0, 0);

                    top.addView(primary[idx]);
                    top.addView(secondary[idx]);

                    title[idx] = new TextView(context);
                    title[idx].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    title[idx].setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));

                    cell.addView(top);
                    cell.addView(title[idx]);
                    row.addView(cell, LayoutHelper.createLinear(0, -2, 1f));
                }
                grid.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, r == 2 ? 12 : 14));
            }
            addView(grid, LayoutHelper.createLinear(-1, -2));
        }

        void bind(ComputedStats cs, boolean isGroup) {
            header.setTitle(getHostString("StatisticOverview", tr("Общая", "Overview")));
            if (cs != null && cs.minDateMs > 0 && cs.maxDateMs > 0) {
                header.showDate(true);
                header.setDates(cs.minDateMs, cs.maxDateMs);
            } else {
                header.showDate(false);
            }
            if (isGroup) {
                setItem(0,
                    getHostString("MembersOverviewTitle", tr("Участники", "Members")),
                    cs != null && cs.followersCurrent > 0 ? cs.followersCurrent : -1,
                    cs != null && cs.hasFollowersDelta,
                    cs != null ? cs.followersPrev : 0
                );
                setItem(1,
                    getHostString("MessagesOverview", tr("Сообщения", "Messages")),
                    cs != null && (cs.messagesCur7d > 0 || cs.hasMessagesDelta || cs.messagesPerDayData != null) ? cs.messagesCur7d : -1,
                    cs != null && cs.hasMessagesDelta,
                    cs != null ? cs.messagesPrev7d : 0
                );
                for (int i = 2; i < 5; i++) {
                    View p = (View) title[i].getParent();
                    if (p != null) p.setVisibility(GONE);
                }
                View row1 = (View) ((View) title[2].getParent()).getParent();
                View row2 = (View) ((View) title[4].getParent()).getParent();
                if (row1 != null) row1.setVisibility(GONE);
                if (row2 != null) row2.setVisibility(GONE);
                return;
            }
            for (int i = 2; i < 5; i++) {
                View p = (View) title[i].getParent();
                if (p != null) p.setVisibility(VISIBLE);
            }
            View row1 = (View) ((View) title[2].getParent()).getParent();
            View row2 = (View) ((View) title[4].getParent()).getParent();
            if (row1 != null) row1.setVisibility(VISIBLE);
            if (row2 != null) row2.setVisibility(VISIBLE);
            setItem(0,
                getHostString("FollowersChartTitle", tr("Подписчики", "Followers")),
                cs != null && cs.followersCurrent > 0 ? cs.followersCurrent : -1,
                cs != null && cs.hasFollowersDelta,
                cs != null ? cs.followersPrev : 0
            );
            setDash(1, getHostString("EnabledNotifications", tr("Уведомления включены", "Enabled notifications")));
            setItem(2,
                getHostString("ViewsPerPost", tr("Просмотры постов", "Views per post")),
                cs != null && cs.totalPostsAnalyzed > 0 ? cs.avgViews : -1,
                cs != null && cs.hasViewsDelta,
                cs != null ? cs.avgViewsPrev : 0
            );
            setItem(3,
                getHostString("SharesPerPost", tr("Пересылка постов", "Shares per post")),
                cs != null && cs.totalPostsAnalyzed > 0 ? cs.avgShares : -1,
                cs != null && cs.hasSharesDelta,
                cs != null ? cs.avgSharesPrev : 0
            );
            setItem(4,
                getHostString("ReactionsPerPost", tr("Реакции на посты", "Reactions per post")),
                cs != null && cs.totalPostsAnalyzed > 0 ? cs.avgReactions : -1,
                cs != null && cs.hasReactionsDelta,
                cs != null ? cs.avgReactionsPrev : 0
            );
        }

        private void setDash(int idx, String label) {
            title[idx].setText(label);
            primary[idx].setText("—");
            secondary[idx].setText("");
        }

        private void setItem(int idx, String label, int current, boolean hasPrev, int prev) {
            title[idx].setText(label);
            if (current < 0) {
                primary[idx].setText("—");
                secondary[idx].setText("");
                return;
            }
            primary[idx].setText(AndroidUtilities.formatWholeNumber(current, 0));
            if (!hasPrev || prev == current) {
                secondary[idx].setText("");
                return;
            }
            int dif = current - prev;
            float pct = prev == 0 ? 0f : Math.abs(dif / (float) prev * 100f);
            String sec;
            if (pct == 0f) {
                sec = (dif > 0 ? "+" : "") + AndroidUtilities.formatWholeNumber(dif, 0);
            } else if (pct == (int) pct) {
                sec = String.format(Locale.ENGLISH, "%s (%d%%)", (dif > 0 ? "+" : "") + AndroidUtilities.formatWholeNumber(dif, 0), (int) pct);
            } else {
                sec = String.format(Locale.ENGLISH, "%s (%.1f%%)", (dif > 0 ? "+" : "") + AndroidUtilities.formatWholeNumber(dif, 0), pct);
            }
            secondary[idx].setText(sec);
            secondary[idx].setTextColor(Theme.getColor(
                dif >= 0 ? Theme.key_windowBackgroundWhiteGreenText2 : Theme.key_text_RedRegular
            ));
        }
    }

    private interface OnPostClickListener {
        void onPostClick(PostRecord post);
    }

    public static class PostStatisticActivity extends BaseFragment {
        private final long chatId;
        private final int account;
        private final PostRecord post;
        private final int followers;
        private final MessageObject mediaObj;

        public PostStatisticActivity(long chatId, int account, PostRecord post, int followers, MessageObject mediaObj) {
            this.chatId = chatId;
            this.account = account;
            this.post = post;
            this.followers = followers;
            this.mediaObj = mediaObj;
            this.currentAccount = account;
        }

        private void openInChat() {
            Bundle args = new Bundle();
            args.putLong("chat_id", chatId);
            args.putInt("message_id", post.id);
            presentFragment(new ChatActivity(args));
        }

        @Override
        public View createView(Context context) {
            Object chat = getChatCompat(MessagesController.getInstance(account), chatId);

            actionBar.setBackButtonImage(resId("ic_ab_back", "drawable"));
            actionBar.setAllowOverlayTitle(true);
            actionBar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
            actionBar.setCastShadows(false);
            actionBar.setTitleColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            actionBar.setItemsColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), false);
            actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_listSelector), false);
            actionBar.setTitle(getHostString("PostStatistics", tr("Статистика поста", "Post statistics")));
            actionBar.setSubtitleColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            if (chat != null) {
                actionBar.setSubtitle(getStrField(chat, "title"));
            }
            ActionBarMenu menu = actionBar.createMenu();
            menu.addItem(1, resId("msg_openprofile", "drawable"));
            actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == 1) {
                        openInChat();
                    }
                }
            });

            android.widget.ScrollView scroll = new android.widget.ScrollView(context);
            scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
            scroll.setVerticalScrollBarEnabled(false);

            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(24));

            // 1. Preview Card
            LinearLayout preview = new LinearLayout(context);
            preview.setOrientation(LinearLayout.HORIZONTAL);
            preview.setGravity(Gravity.CENTER_VERTICAL);
            preview.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
            preview.setBackground(Theme.getSelectorDrawable(false));
            preview.setOnClickListener(v -> openInChat());

            BackupImageView thumb = new BackupImageView(context);
            boolean hasThumb = false;
            if (mediaObj != null && mediaObj.photoThumbs != null && !mediaObj.photoThumbs.isEmpty()) {
                try {
                    Object size = closestPhotoSizeCompat(mediaObj.photoThumbs, AndroidUtilities.getPhotoSize());
                    Object thumbSize = closestPhotoSizeCompat(mediaObj.photoThumbs, 50);
                    thumb.setImage(
                        imageLocForObjCompat(size, mediaObj.photoThumbsObject), "50_50",
                        imageLocForObjCompat(thumbSize, mediaObj.photoThumbsObject), "b1", 0, mediaObj
                    );
                    thumb.setRoundRadius(AndroidUtilities.dp(10));
                    hasThumb = true;
                } catch (Throwable ignore) {}
            }
            if (!hasThumb && chat != null) {
                AvatarDrawable ad = new AvatarDrawable();
                setAvatarInfoCompat(ad, chat);
                thumb.setForUserOrChat((TLObject) chat, ad);
                thumb.setRoundRadius(AndroidUtilities.dp(24));
            }
            preview.addView(thumb, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            LinearLayout pText = new LinearLayout(context);
            pText.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(context);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            tvTitle.setTypeface(AndroidUtilities.bold());
            tvTitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            tvTitle.setMaxLines(3);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            tvTitle.setText(!TextUtils.isEmpty(post.text) ? post.text : tr("Пост #" + post.id, "Post #" + post.id));
            pText.addView(tvTitle);

            SimpleDateFormat df = new SimpleDateFormat("dd.MM.yy", Locale.getDefault());
            SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.getDefault());
            Date d = new Date(post.dateSec * 1000L);
            TextView tvDate = new TextView(context);
            tvDate.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tvDate.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            tvDate.setText(df.format(d) + tr(" в ", " at ") + tf.format(d));
            pText.addView(tvDate, LayoutHelper.createLinear(-1, -2, 0, 4, 0, 0));
            preview.addView(pText, LayoutHelper.createLinear(0, -2, 1f));
            content.addView(wrapInCard(context, preview, 16), LayoutHelper.createLinear(-1, -2));

            // 2. Metrics Card (Overview + ER + ERR)
            LinearLayout metrics = new LinearLayout(context);
            metrics.setOrientation(LinearLayout.VERTICAL);
            metrics.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

            TextView mHdr = new TextView(context);
            mHdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            mHdr.setTypeface(AndroidUtilities.bold());
            mHdr.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            mHdr.setText(tr("Общая", "Overview"));
            metrics.addView(mHdr, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

            addMetricRow(metrics, context,
                tr("Просмотры", "Views"), AndroidUtilities.formatWholeNumber(post.views, 0),
                tr("Репосты", "Shares"), AndroidUtilities.formatWholeNumber(post.forwards, 0));
            String erStr = post.views > 0
                ? String.format(Locale.ENGLISH, "%.2f%%", (post.reactionsTotal + post.forwards) * 100.0 / post.views)
                : "—";
            String errStr = (followers > 0 && post.views > 0)
                ? String.format(Locale.ENGLISH, "%.1f%%", post.views * 100.0 / followers)
                : "—";
            addMetricRow(metrics, context,
                tr("Реакции", "Reactions"), AndroidUtilities.formatWholeNumber(post.reactionsTotal, 0),
                "ER", erStr);
            addMetricRow(metrics, context,
                "ERR", errStr,
                tr("Переход в чат", "Post ID"), "#" + post.id);
            content.addView(wrapInCard(context, metrics, 16), LayoutHelper.createLinear(-1, -2));

            // 3. Reactions breakdown card
            LinearLayout rxCard = new LinearLayout(context);
            rxCard.setOrientation(LinearLayout.VERTICAL);
            rxCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));

            TextView rxHdr = new TextView(context);
            rxHdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            rxHdr.setTypeface(AndroidUtilities.bold());
            rxHdr.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            rxHdr.setText(tr("Реакции", "Reactions"));
            rxCard.addView(rxHdr, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));

            if (post.reactions.isEmpty()) {
                TextView empty = new TextView(context);
                empty.setText("—");
                empty.setGravity(Gravity.CENTER);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                empty.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
                rxCard.addView(empty, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 8));
            } else {
                List<Map.Entry<String, Integer>> list = new ArrayList<>(post.reactions.entrySet());
                Collections.sort(list, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
                int maxCnt = Math.max(1, list.get(0).getValue());
                int total = Math.max(1, post.reactionsTotal);
                int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
                int barBg = Theme.getColor(Theme.key_windowBackgroundGray);
                for (Map.Entry<String, Integer> e : list) {
                    int cnt = e.getValue();
                    int sent = classifyReactionSentiment(e.getKey());
                    int barColor = sent > 0 ? 0xFF52B440 : (sent < 0 ? 0xFFE55052 : 0xFFE9833C);
                    if (accent == 0) barColor = 0xFF3391D4;

                    LinearLayout r = new LinearLayout(context);
                    r.setOrientation(LinearLayout.HORIZONTAL);
                    r.setGravity(Gravity.CENTER_VERTICAL);

                    TextView em = new TextView(context);
                    em.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
                    em.setText(e.getKey());
                    r.addView(em, LayoutHelper.createLinear(34, -2));

                    FrameLayout track = new FrameLayout(context);
                    track.setBackground(createRoundedBg(barBg, 4));
                    View fill = new View(context);
                    fill.setBackground(createRoundedBg(barColor, 4));
                    float frac = Math.max(0.04f, cnt / (float) maxCnt);
                    track.addView(fill, LayoutHelper.createFrame(-1, -1));
                    LinearLayout barWrap = new LinearLayout(context);
                    barWrap.setOrientation(LinearLayout.HORIZONTAL);
                    barWrap.setBackground(createRoundedBg(barBg, 4));
                    View fillView = new View(context);
                    fillView.setBackground(createRoundedBg(barColor, 4));
                    barWrap.addView(fillView, LayoutHelper.createLinear(0, 8, frac));
                    if (frac < 1f) {
                        barWrap.addView(new View(context), LayoutHelper.createLinear(0, 8, 1f - frac));
                    }
                    r.addView(barWrap, LayoutHelper.createLinear(0, 8, 1f, 0, 0, 10, 0));

                    TextView num = new TextView(context);
                    num.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    num.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
                    num.setText(cnt + " (" + Math.round(cnt * 100f / total) + "%)");
                    r.addView(num, LayoutHelper.createLinear(-2, -2));

                    rxCard.addView(r, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
                }
            }
            content.addView(wrapInCard(context, rxCard, 16), LayoutHelper.createLinear(-1, -2));

            // 4. Open in chat button card
            TextView openBtn = new TextView(context);
            openBtn.setText(tr("Открыть пост в чате", "Open post in chat"));
            openBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            openBtn.setTypeface(AndroidUtilities.bold());
            openBtn.setGravity(Gravity.CENTER);
            openBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            openBtn.setBackground(Theme.getSelectorDrawable(false));
            openBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
            openBtn.setOnClickListener(v -> openInChat());
            content.addView(wrapInCard(context, openBtn, 16), LayoutHelper.createLinear(-1, -2));

            scroll.addView(content, LayoutHelper.createFrame(-1, -2));
            fragmentView = scroll;
            return fragmentView;
        }

        private void addMetricRow(LinearLayout parent, Context ctx, String l1, String v1, String l2, String v2) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(makeMetricCell(ctx, l1, v1), LayoutHelper.createLinear(0, -2, 1f));
            row.addView(makeMetricCell(ctx, l2, v2), LayoutHelper.createLinear(0, -2, 1f));
            parent.addView(row, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        }

        private View makeMetricCell(Context ctx, String label, String value) {
            LinearLayout c = new LinearLayout(ctx);
            c.setOrientation(LinearLayout.VERTICAL);
            TextView tvVal = new TextView(ctx);
            tvVal.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            tvVal.setTypeface(AndroidUtilities.bold());
            tvVal.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            tvVal.setText(value);
            TextView tvLab = new TextView(ctx);
            tvLab.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tvLab.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            tvLab.setText(label);
            c.addView(tvVal);
            c.addView(tvLab);
            return c;
        }
    }

    private static class RecentPostsCard extends LinearLayout {
        private final ChartHeaderView header;
        private final LinearLayout listContainer;
        private final Object chat;
        private final OnPostClickListener listener;
        private final SimpleDateFormat df = new SimpleDateFormat("dd.MM.yy", Locale.getDefault());
        private final SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.getDefault());

        RecentPostsCard(Context context, Object chat, OnPostClickListener listener) {
            super(context);
            this.chat = chat;
            this.listener = listener;
            setOrientation(VERTICAL);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

            header = new ChartHeaderView(context);
            header.showDate(false);
            header.setTitle(getHostString("RecentPostsCapitalize", tr("Недавние посты", "Recent posts")));
            header.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(6));
            addView(header, LayoutHelper.createLinear(-1, -2));

            listContainer = new LinearLayout(context);
            listContainer.setOrientation(VERTICAL);
            addView(listContainer, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        }

        void bind(List<PostRecord> posts, Map<Integer, MessageObject> mediaMap) {
            listContainer.removeAllViews();
            Context ctx = getContext();
            int iconColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
            int likesRes = resId("mini_stats_likes", "drawable");
            int sharesRes = resId("mini_stats_shares", "drawable");
            for (int i = 0; i < posts.size(); i++) {
                final PostRecord post = posts.get(i);
                final boolean needDivider = i < posts.size() - 1;
                LinearLayout row = new LinearLayout(ctx) {
                    @Override
                    protected void onDraw(Canvas canvas) {
                        super.onDraw(canvas);
                        if (needDivider) {
                            canvas.drawLine(AndroidUtilities.dp(72), getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight() - 1, Theme.dividerPaint);
                        }
                    }
                };
                row.setWillNotDraw(false);
                row.setOrientation(HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(Theme.getSelectorDrawable(false));
                row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
                row.setOnClickListener(v -> {
                    if (listener != null) listener.onPostClick(post);
                });

                BackupImageView thumb = new BackupImageView(ctx);
                boolean hasMediaThumb = false;
                MessageObject mo = mediaMap != null ? mediaMap.get(post.id) : null;
                if (mo != null && mo.photoThumbs != null && !mo.photoThumbs.isEmpty()) {
                    try {
                        Object size = closestPhotoSizeCompat(mo.photoThumbs, AndroidUtilities.getPhotoSize());
                        Object thumbSize = closestPhotoSizeCompat(mo.photoThumbs, 50);
                        thumb.setImage(
                            imageLocForObjCompat(size, mo.photoThumbsObject), "50_50",
                            imageLocForObjCompat(thumbSize, mo.photoThumbsObject), "b1", 0, mo
                        );
                        thumb.setRoundRadius(AndroidUtilities.dp(9));
                        hasMediaThumb = true;
                    } catch (Throwable ignore) {}
                }
                if (!hasMediaThumb && chat != null) {
                    AvatarDrawable ad = new AvatarDrawable();
                    setAvatarInfoCompat(ad, chat);
                    thumb.setForUserOrChat((TLObject) chat, ad);
                    thumb.setRoundRadius(AndroidUtilities.dp(22));
                }
                row.addView(thumb, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

                LinearLayout info = new LinearLayout(ctx);
                info.setOrientation(VERTICAL);

                // Top line: title + views
                LinearLayout topLine = new LinearLayout(ctx);
                topLine.setOrientation(HORIZONTAL);
                topLine.setGravity(Gravity.CENTER_VERTICAL);

                TextView titleView = new TextView(ctx);
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                titleView.setTypeface(AndroidUtilities.bold());
                titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                titleView.setSingleLine(true);
                titleView.setEllipsize(TextUtils.TruncateAt.END);
                titleView.setText(!TextUtils.isEmpty(post.text) ? post.text : tr("Пост #" + post.id, "Post #" + post.id));
                topLine.addView(titleView, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

                TextView viewsView = new TextView(ctx);
                viewsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                viewsView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                viewsView.setSingleLine(true);
                String viewsTxt;
                try {
                    viewsTxt = String.format(LocaleController.getPluralString("Views", post.views), AndroidUtilities.formatWholeNumber(post.views, 0));
                } catch (Throwable t) {
                    viewsTxt = AndroidUtilities.formatWholeNumber(post.views, 0) + " " + tr("просм.", "views");
                }
                viewsView.setText(viewsTxt);
                topLine.addView(viewsView, LayoutHelper.createLinear(-2, -2));

                info.addView(topLine, LayoutHelper.createLinear(-1, -2));

                // Bottom line: date + heart/share icons
                LinearLayout botLine = new LinearLayout(ctx);
                botLine.setOrientation(HORIZONTAL);
                botLine.setGravity(Gravity.CENTER_VERTICAL);

                Date d = new Date(post.dateSec * 1000L);
                TextView dateView = new TextView(ctx);
                dateView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                dateView.setTextColor(iconColor);
                dateView.setSingleLine(true);
                dateView.setText(df.format(d) + tr(" в ", " at ") + tf.format(d));
                botLine.addView(dateView, LayoutHelper.createLinear(0, -2, 1f, 0, 0, 8, 0));

                if (post.reactionsTotal > 0) {
                    TextView likesView = new TextView(ctx);
                    likesView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    likesView.setTextColor(iconColor);
                    likesView.setGravity(Gravity.CENTER_VERTICAL);
                    likesView.setCompoundDrawablePadding(AndroidUtilities.dp(3));
                    likesView.setText(AndroidUtilities.formatWholeNumber(post.reactionsTotal, 0));
                    if (likesRes != 0) {
                        Drawable ld = ctx.getResources().getDrawable(likesRes);
                        if (ld != null) {
                            ld = ld.mutate();
                            ld.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY));
                            likesView.setCompoundDrawablesWithIntrinsicBounds(ld, null, null, null);
                        }
                    }
                    botLine.addView(likesView, LayoutHelper.createLinear(-2, -2, 0, 0, 10, 0));
                }

                TextView sharesView = new TextView(ctx);
                sharesView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                sharesView.setTextColor(iconColor);
                sharesView.setGravity(Gravity.CENTER_VERTICAL);
                sharesView.setCompoundDrawablePadding(AndroidUtilities.dp(3));
                sharesView.setText(AndroidUtilities.formatWholeNumber(post.forwards, 0));
                if (sharesRes != 0) {
                    Drawable sd = ctx.getResources().getDrawable(sharesRes);
                    if (sd != null) {
                        sd = sd.mutate();
                        sd.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY));
                        sharesView.setCompoundDrawablesWithIntrinsicBounds(sd, null, null, null);
                    }
                }
                botLine.addView(sharesView, LayoutHelper.createLinear(-2, -2));

                info.addView(botLine, LayoutHelper.createLinear(-1, -2, 0, 3, 0, 0));
                row.addView(info, LayoutHelper.createLinear(0, -2, 1f));
                listContainer.addView(row, LayoutHelper.createLinear(-1, -2));
            }
        }
    }

    private static class EmptyChartSectionView extends LinearLayout {
        private final ChartHeaderView header;
        private final TextView dashView;
        private final TextView subView;

        EmptyChartSectionView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

            header = new ChartHeaderView(context);
            header.showDate(false);
            header.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(4));
            addView(header, LayoutHelper.createLinear(-1, -2));

            dashView = new TextView(context);
            dashView.setText("—");
            dashView.setGravity(Gravity.CENTER);
            dashView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
            dashView.setTypeface(AndroidUtilities.bold());
            dashView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            addView(dashView, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 2));

            subView = new TextView(context);
            subView.setGravity(Gravity.CENTER);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            subView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            addView(subView, LayoutHelper.createLinear(-1, -2, 16, 0, 16, 18));
        }

        void bind(String title, String subtitle) {
            if (TextUtils.isEmpty(title)) {
                header.setVisibility(GONE);
            } else {
                header.setVisibility(VISIBLE);
                header.setTitle(title);
            }
            subView.setText(subtitle != null ? subtitle : "");
        }
    }

    private static class RecentPostRowView extends LinearLayout {
        private final TextView titleView;
        private final TextView dateView;
        private final TextView viewsView;
        private final TextView sharesView;
        private boolean needDivider;
        private final SimpleDateFormat df = new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault());

        RecentPostRowView(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setWillNotDraw(false);
            setBackground(Theme.getSelectorDrawable(true));
            setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));

            LinearLayout left = new LinearLayout(context);
            left.setOrientation(VERTICAL);

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            left.addView(titleView);

            dateView = new TextView(context);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            dateView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            dateView.setSingleLine(true);
            left.addView(dateView, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));

            addView(left, LayoutHelper.createLinear(0, -2, 1f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            LinearLayout right = new LinearLayout(context);
            right.setOrientation(VERTICAL);
            right.setGravity(Gravity.END);

            viewsView = new TextView(context);
            viewsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            viewsView.setTypeface(AndroidUtilities.bold());
            viewsView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            right.addView(viewsView);

            sharesView = new TextView(context);
            sharesView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            sharesView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            right.addView(sharesView, LayoutHelper.createLinear(-2, -2, 0, 2, 0, 0));

            addView(right, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_VERTICAL));
        }

        void bind(PostRecord post, boolean divider) {
            this.needDivider = divider;
            titleView.setText(!TextUtils.isEmpty(post.text) ? post.text : tr("Пост #" + post.id, "Post #" + post.id));
            dateView.setText(df.format(new Date(post.dateSec * 1000L)));
            viewsView.setText(AndroidUtilities.formatWholeNumber(post.views, 0) + " " + tr("просм.", "views"));
            StringBuilder meta = new StringBuilder();
            meta.append(AndroidUtilities.formatWholeNumber(post.forwards, 0)).append(" ").append(tr("реп.", "shares"));
            if (post.reactionsTotal > 0) {
                meta.append(" · ").append(AndroidUtilities.formatWholeNumber(post.reactionsTotal, 0)).append(" ").append(tr("реакц.", "reacts"));
            }
            sharesView.setText(meta.toString());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            super.onDraw(canvas);
            if (needDivider) {
                canvas.drawLine(AndroidUtilities.dp(16), getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight() - 1, Theme.dividerPaint);
            }
        }
    }
}
