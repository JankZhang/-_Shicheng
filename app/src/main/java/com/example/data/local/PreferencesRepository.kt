package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AppThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.shichengDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shicheng_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

enum class SwipeAction(val label: String) {
    COMPLETE("完成"),
    FOCUS_5_MIN("先做5分"),
    POSTPONE_TOMORROW("推迟明天"),
    DELETE("删除"),
    NONE("无")
}

enum class TaskSortOrder(val label: String, val shortLabel: String) {
    DUE_DATE("按截止时间", "截止时间"),
    PRIORITY("按四象限", "四象限"),
    CREATED_AT("按新建时间", "新建时间"),
    UPDATED_AT("按最新编辑时间", "最新编辑"),
    MANUAL("手动排序", "手动")
}

enum class DefaultDueRule(val label: String) {
    NOW("无（当前时刻）"),
    TODAY_18("今天 18:00"),
    TOMORROW_09("明天 09:00"),
    PLUS_3_DAYS_09("3 天后 09:00"),
    NEXT_MONDAY_09("下周一 09:00")
}

enum class IconAliasOption(val label: String) {
    BLUE("默认蓝"),
    TEAL("青绿"),
    AMBER("琥珀")
}

enum class WidgetThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("始终浅色"),
    DARK("始终深色")
}

enum class WidgetBgOpacity(val label: String, val alphaPercent: Int) {
    SOLID("不透明", 100),
    TRANSLUCENT("半透明", 85),
    GLASS("轻透", 65),
    CLEAR("极简通透", 35)
}

enum class WidgetTaskScope(val label: String, val shortLabel: String) {
    TODAY_AND_OVERDUE("今日及逾期", "今日"),
    NEXT_7_DAYS("近7天待办", "近7天"),
    ALL_DATED("全部待办", "全部");

    fun next(): WidgetTaskScope {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class SettingsSectionId {
    APPEARANCE,
    CALENDAR_DISPLAY,
    APP_LOCK,
    GESTURES_NAV_WIDGET,
    NOTIFICATIONS,
    FOCUS_BLOCKER,
    TASK_DEFAULTS,
    LOCAL_BACKUP,
    IMPORT_EXPORT,
    SYSTEM_CALENDAR,
    FEATURE_ENTRIES,
    USER_GUIDE,
    KEEP_ALIVE_DIAG,
    ABOUT;

    companion object {
        val defaultOrder: List<SettingsSectionId> = entries.toList()

        fun normalizeOrder(rawCsv: String?): List<SettingsSectionId> {
            if (rawCsv.isNullOrBlank()) return defaultOrder
            val parsed = rawCsv.split(",")
                .mapNotNull { token -> runCatching { valueOf(token.trim()) }.getOrNull() }
                .distinct()
            val missing = defaultOrder.filterNot { it in parsed }
            return parsed + missing
        }

        fun parseExpandedSet(rawSet: Set<String>?): Set<SettingsSectionId> {
            if (rawSet.isNullOrEmpty()) return emptySet()
            return rawSet.mapNotNull { token -> runCatching { valueOf(token.trim()) }.getOrNull() }.toSet()
        }
    }
}

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val guideSeeded: Boolean = false,
    val guideTasksMigrated: Boolean = false,
    val lastVersionCode: Int = 0,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val themeStyle: AppThemeStyle = AppThemeStyle.AZURE_MIST,
    val dynamicColor: Boolean = false,
    /** 1 = Monday, 7 = Sunday, 6 = Saturday */
    val weekStartDay: Int = 1,
    val showLunar: Boolean = true,
    val showHolidays: Boolean = true,
    val calendarShowCourses: Boolean = false,
    val agendaRangeDays: Int = 30,
    val iconAlias: IconAliasOption = IconAliasOption.BLUE,
    val appLockEnabled: Boolean = false,
    val appLockTimeoutMinutes: Int = 0, // 0 = immediately, 1, 5, 15
    val appBlockerEnabled: Boolean = false,
    val blockerWhitelist: Set<String> = emptySet(),
    val blockerWhitelistInitialized: Boolean = false,
    // Task defaults
    val defaultReminderOffsetMinutes: Int = -1, // -1 = none, 0, 15, 60, 1440
    val defaultListId: Long = -1L, // -1 = Inbox
    val defaultPriority: Int = TaskPriority.NONE,
    val defaultDueRule: DefaultDueRule = DefaultDueRule.NOW,
    val autoNlpOnSave: Boolean = false,
    val taskSortOrder: TaskSortOrder = TaskSortOrder.DUE_DATE,
    val taskSortAscending: Boolean = false,
    // Swipe gestures
    val swipeRightAction: SwipeAction = SwipeAction.COMPLETE,
    val swipeLeftAction: SwipeAction = SwipeAction.DELETE,
    // Bottom nav visibility
    val showNavCalendar: Boolean = true,
    val showNavHabits: Boolean = true,
    val showNavFocus: Boolean = true,
    val showNavCountdown: Boolean = true,
    // Privacy & Notifications
    val lockScreenHideContent: Boolean = false,
    val dailyDigestEnabled: Boolean = false,
    val dailyDigestTimeHm: String = "20:00",
    val notificationBannerDismissed: Boolean = false,
    val habitHapticsEnabled: Boolean = true,
    val silentModeForceVibrate: Boolean = true,
    val reminderPersistentRetryEnabled: Boolean = false,
    // Focus config
    val focusPomodoroMinutes: Int = 25,
    val focusShortBreakMinutes: Int = 5,
    val focusLongBreakMinutes: Int = 15,
    val focusLongBreakInterval: Int = 4,
    val focusAutoStartBreak: Boolean = false,
    val focusAutoStartPomodoro: Boolean = false,
    val focusDailyGoalMinutes: Int = 60,
    val focusWhiteNoiseEnabled: Boolean = false,
    val focusMinimalNightTheme: Boolean = false,
    val focusVibrateOnComplete: Boolean = true,
    val focusGoalExcludedTaskIds: Set<Long> = emptySet(),
    val focusGoalExcludedKeywords: Set<String> = emptySet(),
    // Courses
    val semesterStartDateIso: String = "",
    // System calendar
    val systemCalendarTwoWaySync: Boolean = false,
    // Widgets
    val widgetDisplayCount: Int = 5, // 3, 5, 8, or 0 = unlimited scrollable
    val widgetThemeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val widgetBgOpacity: WidgetBgOpacity = WidgetBgOpacity.SOLID,
    val widgetTaskScope: WidgetTaskScope = WidgetTaskScope.TODAY_AND_OVERDUE,
    // Backup status
    val lastBackupAt: Long = 0L,
    val lastBackupCount: Int = 0,
    val lastBackupError: String = "",
    // Settings page layout customization
    val settingsSectionOrder: List<SettingsSectionId> = SettingsSectionId.defaultOrder,
    val settingsExpandedSections: Set<SettingsSectionId> = emptySet(),
    // Achievement custom rewards & claimed status
    val achievementRewards: Map<String, String> = emptyMap(),
    val claimedAchievementRewards: Set<String> = emptySet(),
    // Behavioral motivation & daily ritual state
    val dailyMitDateIso: String = "",
    val dailyMitTaskIds: List<Long> = emptyList(),
    val focusCalmAbortEnabled: Boolean = true,
    val focusAbortReasonsJson: String = "{}",
    val streakShieldDatesCsv: String = "",
    val eveningWindDownTimeHm: String = "21:30",
    val eveningReflectionsJson: String = "{}",
    // v2.0.2 Behavioral psychology & retention state
    val morningEnergyDateIso: String = "",
    val morningEnergyLevel: Int = 1, // 0 = low, 1 = steady, 2 = high
    val morningStartDismissedDateIso: String = "",
    val taskEstimatedPomodorosJson: String = "{}",
    val habitCueAndFallbackJson: String = "{}",
    val rewardShopItemsJson: String = "",
    val rewardRedemptionsJson: String = "[]",
    val rewardArchivedSpentBeans: Int = 0,
    val archivedEveningReflectionCount: Int = 0,
    val archivedUnplannedWinsCount: Int = 0,
    val archivedNotToDoKeptCount: Int = 0,
    val pinnedGoalCountdownId: Long = -1L,
    val pinnedGoalLinkTag: String = "",
    // v2.0.3 Retention, Rituals, Procrastination Radar, DND & Habit Stacking
    val weeklyPlanWeekIso: String = "",
    val weeklyBig3Json: String = "[]",
    val taskPostponeCountsJson: String = "{}",
    val focusAutoDndEnabled: Boolean = false,
    val habitRoutineGroupsJson: String = "{}",
    val unplannedWinsJson: String = "[]",
    val morningReminderEnabled: Boolean = true,
    val morningReminderTimeHm: String = "08:30",
    val eveningReminderEnabled: Boolean = true,
    val weeklyReviewReminderEnabled: Boolean = true,
    val weeklyReviewReminderTimeHm: String = "20:30",
    val streakRescueReminderEnabled: Boolean = true,
    // v2.0.4 Momentum Pro: Flip-to-Focus, Stake Commitment, Break Recovery, Dual Soundscape, Challenges, Contracts, Capsules, Minimal Workspace
    val flipToFocusEnabled: Boolean = false,
    val breakKeepBlockingEnabled: Boolean = false,
    val focusNoteToSelf: String = "",
    val focusCompanionEnabled: Boolean = true,
    val focusSecondarySoundTrack: String = "NONE",
    val focusSecondarySoundVolume: Float = 0.45f,
    val minimalHomeWorkspace: Boolean = false,
    val stakeRecoveryPoolBeans: Int = 0,
    val stakeBonusBeansEarned: Int = 0,
    val weeklyChallengeWeekIso: String = "",
    val weeklyChallengeClaimedIdsCsv: String = "",
    val activeDisciplineContractJson: String = "",
    val completedContractsJson: String = "[]",
    val timeCapsulesJson: String = "[]",
    // v2.0.7 Persistent Today MIT completion snapshots & delayed Recycle Bin purge retention
    val dailyMitClearedDateIso: String = "",
    val dailyMitDoneSnapshotsJson: String = "[]",
    val trashPurgeDelayDays: Int = 7,
    // v2.0.9 Discipline Plus: Not-To-Do, Next Morning Domino, WOOP, 10s Prelude, Welcome Back, Commemorative Seals
    val notToDoJson: String = "[]",
    val nextMorningDominoDateIso: String = "",
    val nextMorningDominoTaskId: Long = 0L,
    val nextMorningDominoTitle: String = "",
    val nextMorningDominoFirstStep: String = "",
    val taskWoopPlansJson: String = "{}",
    val taskPrerequisitesJson: String = "{}",
    val focusBreathPreludeEnabled: Boolean = true,
    val focusFlowtimeAutoOvertime: Boolean = false,
    val lastActiveDateIso: String = "",
    val welcomeBackDismissedDateIso: String = "",
    val unlockedSealIdsCsv: String = "",
    val equippedSealId: String = "",
    // v2.0.10 Daily meal & sleep routine bands for Calendar Day View
    val dailyRoutineJson: String = "",
    // v2.0.11 Home workspace module visibility & Day View pinch-zoom density
    val homeShowHeroCard: Boolean = true,
    val homeShowQuickTools: Boolean = true,
    val homeShowGoalBanner: Boolean = true,
    val homeShowRitualBanners: Boolean = true,
    val homeShowWeeklyBig3: Boolean = false,
    val calendarDayHourHeightDp: Float = 62f,
    val expandedSubtaskTaskIds: Set<Long> = emptySet(),
    val expandedHabitGroupIds: Set<Long> = emptySet(),
    val focusCountdownMinutes: Int = 15,
    val coursesHideWeekend: Boolean = false,
    val calendarViewMode: String = "MONTH",
    val focusSelectedTab: Int = 0,
    val habitsOnlyToday: Boolean = true,
    val habitsWeeklyMatrix: Boolean = false,
    val countdownFilterMode: String = "ALL",
    val countdownSortMode: String = "SOONEST",
    val countdownExpandPast: Boolean = false,
    val statsSubTab: String = "OVERVIEW",
    val statsGranularity: String = "WEEK"
)

class PreferencesRepository(private val context: Context) {
    private val ds = context.shichengDataStore

