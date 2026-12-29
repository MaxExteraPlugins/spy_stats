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
                        block = src[i + len(b_mark):j]
                        ns = {}
                        exec(block, ns)
                        payload = ns.get("_DEX_PAYLOAD", "")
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

    def on_plugin_unload(self):
        pass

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
        return items


# __DEX_BEGIN__
_DEX_PAYLOAD = ""
# __DEX_END__
