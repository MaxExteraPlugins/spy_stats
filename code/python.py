# -*- coding: utf-8 -*-
import base64
import os
import traceback
import zlib
from typing import Any, List

from android.content import Context
from java import jclass
from org.telegram.messenger import ApplicationLoader, LocaleController

from android_utils import log
from base_plugin import BasePlugin
from ui.alert import AlertDialogBuilder
from ui.bulletin import BulletinHelper
from ui.settings import Divider, Header, Selector, Switch, Text

__id__ = "spy_stats"
__name__ = "Spy Stats"
__description__ = (
    "[RU]: Статистика для чужих каналов и групп в стиле Telegram.\n\n"
    "[EN]: Statistics for other channels and groups in Telegram style."
)
__author__ = "@itNotMax - @MaxExteraPlugins"
__version__ = "1.1.0"
__icon__ = "MaxExteraPluginsStickers/40"
__min_version__ = "12.10.6"
__app_version__ = ">=12.10.6"

ENTRY_CLASS = "com.exteraplugins.spy_stats.Main"
PREFS_NAME = "spy_stats_prefs"
DEX_BEGIN = "__DEX_BEGIN__"
DEX_END = "__DEX_END__"

FIRST_SCAN_VALUES = [50, 100, 200, 500, 1000, 2000, 0]
ACTIVE_DAYS_VALUES = [1, 3, 7, 14, 30, 0]
GROUP_FIRST_DAYS_VALUES = [7, 14, 30, 60, 90]
GROUP_MONITOR_DAYS_VALUES = [1, 3, 7, 14, 30]
BG_INTERVAL_MINUTES = [30, 60, 180, 360, 720, 1440]


def _detect_lang() -> str:
    try:
        lang = LocaleController.getInstance().getCurrentLocale().getLanguage()
        if lang in ("ru", "be", "uk", "kk"):
            return "ru"
    except Exception:
        pass
    return "en"


_STRINGS = {
    "sec_general": {"ru": "Основные", "en": "General"},
    "bg_track_title": {"ru": "Фоновый трекинг статистики", "en": "Background stats tracking"},
    "bg_track_sub": {
        "ru": "Сохраняет подписчиков при открытии и по расписанию для реальных +/−",
        "en": "Saves followers on open and periodically for real +/− stats",
    },
    "bg_interval_title": {"ru": "Интервал", "en": "Interval"},
    "bg_interval_items": {
        "ru": ["30 мин", "1 час", "3 часа", "6 часов", "12 часов", "24 часа"],
        "en": ["30 min", "1 hour", "3 hours", "6 hours", "12 hours", "24 hours"],
    },
    "hide_unavail_title": {"ru": "Скрывать недоступные разделы", "en": "Hide unavailable sections"},
    "hide_unavail_sub": {
        "ru": "Прятать карточки с прочерками «—»",
        "en": "Hide cards with «—» dashes",
    },
    "sec_display": {"ru": "Отображение", "en": "Display"},
    "show_channels_title": {"ru": "Показывать для каналов", "en": "Show for channels"},
    "show_groups_title": {"ru": "Показывать для групп", "en": "Show for groups"},
    "sec_scan_channels": {"ru": "Сканирование каналов", "en": "Channel Scanning"},
    "sec_scan_groups": {"ru": "Сканирование групп", "en": "Group Scanning"},
    "first_scan_title": {"ru": "Глубина первого сканирования", "en": "First scan depth"},
    "first_scan_items": {
        "ru": ["50 постов", "100 постов", "200 постов", "500 постов", "1 000 постов", "2 000 постов", "Все посты"],
        "en": ["50 posts", "100 posts", "200 posts", "500 posts", "1,000 posts", "2,000 posts", "All posts"],
    },
    "active_days_title": {"ru": "Глубина актуальных постов", "en": "Recent posts window"},
    "active_days_items": {
        "ru": ["1 день", "3 дня", "7 дней", "14 дней", "30 дней", "Все"],
        "en": ["1 day", "3 days", "7 days", "14 days", "30 days", "All"],
    },
    "group_first_title": {"ru": "Глубина первого сканирования", "en": "First scan depth"},
    "group_first_items": {
        "ru": ["7 дней", "14 дней", "30 дней", "60 дней", "90 дней"],
        "en": ["7 days", "14 days", "30 days", "60 days", "90 days"],
    },
    "group_monitor_title": {"ru": "Глубина мониторинга", "en": "Monitoring depth"},
    "group_monitor_items": {
        "ru": ["1 день", "3 дня", "7 дней", "14 дней", "30 дней"],
        "en": ["1 day", "3 days", "7 days", "14 days", "30 days"],
    },
    "scan_all_title": {"ru": "Просканировать все каналы", "en": "Scan all channels"},
    "scan_all_sub": {
        "ru": "Загрузить статистику всех подходящих чатов",
        "en": "Load stats for all matching chats",
    },
    "sec_targets": {"ru": "Целевые каналы", "en": "Target Channels"},
    "target_mode_title": {"ru": "Режим отбора каналов", "en": "Channel filter mode"},
    "target_mode_items": {
        "ru": ["Все, кроме выбранных", "Только выбранные"],
        "en": ["All except selected", "Only selected"],
    },
    "target_pick_title": {"ru": "Выбрать каналы", "en": "Select channels"},
    "target_pick_sub": {"ru": "Выбрано: {count}", "en": "Selected: {count}"},
    "sec_reset": {"ru": "Сброс", "en": "Reset"},
    "reset_title": {"ru": "Сбросить статистику", "en": "Reset statistics"},
    "reset_sub_fmt": {
        "ru": "Удалит всё без возврата • Чатов: {count}, {size}",
        "en": "Deletes everything • Chats: {count}, {size}",
    },
    "reset_confirm_title": {"ru": "Сбросить всю статистику?", "en": "Reset all statistics?"},
    "reset_confirm_msg": {
        "ru": "Вся накопленная история, графики и снимки подписчиков будут удалены без возможности восстановления.",
        "en": "All saved history, charts, and follower snapshots will be permanently deleted.",
    },
    "cancel": {"ru": "Отмена", "en": "Cancel"},
    "reset_btn": {"ru": "Сбросить", "en": "Reset"},
    "reset_done": {"ru": "Статистика сброшена", "en": "Statistics reset"},
}