    @Volatile
    var lastKnownPreferences: AppPreferences? = null
        private set

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val GUIDE_SEEDED = booleanPreferencesKey("guide_seeded")
        val GUIDE_TASKS_MIGRATED = booleanPreferencesKey("guide_tasks_migrated")
        val LAST_VERSION_CODE = intPreferencesKey("last_version_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val WEEK_START_DAY = intPreferencesKey("week_start_day")
        val SHOW_LUNAR = booleanPreferencesKey("show_lunar")
        val SHOW_HOLIDAYS = booleanPreferencesKey("show_holidays")
        val CALENDAR_SHOW_COURSES = booleanPreferencesKey("calendar_show_courses")
        val AGENDA_RANGE_DAYS = intPreferencesKey("agenda_range_days")
        val ICON_ALIAS = stringPreferencesKey("icon_alias")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT = intPreferencesKey("app_lock_timeout")
        val APP_BLOCKER_ENABLED = booleanPreferencesKey("app_blocker_enabled")
        val BLOCKER_WHITELIST = stringSetPreferencesKey("blocker_whitelist")
        val BLOCKER_WHITELIST_INIT = booleanPreferencesKey("blocker_whitelist_init")
        val DEF_REMINDER = intPreferencesKey("def_reminder")
        val DEF_LIST_ID = longPreferencesKey("def_list_id")
        val DEF_PRIORITY = intPreferencesKey("def_priority")
        val DEF_DUE_RULE = stringPreferencesKey("def_due_rule")
        val AUTO_NLP = booleanPreferencesKey("auto_nlp")
        val TASK_SORT = stringPreferencesKey("task_sort")
        val TASK_SORT_ASC = booleanPreferencesKey("task_sort_asc")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val NAV_CALENDAR = booleanPreferencesKey("nav_calendar")
        val NAV_HABITS = booleanPreferencesKey("nav_habits")
        val NAV_FOCUS = booleanPreferencesKey("nav_focus")
        val NAV_COUNTDOWN = booleanPreferencesKey("nav_countdown")
        val LOCKSCREEN_HIDE = booleanPreferencesKey("lockscreen_hide")
        val DAILY_DIGEST_ON = booleanPreferencesKey("daily_digest_on")
        val DAILY_DIGEST_TIME = stringPreferencesKey("daily_digest_time")
        val NOTIF_BANNER_DISMISSED = booleanPreferencesKey("notif_banner_dismissed")
        val HABIT_HAPTICS_ENABLED = booleanPreferencesKey("habit_haptics_enabled")
        val SILENT_MODE_FORCE_VIBRATE = booleanPreferencesKey("silent_mode_force_vibrate")
        val REMINDER_PERSISTENT_RETRY_ENABLED = booleanPreferencesKey("reminder_persistent_retry_enabled")
        val FOCUS_POMO = intPreferencesKey("focus_pomo")
        val FOCUS_SHORT = intPreferencesKey("focus_short")
        val FOCUS_LONG = intPreferencesKey("focus_long")
        val FOCUS_INTERVAL = intPreferencesKey("focus_interval")
        val FOCUS_AUTO_BREAK = booleanPreferencesKey("focus_auto_break")
        val FOCUS_AUTO_POMO = booleanPreferencesKey("focus_auto_pomo")
        val FOCUS_DAILY_GOAL = intPreferencesKey("focus_daily_goal")
        val FOCUS_WHITE_NOISE = booleanPreferencesKey("focus_white_noise")
        val FOCUS_MINIMAL_NIGHT = booleanPreferencesKey("focus_minimal_night")
        val FOCUS_VIBRATE_COMPLETE = booleanPreferencesKey("focus_vibrate_complete")
        val FOCUS_GOAL_EXCLUDED_TASK_IDS = stringSetPreferencesKey("focus_goal_excluded_task_ids")
        val FOCUS_GOAL_EXCLUDED_KEYWORDS = stringSetPreferencesKey("focus_goal_excluded_keywords")
        val SEMESTER_START = stringPreferencesKey("semester_start")
        val SYS_CAL_TWO_WAY = booleanPreferencesKey("sys_cal_two_way")
        val WIDGET_COUNT = intPreferencesKey("widget_count")
        val WIDGET_THEME = stringPreferencesKey("widget_theme")
        val WIDGET_OPACITY = stringPreferencesKey("widget_opacity")
        val WIDGET_TASK_SCOPE = stringPreferencesKey("widget_task_scope")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LAST_BACKUP_COUNT = intPreferencesKey("last_backup_count")
        val LAST_BACKUP_ERR = stringPreferencesKey("last_backup_err")
        val SETTINGS_SECTION_ORDER = stringPreferencesKey("settings_section_order")
        val SETTINGS_EXPANDED_SECTIONS = stringSetPreferencesKey("settings_expanded_sections")
        val ACHIEVEMENT_REWARDS_JSON = stringPreferencesKey("achievement_rewards_json")
        val CLAIMED_ACHIEVEMENT_REWARDS = stringSetPreferencesKey("claimed_achievement_rewards")
        val DAILY_MIT_DATE_ISO = stringPreferencesKey("daily_mit_date_iso")
        val DAILY_MIT_TASK_IDS_CSV = stringPreferencesKey("daily_mit_task_ids_csv")
        val FOCUS_CALM_ABORT_ENABLED = booleanPreferencesKey("focus_calm_abort_enabled")
        val FOCUS_ABORT_REASONS_JSON = stringPreferencesKey("focus_abort_reasons_json")
        val STREAK_SHIELD_DATES_CSV = stringPreferencesKey("streak_shield_dates_csv")
        val EVENING_WINDDOWN_TIME = stringPreferencesKey("evening_winddown_time")
        val EVENING_REFLECTIONS_JSON = stringPreferencesKey("evening_reflections_json")
        val MORNING_ENERGY_DATE_ISO = stringPreferencesKey("morning_energy_date_iso")
        val MORNING_ENERGY_LEVEL = intPreferencesKey("morning_energy_level")
        val MORNING_START_DISMISSED_DATE_ISO = stringPreferencesKey("morning_start_dismissed_date_iso")
        val TASK_ESTIMATED_POMODOROS_JSON = stringPreferencesKey("task_estimated_pomodoros_json")
        val HABIT_CUE_FALLBACK_JSON = stringPreferencesKey("habit_cue_fallback_json")
        val REWARD_SHOP_ITEMS_JSON = stringPreferencesKey("reward_shop_items_json")
        val REWARD_REDEMPTIONS_JSON = stringPreferencesKey("reward_redemptions_json")
        val REWARD_ARCHIVED_SPENT_BEANS = intPreferencesKey("reward_archived_spent_beans")
        val ARCHIVED_EVENING_REFLECTION_COUNT = intPreferencesKey("archived_evening_reflection_count")
        val ARCHIVED_UNPLANNED_WINS_COUNT = intPreferencesKey("archived_unplanned_wins_count")
        val ARCHIVED_NOT_TO_DO_KEPT_COUNT = intPreferencesKey("archived_not_to_do_kept_count")
        val PINNED_GOAL_COUNTDOWN_ID = longPreferencesKey("pinned_goal_countdown_id")
        val PINNED_GOAL_LINK_TAG = stringPreferencesKey("pinned_goal_link_tag")
        val WEEKLY_PLAN_WEEK_ISO = stringPreferencesKey("weekly_plan_week_iso")
        val WEEKLY_BIG3_JSON = stringPreferencesKey("weekly_big3_json")
        val TASK_POSTPONE_COUNTS_JSON = stringPreferencesKey("task_postpone_counts_json")
        val FOCUS_AUTO_DND_ENABLED = booleanPreferencesKey("focus_auto_dnd_enabled")
        val HABIT_ROUTINE_GROUPS_JSON = stringPreferencesKey("habit_routine_groups_json")
        val UNPLANNED_WINS_JSON = stringPreferencesKey("unplanned_wins_json")
        val MORNING_REMINDER_ENABLED = booleanPreferencesKey("morning_reminder_enabled")
        val MORNING_REMINDER_TIME = stringPreferencesKey("morning_reminder_time")
        val EVENING_REMINDER_ENABLED = booleanPreferencesKey("evening_reminder_enabled")
        val WEEKLY_REVIEW_REMINDER_ENABLED = booleanPreferencesKey("weekly_review_reminder_enabled")
        val WEEKLY_REVIEW_REMINDER_TIME = stringPreferencesKey("weekly_review_reminder_time")
        val STREAK_RESCUE_REMINDER_ENABLED = booleanPreferencesKey("streak_rescue_reminder_enabled")
        val FLIP_TO_FOCUS_ENABLED = booleanPreferencesKey("flip_to_focus_enabled")
        val BREAK_KEEP_BLOCKING_ENABLED = booleanPreferencesKey("break_keep_blocking_enabled")
        val FOCUS_NOTE_TO_SELF = stringPreferencesKey("focus_note_to_self")
        val FOCUS_COMPANION_ENABLED = booleanPreferencesKey("focus_companion_enabled")
        val FOCUS_SECONDARY_SOUND_TRACK = stringPreferencesKey("focus_secondary_sound_track")
        val FOCUS_SECONDARY_SOUND_VOLUME = floatPreferencesKey("focus_secondary_sound_volume")
        val MINIMAL_HOME_WORKSPACE = booleanPreferencesKey("minimal_home_workspace")
        val STAKE_RECOVERY_POOL_BEANS = intPreferencesKey("stake_recovery_pool_beans")
        val STAKE_BONUS_BEANS_EARNED = intPreferencesKey("stake_bonus_beans_earned")
        val WEEKLY_CHALLENGE_WEEK_ISO = stringPreferencesKey("weekly_challenge_week_iso")
        val WEEKLY_CHALLENGE_CLAIMED_IDS_CSV = stringPreferencesKey("weekly_challenge_claimed_ids_csv")
        val ACTIVE_DISCIPLINE_CONTRACT_JSON = stringPreferencesKey("active_discipline_contract_json")
        val COMPLETED_CONTRACTS_JSON = stringPreferencesKey("completed_contracts_json")
        val TIME_CAPSULES_JSON = stringPreferencesKey("time_capsules_json")
        val DAILY_MIT_CLEARED_DATE_ISO = stringPreferencesKey("daily_mit_cleared_date_iso")
        val DAILY_MIT_DONE_SNAPSHOTS_JSON = stringPreferencesKey("daily_mit_done_snapshots_json")
        val TRASH_PURGE_DELAY_DAYS = intPreferencesKey("trash_purge_delay_days")
        val NOT_TO_DO_JSON = stringPreferencesKey("not_to_do_json")
        val NEXT_MORNING_DOMINO_DATE_ISO = stringPreferencesKey("next_morning_domino_date_iso")
        val NEXT_MORNING_DOMINO_TASK_ID = longPreferencesKey("next_morning_domino_task_id")
        val NEXT_MORNING_DOMINO_TITLE = stringPreferencesKey("next_morning_domino_title")
        val NEXT_MORNING_DOMINO_FIRST_STEP = stringPreferencesKey("next_morning_domino_first_step")
        val TASK_WOOP_PLANS_JSON = stringPreferencesKey("task_woop_plans_json")
        val TASK_PREREQUISITES_JSON = stringPreferencesKey("task_prerequisites_json")
        val FOCUS_BREATH_PRELUDE_ENABLED = booleanPreferencesKey("focus_breath_prelude_enabled")
        val FOCUS_FLOWTIME_AUTO_OVERTIME = booleanPreferencesKey("focus_flowtime_auto_overtime")
        val LAST_ACTIVE_DATE_ISO = stringPreferencesKey("last_active_date_iso")
        val WELCOME_BACK_DISMISSED_DATE_ISO = stringPreferencesKey("welcome_back_dismissed_date_iso")
        val UNLOCKED_SEAL_IDS_CSV = stringPreferencesKey("unlocked_seal_ids_csv")
        val EQUIPPED_SEAL_ID = stringPreferencesKey("equipped_seal_id")
        val DAILY_ROUTINE_JSON = stringPreferencesKey("daily_routine_json")
        val HOME_SHOW_HERO_CARD = booleanPreferencesKey("home_show_hero_card")
        val HOME_SHOW_QUICK_TOOLS = booleanPreferencesKey("home_show_quick_tools")
        val HOME_SHOW_GOAL_BANNER = booleanPreferencesKey("home_show_goal_banner")
        val HOME_SHOW_RITUAL_BANNERS = booleanPreferencesKey("home_show_ritual_banners")
        val HOME_SHOW_WEEKLY_BIG3 = booleanPreferencesKey("home_show_weekly_big3")
        val CALENDAR_DAY_HOUR_HEIGHT_DP = floatPreferencesKey("calendar_day_hour_height_dp")
        val EXPANDED_SUBTASK_TASK_IDS_CSV = stringPreferencesKey("expanded_subtask_task_ids_csv")
        val EXPANDED_HABIT_GROUP_IDS_CSV = stringPreferencesKey("expanded_habit_group_ids_csv")
        val FOCUS_COUNTDOWN_MINUTES = intPreferencesKey("focus_countdown_minutes")
        val COURSES_HIDE_WEEKEND = booleanPreferencesKey("courses_hide_weekend")
        val CALENDAR_VIEW_MODE = stringPreferencesKey("calendar_view_mode")
        val FOCUS_SELECTED_TAB = intPreferencesKey("focus_selected_tab")
        val HABITS_ONLY_TODAY = booleanPreferencesKey("habits_only_today")
        val HABITS_WEEKLY_MATRIX = booleanPreferencesKey("habits_weekly_matrix")
        val COUNTDOWN_FILTER_MODE = stringPreferencesKey("countdown_filter_mode")
        val COUNTDOWN_SORT_MODE = stringPreferencesKey("countdown_sort_mode")
        val COUNTDOWN_EXPAND_PAST = booleanPreferencesKey("countdown_expand_past")
        val STATS_SUB_TAB = stringPreferencesKey("stats_sub_tab")
        val STATS_GRANULARITY = stringPreferencesKey("stats_granularity")
    }

    private class RawCache<K, V>(private val parser: (K) -> V) {
        @Volatile private var entry: Pair<K, V>? = null

        fun get(key: K): V {
            val cached = entry
            if (cached != null && cached.first == key) return cached.second
            val computed = parser(key)
            entry = key to computed
            return computed
        }
    }