def _t(key: str, lang: str = None):
    if lang is None:
        lang = _detect_lang()
    entry = _STRINGS.get(key)
    if not entry:
        return key
    return entry.get(lang) or entry.get("en") or key


def _format_bytes(n: int) -> str:
    if n < 1024:
        return f"{n} B"
    if n < 1024 * 1024:
        return f"{n / 1024:.1f} KB"
    return f"{n / (1024 * 1024):.1f} MB"


class _DexBridge:
    def __init__(self):
        self._entry = None

    def load(self) -> bool:
        if self._entry is not None:
            return True
        payload = globals().get("_DEX_PAYLOAD")
        if not payload:
            try:
                path = globals().get("__file__")
                if path and os.path.exists(path):
                    with open(path, "r", encoding="utf-8") as f:
                        src = f.read()
                    b_mark = "# " + DEX_BEGIN
                    e_mark = "# " + DEX_END
                    i = src.find(b_mark)
                    j = src.find(e_mark)
                    if i != -1 and j != -1 and j > i:
                        import ast
                        block = src[i + len(b_mark):j]
                        tree = ast.parse(block)
                        for node in tree.body:
                            if isinstance(node, ast.Assign):
                                for tgt in node.targets:
                                    if isinstance(tgt, ast.Name) and tgt.id == "_DEX_PAYLOAD":
                                        payload = ast.literal_eval(node.value)
                                        break
            except Exception as e:
                log(f"spy_stats: fallback dex read failed: {e}")
        if not payload:
            log("spy_stats: empty _DEX_PAYLOAD")
            return False
        try:
            raw = zlib.decompress(base64.b64decode(payload))
            ByteBuffer = jclass("java.nio.ByteBuffer")
            InMemoryDexClassLoader = jclass("dalvik.system.InMemoryDexClassLoader")
            buf = ByteBuffer.wrap(raw)
            parent = ApplicationLoader.applicationContext.getClassLoader()
            loader = InMemoryDexClassLoader(buf, parent)
            self._entry = loader.loadClass(ENTRY_CLASS)
            self.call("load")
            return True
        except Exception:
            log("spy_stats: dex load error:\n" + traceback.format_exc())
            return False

    def call(self, method_name: str, *args):
        if self._entry is None:
            return None
        try:
            for m in self._entry.getDeclaredMethods():
                if m.getName() == method_name and len(m.getParameterTypes()) == len(args):
                    return m.invoke(None, list(args))
        except Exception:
            log(f"spy_stats: dex call {method_name} error:\n" + traceback.format_exc())
        return None


_dex = _DexBridge()