    private val themeModeCache = RawCache<String?, AppThemeMode> {
        runCatching { AppThemeMode.valueOf(it ?: "") }.getOrDefault(AppThemeMode.SYSTEM)
    }
    private val themeStyleCache = RawCache<String?, AppThemeStyle> {
        runCatching { AppThemeStyle.valueOf(it ?: "") }.getOrDefault(AppThemeStyle.AZURE_MIST)
    }
    private val iconAliasCache = RawCache<String?, IconAliasOption> {
        runCatching { IconAliasOption.valueOf(it ?: "") }.getOrDefault(IconAliasOption.BLUE)
    }
    private val defaultDueRuleCache = RawCache<String?, DefaultDueRule> {
        runCatching { DefaultDueRule.valueOf(it ?: "") }.getOrDefault(DefaultDueRule.NOW)
    }
    private val taskSortOrderCache = RawCache<String?, TaskSortOrder> {
        runCatching { TaskSortOrder.valueOf(it ?: "") }.getOrDefault(TaskSortOrder.DUE_DATE)
    }
    private val swipeRightCache = RawCache<String?, SwipeAction> {
        runCatching { SwipeAction.valueOf(it ?: "") }.getOrDefault(SwipeAction.COMPLETE)
    }
    private val swipeLeftCache = RawCache<String?, SwipeAction> {
        runCatching { SwipeAction.valueOf(it ?: "") }.getOrDefault(SwipeAction.DELETE)
    }
    private val widgetThemeModeCache = RawCache<String?, WidgetThemeMode> {
        runCatching { WidgetThemeMode.valueOf(it ?: "") }.getOrDefault(WidgetThemeMode.SYSTEM)
    }
    private val widgetBgOpacityCache = RawCache<String?, WidgetBgOpacity> {
        runCatching { WidgetBgOpacity.valueOf(it ?: "") }.getOrDefault(WidgetBgOpacity.SOLID)
    }
    private val widgetTaskScopeCache = RawCache<String?, WidgetTaskScope> {
        runCatching { WidgetTaskScope.valueOf(it ?: "") }.getOrDefault(WidgetTaskScope.TODAY_AND_OVERDUE)
    }
    private val excludedTaskIdsCache = RawCache<Set<String>?, Set<Long>> { raw ->
        if (raw.isNullOrEmpty()) emptySet() else raw.mapNotNull { it.toLongOrNull() }.toSet()
    }
    private val excludedKeywordsCache = RawCache<Set<String>?, Set<String>> { raw ->
        if (raw.isNullOrEmpty()) emptySet() else raw.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
    private val sectionOrderCache = RawCache<String?, List<SettingsSectionId>> {
        SettingsSectionId.normalizeOrder(it)
    }
    private val expandedSectionsCache = RawCache<Set<String>?, Set<SettingsSectionId>> {
        SettingsSectionId.parseExpandedSet(it)
    }
    private val achievementRewardsCache = RawCache<String?, Map<String, String>> {
        parseRewardsJson(it)
    }
    private val dailyMitIdsCache = RawCache<String?, List<Long>> { raw ->
        if (raw.isNullOrBlank()) emptyList()
        else raw.split(",").mapNotNull { it.trim().toLongOrNull() }.filter { it != 0L }.distinct().take(3)
    }
    private val expandedSubtaskIdsCache = RawCache<String?, Set<Long>> { raw ->
        if (raw.isNullOrBlank()) emptySet()
        else raw.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
    }
    private val expandedHabitGroupIdsCache = RawCache<String?, Set<Long>> { raw ->
        if (raw.isNullOrBlank()) emptySet()
        else raw.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
    }

    val preferencesFlow: Flow<AppPreferences> = ds.data.map { p ->
        AppPreferences(
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            guideSeeded = p[Keys.GUIDE_SEEDED] ?: false,
            guideTasksMigrated = p[Keys.GUIDE_TASKS_MIGRATED] ?: false,
            lastVersionCode = p[Keys.LAST_VERSION_CODE] ?: 0,
            themeMode = themeModeCache.get(p[Keys.THEME_MODE]),
            themeStyle = themeStyleCache.get(p[Keys.THEME_STYLE]),
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            weekStartDay = p[Keys.WEEK_START_DAY] ?: 1,
            showLunar = p[Keys.SHOW_LUNAR] ?: true,
            showHolidays = p[Keys.SHOW_HOLIDAYS] ?: true,
            calendarShowCourses = p[Keys.CALENDAR_SHOW_COURSES] ?: false,
            agendaRangeDays = p[Keys.AGENDA_RANGE_DAYS] ?: 30,
            iconAlias = iconAliasCache.get(p[Keys.ICON_ALIAS]),
            appLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: false,
            appLockTimeoutMinutes = p[Keys.APP_LOCK_TIMEOUT] ?: 0,
            appBlockerEnabled = p[Keys.APP_BLOCKER_ENABLED] ?: false,
            blockerWhitelist = p[Keys.BLOCKER_WHITELIST] ?: emptySet(),
            blockerWhitelistInitialized = p[Keys.BLOCKER_WHITELIST_INIT] ?: false,
            defaultReminderOffsetMinutes = p[Keys.DEF_REMINDER] ?: -1,
            defaultListId = p[Keys.DEF_LIST_ID] ?: -1L,
            defaultPriority = p[Keys.DEF_PRIORITY] ?: TaskPriority.NONE,
            defaultDueRule = defaultDueRuleCache.get(p[Keys.DEF_DUE_RULE]),
            autoNlpOnSave = p[Keys.AUTO_NLP] ?: false,
            taskSortOrder = taskSortOrderCache.get(p[Keys.TASK_SORT]),
            taskSortAscending = p[Keys.TASK_SORT_ASC] ?: false,
            swipeRightAction = swipeRightCache.get(p[Keys.SWIPE_RIGHT]),
            swipeLeftAction = swipeLeftCache.get(p[Keys.SWIPE_LEFT]),
            showNavCalendar = p[Keys.NAV_CALENDAR] ?: true,
            showNavHabits = p[Keys.NAV_HABITS] ?: true,
            showNavFocus = p[Keys.NAV_FOCUS] ?: true,
            showNavCountdown = p[Keys.NAV_COUNTDOWN] ?: true,
            lockScreenHideContent = p[Keys.LOCKSCREEN_HIDE] ?: false,
            dailyDigestEnabled = p[Keys.DAILY_DIGEST_ON] ?: false,
            dailyDigestTimeHm = p[Keys.DAILY_DIGEST_TIME] ?: "20:00",
            notificationBannerDismissed = p[Keys.NOTIF_BANNER_DISMISSED] ?: false,
            habitHapticsEnabled = p[Keys.HABIT_HAPTICS_ENABLED] ?: true,
            silentModeForceVibrate = p[Keys.SILENT_MODE_FORCE_VIBRATE] ?: true,
            reminderPersistentRetryEnabled = p[Keys.REMINDER_PERSISTENT_RETRY_ENABLED] ?: false,
            focusPomodoroMinutes = p[Keys.FOCUS_POMO] ?: 25,
            focusShortBreakMinutes = p[Keys.FOCUS_SHORT] ?: 5,
            focusLongBreakMinutes = p[Keys.FOCUS_LONG] ?: 15,
            focusLongBreakInterval = p[Keys.FOCUS_INTERVAL] ?: 4,
            focusAutoStartBreak = p[Keys.FOCUS_AUTO_BREAK] ?: false,
            focusAutoStartPomodoro = p[Keys.FOCUS_AUTO_POMO] ?: false,
            focusDailyGoalMinutes = p[Keys.FOCUS_DAILY_GOAL] ?: 60,
            focusWhiteNoiseEnabled = p[Keys.FOCUS_WHITE_NOISE] ?: false,
            focusMinimalNightTheme = p[Keys.FOCUS_MINIMAL_NIGHT] ?: false,
            focusVibrateOnComplete = p[Keys.FOCUS_VIBRATE_COMPLETE] ?: true,
            focusGoalExcludedTaskIds = excludedTaskIdsCache.get(p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS]),
            focusGoalExcludedKeywords = excludedKeywordsCache.get(p[Keys.FOCUS_GOAL_EXCLUDED_KEYWORDS]),
            semesterStartDateIso = p[Keys.SEMESTER_START] ?: "",
            systemCalendarTwoWaySync = p[Keys.SYS_CAL_TWO_WAY] ?: false,
            widgetDisplayCount = p[Keys.WIDGET_COUNT] ?: 5,
            widgetThemeMode = widgetThemeModeCache.get(p[Keys.WIDGET_THEME]),
            widgetBgOpacity = widgetBgOpacityCache.get(p[Keys.WIDGET_OPACITY]),
            widgetTaskScope = widgetTaskScopeCache.get(p[Keys.WIDGET_TASK_SCOPE]),
            lastBackupAt = p[Keys.LAST_BACKUP_AT] ?: 0L,
            lastBackupCount = p[Keys.LAST_BACKUP_COUNT] ?: 0,
            lastBackupError = p[Keys.LAST_BACKUP_ERR] ?: "",
            settingsSectionOrder = sectionOrderCache.get(p[Keys.SETTINGS_SECTION_ORDER]),
            settingsExpandedSections = expandedSectionsCache.get(p[Keys.SETTINGS_EXPANDED_SECTIONS]),
            achievementRewards = achievementRewardsCache.get(p[Keys.ACHIEVEMENT_REWARDS_JSON]),
            claimedAchievementRewards = p[Keys.CLAIMED_ACHIEVEMENT_REWARDS] ?: emptySet(),
            dailyMitDateIso = p[Keys.DAILY_MIT_DATE_ISO] ?: "",
            dailyMitTaskIds = dailyMitIdsCache.get(p[Keys.DAILY_MIT_TASK_IDS_CSV]),
            focusCalmAbortEnabled = p[Keys.FOCUS_CALM_ABORT_ENABLED] ?: true,
            focusAbortReasonsJson = p[Keys.FOCUS_ABORT_REASONS_JSON] ?: "{}",
            streakShieldDatesCsv = p[Keys.STREAK_SHIELD_DATES_CSV] ?: "",
            eveningWindDownTimeHm = p[Keys.EVENING_WINDDOWN_TIME] ?: "21:30",
            eveningReflectionsJson = p[Keys.EVENING_REFLECTIONS_JSON] ?: "{}",
            morningEnergyDateIso = p[Keys.MORNING_ENERGY_DATE_ISO] ?: "",
            morningEnergyLevel = (p[Keys.MORNING_ENERGY_LEVEL] ?: 1).coerceIn(0, 2),
            morningStartDismissedDateIso = p[Keys.MORNING_START_DISMISSED_DATE_ISO] ?: "",
            taskEstimatedPomodorosJson = p[Keys.TASK_ESTIMATED_POMODOROS_JSON] ?: "{}",
            habitCueAndFallbackJson = p[Keys.HABIT_CUE_FALLBACK_JSON] ?: "{}",
            rewardShopItemsJson = p[Keys.REWARD_SHOP_ITEMS_JSON] ?: "",
            rewardRedemptionsJson = p[Keys.REWARD_REDEMPTIONS_JSON] ?: "[]",
            rewardArchivedSpentBeans = (p[Keys.REWARD_ARCHIVED_SPENT_BEANS] ?: 0).coerceAtLeast(0),
            archivedEveningReflectionCount = (p[Keys.ARCHIVED_EVENING_REFLECTION_COUNT] ?: 0).coerceAtLeast(0),
            archivedUnplannedWinsCount = (p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] ?: 0).coerceAtLeast(0),
            archivedNotToDoKeptCount = (p[Keys.ARCHIVED_NOT_TO_DO_KEPT_COUNT] ?: 0).coerceAtLeast(0),
            pinnedGoalCountdownId = p[Keys.PINNED_GOAL_COUNTDOWN_ID] ?: -1L,
            pinnedGoalLinkTag = p[Keys.PINNED_GOAL_LINK_TAG] ?: "",
            weeklyPlanWeekIso = p[Keys.WEEKLY_PLAN_WEEK_ISO] ?: "",
            weeklyBig3Json = p[Keys.WEEKLY_BIG3_JSON] ?: "[]",
            taskPostponeCountsJson = p[Keys.TASK_POSTPONE_COUNTS_JSON] ?: "{}",
            focusAutoDndEnabled = p[Keys.FOCUS_AUTO_DND_ENABLED] ?: false,
            habitRoutineGroupsJson = p[Keys.HABIT_ROUTINE_GROUPS_JSON] ?: "{}",
            unplannedWinsJson = p[Keys.UNPLANNED_WINS_JSON] ?: "[]",
            morningReminderEnabled = p[Keys.MORNING_REMINDER_ENABLED] ?: true,
            morningReminderTimeHm = p[Keys.MORNING_REMINDER_TIME] ?: "08:30",
            eveningReminderEnabled = p[Keys.EVENING_REMINDER_ENABLED] ?: true,
            weeklyReviewReminderEnabled = p[Keys.WEEKLY_REVIEW_REMINDER_ENABLED] ?: true,
            weeklyReviewReminderTimeHm = p[Keys.WEEKLY_REVIEW_REMINDER_TIME] ?: "20:30",
            streakRescueReminderEnabled = p[Keys.STREAK_RESCUE_REMINDER_ENABLED] ?: true,
            flipToFocusEnabled = p[Keys.FLIP_TO_FOCUS_ENABLED] ?: false,
            breakKeepBlockingEnabled = p[Keys.BREAK_KEEP_BLOCKING_ENABLED] ?: false,
            focusNoteToSelf = p[Keys.FOCUS_NOTE_TO_SELF] ?: "",
            focusCompanionEnabled = p[Keys.FOCUS_COMPANION_ENABLED] ?: true,
            focusSecondarySoundTrack = p[Keys.FOCUS_SECONDARY_SOUND_TRACK] ?: "NONE",
            focusSecondarySoundVolume = (p[Keys.FOCUS_SECONDARY_SOUND_VOLUME] ?: 0.45f).coerceIn(0f, 1f),
            minimalHomeWorkspace = p[Keys.MINIMAL_HOME_WORKSPACE] ?: false,
            stakeRecoveryPoolBeans = (p[Keys.STAKE_RECOVERY_POOL_BEANS] ?: 0).coerceAtLeast(0),
            stakeBonusBeansEarned = (p[Keys.STAKE_BONUS_BEANS_EARNED] ?: 0).coerceAtLeast(0),
            weeklyChallengeWeekIso = p[Keys.WEEKLY_CHALLENGE_WEEK_ISO] ?: "",
            weeklyChallengeClaimedIdsCsv = p[Keys.WEEKLY_CHALLENGE_CLAIMED_IDS_CSV] ?: "",
            activeDisciplineContractJson = p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] ?: "",
            completedContractsJson = p[Keys.COMPLETED_CONTRACTS_JSON] ?: "[]",
            timeCapsulesJson = p[Keys.TIME_CAPSULES_JSON] ?: "[]",
            dailyMitClearedDateIso = p[Keys.DAILY_MIT_CLEARED_DATE_ISO] ?: "",
            dailyMitDoneSnapshotsJson = p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] ?: "[]",
            trashPurgeDelayDays = (p[Keys.TRASH_PURGE_DELAY_DAYS] ?: 7).coerceIn(0, 90),
            notToDoJson = p[Keys.NOT_TO_DO_JSON] ?: "[]",
            nextMorningDominoDateIso = p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] ?: "",
            nextMorningDominoTaskId = p[Keys.NEXT_MORNING_DOMINO_TASK_ID] ?: 0L,
            nextMorningDominoTitle = p[Keys.NEXT_MORNING_DOMINO_TITLE] ?: "",
            nextMorningDominoFirstStep = p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] ?: "",
            taskWoopPlansJson = p[Keys.TASK_WOOP_PLANS_JSON] ?: "{}",
            taskPrerequisitesJson = p[Keys.TASK_PREREQUISITES_JSON] ?: "{}",
            focusBreathPreludeEnabled = p[Keys.FOCUS_BREATH_PRELUDE_ENABLED] ?: true,
            focusFlowtimeAutoOvertime = p[Keys.FOCUS_FLOWTIME_AUTO_OVERTIME] ?: false,
            lastActiveDateIso = p[Keys.LAST_ACTIVE_DATE_ISO] ?: "",
            welcomeBackDismissedDateIso = p[Keys.WELCOME_BACK_DISMISSED_DATE_ISO] ?: "",
            unlockedSealIdsCsv = p[Keys.UNLOCKED_SEAL_IDS_CSV] ?: "",
            equippedSealId = p[Keys.EQUIPPED_SEAL_ID] ?: "",
            dailyRoutineJson = p[Keys.DAILY_ROUTINE_JSON] ?: "",
            homeShowHeroCard = p[Keys.HOME_SHOW_HERO_CARD] ?: true,
            homeShowQuickTools = p[Keys.HOME_SHOW_QUICK_TOOLS] ?: true,
            homeShowGoalBanner = p[Keys.HOME_SHOW_GOAL_BANNER] ?: true,
            homeShowRitualBanners = p[Keys.HOME_SHOW_RITUAL_BANNERS] ?: true,
            homeShowWeeklyBig3 = p[Keys.HOME_SHOW_WEEKLY_BIG3] ?: false,
            calendarDayHourHeightDp = (p[Keys.CALENDAR_DAY_HOUR_HEIGHT_DP] ?: 62f).coerceIn(36f, 110f),
            expandedSubtaskTaskIds = expandedSubtaskIdsCache.get(p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV]),
            expandedHabitGroupIds = expandedHabitGroupIdsCache.get(p[Keys.EXPANDED_HABIT_GROUP_IDS_CSV]),
            focusCountdownMinutes = (p[Keys.FOCUS_COUNTDOWN_MINUTES] ?: 15).coerceIn(1, 360),
            coursesHideWeekend = p[Keys.COURSES_HIDE_WEEKEND] ?: false,
            calendarViewMode = p[Keys.CALENDAR_VIEW_MODE] ?: "MONTH",
            focusSelectedTab = (p[Keys.FOCUS_SELECTED_TAB] ?: 0).coerceIn(0, 2),
            habitsOnlyToday = p[Keys.HABITS_ONLY_TODAY] ?: true,
            habitsWeeklyMatrix = p[Keys.HABITS_WEEKLY_MATRIX] ?: false,
            countdownFilterMode = p[Keys.COUNTDOWN_FILTER_MODE] ?: "ALL",
            countdownSortMode = p[Keys.COUNTDOWN_SORT_MODE] ?: "SOONEST",
            countdownExpandPast = p[Keys.COUNTDOWN_EXPAND_PAST] ?: false,
            statsSubTab = p[Keys.STATS_SUB_TAB] ?: "OVERVIEW",
            statsGranularity = p[Keys.STATS_GRANULARITY] ?: "WEEK"
        ).also { lastKnownPreferences = it }
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(done: Boolean) = ds.edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setGuideSeeded(seeded: Boolean) = ds.edit { it[Keys.GUIDE_SEEDED] = seeded }
    suspend fun setGuideTasksMigrated(migrated: Boolean) = ds.edit { it[Keys.GUIDE_TASKS_MIGRATED] = migrated }
    suspend fun setLastVersionCode(code: Int) = ds.edit { it[Keys.LAST_VERSION_CODE] = code }
    suspend fun setThemeMode(mode: AppThemeMode) = ds.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setThemeStyle(style: AppThemeStyle, lockModeToStyle: Boolean = true) = ds.edit {
        it[Keys.THEME_STYLE] = style.name
        if (lockModeToStyle) {
            it[Keys.THEME_MODE] = if (style.isDark) AppThemeMode.DARK.name else AppThemeMode.LIGHT.name
        }
    }
    suspend fun setDynamicColor(enabled: Boolean) = ds.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setWeekStartDay(day: Int) = ds.edit { it[Keys.WEEK_START_DAY] = day }
    suspend fun setShowLunar(show: Boolean) = ds.edit { it[Keys.SHOW_LUNAR] = show }
    suspend fun setShowHolidays(show: Boolean) = ds.edit { it[Keys.SHOW_HOLIDAYS] = show }
    suspend fun setCalendarShowCourses(show: Boolean) = ds.edit { it[Keys.CALENDAR_SHOW_COURSES] = show }
    suspend fun setAgendaRangeDays(days: Int) = ds.edit { it[Keys.AGENDA_RANGE_DAYS] = days }
    suspend fun setIconAlias(alias: IconAliasOption) = ds.edit { it[Keys.ICON_ALIAS] = alias.name }
    suspend fun setAppLockEnabled(enabled: Boolean) = ds.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    suspend fun setAppLockTimeout(minutes: Int) = ds.edit { it[Keys.APP_LOCK_TIMEOUT] = minutes }
    suspend fun setAppBlockerEnabled(enabled: Boolean) = ds.edit { it[Keys.APP_BLOCKER_ENABLED] = enabled }
    suspend fun setBlockerWhitelist(packages: Set<String>) = ds.edit {
        it[Keys.BLOCKER_WHITELIST] = packages
        it[Keys.BLOCKER_WHITELIST_INIT] = true
    }
    suspend fun setDefaultReminder(offset: Int) = ds.edit { it[Keys.DEF_REMINDER] = offset }
    suspend fun setDefaultListId(id: Long) = ds.edit { it[Keys.DEF_LIST_ID] = id }
    suspend fun setDefaultPriority(priority: Int) = ds.edit { it[Keys.DEF_PRIORITY] = priority }
    suspend fun setDefaultDueRule(rule: DefaultDueRule) = ds.edit { it[Keys.DEF_DUE_RULE] = rule.name }
    suspend fun setAutoNlpOnSave(enabled: Boolean) = ds.edit { it[Keys.AUTO_NLP] = enabled }
    suspend fun setTaskSortOrder(order: TaskSortOrder) = ds.edit { it[Keys.TASK_SORT] = order.name }
    suspend fun setTaskSortAscending(ascending: Boolean) = ds.edit { it[Keys.TASK_SORT_ASC] = ascending }
    suspend fun setSwipeRightAction(action: SwipeAction) = ds.edit { it[Keys.SWIPE_RIGHT] = action.name }
    suspend fun setSwipeLeftAction(action: SwipeAction) = ds.edit { it[Keys.SWIPE_LEFT] = action.name }
    suspend fun setNavVisibility(calendar: Boolean? = null, habits: Boolean? = null, focus: Boolean? = null, countdown: Boolean? = null) = ds.edit {
        calendar?.let { v -> it[Keys.NAV_CALENDAR] = v }
        habits?.let { v -> it[Keys.NAV_HABITS] = v }
        focus?.let { v -> it[Keys.NAV_FOCUS] = v }
        countdown?.let { v -> it[Keys.NAV_COUNTDOWN] = v }
    }
    suspend fun setLockScreenHideContent(hide: Boolean) = ds.edit { it[Keys.LOCKSCREEN_HIDE] = hide }
    suspend fun setDailyDigest(enabled: Boolean, timeHm: String? = null) = ds.edit {
        it[Keys.DAILY_DIGEST_ON] = enabled
        timeHm?.let { t -> it[Keys.DAILY_DIGEST_TIME] = t }
    }
    suspend fun setNotificationBannerDismissed(dismissed: Boolean) = ds.edit { it[Keys.NOTIF_BANNER_DISMISSED] = dismissed }
    suspend fun setHabitHapticsEnabled(enabled: Boolean) = ds.edit { it[Keys.HABIT_HAPTICS_ENABLED] = enabled }
    suspend fun setSilentModeForceVibrate(enabled: Boolean) = ds.edit { it[Keys.SILENT_MODE_FORCE_VIBRATE] = enabled }
    suspend fun setReminderPersistentRetryEnabled(enabled: Boolean) = ds.edit { it[Keys.REMINDER_PERSISTENT_RETRY_ENABLED] = enabled }
    suspend fun updateFocusConfig(
        pomodoro: Int? = null,
        shortBreak: Int? = null,
        longBreak: Int? = null,
        interval: Int? = null,
        autoBreak: Boolean? = null,
        autoPomo: Boolean? = null,
        dailyGoal: Int? = null,
        whiteNoise: Boolean? = null,
        minimalNightTheme: Boolean? = null,
        vibrateOnComplete: Boolean? = null
    ) = ds.edit {
        pomodoro?.let { v -> it[Keys.FOCUS_POMO] = v.coerceIn(FocusDurationRules.POMODORO_MIN, FocusDurationRules.POMODORO_MAX) }
        shortBreak?.let { v -> it[Keys.FOCUS_SHORT] = v.coerceIn(FocusDurationRules.SHORT_BREAK_MIN, FocusDurationRules.SHORT_BREAK_MAX) }
        longBreak?.let { v -> it[Keys.FOCUS_LONG] = v.coerceIn(FocusDurationRules.LONG_BREAK_MIN, FocusDurationRules.LONG_BREAK_MAX) }
        interval?.let { v -> it[Keys.FOCUS_INTERVAL] = v.coerceIn(1, 12) }
        autoBreak?.let { v -> it[Keys.FOCUS_AUTO_BREAK] = v }
        autoPomo?.let { v -> it[Keys.FOCUS_AUTO_POMO] = v }
        dailyGoal?.let { v -> it[Keys.FOCUS_DAILY_GOAL] = v.coerceIn(10, 600) }
        whiteNoise?.let { v -> it[Keys.FOCUS_WHITE_NOISE] = v }
        minimalNightTheme?.let { v -> it[Keys.FOCUS_MINIMAL_NIGHT] = v }
        vibrateOnComplete?.let { v -> it[Keys.FOCUS_VIBRATE_COMPLETE] = v }
    }

    suspend fun toggleTaskExcludedFromFocusGoal(taskId: Long, excluded: Boolean) = ds.edit { p ->
        val cur = (p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] ?: emptySet()).toMutableSet()
        val key = taskId.toString()
        if (excluded) cur.add(key) else cur.remove(key)
        p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] = cur
    }

    suspend fun setFocusGoalExcludedKeywords(keywords: Set<String>) = ds.edit { p ->
        p[Keys.FOCUS_GOAL_EXCLUDED_KEYWORDS] = keywords
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    suspend fun toggleFocusGoalExcludedKeyword(keyword: String) = ds.edit { p ->
        val clean = keyword.trim()
        if (clean.isEmpty()) return@edit
        val cur = (p[Keys.FOCUS_GOAL_EXCLUDED_KEYWORDS] ?: emptySet()).toMutableSet()
        if (clean in cur) cur.remove(clean) else cur.add(clean)
        p[Keys.FOCUS_GOAL_EXCLUDED_KEYWORDS] = cur
    }
    suspend fun setSemesterStartDate(iso: String) = ds.edit { it[Keys.SEMESTER_START] = iso }
    suspend fun setSystemCalendarTwoWay(enabled: Boolean) = ds.edit { it[Keys.SYS_CAL_TWO_WAY] = enabled }
    suspend fun setWidgetDisplayCount(count: Int) = ds.edit { it[Keys.WIDGET_COUNT] = count }
    suspend fun setWidgetThemeMode(mode: WidgetThemeMode) = ds.edit { it[Keys.WIDGET_THEME] = mode.name }
    suspend fun setWidgetBgOpacity(opacity: WidgetBgOpacity) = ds.edit { it[Keys.WIDGET_OPACITY] = opacity.name }
    suspend fun setWidgetTaskScope(scope: WidgetTaskScope) = ds.edit { it[Keys.WIDGET_TASK_SCOPE] = scope.name }
    suspend fun recordBackupResult(at: Long, count: Int, error: String) = ds.edit {
        if (error.isEmpty()) {
            it[Keys.LAST_BACKUP_AT] = at
            it[Keys.LAST_BACKUP_COUNT] = count
        }
        it[Keys.LAST_BACKUP_ERR] = error
    }

    suspend fun setSettingsSectionOrder(order: List<SettingsSectionId>) = ds.edit {
        val normalized = SettingsSectionId.normalizeOrder(order.joinToString(",") { id -> id.name })
        it[Keys.SETTINGS_SECTION_ORDER] = normalized.joinToString(",") { id -> id.name }
    }

    suspend fun setSettingsExpandedSections(expanded: Set<SettingsSectionId>) = ds.edit {
        it[Keys.SETTINGS_EXPANDED_SECTIONS] = expanded.map { id -> id.name }.toSet()
    }

    suspend fun resetSettingsLayout() = ds.edit {
        it.remove(Keys.SETTINGS_SECTION_ORDER)
        it.remove(Keys.SETTINGS_EXPANDED_SECTIONS)
    }

    suspend fun setAchievementReward(badgeKey: String, rewardText: String) = ds.edit { p ->
        val map = parseRewardsJson(p[Keys.ACHIEVEMENT_REWARDS_JSON]).toMutableMap()
        val trimmed = rewardText.trim()
        if (trimmed.isEmpty()) {
            map.remove(badgeKey)
        } else {
            map[badgeKey] = trimmed.take(60)
        }
        p[Keys.ACHIEVEMENT_REWARDS_JSON] = serializeRewardsJson(map)
    }

    suspend fun setAchievementRewardClaimed(badgeKey: String, claimed: Boolean) = ds.edit { p ->
        val cur = (p[Keys.CLAIMED_ACHIEVEMENT_REWARDS] ?: emptySet()).toMutableSet()
        if (claimed) cur.add(badgeKey) else cur.remove(badgeKey)
        p[Keys.CLAIMED_ACHIEVEMENT_REWARDS] = cur
    }

    private fun parseRewardsJson(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(raw)
            val result = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    result[k] = v
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun serializeRewardsJson(map: Map<String, String>): String {
        val obj = org.json.JSONObject()
        map.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                obj.put(k, v)
            }
        }
        return obj.toString()
    }

    suspend fun restorePortablePreferences(
        pref: AppPreferences,
        hasExplicitWhitelist: Boolean = false
    ) = ds.edit { p ->
        p[Keys.THEME_MODE] = pref.themeMode.name
        p[Keys.THEME_STYLE] = pref.themeStyle.name
        p[Keys.DYNAMIC_COLOR] = pref.dynamicColor
        p[Keys.WEEK_START_DAY] = pref.weekStartDay
        p[Keys.SHOW_LUNAR] = pref.showLunar
        p[Keys.SHOW_HOLIDAYS] = pref.showHolidays
        p[Keys.CALENDAR_SHOW_COURSES] = pref.calendarShowCourses
        p[Keys.AGENDA_RANGE_DAYS] = pref.agendaRangeDays
        p[Keys.APP_LOCK_TIMEOUT] = pref.appLockTimeoutMinutes
        p[Keys.APP_BLOCKER_ENABLED] = pref.appBlockerEnabled
        if (hasExplicitWhitelist || pref.blockerWhitelist.isNotEmpty()) {
            p[Keys.BLOCKER_WHITELIST] = pref.blockerWhitelist
            p[Keys.BLOCKER_WHITELIST_INIT] = true
        }
        p[Keys.DEF_REMINDER] = pref.defaultReminderOffsetMinutes
        p[Keys.DEF_LIST_ID] = pref.defaultListId
        p[Keys.DEF_PRIORITY] = pref.defaultPriority
        p[Keys.DEF_DUE_RULE] = pref.defaultDueRule.name
        p[Keys.AUTO_NLP] = pref.autoNlpOnSave
        p[Keys.TASK_SORT] = pref.taskSortOrder.name
        p[Keys.TASK_SORT_ASC] = pref.taskSortAscending
        p[Keys.SWIPE_RIGHT] = pref.swipeRightAction.name
        p[Keys.SWIPE_LEFT] = pref.swipeLeftAction.name
        p[Keys.NAV_CALENDAR] = pref.showNavCalendar
        p[Keys.NAV_HABITS] = pref.showNavHabits
        p[Keys.NAV_FOCUS] = pref.showNavFocus
        p[Keys.NAV_COUNTDOWN] = pref.showNavCountdown
        p[Keys.LOCKSCREEN_HIDE] = pref.lockScreenHideContent
        p[Keys.DAILY_DIGEST_ON] = pref.dailyDigestEnabled
        p[Keys.DAILY_DIGEST_TIME] = pref.dailyDigestTimeHm
        p[Keys.HABIT_HAPTICS_ENABLED] = pref.habitHapticsEnabled
        p[Keys.SILENT_MODE_FORCE_VIBRATE] = pref.silentModeForceVibrate
        p[Keys.REMINDER_PERSISTENT_RETRY_ENABLED] = pref.reminderPersistentRetryEnabled
        p[Keys.FOCUS_POMO] = pref.focusPomodoroMinutes.coerceIn(FocusDurationRules.POMODORO_MIN, FocusDurationRules.POMODORO_MAX)
        p[Keys.FOCUS_SHORT] = pref.focusShortBreakMinutes.coerceIn(FocusDurationRules.SHORT_BREAK_MIN, FocusDurationRules.SHORT_BREAK_MAX)
        p[Keys.FOCUS_LONG] = pref.focusLongBreakMinutes.coerceIn(FocusDurationRules.LONG_BREAK_MIN, FocusDurationRules.LONG_BREAK_MAX)
        p[Keys.FOCUS_INTERVAL] = pref.focusLongBreakInterval.coerceIn(1, 12)
        p[Keys.FOCUS_AUTO_BREAK] = pref.focusAutoStartBreak
        p[Keys.FOCUS_AUTO_POMO] = pref.focusAutoStartPomodoro
        p[Keys.FOCUS_DAILY_GOAL] = pref.focusDailyGoalMinutes.coerceIn(10, 600)
        p[Keys.FOCUS_WHITE_NOISE] = pref.focusWhiteNoiseEnabled
        p[Keys.FOCUS_MINIMAL_NIGHT] = pref.focusMinimalNightTheme
        p[Keys.FOCUS_VIBRATE_COMPLETE] = pref.focusVibrateOnComplete
        p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] = pref.focusGoalExcludedTaskIds.map { it.toString() }.toSet()
        p[Keys.FOCUS_GOAL_EXCLUDED_KEYWORDS] = pref.focusGoalExcludedKeywords
        p[Keys.SEMESTER_START] = pref.semesterStartDateIso
        p[Keys.SYS_CAL_TWO_WAY] = pref.systemCalendarTwoWaySync
        p[Keys.WIDGET_COUNT] = pref.widgetDisplayCount
        p[Keys.WIDGET_THEME] = pref.widgetThemeMode.name
        p[Keys.WIDGET_OPACITY] = pref.widgetBgOpacity.name
        p[Keys.WIDGET_TASK_SCOPE] = pref.widgetTaskScope.name
        p[Keys.SETTINGS_SECTION_ORDER] = pref.settingsSectionOrder.joinToString(",") { it.name }
        p[Keys.SETTINGS_EXPANDED_SECTIONS] = pref.settingsExpandedSections.map { it.name }.toSet()
        p[Keys.ACHIEVEMENT_REWARDS_JSON] = serializeRewardsJson(pref.achievementRewards)
        p[Keys.CLAIMED_ACHIEVEMENT_REWARDS] = pref.claimedAchievementRewards
        p[Keys.DAILY_MIT_DATE_ISO] = pref.dailyMitDateIso
        p[Keys.DAILY_MIT_TASK_IDS_CSV] = pref.dailyMitTaskIds.joinToString(",")
        p[Keys.FOCUS_CALM_ABORT_ENABLED] = pref.focusCalmAbortEnabled
        p[Keys.FOCUS_ABORT_REASONS_JSON] = pref.focusAbortReasonsJson
        p[Keys.STREAK_SHIELD_DATES_CSV] = pref.streakShieldDatesCsv
        p[Keys.EVENING_WINDDOWN_TIME] = pref.eveningWindDownTimeHm
        p[Keys.EVENING_REFLECTIONS_JSON] = pref.eveningReflectionsJson
        p[Keys.MORNING_ENERGY_DATE_ISO] = pref.morningEnergyDateIso
        p[Keys.MORNING_ENERGY_LEVEL] = pref.morningEnergyLevel.coerceIn(0, 2)
        p[Keys.MORNING_START_DISMISSED_DATE_ISO] = pref.morningStartDismissedDateIso
        p[Keys.TASK_ESTIMATED_POMODOROS_JSON] = pref.taskEstimatedPomodorosJson
        p[Keys.HABIT_CUE_FALLBACK_JSON] = pref.habitCueAndFallbackJson
        p[Keys.REWARD_SHOP_ITEMS_JSON] = pref.rewardShopItemsJson
        p[Keys.REWARD_REDEMPTIONS_JSON] = pref.rewardRedemptionsJson
        p[Keys.REWARD_ARCHIVED_SPENT_BEANS] = pref.rewardArchivedSpentBeans.coerceAtLeast(0)
        p[Keys.ARCHIVED_EVENING_REFLECTION_COUNT] = pref.archivedEveningReflectionCount.coerceAtLeast(0)
        p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] = pref.archivedUnplannedWinsCount.coerceAtLeast(0)
        p[Keys.ARCHIVED_NOT_TO_DO_KEPT_COUNT] = pref.archivedNotToDoKeptCount.coerceAtLeast(0)
        p[Keys.PINNED_GOAL_COUNTDOWN_ID] = pref.pinnedGoalCountdownId
        p[Keys.PINNED_GOAL_LINK_TAG] = pref.pinnedGoalLinkTag
        p[Keys.WEEKLY_PLAN_WEEK_ISO] = pref.weeklyPlanWeekIso
        p[Keys.WEEKLY_BIG3_JSON] = pref.weeklyBig3Json
        p[Keys.TASK_POSTPONE_COUNTS_JSON] = pref.taskPostponeCountsJson
        p[Keys.FOCUS_AUTO_DND_ENABLED] = pref.focusAutoDndEnabled
        p[Keys.HABIT_ROUTINE_GROUPS_JSON] = pref.habitRoutineGroupsJson
        p[Keys.UNPLANNED_WINS_JSON] = pref.unplannedWinsJson
        p[Keys.MORNING_REMINDER_ENABLED] = pref.morningReminderEnabled
        p[Keys.MORNING_REMINDER_TIME] = pref.morningReminderTimeHm
        p[Keys.EVENING_REMINDER_ENABLED] = pref.eveningReminderEnabled
        p[Keys.WEEKLY_REVIEW_REMINDER_ENABLED] = pref.weeklyReviewReminderEnabled
        p[Keys.WEEKLY_REVIEW_REMINDER_TIME] = pref.weeklyReviewReminderTimeHm
        p[Keys.STREAK_RESCUE_REMINDER_ENABLED] = pref.streakRescueReminderEnabled
        p[Keys.FLIP_TO_FOCUS_ENABLED] = pref.flipToFocusEnabled
        p[Keys.BREAK_KEEP_BLOCKING_ENABLED] = pref.breakKeepBlockingEnabled
        p[Keys.FOCUS_NOTE_TO_SELF] = pref.focusNoteToSelf
        p[Keys.FOCUS_COMPANION_ENABLED] = pref.focusCompanionEnabled
        p[Keys.FOCUS_SECONDARY_SOUND_TRACK] = pref.focusSecondarySoundTrack
        p[Keys.FOCUS_SECONDARY_SOUND_VOLUME] = pref.focusSecondarySoundVolume.coerceIn(0f, 1f)
        p[Keys.MINIMAL_HOME_WORKSPACE] = pref.minimalHomeWorkspace
        p[Keys.STAKE_RECOVERY_POOL_BEANS] = pref.stakeRecoveryPoolBeans.coerceAtLeast(0)
        p[Keys.STAKE_BONUS_BEANS_EARNED] = pref.stakeBonusBeansEarned.coerceAtLeast(0)
        p[Keys.WEEKLY_CHALLENGE_WEEK_ISO] = pref.weeklyChallengeWeekIso
        p[Keys.WEEKLY_CHALLENGE_CLAIMED_IDS_CSV] = pref.weeklyChallengeClaimedIdsCsv
        p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] = pref.activeDisciplineContractJson
        p[Keys.COMPLETED_CONTRACTS_JSON] = pref.completedContractsJson
        p[Keys.TIME_CAPSULES_JSON] = pref.timeCapsulesJson
        p[Keys.DAILY_MIT_CLEARED_DATE_ISO] = pref.dailyMitClearedDateIso
        p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] = pref.dailyMitDoneSnapshotsJson
        p[Keys.TRASH_PURGE_DELAY_DAYS] = pref.trashPurgeDelayDays.coerceIn(0, 90)
        p[Keys.NOT_TO_DO_JSON] = pref.notToDoJson
        p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] = pref.nextMorningDominoDateIso
        p[Keys.NEXT_MORNING_DOMINO_TASK_ID] = pref.nextMorningDominoTaskId
        p[Keys.NEXT_MORNING_DOMINO_TITLE] = pref.nextMorningDominoTitle
        p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] = pref.nextMorningDominoFirstStep
        p[Keys.TASK_WOOP_PLANS_JSON] = pref.taskWoopPlansJson
        p[Keys.TASK_PREREQUISITES_JSON] = pref.taskPrerequisitesJson
        p[Keys.FOCUS_BREATH_PRELUDE_ENABLED] = pref.focusBreathPreludeEnabled
        p[Keys.FOCUS_FLOWTIME_AUTO_OVERTIME] = pref.focusFlowtimeAutoOvertime
        p[Keys.LAST_ACTIVE_DATE_ISO] = pref.lastActiveDateIso
        p[Keys.WELCOME_BACK_DISMISSED_DATE_ISO] = pref.welcomeBackDismissedDateIso
        p[Keys.UNLOCKED_SEAL_IDS_CSV] = pref.unlockedSealIdsCsv
        p[Keys.EQUIPPED_SEAL_ID] = pref.equippedSealId
        p[Keys.DAILY_ROUTINE_JSON] = pref.dailyRoutineJson
        p[Keys.HOME_SHOW_HERO_CARD] = pref.homeShowHeroCard
        p[Keys.HOME_SHOW_QUICK_TOOLS] = pref.homeShowQuickTools
        p[Keys.HOME_SHOW_GOAL_BANNER] = pref.homeShowGoalBanner
        p[Keys.HOME_SHOW_RITUAL_BANNERS] = pref.homeShowRitualBanners
        p[Keys.HOME_SHOW_WEEKLY_BIG3] = pref.homeShowWeeklyBig3
        p[Keys.CALENDAR_DAY_HOUR_HEIGHT_DP] = pref.calendarDayHourHeightDp.coerceIn(36f, 110f)
        p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV] = pref.expandedSubtaskTaskIds.joinToString(",")
        p[Keys.EXPANDED_HABIT_GROUP_IDS_CSV] = pref.expandedHabitGroupIds.joinToString(",")
        p[Keys.FOCUS_COUNTDOWN_MINUTES] = pref.focusCountdownMinutes.coerceIn(1, 360)
        p[Keys.COURSES_HIDE_WEEKEND] = pref.coursesHideWeekend
        p[Keys.CALENDAR_VIEW_MODE] = pref.calendarViewMode
        p[Keys.FOCUS_SELECTED_TAB] = pref.focusSelectedTab.coerceIn(0, 2)
        p[Keys.HABITS_ONLY_TODAY] = pref.habitsOnlyToday
        p[Keys.HABITS_WEEKLY_MATRIX] = pref.habitsWeeklyMatrix
        p[Keys.COUNTDOWN_FILTER_MODE] = pref.countdownFilterMode
        p[Keys.COUNTDOWN_SORT_MODE] = pref.countdownSortMode
        p[Keys.COUNTDOWN_EXPAND_PAST] = pref.countdownExpandPast
        p[Keys.STATS_SUB_TAB] = pref.statsSubTab
        p[Keys.STATS_GRANULARITY] = pref.statsGranularity
    }

    suspend fun setDailyMit(dateIso: String, taskIds: List<Long>) = ds.edit { p ->
        p[Keys.DAILY_MIT_DATE_ISO] = dateIso
        p[Keys.DAILY_MIT_TASK_IDS_CSV] = taskIds.distinct().take(3).joinToString(",")
    }

    suspend fun recordDailyMitDoneSnapshots(
        dateIso: String,
        doneItems: List<Pair<Long, String>>,
        markAllCleared: Boolean
    ) = ds.edit { p ->
        val existingArr = runCatching { org.json.JSONArray(p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        val byId = LinkedHashMap<Long, String>()
        for (i in 0 until existingArr.length()) {
            val o = existingArr.optJSONObject(i) ?: continue
            if (o.optString("dateIso") == dateIso) {
                val id = o.optLong("taskId", 0L)
                if (id != 0L) byId[id] = o.optString("title", "")
            }
        }
        doneItems.forEach { (id, title) ->
            if (id != 0L) byId[id] = title.ifBlank { "(无标题)" }
        }
        val nextArr = org.json.JSONArray()
        byId.entries.take(3).forEach { (id, title) ->
            nextArr.put(
                org.json.JSONObject().apply {
                    put("taskId", id)
                    put("title", title)
                    put("dateIso", dateIso)
                }
            )
        }
        p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] = nextArr.toString()
        if (markAllCleared) {
            p[Keys.DAILY_MIT_CLEARED_DATE_ISO] = dateIso
        }
    }

    suspend fun removeDailyMitDoneSnapshot(dateIso: String, taskId: Long) = ds.edit { p ->
        val existingArr = runCatching { org.json.JSONArray(p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        val nextArr = org.json.JSONArray()
        var removedFromSnapshots = false
        for (i in 0 until existingArr.length()) {
            val o = existingArr.optJSONObject(i) ?: continue
            if (o.optString("dateIso") == dateIso) {
                if (o.optLong("taskId", 0L) == taskId) {
                    removedFromSnapshots = true
                } else {
                    nextArr.put(o)
                }
            }
        }
        p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] = nextArr.toString()
        val isTodayMit = p[Keys.DAILY_MIT_DATE_ISO] == dateIso &&
            (p[Keys.DAILY_MIT_TASK_IDS_CSV] ?: "")
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .any { it == taskId }
        if ((removedFromSnapshots || isTodayMit) && p[Keys.DAILY_MIT_CLEARED_DATE_ISO] == dateIso) {
            p[Keys.DAILY_MIT_CLEARED_DATE_ISO] = ""
        }
    }

    suspend fun clearDailyMitAllClearedIfMatching(dateIso: String) = ds.edit { p ->
        if (p[Keys.DAILY_MIT_CLEARED_DATE_ISO] == dateIso) {
            p[Keys.DAILY_MIT_CLEARED_DATE_ISO] = ""
        }
    }

    suspend fun removeTaskFromDailyMitAndDomino(
        dateIso: String,
        taskId: Long,
        subtaskIds: Collection<Long> = emptyList()
    ) = ds.edit { p ->
        val removedMitIds = buildSet {
            if (taskId > 0L) add(taskId)
            subtaskIds.forEach { subId ->
                if (subId > 0L) add(com.example.core.MitTargetId.forSubtask(subId))
            }
        }
        if (removedMitIds.isNotEmpty()) {
            val rawMitCsv = p[Keys.DAILY_MIT_TASK_IDS_CSV]
            if (!rawMitCsv.isNullOrBlank()) {
                val keptMit = rawMitCsv.split(",")
                    .mapNotNull { it.trim().toLongOrNull() }
                    .filter { it !in removedMitIds }
                val nextMitCsv = keptMit.joinToString(",")
                if (nextMitCsv != rawMitCsv) {
                    p[Keys.DAILY_MIT_TASK_IDS_CSV] = nextMitCsv
                }
            }
            val existingArr = runCatching { org.json.JSONArray(p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            val nextArr = org.json.JSONArray()
            var snapshotRemoved = false
            for (i in 0 until existingArr.length()) {
                val o = existingArr.optJSONObject(i) ?: continue
                val id = o.optLong("taskId", 0L)
                if (o.optString("dateIso") == dateIso && id in removedMitIds) {
                    snapshotRemoved = true
                } else if (o.optString("dateIso") == dateIso) {
                    nextArr.put(o)
                }
            }
            if (snapshotRemoved) {
                p[Keys.DAILY_MIT_DONE_SNAPSHOTS_JSON] = nextArr.toString()
            }
            if (p[Keys.DAILY_MIT_CLEARED_DATE_ISO] == dateIso && (snapshotRemoved || p[Keys.DAILY_MIT_TASK_IDS_CSV].isNullOrBlank())) {
                p[Keys.DAILY_MIT_CLEARED_DATE_ISO] = ""
            }
        }
        if (taskId > 0L && (p[Keys.NEXT_MORNING_DOMINO_TASK_ID] ?: 0L) == taskId) {
            p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] = ""
            p[Keys.NEXT_MORNING_DOMINO_TASK_ID] = 0L
            p[Keys.NEXT_MORNING_DOMINO_TITLE] = ""
            p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] = ""
        }
    }

    suspend fun setTrashPurgeDelayDays(days: Int) = ds.edit { p ->
        p[Keys.TRASH_PURGE_DELAY_DAYS] = days.coerceIn(0, 90)
    }

    suspend fun setFocusCalmAbortEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.FOCUS_CALM_ABORT_ENABLED] = enabled
    }

    suspend fun recordFocusAbortReason(reason: String) = ds.edit { p ->
        val clean = reason.trim()
        if (clean.isEmpty()) return@edit
        val obj = runCatching { org.json.JSONObject(p[Keys.FOCUS_ABORT_REASONS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val prev = obj.optInt(clean, 0)
        obj.put(clean, prev + 1)
        p[Keys.FOCUS_ABORT_REASONS_JSON] = obj.toString()
    }

    suspend fun clearFocusAbortReasons() = ds.edit { p ->
        p[Keys.FOCUS_ABORT_REASONS_JSON] = "{}"
    }

    suspend fun addStreakShieldDate(dateIso: String) = ds.edit { p ->
        val existing = (p[Keys.STREAK_SHIELD_DATES_CSV] ?: "")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        existing.add(dateIso.trim())
        p[Keys.STREAK_SHIELD_DATES_CSV] = existing.sorted().takeLast(60).joinToString(",")
    }

    suspend fun setEveningWindDownTime(timeHm: String) = ds.edit { p ->
        p[Keys.EVENING_WINDDOWN_TIME] = timeHm
    }

    suspend fun saveEveningReflection(dateIso: String, rating: Int, note: String) = ds.edit { p ->
        val obj = runCatching { org.json.JSONObject(p[Keys.EVENING_REFLECTIONS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val entry = org.json.JSONObject().apply {
            put("rating", rating.coerceIn(1, 5))
            put("note", note.trim().take(200))
            put("savedAt", System.currentTimeMillis())
        }
        obj.put(dateIso, entry)
        // Keep most recent 120 dates to prevent unbounded growth
        val keys = buildList {
            val it = obj.keys()
            while (it.hasNext()) add(it.next())
        }.sorted()
        if (keys.size > 120) {
            val dropped = keys.take(keys.size - 120)
            dropped.forEach { old -> obj.remove(old) }
            val prevArchived = (p[Keys.ARCHIVED_EVENING_REFLECTION_COUNT] ?: 0).coerceAtLeast(0)
            p[Keys.ARCHIVED_EVENING_REFLECTION_COUNT] = prevArchived + dropped.size
        }
        p[Keys.EVENING_REFLECTIONS_JSON] = obj.toString()
    }

    suspend fun setMorningEnergy(dateIso: String, level: Int) = ds.edit { p ->
        p[Keys.MORNING_ENERGY_DATE_ISO] = dateIso
        p[Keys.MORNING_ENERGY_LEVEL] = level.coerceIn(0, 2)
        p[Keys.MORNING_START_DISMISSED_DATE_ISO] = dateIso
    }

    suspend fun dismissMorningStart(dateIso: String) = ds.edit { p ->
        p[Keys.MORNING_START_DISMISSED_DATE_ISO] = dateIso
    }

    suspend fun setTaskEstimatedPomodoros(taskId: Long, count: Int) = ds.edit { p ->
        val obj = runCatching { org.json.JSONObject(p[Keys.TASK_ESTIMATED_POMODOROS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val key = taskId.toString()
        if (count <= 0) {
            obj.remove(key)
        } else {
            obj.put(key, count.coerceIn(1, 20))
        }
        p[Keys.TASK_ESTIMATED_POMODOROS_JSON] = obj.toString()
    }

    suspend fun setTaskEstimatedPomodorosBatch(entries: Map<Long, Int>) {
        if (entries.isEmpty()) return
        ds.edit { p ->
            val obj = runCatching { org.json.JSONObject(p[Keys.TASK_ESTIMATED_POMODOROS_JSON] ?: "{}") }
                .getOrElse { org.json.JSONObject() }
            entries.forEach { (taskId, count) ->
                if (taskId <= 0L) return@forEach
                val key = taskId.toString()
                if (count <= 0) {
                    obj.remove(key)
                } else {
                    obj.put(key, count.coerceIn(1, 20))
                }
            }
            p[Keys.TASK_ESTIMATED_POMODOROS_JSON] = obj.toString()
        }
    }

    suspend fun setHabitCueAndFallback(habitId: Long, cue: String, fallback: String) = ds.edit { p ->
        val obj = runCatching { org.json.JSONObject(p[Keys.HABIT_CUE_FALLBACK_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val key = habitId.toString()
        val cleanCue = cue.trim().take(80)
        val cleanFallback = fallback.trim().take(60)
        if (cleanCue.isEmpty() && cleanFallback.isEmpty()) {
            obj.remove(key)
        } else {
            val item = org.json.JSONObject().apply {
                put("cue", cleanCue)
                put("fallback", cleanFallback)
            }
            obj.put(key, item)
        }
        p[Keys.HABIT_CUE_FALLBACK_JSON] = obj.toString()
    }

    suspend fun saveRewardShopItemsJson(json: String) = ds.edit { p ->
        p[Keys.REWARD_SHOP_ITEMS_JSON] = json
    }

    suspend fun addRewardShopItem(item: com.example.core.RewardShopItem) = ds.edit { p ->
        val current = com.example.core.MotivationAdvancedEngine.parseRewardShopItems(
            p[Keys.REWARD_SHOP_ITEMS_JSON].orEmpty()
        )
        p[Keys.REWARD_SHOP_ITEMS_JSON] =
            com.example.core.MotivationAdvancedEngine.serializeRewardShopItems(current + item)
    }

    suspend fun deleteRewardShopItem(itemId: String) = ds.edit { p ->
        val current = com.example.core.MotivationAdvancedEngine.parseRewardShopItems(
            p[Keys.REWARD_SHOP_ITEMS_JSON].orEmpty()
        )
        val filtered = current.filterNot { it.id == itemId }
        if (filtered.size != current.size) {
            p[Keys.REWARD_SHOP_ITEMS_JSON] =
                com.example.core.MotivationAdvancedEngine.serializeRewardShopItems(filtered)
        }
    }

    suspend fun addRewardRedemption(itemId: String, title: String, emoji: String, cost: Int) = ds.edit { p ->
        val arr = runCatching { org.json.JSONArray(p[Keys.REWARD_REDEMPTIONS_JSON] ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        val entry = org.json.JSONObject().apply {
            put("id", "${System.currentTimeMillis()}_${itemId.take(12)}")
            put("itemId", itemId)
            put("title", title.take(40))
            put("emoji", emoji.take(8))
            put("cost", cost.coerceAtLeast(1))
            put("redeemedAt", System.currentTimeMillis())
        }
        arr.put(entry)
        // Keep last 200 redemptions and roll dropped entries' cost into archived spent counter
        val trimmed = org.json.JSONArray()
        val startIdx = (arr.length() - 200).coerceAtLeast(0)
        var droppedCost = 0
        for (i in 0 until startIdx) {
            droppedCost += arr.optJSONObject(i)?.optInt("cost", 0)?.coerceAtLeast(0) ?: 0
        }
        for (i in startIdx until arr.length()) {
            trimmed.put(arr.get(i))
        }
        if (droppedCost > 0) {
            val prevArchived = (p[Keys.REWARD_ARCHIVED_SPENT_BEANS] ?: 0).coerceAtLeast(0)
            p[Keys.REWARD_ARCHIVED_SPENT_BEANS] = prevArchived + droppedCost
        }
        p[Keys.REWARD_REDEMPTIONS_JSON] = trimmed.toString()
    }

    suspend fun redeemRewardIfAffordable(
        itemId: String,
        title: String,
        emoji: String,
        cost: Int,
        totalEarned: Int,
        sealSpend: Int,
        heldStakeBeans: Int
    ): Boolean {
        val cleanCost = cost.coerceAtLeast(1)
        var redeemed = false
        ds.edit { p ->
            val arr = runCatching { org.json.JSONArray(p[Keys.REWARD_REDEMPTIONS_JSON] ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            var currentRedemptionsCost = 0
            for (i in 0 until arr.length()) {
                currentRedemptionsCost += arr.optJSONObject(i)?.optInt("cost", 0)?.coerceAtLeast(0) ?: 0
            }
            val archivedSpent = (p[Keys.REWARD_ARCHIVED_SPENT_BEANS] ?: 0).coerceAtLeast(0)
            val liveSealSpend = com.example.core.DisciplinePlusEngine.totalSealBeansSpent(
                p[Keys.UNLOCKED_SEAL_IDS_CSV] ?: ""
            )
            val effectiveSealSpend = maxOf(sealSpend.coerceAtLeast(0), liveSealSpend)
            val totalSpent = currentRedemptionsCost + archivedSpent + effectiveSealSpend
            val available = (totalEarned - totalSpent - heldStakeBeans.coerceAtLeast(0)).coerceAtLeast(0)
            if (available < cleanCost) {
                redeemed = false
                return@edit
            }
            val entry = org.json.JSONObject().apply {
                put("id", "${System.currentTimeMillis()}_${arr.length()}_${itemId.take(12)}")
                put("itemId", itemId)
                put("title", title.take(40))
                put("emoji", emoji.take(8))
                put("cost", cleanCost)
                put("redeemedAt", System.currentTimeMillis())
            }
            arr.put(entry)
            val trimmed = org.json.JSONArray()
            val startIdx = (arr.length() - 200).coerceAtLeast(0)
            var droppedCost = 0
            for (i in 0 until startIdx) {
                droppedCost += arr.optJSONObject(i)?.optInt("cost", 0)?.coerceAtLeast(0) ?: 0
            }
            for (i in startIdx until arr.length()) {
                trimmed.put(arr.get(i))
            }
            if (droppedCost > 0) {
                p[Keys.REWARD_ARCHIVED_SPENT_BEANS] = archivedSpent + droppedCost
            }
            p[Keys.REWARD_REDEMPTIONS_JSON] = trimmed.toString()
            redeemed = true
        }
        return redeemed
    }

    suspend fun setPinnedGoalCountdown(countdownId: Long, linkTag: String = "") = ds.edit { p ->
        p[Keys.PINNED_GOAL_COUNTDOWN_ID] = countdownId
        p[Keys.PINNED_GOAL_LINK_TAG] = linkTag.trim().trimStart('#').trim().take(30)
    }

    suspend fun saveWeeklyBig3(weekIso: String, big3Json: String) = ds.edit { p ->
        p[Keys.WEEKLY_PLAN_WEEK_ISO] = weekIso
        p[Keys.WEEKLY_BIG3_JSON] = big3Json
    }

    suspend fun toggleWeeklyBig3Item(weekIso: String, itemId: String) = ds.edit { p ->
        val storedWeek = p[Keys.WEEKLY_PLAN_WEEK_ISO].orEmpty()
        val current = com.example.core.RetentionAndRitualEngine.parseWeeklyBig3(
            storedWeekIso = storedWeek,
            json = p[Keys.WEEKLY_BIG3_JSON].orEmpty(),
            currentWeekIso = weekIso
        )
        if (current.isEmpty()) return@edit
        val updated = current.map { if (it.id == itemId) it.copy(isDone = !it.isDone) else it }
        p[Keys.WEEKLY_PLAN_WEEK_ISO] = weekIso
        p[Keys.WEEKLY_BIG3_JSON] = com.example.core.RetentionAndRitualEngine.serializeWeeklyBig3(updated)
    }

    suspend fun setWeeklyBig3LinkedTaskDone(weekIso: String, taskId: Long, isDone: Boolean) = ds.edit { p ->
        val storedWeek = p[Keys.WEEKLY_PLAN_WEEK_ISO].orEmpty()
        val current = com.example.core.RetentionAndRitualEngine.parseWeeklyBig3(
            storedWeekIso = storedWeek,
            json = p[Keys.WEEKLY_BIG3_JSON].orEmpty(),
            currentWeekIso = weekIso
        )
        if (current.isEmpty()) return@edit
        var changed = false
        val updated = current.map { item ->
            if (item.linkedTaskId == taskId && item.isDone != isDone) {
                changed = true
                item.copy(isDone = isDone)
            } else {
                item
            }
        }
        if (!changed) return@edit
        p[Keys.WEEKLY_PLAN_WEEK_ISO] = weekIso
        p[Keys.WEEKLY_BIG3_JSON] = com.example.core.RetentionAndRitualEngine.serializeWeeklyBig3(updated)
    }

    suspend fun incrementTaskPostponeCounts(taskIds: Collection<Long>) = ds.edit { p ->
        if (taskIds.isEmpty()) return@edit
        val obj = runCatching { org.json.JSONObject(p[Keys.TASK_POSTPONE_COUNTS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        taskIds.forEach { id ->
            if (id > 0L) {
                val key = id.toString()
                obj.put(key, (obj.optInt(key, 0) + 1).coerceAtMost(99))
            }
        }
        p[Keys.TASK_POSTPONE_COUNTS_JSON] = obj.toString()
    }

    suspend fun clearTaskPostponeCount(taskId: Long) = ds.edit { p ->
        val obj = runCatching { org.json.JSONObject(p[Keys.TASK_POSTPONE_COUNTS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        obj.remove(taskId.toString())
        p[Keys.TASK_POSTPONE_COUNTS_JSON] = obj.toString()
    }

    suspend fun setFocusAutoDndEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.FOCUS_AUTO_DND_ENABLED] = enabled
    }

    suspend fun setHabitRoutineGroup(habitId: Long, groupCode: String) = ds.edit { p ->
        val obj = runCatching { org.json.JSONObject(p[Keys.HABIT_ROUTINE_GROUPS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val key = habitId.toString()
        val clean = groupCode.trim().uppercase()
        if (clean.isEmpty() || clean == "ANY") {
            obj.remove(key)
        } else {
            obj.put(key, clean)
        }
        p[Keys.HABIT_ROUTINE_GROUPS_JSON] = obj.toString()
    }

    suspend fun addUnplannedWin(dateIso: String, text: String) = ds.edit { p ->
        val clean = text.trim().take(120)
        if (clean.isEmpty()) return@edit
        val arr = runCatching { org.json.JSONArray(p[Keys.UNPLANNED_WINS_JSON] ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        val now = System.currentTimeMillis()
        arr.put(
            org.json.JSONObject().apply {
                put("id", "win_${now}_${arr.length()}")
                put("dateIso", dateIso)
                put("text", clean)
                put("createdAt", now)
            }
        )
        val trimmed = org.json.JSONArray()
        val start = (arr.length() - 240).coerceAtLeast(0)
        for (i in start until arr.length()) {
            trimmed.put(arr.get(i))
        }
        if (start > 0) {
            val prevArchived = (p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] ?: 0).coerceAtLeast(0)
            p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] = prevArchived + start
        }
        p[Keys.UNPLANNED_WINS_JSON] = trimmed.toString()
    }

    /**
     * Atomically records an unplanned win at most once per (dateIso, text) pair.
     * Returns true if a new record was added, or false if an identical record already exists for that date.
     */
    suspend fun addUnplannedWinOncePerDay(dateIso: String, text: String): Boolean {
        val clean = text.trim().take(120)
        if (clean.isEmpty()) return false
        var added = false
        ds.edit { p ->
            val arr = runCatching { org.json.JSONArray(p[Keys.UNPLANNED_WINS_JSON] ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("dateIso") == dateIso && item.optString("text").trim() == clean) {
                    return@edit
                }
            }
            val now = System.currentTimeMillis()
            arr.put(
                org.json.JSONObject().apply {
                    put("id", "win_${now}_${arr.length()}")
                    put("dateIso", dateIso)
                    put("text", clean)
                    put("createdAt", now)
                }
            )
            val trimmed = org.json.JSONArray()
            val start = (arr.length() - 240).coerceAtLeast(0)
            for (i in start until arr.length()) {
                trimmed.put(arr.get(i))
            }
            if (start > 0) {
                val prevArchived = (p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] ?: 0).coerceAtLeast(0)
                p[Keys.ARCHIVED_UNPLANNED_WINS_COUNT] = prevArchived + start
            }
            p[Keys.UNPLANNED_WINS_JSON] = trimmed.toString()
            added = true
        }
        return added
    }

    suspend fun deleteUnplannedWin(winId: String) = ds.edit { p ->
        val arr = runCatching { org.json.JSONArray(p[Keys.UNPLANNED_WINS_JSON] ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        val next = org.json.JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("id") != winId) next.put(item)
        }
        p[Keys.UNPLANNED_WINS_JSON] = next.toString()
    }

    suspend fun updateRitualReminders(
        morningEnabled: Boolean? = null,
        morningTimeHm: String? = null,
        eveningEnabled: Boolean? = null,
        eveningTimeHm: String? = null,
        weeklyReviewEnabled: Boolean? = null,
        weeklyReviewTimeHm: String? = null,
        streakRescueEnabled: Boolean? = null
    ) = ds.edit { p ->
        morningEnabled?.let { p[Keys.MORNING_REMINDER_ENABLED] = it }
        morningTimeHm?.let { p[Keys.MORNING_REMINDER_TIME] = it }
        eveningEnabled?.let { p[Keys.EVENING_REMINDER_ENABLED] = it }
        eveningTimeHm?.let { p[Keys.EVENING_WINDDOWN_TIME] = it }
        weeklyReviewEnabled?.let { p[Keys.WEEKLY_REVIEW_REMINDER_ENABLED] = it }
        weeklyReviewTimeHm?.let { p[Keys.WEEKLY_REVIEW_REMINDER_TIME] = it }
        streakRescueEnabled?.let { p[Keys.STREAK_RESCUE_REMINDER_ENABLED] = it }
    }

    suspend fun setFlipToFocusEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.FLIP_TO_FOCUS_ENABLED] = enabled
    }

    suspend fun setBreakKeepBlockingEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.BREAK_KEEP_BLOCKING_ENABLED] = enabled
    }

    suspend fun setFocusNoteToSelf(note: String) = ds.edit { p ->
        p[Keys.FOCUS_NOTE_TO_SELF] = note.trim().take(80)
    }

    suspend fun setFocusCompanionEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.FOCUS_COMPANION_ENABLED] = enabled
    }

    suspend fun setFocusSecondarySound(trackName: String, volume: Float? = null) = ds.edit { p ->
        p[Keys.FOCUS_SECONDARY_SOUND_TRACK] = trackName
        volume?.let { p[Keys.FOCUS_SECONDARY_SOUND_VOLUME] = it.coerceIn(0f, 1f) }
    }

    suspend fun setMinimalHomeWorkspace(minimal: Boolean) = ds.edit { p ->
        p[Keys.MINIMAL_HOME_WORKSPACE] = minimal
    }

    suspend fun addStakeBonusBeans(delta: Int) = ds.edit { p ->
        if (delta <= 0) return@edit
        val cur = (p[Keys.STAKE_BONUS_BEANS_EARNED] ?: 0).coerceAtLeast(0)
        p[Keys.STAKE_BONUS_BEANS_EARNED] = cur + delta
    }

    suspend fun moveStakeToRecoveryPool(amount: Int) = ds.edit { p ->
        if (amount <= 0) return@edit
        val cur = (p[Keys.STAKE_RECOVERY_POOL_BEANS] ?: 0).coerceAtLeast(0)
        p[Keys.STAKE_RECOVERY_POOL_BEANS] = (cur + amount).coerceAtMost(200)
    }

    suspend fun redeemStakeRecoveryPool(): Int {
        var redeemed = 0
        ds.edit { p ->
            val cur = (p[Keys.STAKE_RECOVERY_POOL_BEANS] ?: 0).coerceAtLeast(0)
            if (cur > 0) {
                redeemed = cur
                p[Keys.STAKE_RECOVERY_POOL_BEANS] = 0
            }
        }
        return redeemed
    }

    suspend fun claimWeeklyChallenge(weekIso: String, challengeId: String, rewardBeans: Int): Boolean {
        var newlyClaimed = false
        ds.edit { p ->
            val storedWeek = p[Keys.WEEKLY_CHALLENGE_WEEK_ISO] ?: ""
            val existing = if (storedWeek == weekIso) {
                (p[Keys.WEEKLY_CHALLENGE_CLAIMED_IDS_CSV] ?: "")
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            } else {
                mutableSetOf()
            }
            if (existing.add(challengeId)) {
                newlyClaimed = true
                p[Keys.WEEKLY_CHALLENGE_WEEK_ISO] = weekIso
                p[Keys.WEEKLY_CHALLENGE_CLAIMED_IDS_CSV] = existing.joinToString(",")
                if (rewardBeans > 0) {
                    val cur = (p[Keys.STAKE_BONUS_BEANS_EARNED] ?: 0).coerceAtLeast(0)
                    p[Keys.STAKE_BONUS_BEANS_EARNED] = cur + rewardBeans
                }
            }
        }
        return newlyClaimed
    }

    suspend fun saveActiveDisciplineContractJson(json: String) = ds.edit { p ->
        p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] = json
    }

    suspend fun saveCompletedContractsJson(json: String) = ds.edit { p ->
        p[Keys.COMPLETED_CONTRACTS_JSON] = json
    }

    /**
     * Atomically archives the active discipline contract if its ID matches [contractId],
     * clears the active slot, and grants [rewardBeans] at most once.
     * Returns true if newly completed and rewarded, false if already completed/inactive.
     */
    suspend fun completeDisciplineContract(
        contractId: String,
        completedAt: Long = System.currentTimeMillis(),
        rewardBeans: Int = 50,
        completedLitDays: Int? = null
    ): Boolean {
        var completedNow = false
        ds.edit { p ->
            val active = com.example.core.MomentumProEngine.parseActiveContract(
                p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] ?: ""
            ) ?: return@edit
            if (active.id != contractId) return@edit
            val existing = com.example.core.MomentumProEngine.parseCompletedContracts(
                p[Keys.COMPLETED_CONTRACTS_JSON] ?: "[]"
            )
            if (existing.any { it.id == contractId }) {
                p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] = ""
                return@edit
            }
            val clampedLitDays = completedLitDays?.coerceIn(0, active.durationDays)
            val archived = active.copy(
                completedAt = completedAt,
                completedLitDays = clampedLitDays
            )
            val updatedList = listOf(archived) + existing
            p[Keys.COMPLETED_CONTRACTS_JSON] =
                com.example.core.MomentumProEngine.serializeCompletedContracts(updatedList)
            p[Keys.ACTIVE_DISCIPLINE_CONTRACT_JSON] = ""
            if (rewardBeans > 0) {
                val cur = (p[Keys.STAKE_BONUS_BEANS_EARNED] ?: 0).coerceAtLeast(0)
                p[Keys.STAKE_BONUS_BEANS_EARNED] = cur + rewardBeans
            }
            completedNow = true
        }
        return completedNow
    }

    suspend fun saveTimeCapsulesJson(json: String) = ds.edit { p ->
        p[Keys.TIME_CAPSULES_JSON] = json
    }

    suspend fun addTimeCapsule(letter: com.example.core.TimeCapsuleLetter): Boolean {
        var added = false
        ds.edit { p ->
            val existing = com.example.core.MomentumProEngine.parseTimeCapsules(
                p[Keys.TIME_CAPSULES_JSON] ?: "[]"
            )
            val unopenedCount = existing.count { it.openedAt == null }
            if (letter.openedAt == null && unopenedCount >= com.example.core.MomentumProEngine.MAX_TIME_CAPSULES) {
                added = false
                return@edit
            }
            p[Keys.TIME_CAPSULES_JSON] =
                com.example.core.MomentumProEngine.serializeTimeCapsules(existing + letter)
            added = true
        }
        return added
    }

    suspend fun markTimeCapsuleOpened(capsuleId: String, openedAt: Long = System.currentTimeMillis()) = ds.edit { p ->
        val existing = com.example.core.MomentumProEngine.parseTimeCapsules(
            p[Keys.TIME_CAPSULES_JSON] ?: "[]"
        )
        var changed = false
        val updated = existing.map {
            if (it.id == capsuleId && it.openedAt == null) {
                changed = true
                it.copy(openedAt = openedAt)
            } else it
        }
        if (changed) {
            p[Keys.TIME_CAPSULES_JSON] =
                com.example.core.MomentumProEngine.serializeTimeCapsules(updated)
        }
    }

    suspend fun deleteTimeCapsule(capsuleId: String) = ds.edit { p ->
        val existing = com.example.core.MomentumProEngine.parseTimeCapsules(
            p[Keys.TIME_CAPSULES_JSON] ?: "[]"
        )
        val updated = existing.filterNot { it.id == capsuleId }
        if (updated.size != existing.size) {
            p[Keys.TIME_CAPSULES_JSON] =
                com.example.core.MomentumProEngine.serializeTimeCapsules(updated)
        }
    }

    suspend fun saveNotToDoJson(json: String) = ds.edit { p ->
        p[Keys.NOT_TO_DO_JSON] = json
    }

    private fun writeNotToDoRulesLocked(
        p: androidx.datastore.preferences.core.MutablePreferences,
        rules: List<com.example.core.NotToDoRule>
    ) {
        val droppedKept = if (rules.size > 180) {
            rules.dropLast(180).count { it.kept }
        } else 0
        if (droppedKept > 0) {
            val prevArchived = (p[Keys.ARCHIVED_NOT_TO_DO_KEPT_COUNT] ?: 0).coerceAtLeast(0)
            p[Keys.ARCHIVED_NOT_TO_DO_KEPT_COUNT] = prevArchived + droppedKept
        }
        p[Keys.NOT_TO_DO_JSON] = com.example.core.DisciplinePlusEngine.serializeNotToDoRules(rules)
    }

    suspend fun saveNotToDoRules(rules: List<com.example.core.NotToDoRule>) = ds.edit { p ->
        writeNotToDoRulesLocked(p, rules)
    }

    suspend fun addNotToDoRules(newRules: List<com.example.core.NotToDoRule>) {
        if (newRules.isEmpty()) return
        ds.edit { p ->
            val existing = com.example.core.DisciplinePlusEngine.parseNotToDoRules(
                p[Keys.NOT_TO_DO_JSON] ?: "[]"
            )
            writeNotToDoRulesLocked(p, existing + newRules)
        }
    }

    suspend fun toggleNotToDoRuleKept(ruleId: String): com.example.core.NotToDoRule? {
        var updatedRule: com.example.core.NotToDoRule? = null
        ds.edit { p ->
            val existing = com.example.core.DisciplinePlusEngine.parseNotToDoRules(
                p[Keys.NOT_TO_DO_JSON] ?: "[]"
            )
            val updated = existing.map { r ->
                if (r.id == ruleId) {
                    val toggled = r.copy(kept = !r.kept)
                    updatedRule = toggled
                    toggled
                } else r
            }
            if (updatedRule != null) {
                writeNotToDoRulesLocked(p, updated)
            }
        }
        return updatedRule
    }

    suspend fun deleteNotToDoRule(ruleId: String) = ds.edit { p ->
        val existing = com.example.core.DisciplinePlusEngine.parseNotToDoRules(
            p[Keys.NOT_TO_DO_JSON] ?: "[]"
        )
        val updated = existing.filterNot { it.id == ruleId }
        if (updated.size != existing.size) {
            writeNotToDoRulesLocked(p, updated)
        }
    }

    suspend fun setNextMorningDomino(
        dateIso: String,
        taskId: Long,
        title: String,
        firstStep: String
    ) = ds.edit { p ->
        p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] = dateIso
        p[Keys.NEXT_MORNING_DOMINO_TASK_ID] = taskId
        p[Keys.NEXT_MORNING_DOMINO_TITLE] = title.trim().take(80)
        p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] = firstStep.trim().take(80)
    }

    suspend fun clearNextMorningDomino() = ds.edit { p ->
        p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] = ""
        p[Keys.NEXT_MORNING_DOMINO_TASK_ID] = 0L
        p[Keys.NEXT_MORNING_DOMINO_TITLE] = ""
        p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] = ""
    }

    suspend fun setTaskWoopPlan(taskId: Long, plan: String) = ds.edit { p ->
        if (taskId <= 0L) return@edit
        val obj = runCatching { org.json.JSONObject(p[Keys.TASK_WOOP_PLANS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val clean = plan.trim().take(120)
        if (clean.isEmpty()) {
            obj.remove(taskId.toString())
        } else {
            obj.put(taskId.toString(), clean)
        }
        p[Keys.TASK_WOOP_PLANS_JSON] = obj.toString()
    }

    suspend fun copyTaskMetadata(
        sourceTaskId: Long,
        targetTaskId: Long,
        excludedSubtaskNodeIds: Collection<Long> = emptyList()
    ) = ds.edit { p ->
        if (sourceTaskId <= 0L || targetTaskId <= 0L || sourceTaskId == targetTaskId) return@edit
        val srcKey = sourceTaskId.toString()
        val dstKey = targetTaskId.toString()

        val estObj = runCatching { org.json.JSONObject(p[Keys.TASK_ESTIMATED_POMODOROS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val estVal = estObj.optInt(srcKey, 0)
        if (estVal > 0) {
            estObj.put(dstKey, estVal.coerceIn(1, 20))
            p[Keys.TASK_ESTIMATED_POMODOROS_JSON] = estObj.toString()
        }

        val woopObj = runCatching { org.json.JSONObject(p[Keys.TASK_WOOP_PLANS_JSON] ?: "{}") }
            .getOrElse { org.json.JSONObject() }
        val woopVal = woopObj.optString(srcKey, "").trim()
        if (woopVal.isNotEmpty()) {
            woopObj.put(dstKey, woopVal.take(120))
            p[Keys.TASK_WOOP_PLANS_JSON] = woopObj.toString()
        }

        val excludedSet = p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] ?: emptySet()
        val additions = buildList {
            if (srcKey in excludedSet) add(dstKey)
            excludedSubtaskNodeIds.forEach { nodeId ->
                if (com.example.core.TaskDependencyEngine.isValidNodeId(nodeId)) {
                    add(nodeId.toString())
                }
            }
        }
        if (additions.isNotEmpty()) {
            p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] = excludedSet + additions
        }
    }

    suspend fun setTaskPrerequisites(
        nodeId: Long,
        prerequisiteIds: List<Long>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ) = ds.edit { p ->
        if (!com.example.core.TaskDependencyEngine.isValidNodeId(nodeId)) return@edit
        val currentMap = com.example.core.TaskDependencyEngine
            .parsePrerequisites(p[Keys.TASK_PREREQUISITES_JSON])
            .toMutableMap()
        val clean = prerequisiteIds
            .filter { com.example.core.TaskDependencyEngine.isValidNodeId(it) && it != nodeId }
            .distinct()
            .filter { cand ->
                !com.example.core.TaskDependencyEngine.wouldCreateCycle(nodeId, cand, currentMap, subtasksById)
            }
        if (clean.isEmpty()) {
            currentMap.remove(nodeId)
        } else {
            currentMap[nodeId] = clean
        }
        p[Keys.TASK_PREREQUISITES_JSON] = com.example.core.TaskDependencyEngine.serializePrerequisites(currentMap)
    }

    suspend fun removeNodesFromPrerequisites(nodeIds: Collection<Long>) = ds.edit { p ->
        val validIds = nodeIds.filter { com.example.core.TaskDependencyEngine.isValidNodeId(it) }.toSet()
        if (validIds.isEmpty()) return@edit
        val currentMap = com.example.core.TaskDependencyEngine
            .parsePrerequisites(p[Keys.TASK_PREREQUISITES_JSON])
        if (currentMap.isEmpty()) return@edit
        var changed = false
        val next = LinkedHashMap<Long, List<Long>>()
        currentMap.forEach { (nid, prereqs) ->
            if (nid in validIds) {
                changed = true
            } else {
                val filtered = prereqs.filter { it !in validIds }
                if (filtered.size != prereqs.size) changed = true
                if (filtered.isNotEmpty()) {
                    next[nid] = filtered
                }
            }
        }
        if (changed) {
            p[Keys.TASK_PREREQUISITES_JSON] = com.example.core.TaskDependencyEngine.serializePrerequisites(next)
        }
    }

    suspend fun removeTaskFromPrerequisites(nodeId: Long) = removeNodesFromPrerequisites(listOf(nodeId))

    /**
     * Restores previously snapshotted prerequisite edges `(dependentNodeId to prerequisiteNodeId)`
     * after undoing a permanent task deletion.
     */
    suspend fun restorePrerequisiteEdges(edges: Collection<Pair<Long, Long>>) = ds.edit { p ->
        if (edges.isEmpty()) return@edit
        val currentMap = com.example.core.TaskDependencyEngine
            .parsePrerequisites(p[Keys.TASK_PREREQUISITES_JSON])
            .mapValues { it.value.toMutableList() }
            .toMutableMap()
        var changed = false
        edges.forEach { (depId, prereqId) ->
            if (com.example.core.TaskDependencyEngine.isValidNodeId(depId) &&
                com.example.core.TaskDependencyEngine.isValidNodeId(prereqId) &&
                depId != prereqId
            ) {
                val list = currentMap.getOrPut(depId) { mutableListOf() }
                if (prereqId !in list) {
                    list.add(prereqId)
                    changed = true
                }
            }
        }
        if (changed) {
            p[Keys.TASK_PREREQUISITES_JSON] = com.example.core.TaskDependencyEngine.serializePrerequisites(currentMap)
        }
    }

    /**
     * Atomically cleans up all task-scoped DataStore preferences when tasks are physically deleted:
     * prerequisites, WOOP plans, estimated pomodoros, postpone counts, focus goal exclusions,
     * expanded subtask state, and stale Next-Morning Domino references.
     */
    suspend fun pruneDeletedTaskPreferences(
        taskIds: Collection<Long>,
        subtaskNodeIds: Collection<Long> = emptyList(),
        preserveFocusGoalExcludedNodeIds: Set<Long> = emptySet(),
        addFocusGoalExcludedNodeIds: Set<Long> = emptySet()
    ) = ds.edit { p ->
        val taskIdSet = taskIds.filter { it > 0L }.toSet()
        val allNodeIds = buildSet {
            addAll(taskIdSet)
            subtaskNodeIds.forEach { if (com.example.core.TaskDependencyEngine.isValidNodeId(it)) add(it) }
        }
        if (allNodeIds.isEmpty()) return@edit

        // 1. Prerequisites map
        val currentPrereq = com.example.core.TaskDependencyEngine.parsePrerequisites(p[Keys.TASK_PREREQUISITES_JSON])
        if (currentPrereq.isNotEmpty()) {
            var prereqChanged = false
            val nextPrereq = LinkedHashMap<Long, List<Long>>()
            currentPrereq.forEach { (nid, prereqs) ->
                if (nid in allNodeIds) {
                    prereqChanged = true
                } else {
                    val filtered = prereqs.filter { it !in allNodeIds }
                    if (filtered.size != prereqs.size) prereqChanged = true
                    if (filtered.isNotEmpty()) nextPrereq[nid] = filtered
                }
            }
            if (prereqChanged) {
                p[Keys.TASK_PREREQUISITES_JSON] = com.example.core.TaskDependencyEngine.serializePrerequisites(nextPrereq)
            }
        }

        // 2. Task-keyed JSON maps (WOOP plans, estimated pomodoros, postpone counts)
        if (taskIdSet.isNotEmpty()) {
            val taskIdStrs = taskIdSet.mapTo(HashSet(taskIdSet.size)) { it.toString() }
            listOf(
                Keys.TASK_WOOP_PLANS_JSON,
                Keys.TASK_ESTIMATED_POMODOROS_JSON,
                Keys.TASK_POSTPONE_COUNTS_JSON
            ).forEach { key ->
                val raw = p[key]
                if (!raw.isNullOrBlank() && raw != "{}") {
                    val obj = runCatching { org.json.JSONObject(raw) }.getOrNull()
                    if (obj != null) {
                        var removedAny = false
                        taskIdStrs.forEach { k ->
                            if (obj.has(k)) {
                                obj.remove(k)
                                removedAny = true
                            }
                        }
                        if (removedAny) {
                            p[key] = obj.toString()
                        }
                    }
                }
            }

            // 3. Expanded subtask task IDs CSV
            val rawExpanded = p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV]
            if (!rawExpanded.isNullOrBlank()) {
                val kept = rawExpanded.split(",")
                    .mapNotNull { it.trim().toLongOrNull() }
                    .filter { it !in taskIdSet }
                val nextCsv = kept.joinToString(",")
                if (nextCsv != rawExpanded) {
                    p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV] = nextCsv
                }
            }

            // 4. Stale Next-Morning Domino task link
            val dominoTaskId = p[Keys.NEXT_MORNING_DOMINO_TASK_ID] ?: 0L
            if (dominoTaskId in taskIdSet) {
                p[Keys.NEXT_MORNING_DOMINO_DATE_ISO] = ""
                p[Keys.NEXT_MORNING_DOMINO_TASK_ID] = 0L
                p[Keys.NEXT_MORNING_DOMINO_TITLE] = ""
                p[Keys.NEXT_MORNING_DOMINO_FIRST_STEP] = ""
            }
        }

        // 5. Focus goal excluded task/subtask IDs (preserve IDs still referenced by historical focus sessions,
        //    and materialize inherited/DB-only subtask exclusions before the subtask row is removed)
        val currentExcluded = p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] ?: emptySet()
        val prunableExcludedStrs = allNodeIds
            .asSequence()
            .filter { it !in preserveFocusGoalExcludedNodeIds && it !in addFocusGoalExcludedNodeIds }
            .mapTo(HashSet(allNodeIds.size)) { it.toString() }
        val nextExcluded = LinkedHashSet<String>(currentExcluded.size + addFocusGoalExcludedNodeIds.size)
        currentExcluded.forEach { if (it !in prunableExcludedStrs) nextExcluded.add(it) }
        addFocusGoalExcludedNodeIds.forEach { nodeId ->
            if (com.example.core.TaskDependencyEngine.isValidNodeId(nodeId)) {
                nextExcluded.add(nodeId.toString())
            }
        }
        if (nextExcluded != currentExcluded) {
            p[Keys.FOCUS_GOAL_EXCLUDED_TASK_IDS] = nextExcluded
        }
    }

    /**
     * Atomically cleans up habit-scoped DataStore preferences when habits are physically deleted:
     * habit routine group assignments and cue/fallback metadata.
     */
    suspend fun pruneDeletedHabitPreferences(habitIds: Collection<Long>) = ds.edit { p ->
        val idStrs = habitIds.filter { it > 0L }.mapTo(HashSet()) { it.toString() }
        if (idStrs.isEmpty()) return@edit
        listOf(
            Keys.HABIT_ROUTINE_GROUPS_JSON,
            Keys.HABIT_CUE_FALLBACK_JSON
        ).forEach { key ->
            val raw = p[key]
            if (!raw.isNullOrBlank() && raw != "{}") {
                val obj = runCatching { org.json.JSONObject(raw) }.getOrNull()
                if (obj != null) {
                    var removedAny = false
                    idStrs.forEach { k ->
                        if (obj.has(k)) {
                            obj.remove(k)
                            removedAny = true
                        }
                    }
                    if (removedAny) {
                        p[key] = obj.toString()
                    }
                }
            }
        }
    }

    suspend fun setFocusBreathPreludeEnabled(enabled: Boolean) = ds.edit { p ->
        p[Keys.FOCUS_BREATH_PRELUDE_ENABLED] = enabled
    }

    suspend fun setFocusFlowtimeAutoOvertime(enabled: Boolean) = ds.edit { p ->
        p[Keys.FOCUS_FLOWTIME_AUTO_OVERTIME] = enabled
    }

    suspend fun recordActiveDate(dateIso: String) = ds.edit { p ->
        if (dateIso.isNotBlank()) {
            p[Keys.LAST_ACTIVE_DATE_ISO] = dateIso
        }
    }

    suspend fun dismissWelcomeBack(dateIso: String) = ds.edit { p ->
        p[Keys.WELCOME_BACK_DISMISSED_DATE_ISO] = dateIso
        p[Keys.LAST_ACTIVE_DATE_ISO] = dateIso
    }

    suspend fun unlockSeal(sealId: String, autoEquip: Boolean = true) = ds.edit { p ->
        val clean = sealId.trim()
        if (clean.isEmpty()) return@edit
        val existing = (p[Keys.UNLOCKED_SEAL_IDS_CSV] ?: "")
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        existing.add(clean)
        p[Keys.UNLOCKED_SEAL_IDS_CSV] = existing.joinToString(",")
        if (autoEquip) {
            p[Keys.EQUIPPED_SEAL_ID] = clean
        }
    }

    suspend fun unlockSealIfAffordable(
        sealId: String,
        sealCostBeans: Int,
        totalEarned: Int,
        heldStakeBeans: Int,
        autoEquip: Boolean = true
    ): Boolean {
        val clean = sealId.trim()
        if (clean.isEmpty()) return false
        val cleanCost = sealCostBeans.coerceAtLeast(0)
        var unlocked = false
        ds.edit { p ->
            val unlockedCsv = p[Keys.UNLOCKED_SEAL_IDS_CSV] ?: ""
            val existing = unlockedCsv
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            if (clean in existing) {
                if (autoEquip) {
                    p[Keys.EQUIPPED_SEAL_ID] = clean
                }
                unlocked = true
                return@edit
            }
            val arr = runCatching { org.json.JSONArray(p[Keys.REWARD_REDEMPTIONS_JSON] ?: "[]") }
                .getOrElse { org.json.JSONArray() }
            var currentRedemptionsCost = 0
            for (i in 0 until arr.length()) {
                currentRedemptionsCost += arr.optJSONObject(i)?.optInt("cost", 0)?.coerceAtLeast(0) ?: 0
            }
            val archivedSpent = (p[Keys.REWARD_ARCHIVED_SPENT_BEANS] ?: 0).coerceAtLeast(0)
            val currentSealSpend = com.example.core.DisciplinePlusEngine.totalSealBeansSpent(unlockedCsv)
            val totalSpent = currentRedemptionsCost + archivedSpent + currentSealSpend
            val available = (totalEarned - totalSpent - heldStakeBeans.coerceAtLeast(0)).coerceAtLeast(0)
            if (available < cleanCost) {
                unlocked = false
                return@edit
            }
            existing.add(clean)
            p[Keys.UNLOCKED_SEAL_IDS_CSV] = existing.joinToString(",")
            if (autoEquip) {
                p[Keys.EQUIPPED_SEAL_ID] = clean
            }
            unlocked = true
        }
        return unlocked
    }

    suspend fun equipSeal(sealId: String) = ds.edit { p ->
        p[Keys.EQUIPPED_SEAL_ID] = sealId.trim()
    }

    suspend fun setDailyRoutineJson(json: String) = ds.edit { p ->
        p[Keys.DAILY_ROUTINE_JSON] = json
    }

    suspend fun setHomeShowHeroCard(show: Boolean) = ds.edit { p ->
        p[Keys.HOME_SHOW_HERO_CARD] = show
    }

    suspend fun setHomeShowQuickTools(show: Boolean) = ds.edit { p ->
        p[Keys.HOME_SHOW_QUICK_TOOLS] = show
    }

    suspend fun setHomeShowGoalBanner(show: Boolean) = ds.edit { p ->
        p[Keys.HOME_SHOW_GOAL_BANNER] = show
    }

    suspend fun setHomeShowRitualBanners(show: Boolean) = ds.edit { p ->
        p[Keys.HOME_SHOW_RITUAL_BANNERS] = show
    }

    suspend fun setHomeShowWeeklyBig3(show: Boolean) = ds.edit { p ->
        p[Keys.HOME_SHOW_WEEKLY_BIG3] = show
    }

    suspend fun setCalendarDayHourHeightDp(heightDp: Float) = ds.edit { p ->
        p[Keys.CALENDAR_DAY_HOUR_HEIGHT_DP] = heightDp.coerceIn(36f, 110f)
    }

    suspend fun toggleTaskSubtasksExpanded(taskId: Long) = ds.edit { p ->
        val existing = (p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV] ?: "")
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .toMutableSet()
        if (!existing.add(taskId)) {
            existing.remove(taskId)
        }
        p[Keys.EXPANDED_SUBTASK_TASK_IDS_CSV] = existing.joinToString(",")
    }

    suspend fun toggleHabitGroupExpanded(groupId: Long) = ds.edit { p ->
        val existing = (p[Keys.EXPANDED_HABIT_GROUP_IDS_CSV] ?: "")
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .toMutableSet()
        if (!existing.add(groupId)) {
            existing.remove(groupId)
        }
        p[Keys.EXPANDED_HABIT_GROUP_IDS_CSV] = existing.joinToString(",")
    }

    suspend fun setFocusCountdownMinutes(minutes: Int) = ds.edit { p ->
        p[Keys.FOCUS_COUNTDOWN_MINUTES] = minutes.coerceIn(1, 360)
    }

    suspend fun setCoursesHideWeekend(hide: Boolean) = ds.edit { p ->
        p[Keys.COURSES_HIDE_WEEKEND] = hide
    }

    suspend fun setCalendarViewMode(modeName: String) = ds.edit { p ->
        p[Keys.CALENDAR_VIEW_MODE] = modeName
    }

    suspend fun setFocusSelectedTab(tab: Int) = ds.edit { p ->
        p[Keys.FOCUS_SELECTED_TAB] = tab.coerceIn(0, 2)
    }

    suspend fun setHabitsOnlyToday(onlyToday: Boolean) = ds.edit { p ->
        p[Keys.HABITS_ONLY_TODAY] = onlyToday
    }

    suspend fun setHabitsWeeklyMatrix(matrix: Boolean) = ds.edit { p ->
        p[Keys.HABITS_WEEKLY_MATRIX] = matrix
    }

    suspend fun setCountdownFilterMode(mode: String) = ds.edit { p ->
        p[Keys.COUNTDOWN_FILTER_MODE] = mode
    }

    suspend fun setCountdownSortMode(mode: String) = ds.edit { p ->
        p[Keys.COUNTDOWN_SORT_MODE] = mode
    }

    suspend fun setCountdownExpandPast(expand: Boolean) = ds.edit { p ->
        p[Keys.COUNTDOWN_EXPAND_PAST] = expand
    }

    suspend fun setStatsSubTab(subTab: String) = ds.edit { p ->
        p[Keys.STATS_SUB_TAB] = subTab
    }

    suspend fun setStatsGranularity(granularity: String) = ds.edit { p ->
        p[Keys.STATS_GRANULARITY] = granularity
    }
}

object FocusDurationRules {
    const val POMODORO_MIN = 1
    const val POMODORO_MAX = 180
    const val POMODORO_STEP = 5

    const val SHORT_BREAK_MIN = 1
    const val SHORT_BREAK_MAX = 60
    const val SHORT_BREAK_STEP = 1

    const val LONG_BREAK_MIN = 1
    const val LONG_BREAK_MAX = 120
    const val LONG_BREAK_STEP = 5

    fun stepAligned(current: Int, increase: Boolean, step: Int, min: Int, max: Int): Int {
        val safeStep = step.coerceAtLeast(1)
        val clamped = current.coerceIn(min, max)
        return if (increase) {
            if (clamped >= max) max
            else (((clamped / safeStep) + 1) * safeStep).coerceIn(min, max)
        } else {
            if (clamped <= min) min
            else (((clamped - 1) / safeStep) * safeStep).coerceIn(min, max)
        }
    }
}