class AuthorChannelHelper:
    CONFIG_URL = "https://raw.githubusercontent.com/MaxExteraPlugins/config/main/links.json"
    GLOBAL_PREFS_NAME = "max_extera_plugins_global"
    HINT_TAG = "mep_sub_hint_cell"

    DEFAULT_LINKS = {
        "channel_username": "MaxExteraPlugins",
        "channel_url": "https://t.me/MaxExteraPlugins",
        "header": {"ru": "MaxExteraPlugins", "en": "MaxExteraPlugins"},
        "buttons": [
            {"title": {"ru": "Канал автора", "en": "Author's Channel"}, "icon": "msg_channel", "url": "https://t.me/MaxExteraPlugins"},
            {"title": {"ru": "Сообщить о баге", "en": "Report a bug"}, "icon": "msg_help", "url": "https://t.me/MaxExteraBot"}
        ]
    }

    _TEXTS = {
        "hint_title": {"ru": "MaxExteraPlugins", "en": "MaxExteraPlugins"},
        "hint_subtitle": {
            "ru": "Вы используете наши плагины — будем рады подписке!",
            "en": "You use our plugins — we'd appreciate your subscription!"
        },
        "settings_channel": {"ru": "Канал автора", "en": "Author's Channel"},
        "settings_bug_report": {"ru": "Сообщить о баге", "en": "Report a bug"}
    }

    @classmethod
    def is_ru(cls) -> bool:
        try:
            from org.telegram.messenger import LocaleController
            lang = str(LocaleController.getInstance().getCurrentLocale().getLanguage() or "").lower()
            return lang in ("ru", "be", "uk", "kk")
        except Exception:
            return True

    @classmethod
    def tr(cls, key: str) -> str:
        entry = cls._TEXTS.get(key, {})
        return entry.get("ru" if cls.is_ru() else "en", entry.get("en", key))

    def __init__(self, plugin, icon_sticker=None):
        self.plugin = plugin
        self.icon_sticker = icon_sticker or getattr(plugin, "__icon__", "MaxExteraPluginsStickers/1")
        self._stopped = False
        self._not_sub_verified = False
        self._recheck_on_resume = False
        self._dialogs_hooks = []

    def _get_global_prefs(self):
        try:
            from org.telegram.messenger import ApplicationLoader
            ctx = ApplicationLoader.applicationContext
            if ctx is not None:
                return ctx.getSharedPreferences(self.GLOBAL_PREFS_NAME, 0)
        except Exception:
            pass
        return None

    def _get_g_bool(self, key: str, default: bool = False) -> bool:
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                return bool(prefs.getBoolean(key, default))
        except Exception:
            pass
        return default

    def _set_g_bool(self, key: str, val: bool):
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                prefs.edit().putBoolean(key, bool(val)).apply()
        except Exception:
            pass

    def _get_g_long(self, key: str, default: int = 0) -> int:
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                return int(prefs.getLong(key, int(default)))
        except Exception:
            pass
        return int(default)

    def _set_g_long(self, key: str, val: int):
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                prefs.edit().putLong(key, int(val)).apply()
        except Exception:
            pass

    def _get_g_str(self, key: str, default=None):
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                return prefs.getString(key, default)
        except Exception:
            pass
        return default

    def _set_g_str(self, key: str, val: str):
        try:
            prefs = self._get_global_prefs()
            if prefs is not None:
                prefs.edit().putString(key, str(val)).apply()
        except Exception:
            pass

    def _is_globally_dismissed(self) -> bool:
        if self._get_g_bool("sub_card_dismissed", False):
            return True
        try:
            if bool(self.plugin.get_setting("never_show_sub_prompt", False)):
                self._set_g_bool("sub_card_dismissed", True)
                return True
        except Exception:
            pass
        return False

    def _is_globally_subscribed(self) -> bool:
        if self._get_g_bool("sub_was_subscribed", False):
            return True
        try:
            if bool(self.plugin.get_setting("was_subscribed", False)):
                self._set_g_bool("sub_was_subscribed", True)
                return True
        except Exception:
            pass
        return False

    def on_load(self):
        self._stopped = False
        self._not_sub_verified = False
        self._recheck_on_resume = False
        self._load_remote_links_async()
        if not self._is_globally_dismissed() and not self._is_globally_subscribed():
            self._install_dialogs_hooks()
            self._check_initial_subscription_flow()

    def on_event(self, event_type):
        try:
            if self._stopped or not self._recheck_on_resume:
                return
            if self._is_globally_dismissed() or self._is_globally_subscribed():
                self._recheck_on_resume = False
                self._hide_hint_now()
                return
            name = str(event_type).upper()
            if name.endswith("START") or name.endswith("RESUME"):
                self._recheck_on_resume = False
                def _bg_check():
                    try:
                        if self._stopped:
                            return
                        if self.is_subscribed():
                            self._set_g_bool("sub_was_subscribed", True)
                            try:
                                self.plugin.set_setting("was_subscribed", True)
                            except Exception:
                                pass
                            self._not_sub_verified = False
                            self._hide_hint_now()
                    except Exception:
                        pass
                from client_utils import run_on_queue, EXTERNAL_NETWORK_QUEUE
                run_on_queue(_bg_check, EXTERNAL_NETWORK_QUEUE)
        except Exception:
            pass

    def on_unload(self):
        self._stopped = True
        self._unhook_dialogs()

    def is_allowed(self) -> bool:
        return True

    def _get_links(self) -> dict:
        import json
        raw = self._get_g_str("remote_links_cache", None)
        if not raw:
            raw = self.plugin.get_setting("remote_links_cache", None)
        if raw:
            try:
                data = json.loads(str(raw))
                if isinstance(data, dict):
                    return data
            except Exception:
                pass
        return self.DEFAULT_LINKS

    def _load_remote_links_async(self):
        def worker():
            try:
                if self._stopped:
                    return
                import time, urllib.request, json
                now = int(time.time())
                last_ts = self._get_g_long("remote_links_cache_ts", 0)
                if not last_ts:
                    last_ts = int(self.plugin.get_setting("remote_links_cache_ts", 0) or 0)
                cached = self._get_g_str("remote_links_cache", None) or self.plugin.get_setting("remote_links_cache", None)
                if now - last_ts < 21600 and cached:
                    cid = self._get_g_long("resolved_channel_id", 0) or int(self.plugin.get_setting("resolved_channel_id", 0) or 0)
                    if not cid:
                        links = self._get_links()
                        self._resolve_channel_in_telegram(links.get("channel_username", "MaxExteraPlugins"))
                    return
                req = urllib.request.Request(self.CONFIG_URL, headers={"User-Agent": "MaxExteraPlugins"})
                with urllib.request.urlopen(req, timeout=4) as resp:
                    if resp.status == 200 and not self._stopped:
                        data = json.loads(resp.read().decode("utf-8"))
                        if isinstance(data, dict):
                            raw_str = json.dumps(data)
                            self._set_g_str("remote_links_cache", raw_str)
                            self._set_g_long("remote_links_cache_ts", now)
                            try:
                                self.plugin.set_setting("remote_links_cache", raw_str)
                                self.plugin.set_setting("remote_links_cache_ts", now)
                            except Exception:
                                pass
                            self._resolve_channel_in_telegram(data.get("channel_username", "MaxExteraPlugins"))
            except Exception:
                pass
        from client_utils import run_on_queue, EXTERNAL_NETWORK_QUEUE
        run_on_queue(worker, EXTERNAL_NETWORK_QUEUE)

    def _open_url(self, url: str, view=None):
        try:
            from org.telegram.messenger.browser import Browser
            from org.telegram.messenger import ApplicationLoader
            from client_utils import get_last_fragment
            ctx = None
            if view is not None:
                ctx = view.getContext()
            if ctx is None:
                frag = get_last_fragment()
                if frag is not None:
                    ctx = frag.getParentActivity()
            if ctx is None:
                ctx = ApplicationLoader.applicationContext
            Browser.openUrl(ctx, url)
        except Exception:
            pass

    def _resolve_channel_in_telegram(self, username: str):
        try:
            from org.telegram.messenger import UserConfig, MessagesController
            from org.telegram.tgnet import TLRPC, ConnectionsManager
            from client_utils import RequestCallback
            clean_user = str(username or "").lstrip("@")
            if not clean_user:
                return
            acc = int(UserConfig.selectedAccount)
            mc = MessagesController.getInstance(acc)
            if not mc:
                return
            req = TLRPC.TL_contacts_resolveUsername()
            req.username = clean_user
            helper_ref = self
            def _on_resolved(response, error):
                try:
                    if helper_ref._stopped or error is not None or response is None:
                        return
                    chats = getattr(response, "chats", None)
                    if chats is not None and chats.size() > 0:
                        try:
                            MessagesController.getInstance(acc).putChats(chats, False)
                        except Exception:
                            pass
                        c = chats.get(0)
                        cid = int(getattr(c, "id", 0) or 0)
                        if cid > 0:
                            helper_ref._set_g_long("resolved_channel_id", cid)
                            try:
                                helper_ref.plugin.set_setting("resolved_channel_id", cid)
                            except Exception:
                                pass
                except Exception:
                    pass
            ConnectionsManager.getInstance(acc).sendRequest(req, RequestCallback(_on_resolved, acc))
        except Exception:
            pass

    def is_subscribed(self) -> bool:
        try:
            from org.telegram.messenger import UserConfig, MessagesController, MessagesStorage
            from java.lang import Long as JLong
            links = self._get_links()
            target = str(links.get("channel_username", "MaxExteraPlugins") or "MaxExteraPlugins").lower().lstrip("@")
            saved_cid = self._get_g_long("resolved_channel_id", 0) or int(self.plugin.get_setting("resolved_channel_id", 0) or 0)

            for acc in range(UserConfig.MAX_ACCOUNT_COUNT):
                try:
                    uconf = UserConfig.getInstance(acc)
                    if not uconf.isClientActivated():
                        continue

                    mc = MessagesController.getInstance(acc)
                    storage = MessagesStorage.getInstance(acc)

                    # 1. In-memory check by resolved_channel_id
                    if saved_cid and mc is not None:
                        try:
                            c = mc.getChat(JLong(saved_cid))
                            if c is not None:
                                left = bool(getattr(c, "left", True))
                                kicked = bool(getattr(c, "kicked", False))
                                if not left and not kicked:
                                    return True
                        except Exception:
                            pass

                    # 2. In-memory check by username
                    if mc is not None:
                        try:
                            chat = mc.getUserOrChat(target)
                            if chat is not None:
                                cid = int(getattr(chat, "id", 0) or 0)
                                if cid and not saved_cid:
                                    saved_cid = cid
                                    self._set_g_long("resolved_channel_id", cid)
                                    try:
                                        self.plugin.set_setting("resolved_channel_id", cid)
                                    except Exception:
                                        pass
                                left = bool(getattr(chat, "left", True))
                                kicked = bool(getattr(chat, "kicked", False))
                                if not left and not kicked:
                                    return True
                        except Exception:
                            pass

                    # 3. In-memory dialogs check
                    if mc is not None:
                        try:
                            dialog_lists = []
                            d_chan = getattr(mc, "dialogsChannelsOnly", None)
                            if d_chan is not None and d_chan.size() > 0:
                                dialog_lists.append(d_chan)
                            d_all = mc.getAllDialogs() if hasattr(mc, "getAllDialogs") else getattr(mc, "allDialogs", None)
                            if d_all is not None and d_all.size() > 0:
                                dialog_lists.append(d_all)

                            for d_list in dialog_lists:
                                limit = min(d_list.size(), 300)
                                for i in range(limit):
                                    d = d_list.get(i)
                                    did = getattr(d, "id", 0)
                                    if did < 0:
                                        cid = -did
                                        if saved_cid and cid == saved_cid:
                                            c = mc.getChat(JLong(cid))
                                            if c is not None:
                                                left = bool(getattr(c, "left", True))
                                                kicked = bool(getattr(c, "kicked", False))
                                                if not left and not kicked:
                                                    return True
                                        else:
                                            c = mc.getChat(JLong(cid))
                                            if c is not None:
                                                uname = str(getattr(c, "username", "") or "").lower()
                                                if uname == target:
                                                    if not saved_cid:
                                                        saved_cid = cid
                                                        self._set_g_long("resolved_channel_id", cid)
                                                        try:
                                                            self.plugin.set_setting("resolved_channel_id", cid)
                                                        except Exception:
                                                            pass
                                                    left = bool(getattr(c, "left", True))
                                                    kicked = bool(getattr(c, "kicked", False))
                                                    if not left and not kicked:
                                                        return True
                        except Exception:
                            pass

                    # 4. Storage check (SQLite on disk)
                    if storage is not None and saved_cid:
                        try:
                            if storage.containsLocalDialog(JLong(-saved_cid)):
                                c_sync = storage.getChatSync(JLong(saved_cid))
                                if c_sync is not None:
                                    left = bool(getattr(c_sync, "left", True))
                                    kicked = bool(getattr(c_sync, "kicked", False))
                                    if not left and not kicked:
                                        return True
                                else:
                                    return True
                        except Exception:
                            pass

                        try:
                            db = storage.getDatabase()
                            if db is not None:
                                cur = db.queryFinalized("SELECT did FROM dialogs WHERE did = ?", [JLong(-saved_cid)])
                                if cur is not None:
                                    has_row = bool(cur.next())
                                    cur.dispose()
                                    if has_row:
                                        return True
                        except Exception:
                            pass
                except Exception:
                    pass
        except Exception:
            pass
        return False

    def _build_author_items(self):
        from ui.settings import Header, Text
        links = self._get_links()
        buttons_config = links.get("buttons")

        author_items = []
        if isinstance(buttons_config, list):
            for btn in buttons_config:
                if not isinstance(btn, dict):
                    continue
                raw_url = btn.get("url")
                if isinstance(raw_url, dict):
                    keys = [
                        getattr(self.plugin, "id", None),
                        globals().get("__id__", None),
                        globals().get("__name__", None),
                        self.plugin.__class__.__name__
                    ]
                    keys += [k.lower() for k in keys if isinstance(k, str)]
                    resolved_url = ""
                    for k in keys:
                        if k and k in raw_url:
                            resolved_url = str(raw_url[k] or "").strip()
                            if resolved_url:
                                break
                    url = resolved_url
                elif isinstance(raw_url, str):
                    url = raw_url.strip()
                else:
                    url = ""

                if not url:
                    continue

                title_data = btn.get("title")
                if isinstance(title_data, dict):
                    title = title_data.get("ru" if self.is_ru() else "en") or title_data.get("en") or title_data.get("ru") or ""
                elif isinstance(title_data, str) and title_data:
                    title = title_data
                else:
                    title = btn.get("title_ru" if self.is_ru() else "title_en") or btn.get("title_ru") or btn.get("title_en") or ""

                if not title:
                    continue
                icon = str(btn.get("icon") or "msg_channel").strip()

                def make_click(u):
                    return lambda v=None: self._open_url(u, v)

                author_items.append(Text(text=title, icon=icon, on_click=make_click(url)))
        else:
            for k, text_key, icon_name in [
                ("channel_url", "settings_channel", "msg_channel"),
                ("bug_report_url", "settings_bug_report", "msg_help")
            ]:
                u = str(links.get(k) or "").strip()
                if u:
                    author_items.append(Text(text=self.tr(text_key), icon=icon_name, on_click=lambda v=None, target_u=u: self._open_url(target_u, v)))

        hdr = links.get("header") or "MaxExteraPlugins"
        if isinstance(hdr, dict):
            hdr_text = hdr.get("ru" if self.is_ru() else "en") or hdr.get("ru") or hdr.get("en") or "MaxExteraPlugins"
        else:
            hdr_text = str(hdr)
        return hdr_text, author_items

    def append_settings(self, original_items=None) -> list:
        from ui.settings import Header, Divider

        if original_items and any(getattr(x, "text", "") == "MaxExteraPlugins" for x in original_items if type(x).__name__ == "Header"):
            return original_items

        hdr_text, author_items = self._build_author_items()
        res = list(original_items) if original_items else []
        if author_items:
            if res and type(res[-1]).__name__ != "Divider":
                res.append(Divider())
            res.append(Header(text=hdr_text))
            res.extend(author_items)
        return res

    def prepend_settings(self, original_items=None) -> list:
        return self.append_settings(original_items)

    def _is_main_dialogs_screen(self, fragment) -> bool:
        try:
            if fragment is None:
                return False
            if str(fragment.getClass().getName()) != "org.telegram.ui.DialogsActivity":
                return False
            from hook_utils import get_private_field
            try:
                fid = get_private_field(fragment, "folderId")
                if fid is not None and int(fid) != 0:
                    return False
            except Exception:
                pass
            try:
                only_sel = get_private_field(fragment, "onlySelect")
                if bool(only_sel):
                    return False
            except Exception:
                pass
            return True
        except Exception:
            return False

    def _get_current_dialogs_fragment(self):
        try:
            from java import jclass
            LaunchActivity = jclass("org.telegram.ui.LaunchActivity")
            if hasattr(LaunchActivity, "getLastFragmentIncludeMainTabs"):
                f = LaunchActivity.getLastFragmentIncludeMainTabs()
                if f is not None and self._is_main_dialogs_screen(f):
                    return f
        except Exception:
            pass
        try:
            from client_utils import get_last_fragment
            f = get_last_fragment()
            if f is not None and self._is_main_dialogs_screen(f):
                return f
        except Exception:
            pass
        return None

    def _install_dialogs_hooks(self):
        if self._dialogs_hooks:
            return
        try:
            from hook_utils import find_class
            from base_plugin import MethodHook
            hook_all = getattr(self.plugin, "hook_all_methods", None)
            if hook_all is None:
                return
            dialogs_clazz = find_class("org.telegram.ui.DialogsActivity")
            if dialogs_clazz is None:
                return
            helper_ref = self

            class _MepDialogsHook(MethodHook):
                def after_hooked_method(self, param):
                    try:
                        if helper_ref._stopped or not helper_ref._not_sub_verified:
                            return
                        if helper_ref._is_globally_dismissed() or helper_ref._is_globally_subscribed():
                            helper_ref._hide_hint_on_fragment(param.thisObject)
                            return
                        helper_ref._show_hint_on_fragment(param.thisObject)
                    except Exception:
                        pass

            h_cls = _MepDialogsHook()
            for mname in ("onResume", "onBecomeFullyVisible"):
                try:
                    uh = hook_all(dialogs_clazz, mname, h_cls)
                    if uh is not None:
                        if isinstance(uh, (list, tuple, set)):
                            self._dialogs_hooks.extend([h for h in uh if h is not None])
                        else:
                            self._dialogs_hooks.append(uh)
                except Exception:
                    pass
        except Exception:
            pass

    def _unhook_dialogs(self):
        unhook = getattr(self.plugin, "unhook_method", None)
        if unhook is not None:
            for h in self._dialogs_hooks:
                try:
                    unhook(h)
                except Exception:
                    pass
        self._dialogs_hooks = []

    def _dismiss_hint_forever(self, top_panel, cell):
        self._set_g_bool("sub_card_dismissed", True)
        self._not_sub_verified = False
        self._recheck_on_resume = False
        self._unhook_dialogs()
        try:
            from android.view import View
            if top_panel is not None and cell is not None:
                if hasattr(top_panel, "setViewVisible"):
                    top_panel.setViewVisible(cell, False)
                else:
                    cell.setVisibility(View.GONE)
        except Exception:
            pass

    def _hide_hint_on_fragment(self, fragment):
        try:
            if fragment is None:
                return
            from hook_utils import get_private_field
            from android.view import View
            top_panel = get_private_field(fragment, "topPanelLayout")
            if top_panel is None:
                return
            cell = top_panel.findViewWithTag(self.HINT_TAG)
            if cell is not None:
                if hasattr(top_panel, "setViewVisible"):
                    top_panel.setViewVisible(cell, False)
                else:
                    cell.setVisibility(View.GONE)
        except Exception:
            pass

    def _hide_hint_now(self):
        def _ui():
            try:
                self._hide_hint_on_fragment(self._get_current_dialogs_fragment())
            except Exception:
                pass
        try:
            from android_utils import run_on_ui_thread
            run_on_ui_thread(_ui)
        except Exception:
            pass

    def _show_hint_on_fragment(self, fragment):
        try:
            if self._stopped or not self._is_main_dialogs_screen(fragment):
                return
            if self._is_globally_dismissed() or self._is_globally_subscribed():
                self._hide_hint_on_fragment(fragment)
                return
            from hook_utils import get_private_field
            from android.view import View
            top_panel = get_private_field(fragment, "topPanelLayout")
            if top_panel is None:
                return

            cell = None
            try:
                cell = top_panel.findViewWithTag(self.HINT_TAG)
            except Exception:
                cell = None

            if cell is not None:
                try:
                    if cell.getVisibility() == View.VISIBLE:
                        return
                except Exception:
                    pass

            if cell is None:
                from hook_utils import find_class
                from android_utils import OnClickListener
                hint_cls = find_class("org.telegram.ui.Cells.DialogsHintCell")
                if hint_cls is None:
                    return
                ctx = top_panel.getContext()
                if ctx is None:
                    return
                cell = hint_cls(ctx)
                try:
                    cell.setTag(self.HINT_TAG)
                except Exception:
                    pass
                try:
                    from org.telegram.ui.ActionBar import Theme
                    cell.setBackground(Theme.getSelectorDrawable(False))
                except Exception:
                    pass
                top_panel.addView(cell)

            title = self.tr("hint_title")
            sub = self.tr("hint_subtitle")
            try:
                cell.setText(title, sub, False, False)
            except Exception:
                try:
                    cell.setText(title, sub)
                except Exception:
                    pass

            from android_utils import OnClickListener
            links = self._get_links()
            url = str(links.get("channel_url") or "https://t.me/MaxExteraPlugins")

            def _on_click(v):
                self._recheck_on_resume = True
                self._open_url(url, v)

            def _on_close(v):
                self._dismiss_hint_forever(top_panel, cell)

            cell.setOnClickListener(OnClickListener(_on_click))
            try:
                cell.setOnCloseListener(OnClickListener(_on_close))
            except Exception:
                pass
            try:
                cell.updateColors()
            except Exception:
                pass
            try:
                if hasattr(top_panel, "setViewVisible"):
                    top_panel.setViewVisible(cell, True)
                else:
                    cell.setVisibility(View.VISIBLE)
            except Exception:
                pass
        except Exception:
            pass

    def _check_initial_subscription_flow(self):
        def flow():
            try:
                if self._stopped or self._is_globally_dismissed() or self._is_globally_subscribed():
                    return
                if self.is_subscribed():
                    self._set_g_bool("sub_was_subscribed", True)
                    try:
                        self.plugin.set_setting("was_subscribed", True)
                    except Exception:
                        pass
                    self._unhook_dialogs()
                    return
                if self._stopped or self._is_globally_dismissed():
                    return
                self._not_sub_verified = True
                def _ui():
                    try:
                        if self._stopped or self._is_globally_dismissed() or self._is_globally_subscribed():
                            return
                        frag = self._get_current_dialogs_fragment()
                        if frag is not None:
                            self._show_hint_on_fragment(frag)
                    except Exception:
                        pass
                from android_utils import run_on_ui_thread
                run_on_ui_thread(_ui)
            except Exception:
                pass
        from client_utils import run_on_queue, EXTERNAL_NETWORK_QUEUE
        run_on_queue(flow, EXTERNAL_NETWORK_QUEUE, 1500)



class SpyStats(BasePlugin):
    def _prefs(self):
        return ApplicationLoader.applicationContext.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )

    def _sync_prefs_to_java(self):
        try:
            lang = _detect_lang()
            first_idx = int(self.get_setting("first_scan_limit_idx", 3))
            if first_idx < 0 or first_idx >= len(FIRST_SCAN_VALUES):
                first_idx = 3
            days_idx = int(self.get_setting("active_posts_days_idx", 2))
            if days_idx < 0 or days_idx >= len(ACTIVE_DAYS_VALUES):
                days_idx = 2
            bg_idx = int(self.get_setting("bg_snapshot_interval_idx", 2))
            if bg_idx < 0 or bg_idx >= len(BG_INTERVAL_MINUTES):
                bg_idx = 2
            gf_idx = int(self.get_setting("group_first_days_idx", 2))
            if gf_idx < 0 or gf_idx >= len(GROUP_FIRST_DAYS_VALUES):
                gf_idx = 2
            gm_idx = int(self.get_setting("group_monitor_days_idx", 2))
            if gm_idx < 0 or gm_idx >= len(GROUP_MONITOR_DAYS_VALUES):
                gm_idx = 2
            sp = self._prefs()
            ed = sp.edit()
            ed.putBoolean("enabled", True)
            ed.putBoolean("bg_tracking", bool(self.get_setting("bg_tracking", False)))
            ed.putInt("bg_snapshot_interval_min", BG_INTERVAL_MINUTES[bg_idx])
            ed.putBoolean("hide_unavailable", bool(self.get_setting("hide_unavailable", False)))
            ed.putBoolean("enable_channels", bool(self.get_setting("enable_channels", True)))
            ed.putBoolean("enable_groups", bool(self.get_setting("enable_groups", True)))
            ed.putInt("first_scan_limit", FIRST_SCAN_VALUES[first_idx])
            ed.putInt("active_posts_days", ACTIVE_DAYS_VALUES[days_idx])
            ed.putInt("group_first_days", GROUP_FIRST_DAYS_VALUES[gf_idx])
            ed.putInt("group_monitor_days", GROUP_MONITOR_DAYS_VALUES[gm_idx])
            ed.putInt("target_mode", int(self.get_setting("target_mode_idx", 0)))
            ed.putString("lang", lang)
            ed.apply()
            _dex.call("pyFlushConfig")
        except Exception:
            log("spy_stats: _sync_prefs_to_java error:\n" + traceback.format_exc())

    def on_plugin_load(self):
        self._sync_prefs_to_java()
        _dex.load()
        self._sync_prefs_to_java()
        self._author_helper = AuthorChannelHelper(self, icon_sticker=globals().get("__icon__", "MaxExteraPluginsStickers/40"))
        self._author_helper.on_load()

    def on_app_event(self, event_type):
        if hasattr(self, "_author_helper"):
            self._author_helper.on_event(event_type)

    def on_plugin_unload(self):
        if hasattr(self, "_author_helper"):
            self._author_helper.on_unload()

    def _on_bool_change(self, key: str, value: bool, reload_ui: bool = False):
        if reload_ui:
            try:
                self.set_setting(key, bool(value), reload_settings=True)
            except TypeError:
                self.set_setting(key, bool(value))
        else:
            self.set_setting(key, bool(value))
        self._sync_prefs_to_java()

    def _on_selector_change(self, key: str, index: int):
        self.set_setting(key, int(index))
        self._sync_prefs_to_java()

    def _get_target_count_sub(self, lang: str) -> str:
        raw = _dex.call("pyGetTargetCount")
        count = 0
        if raw:
            try:
                count = int(str(raw))
            except Exception:
                pass
        return _t("target_pick_sub", lang).format(count=count)

    def _on_pick_channels_click(self, _view):
        _dex.call("pyOpenChannelPicker")

    def _on_scan_all_click(self, _view):
        _dex.call("pyStartScanAll")

    def _get_reset_sub(self, lang: str) -> str:
        raw = _dex.call("pyGetCacheInfo")
        count, size = 0, 0
        if raw:
            try:
                parts = str(raw).split(":")
                count = int(parts[0])
                size = int(parts[1])
            except Exception:
                pass
        return _t("reset_sub_fmt", lang).format(count=count, size=_format_bytes(size))

    def _on_reset_click(self, _view):
        lang = _detect_lang()
        try:
            from client_utils import get_last_fragment
            frag = get_last_fragment()
            ctx = frag.getParentActivity() if frag else None
            if not ctx:
                return

            def _do_reset(_d=None, _w=None):
                _dex.call("pyClearCache")
                BulletinHelper.show_success(_t("reset_done", lang))
                try:
                    self.set_setting("_cache_ts", str(id(_d)), reload_settings=True)
                except Exception:
                    pass
                if _d is not None:
                    try:
                        _d.dismiss()
                    except Exception:
                        pass

            builder = AlertDialogBuilder(ctx)
            builder.set_title(_t("reset_confirm_title", lang))
            builder.set_message(_t("reset_confirm_msg", lang))
            builder.set_positive_button(_t("reset_btn", lang), _do_reset)
            builder.set_negative_button(_t("cancel", lang), lambda d, w: d.dismiss())
            builder.show()
        except Exception:
            log("spy_stats: reset dialog error:\n" + traceback.format_exc())

    def create_settings(self) -> List[Any]:
        lang = _detect_lang()
        bg_on = bool(self.get_setting("bg_tracking", False))
        first_idx = int(self.get_setting("first_scan_limit_idx", 3))
        if first_idx < 0 or first_idx >= len(FIRST_SCAN_VALUES):
            first_idx = 3
        days_idx = int(self.get_setting("active_posts_days_idx", 2))
        if days_idx < 0 or days_idx >= len(ACTIVE_DAYS_VALUES):
            days_idx = 2
        bg_idx = int(self.get_setting("bg_snapshot_interval_idx", 2))
        if bg_idx < 0 or bg_idx >= len(BG_INTERVAL_MINUTES):
            bg_idx = 2

        items: List[Any] = [
            Header(text=_t("sec_general", lang)),
            Switch(
                key="bg_tracking",
                text=_t("bg_track_title", lang),
                subtext=_t("bg_track_sub", lang),
                default=False,
                on_change=lambda v: self._on_bool_change("bg_tracking", v, reload_ui=True),
            ),
        ]
        if bg_on:
            items.append(
                Selector(
                    key="bg_snapshot_interval_idx",
                    text=_t("bg_interval_title", lang),
                    default=bg_idx,
                    items=_t("bg_interval_items", lang),
                    on_change=lambda i: self._on_selector_change("bg_snapshot_interval_idx", i),
                )
            )
        items.extend([
            Switch(
                key="hide_unavailable",
                text=_t("hide_unavail_title", lang),
                subtext=_t("hide_unavail_sub", lang),
                default=False,
                on_change=lambda v: self._on_bool_change("hide_unavailable", v),
            ),
            Divider(),
            Header(text=_t("sec_display", lang)),
            Switch(
                key="enable_channels",
                text=_t("show_channels_title", lang),
                default=True,
                on_change=lambda v: self._on_bool_change("enable_channels", v),
            ),
            Switch(
                key="enable_groups",
                text=_t("show_groups_title", lang),
                default=True,
                on_change=lambda v: self._on_bool_change("enable_groups", v, reload_ui=True),
            ),
            Divider(),
            Header(text=_t("sec_scan_channels", lang)),
            Selector(
                key="first_scan_limit_idx",
                text=_t("first_scan_title", lang),
                default=first_idx,
                items=_t("first_scan_items", lang),
                on_change=lambda i: self._on_selector_change("first_scan_limit_idx", i),
            ),
            Selector(
                key="active_posts_days_idx",
                text=_t("active_days_title", lang),
                default=days_idx,
                items=_t("active_days_items", lang),
                on_change=lambda i: self._on_selector_change("active_posts_days_idx", i),
            ),
            Text(
                text=_t("scan_all_title", lang),
                subtext=_t("scan_all_sub", lang),
                on_click=self._on_scan_all_click,
            ),
        ])
        if bool(self.get_setting("enable_groups", True)):
            gf_idx = int(self.get_setting("group_first_days_idx", 2))
            if gf_idx < 0 or gf_idx >= len(GROUP_FIRST_DAYS_VALUES):
                gf_idx = 2
            gm_idx = int(self.get_setting("group_monitor_days_idx", 2))
            if gm_idx < 0 or gm_idx >= len(GROUP_MONITOR_DAYS_VALUES):
                gm_idx = 2
            items.extend([
                Divider(),
                Header(text=_t("sec_scan_groups", lang)),
                Selector(
                    key="group_first_days_idx",
                    text=_t("group_first_title", lang),
                    default=gf_idx,
                    items=_t("group_first_items", lang),
                    on_change=lambda i: self._on_selector_change("group_first_days_idx", i),
                ),
                Selector(
                    key="group_monitor_days_idx",
                    text=_t("group_monitor_title", lang),
                    default=gm_idx,
                    items=_t("group_monitor_items", lang),
                    on_change=lambda i: self._on_selector_change("group_monitor_days_idx", i),
                ),
            ])
        items.extend([
            Divider(),
            Header(text=_t("sec_targets", lang)),
            Selector(
                key="target_mode_idx",
                text=_t("target_mode_title", lang),
                default=int(self.get_setting("target_mode_idx", 0)),
                items=_t("target_mode_items", lang),
                on_change=lambda i: self._on_selector_change("target_mode_idx", i),
            ),
            Text(
                text=_t("target_pick_title", lang),
                subtext=self._get_target_count_sub(lang),
                on_click=self._on_pick_channels_click,
            ),
            Divider(),
            Header(text=_t("sec_reset", lang)),
            Text(
                text=_t("reset_title", lang),
                subtext=self._get_reset_sub(lang),
                icon="msg_delete",
                red=True,
                on_click=self._on_reset_click,
            ),
        ])
        if hasattr(self, "_author_helper"):
            return self._author_helper.append_settings(items)
        return items


# __DEX_BEGIN__
_DEX_PAYLOAD = ""
# __DEX_END__
