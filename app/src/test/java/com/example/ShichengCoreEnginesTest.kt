package com.example

import com.example.core.*
import com.example.data.local.*
import org.junit.Assert.*
import org.junit.Test

class ShichengCoreEnginesTest {

    @Test
    fun lunarCalendar_convertsKnownFestivalsAccurately() {
        // 2025-01-29 is Lunar 2025正月初一 (Spring Festival)
        val cny2025 = DateYmd(2025, 1, 29)
        val lunar = LunarCalendar.solarToLunar(cny2025)
        assertNotNull(lunar)
        assertEquals(2025, lunar!!.year)
        assertEquals(1, lunar.month)
        assertEquals(1, lunar.day)
        assertFalse(lunar.isLeap)

        val roundTrip = LunarCalendar.lunarToSolar(2025, 1, 1, isLeap = false)
        assertEquals(cny2025, roundTrip)

        val deco = LunarCalendar.decorate(cny2025)
        assertTrue(deco.isStatutoryHoliday)
    }

    @Test
    fun lunarCalendar_computes24SolarTermsAccurately_2025To2027() {
        // Verify full 24 terms produced for each year
        assertEquals(24, LunarCalendar.solarTermsForYear(2025).size)
        assertEquals(24, LunarCalendar.solarTermsForYear(2026).size)
        assertEquals(24, LunarCalendar.solarTermsForYear(2027).size)

        // Official Purple Mountain Observatory (UTC+8) dates
        val expectedTerms = listOf(
            // 2025
            DateYmd(2025, 1, 5) to "小寒",
            DateYmd(2025, 2, 3) to "立春",
            DateYmd(2025, 3, 20) to "春分",
            DateYmd(2025, 4, 4) to "清明",
            DateYmd(2025, 6, 21) to "夏至",
            DateYmd(2025, 9, 23) to "秋分",
            DateYmd(2025, 11, 7) to "立冬",
            DateYmd(2025, 11, 22) to "小雪",
            DateYmd(2025, 12, 21) to "冬至",
            // 2026
            DateYmd(2026, 1, 5) to "小寒",
            DateYmd(2026, 2, 4) to "立春",
            DateYmd(2026, 3, 20) to "春分",
            DateYmd(2026, 4, 5) to "清明",
            DateYmd(2026, 5, 5) to "立夏",
            DateYmd(2026, 6, 21) to "夏至",
            DateYmd(2026, 8, 7) to "立秋",
            DateYmd(2026, 9, 23) to "秋分",
            DateYmd(2026, 11, 7) to "立冬",
            DateYmd(2026, 11, 22) to "小雪",
            DateYmd(2026, 12, 7) to "大雪",
            DateYmd(2026, 12, 22) to "冬至",
            // 2027
            DateYmd(2027, 2, 4) to "立春",
            DateYmd(2027, 4, 5) to "清明",
            DateYmd(2027, 6, 21) to "夏至",
            DateYmd(2027, 12, 22) to "冬至"
        )
        expectedTerms.forEach { (date, term) ->
            assertEquals("Expected $term on ${date.toIsoString()}", term, LunarCalendar.solarTermOf(date))
        }

        // Verify sub-label resolution: solar term prioritized over regular lunar day
        val xiaoxue2026 = LunarCalendar.decorate(DateYmd(2026, 11, 22))
        val sub = xiaoxue2026.resolvedSubLabel(showLunar = true, showHolidays = true)
        assertEquals("小雪", sub.text)
        assertEquals(CalendarSubLabelKind.SOLAR_TERM, sub.kind)

        // Regular lunar day shows lunar day name
        val regularDay = LunarCalendar.decorate(DateYmd(2026, 11, 25))
        val regSub = regularDay.resolvedSubLabel(showLunar = true, showHolidays = true)
        assertEquals(CalendarSubLabelKind.LUNAR_DAY, regSub.kind)
        assertTrue(regSub.text.isNotEmpty())
    }

    @Test
    fun recurrenceEngine_exceptionsDoNotConsumeCount_andPreviewReturns3Dates() {
        val anchor = DateYmd(2026, 3, 1)
        val rule = "FREQ=DAILY;COUNT=3"
        // Exclude March 2 -> should still produce 3 dates: Mar 1, Mar 3, Mar 4
        val exceptions = setOf(DateYmd(2026, 3, 2))
        val expanded = RecurrenceEngine.expand(
            anchorDate = anchor,
            rawRule = rule,
            exceptionDates = exceptions,
            windowStart = DateYmd(2026, 3, 1),
            windowEnd = DateYmd(2026, 3, 10)
        )
        assertEquals(listOf(DateYmd(2026, 3, 1), DateYmd(2026, 3, 3), DateYmd(2026, 3, 4)), expanded)

        val preview = RecurrenceEngine.previewNextOccurrences(anchor, "FREQ=MONTHLY;BYMONTHDAY=-1", limit = 3)
        assertEquals(
            listOf(DateYmd(2026, 3, 31), DateYmd(2026, 4, 30), DateYmd(2026, 5, 31)),
            preview
        )
    }

    @Test
    fun recurrenceEngine_lunarYearlyCustomMonthDay_andValidation() {
        val rule = RecurrenceEngine.buildRuleForPreset(
            preset = RecurrenceEngine.PresetType.LUNAR_YEARLY,
            anchorDate = DateYmd(2026, 1, 1),
            lunarMonth = 8,
            lunarDay = 15
        )
        assertEquals("LUNAR:YEARLY:08-15", rule)
        assertNull(RecurrenceEngine.validateRule(rule))
        assertNotNull(RecurrenceEngine.validateRule("INVALID_RULE_XYZ"))

        val preview = RecurrenceEngine.previewNextOccurrences(DateYmd(2026, 1, 1), rule, limit = 2)
        assertEquals(2, preview.size)
        preview.forEach { d ->
            val l = LunarCalendar.solarToLunar(d)
            assertEquals(8, l?.month)
            assertEquals(15, l?.day)
        }
    }

    @Test
    fun courseScheduleEngine_fixesB06ExactDatesPerViewedWeek_andDetectsConflicts() {
        val semInfo = CourseScheduleEngine.computeSemesterInfo("2026-09-01", today = DateYmd(2026, 9, 1))
        // 2026-09-01 is Tuesday -> semester Monday is 2026-08-31
        assertEquals(DateYmd(2026, 8, 31), semInfo.semesterMonday)
        val week2Dates = CourseScheduleEngine.datesForWeek(semInfo, viewedWeek = 2, today = DateYmd(2026, 9, 1))
        assertEquals(7, week2Dates.size)
        assertEquals(DateYmd(2026, 9, 7), week2Dates.first())
        assertEquals(DateYmd(2026, 9, 13), week2Dates.last())

        val c1 = CourseEntity(id = 1, name = "高数", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16, weekType = 1)
        val c2Odd = CourseEntity(id = 2, name = "线代", dayOfWeek = 1, startPeriod = 2, endPeriod = 3, startWeek = 1, endWeek = 16, weekType = 1)
        val c3Even = CourseEntity(id = 3, name = "实验", dayOfWeek = 1, startPeriod = 2, endPeriod = 3, startWeek = 1, endWeek = 16, weekType = 2)
        assertEquals(1, CourseScheduleEngine.findConflicts(c2Odd, listOf(c1)).size)
        assertEquals(0, CourseScheduleEngine.findConflicts(c3Even, listOf(c1)).size)
    }

    @Test
    fun habitStatsEngine_streakSurvivesSkipAndFreeze() {
        val today = DateYmd(2026, 4, 10)
        val habit = HabitEntity(id = 1, name = "晨跑", createdDateIso = "2026-04-06")
        val logs = listOf(
            HabitLogEntity(habitId = 1, dateIso = "2026-04-06", value = 1),
            HabitLogEntity(habitId = 1, dateIso = "2026-04-07", value = 0, isSkipped = true),
            HabitLogEntity(habitId = 1, dateIso = "2026-04-09", value = 1),
            HabitLogEntity(habitId = 1, dateIso = "2026-04-10", value = 1)
        )
        val freezes = listOf(
            HabitFreezeEntity(habitId = 1, startDateIso = "2026-04-08", endDateIso = "2026-04-08")
        )
        val stats = HabitStatsEngine.computeStats(habit, logs, freezes, today)
        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
        assertEquals(3, stats.totalCheckIns)
    }

    @Test
    fun statsAndAchievements_excludesNotes_includesArchivedHabits_andLocksBadgesPermanently() {
        val today = DateYmd(2026, 4, 10)
        val tasks = listOf(
            TaskEntity(id = 1, title = "任务1", isNote = false, status = TaskStatus.DONE, completedAt = today.toStartOfDayMillis()),
            TaskEntity(id = 2, title = "笔记1", isNote = true, status = TaskStatus.TODO),
            TaskEntity(id = 3, title = "已删任务", isNote = false, status = TaskStatus.TRASHED, completedAt = today.toStartOfDayMillis())
        )
        val archivedHabit = HabitEntity(id = 1, name = "旧习惯", isArchived = true, createdDateIso = "2026-01-01")
        val habitLogs = (1..3).map { d -> HabitLogEntity(habitId = 1, dateIso = DateYmd(2026, 1, d).toIsoString(), value = 1) }
        val locks = listOf(AchievementLockEntity(badgeKey = StatsAndAchievementEngine.BADGE_100_TASKS, unlockedAt = 1000L))

        val overall = StatsAndAchievementEngine.computeOverall(
            tasks = tasks,
            focusSessions = emptyList(),
            habits = listOf(archivedHabit),
            habitLogs = habitLogs,
            habitFreezes = emptyList(),
            locks = locks,
            weekStartDay = 1,
            today = today
        )
        // Notes excluded; completed tasks retain lifetime credit even if trashed -> totalTasks = 2, completedTasks = 2, 100%
        assertEquals(2, overall.totalTasks)
        assertEquals(2, overall.completedTasks)
        assertEquals(100, overall.completionRatePercent)
        // Archived habit check-ins included in cumulative count
        assertEquals(0, overall.activeHabitsCount)
        assertEquals(3, overall.cumulativeHabitCheckIns)
        // Permanent lock preserves BADGE_100_TASKS even if completedTasks < 100
        assertTrue(overall.badges.first { it.key == StatsAndAchievementEngine.BADGE_100_TASKS }.isUnlocked)
        assertTrue(overall.badges.first { it.key == StatsAndAchievementEngine.BADGE_FIRST_TASK }.isUnlocked)
    }

    @Test
    fun habitReminderWorkManager_computesExactNextTrigger() {
        val baseDay = DateYmd(2026, 11, 25) // Wednesday (ISO dow = 3)
        val nowMorning = baseDay.toMillisAt(9, 0)
        val habit = HabitEntity(
            id = 42,
            name = "晚间阅读",
            reminderTimeHm = "21:30",
            repeatDaysCsv = "",
            createdDateIso = "2026-11-01"
        )

        // Same day in future -> fires today 21:30
        val sameDayTrigger = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = habit,
            freezes = emptyList(),
            nowMillis = nowMorning
        )
        assertEquals(baseDay.toMillisAt(21, 30), sameDayTrigger)

        // After 21:30 -> rolls to next day 21:30
        val afterTime = baseDay.toMillisAt(22, 0)
        val nextDayTrigger = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = habit,
            freezes = emptyList(),
            nowMillis = afterTime
        )
        assertEquals(DateYmd(2026, 11, 26).toMillisAt(21, 30), nextDayTrigger)

        // Frozen on 11/25..11/26 -> skips to 11/27
        val freezes = listOf(HabitFreezeEntity(habitId = 42, startDateIso = "2026-11-25", endDateIso = "2026-11-26"))
        val afterFreezeTrigger = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = habit,
            freezes = freezes,
            nowMillis = nowMorning
        )
        assertEquals(DateYmd(2026, 11, 27).toMillisAt(21, 30), afterFreezeTrigger)

        // Custom weekday (only Friday = 5) -> skips Wed & Thu to Fri 2026-11-27
        val fridayOnly = habit.copy(repeatDaysCsv = "5")
        val fridayTrigger = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = fridayOnly,
            freezes = emptyList(),
            nowMillis = nowMorning
        )
        assertEquals(DateYmd(2026, 11, 27).toMillisAt(21, 30), fridayTrigger)

        // Archived or blank reminder -> null
        assertNull(com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(habit.copy(isArchived = true), emptyList(), nowMorning))
        assertNull(com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(habit.copy(reminderTimeHm = null), emptyList(), nowMorning))
    }

    @Test
    fun lunarAlmanacEngine_computesPillarsOfficersAndDisjointAdvice() {
        // Verified classical Sexagenary Day Cycle anchors
        assertEquals("甲子", LunarAlmanacEngine.of(DateYmd(1949, 10, 1)).dayGanZhi)
        assertEquals("戊午", LunarAlmanacEngine.of(DateYmd(2000, 1, 1)).dayGanZhi)

        // 2026-11-27: 丙午马年 (Lunar 2026), non-empty strictly disjoint 宜/忌, valid clash
        val nov27 = DateYmd(2026, 11, 27)
        val almanac = LunarAlmanacEngine.of(nov27)
        assertEquals("丙午", almanac.yearGanZhi)
        assertEquals("马", almanac.zodiac)
        assertTrue(almanac.suitable.size >= 4)
        assertTrue(almanac.avoid.size >= 3)
        assertTrue(almanac.suitable.intersect(almanac.avoid.toSet()).isEmpty())
        assertTrue(almanac.clashLabel.startsWith("冲"))
        assertTrue(almanac.dailyAdvice.isNotBlank())

        // Statutory & solar observance holiday decorations
        val cny2026 = LunarCalendar.decorate(DateYmd(2026, 2, 17))
        assertEquals("春节", cny2026.statutoryFestival)
        assertTrue(cny2026.isStatutoryHoliday)
        val xmas2026 = LunarCalendar.decorate(DateYmd(2026, 12, 25))
        assertEquals("圣诞节", xmas2026.traditionalFestival)
    }

    @Test
    fun focusDurationRules_stepsCleanlyAlongMultiplesWithoutDrifting() {
        // Decreasing from 25 -> 20 -> 15 -> 10 -> 5 -> 1 -> 1
        assertEquals(20, com.example.data.local.FocusDurationRules.stepAligned(25, false, 5, 1, 180))
        assertEquals(5, com.example.data.local.FocusDurationRules.stepAligned(10, false, 5, 1, 180))
        assertEquals(1, com.example.data.local.FocusDurationRules.stepAligned(5, false, 5, 1, 180))
        assertEquals(1, com.example.data.local.FocusDurationRules.stepAligned(1, false, 5, 1, 180))

        // Increasing from 1 snaps back to 5 -> 10 -> 15 (never 6, 11, 16!)
        assertEquals(5, com.example.data.local.FocusDurationRules.stepAligned(1, true, 5, 1, 180))
        assertEquals(10, com.example.data.local.FocusDurationRules.stepAligned(5, true, 5, 1, 180))

        // Previously drifted values (e.g., 6 or 11) snap cleanly back onto multiples of 5
        assertEquals(10, com.example.data.local.FocusDurationRules.stepAligned(6, true, 5, 1, 180))
        assertEquals(5, com.example.data.local.FocusDurationRules.stepAligned(6, false, 5, 1, 180))
        assertEquals(15, com.example.data.local.FocusDurationRules.stepAligned(11, true, 5, 1, 180))
        assertEquals(10, com.example.data.local.FocusDurationRules.stepAligned(11, false, 5, 1, 180))

        // Upper boundary clamp & step down from max
        assertEquals(180, com.example.data.local.FocusDurationRules.stepAligned(179, true, 5, 1, 180))
        assertEquals(180, com.example.data.local.FocusDurationRules.stepAligned(180, true, 5, 1, 180))
        assertEquals(175, com.example.data.local.FocusDurationRules.stepAligned(180, false, 5, 1, 180))

        // 1-minute step (short break) works cleanly across bounds
        assertEquals(1, com.example.data.local.FocusDurationRules.stepAligned(1, false, 1, 1, 60))
        assertEquals(2, com.example.data.local.FocusDurationRules.stepAligned(1, true, 1, 1, 60))
        assertEquals(60, com.example.data.local.FocusDurationRules.stepAligned(60, true, 1, 1, 60))
    }

    @Test
    fun statsAndAchievements_computesWeeklyFocusTrendCorrectly() {
        // 2026-11-27 is Friday; Monday of that week is 2026-11-23
        val friday = DateYmd(2026, 11, 27)
        val monday = DateYmd(2026, 11, 23)
        val wednesday = DateYmd(2026, 11, 25)
        val lastWeekTuesday = DateYmd(2026, 11, 17)

        val sessions = listOf(
            FocusSessionEntity(id = 1, mode = 0, effectiveSeconds = 1500, startedAt = monday.toMillisAt(9, 0), finishedAt = monday.toMillisAt(9, 25), completed = true),
            FocusSessionEntity(id = 2, mode = 0, effectiveSeconds = 1500, startedAt = wednesday.toMillisAt(10, 0), finishedAt = wednesday.toMillisAt(10, 25), completed = true),
            FocusSessionEntity(id = 3, mode = 1, effectiveSeconds = 2100, startedAt = wednesday.toMillisAt(14, 0), finishedAt = wednesday.toMillisAt(14, 35), completed = true),
            // Incomplete session must be ignored
            FocusSessionEntity(id = 4, mode = 0, effectiveSeconds = 900, startedAt = friday.toMillisAt(8, 0), finishedAt = friday.toMillisAt(8, 15), completed = false),
            // Previous week session
            FocusSessionEntity(id = 5, mode = 0, effectiveSeconds = 1800, startedAt = lastWeekTuesday.toMillisAt(11, 0), finishedAt = lastWeekTuesday.toMillisAt(11, 30), completed = true)
        )

        val thisWeek = StatsAndAchievementEngine.computeWeeklyFocusTrend(
            focusSessions = sessions,
            weekStartDay = 1,
            weekOffset = 0,
            today = friday
        )
        assertEquals(7, thisWeek.days.size)
        assertEquals(monday, thisWeek.weekStart)
        assertEquals(DateYmd(2026, 11, 29), thisWeek.weekEnd)
        assertEquals(25, thisWeek.days[0].minutes) // Monday
        assertEquals(0, thisWeek.days[1].minutes)  // Tuesday
        assertEquals(60, thisWeek.days[2].minutes) // Wednesday (25 + 35)
        assertEquals(1, thisWeek.days[2].pomodoros)
        assertEquals(85, thisWeek.totalMinutes)
        assertEquals(17, thisWeek.averageMinutes) // 85 / 5 elapsed days (Mon..Fri)
        assertEquals(2, thisWeek.activeDays)
        assertEquals(wednesday, thisWeek.peakDay?.date)
        assertTrue(thisWeek.days[4].isToday)
        assertTrue(thisWeek.days[5].isFuture)

        val lastWeek = StatsAndAchievementEngine.computeWeeklyFocusTrend(
            focusSessions = sessions,
            weekStartDay = 1,
            weekOffset = -1,
            today = friday
        )
        assertEquals(30, lastWeek.totalMinutes)
        assertEquals(1, lastWeek.activeDays)
        assertEquals(lastWeekTuesday, lastWeek.peakDay?.date)
    }

    @Test
    fun settingsSectionId_normalizesOrderAndExpandedSet() {
        val defaultCount = com.example.data.local.SettingsSectionId.defaultOrder.size
        assertEquals(14, defaultCount)
        assertTrue(com.example.data.local.SettingsSectionId.USER_GUIDE in com.example.data.local.SettingsSectionId.defaultOrder)
        assertTrue(com.example.core.AppUsageGuide.entries.size >= 12)
        assertTrue(com.example.core.AppUsageGuide.entries.all { it.category != com.example.core.UsageGuideCategory.ALL })

        // Blank/null returns full default order
        assertEquals(
            com.example.data.local.SettingsSectionId.defaultOrder,
            com.example.data.local.SettingsSectionId.normalizeOrder(null)
        )

        // Partial/duplicated/unknown tokens preserve custom front order and append all missing sections cleanly
        val normalized = com.example.data.local.SettingsSectionId.normalizeOrder(
            "ABOUT, UNKNOWN_SECTION, APPEARANCE, ABOUT"
        )
        assertEquals(defaultCount, normalized.size)
        assertEquals(com.example.data.local.SettingsSectionId.ABOUT, normalized[0])
        assertEquals(com.example.data.local.SettingsSectionId.APPEARANCE, normalized[1])
        assertEquals(defaultCount, normalized.distinct().size)

        // Expanded set ignores invalid tokens cleanly
        val expanded = com.example.data.local.SettingsSectionId.parseExpandedSet(
            setOf("APPEARANCE", "BOGUS_ID", "NOTIFICATIONS")
        )
        assertEquals(
            setOf(
                com.example.data.local.SettingsSectionId.APPEARANCE,
                com.example.data.local.SettingsSectionId.NOTIFICATIONS
            ),
            expanded
        )
    }

    @Test
    fun habitCheckInFeedbackPlanner_plansCompletionAndMilestones() {
        val boolHabit = HabitEntity(id = 10, name = "早起阅读", icon = "📖", isNumeric = false, createdDateIso = "2026-11-01")
        val baseStats = HabitComputedStats(
            currentStreak = 6,
            longestStreak = 6,
            totalCheckIns = 6,
            todayValue = 0,
            isTodayChecked = false,
            isTodaySkipped = false,
            isTodayFrozen = false,
            activeFreezeEndIso = null,
            cycleDaysDone = 6,
            isCycleCompleted = false
        )
        // 6 -> 7 day streak hits milestone
        val streakPlan = com.example.ui.habits.HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = boolHabit,
            stats = baseStats,
            activeTodayCheckedCount = 0,
            activeTotalCount = 3,
            eventId = 100L
        )
        assertTrue(streakPlan.willComplete)
        assertEquals(7, streakPlan.projectedStreak)
        assertTrue(streakPlan.achievementEvent?.isMilestone == true)
        assertTrue(streakPlan.achievementEvent?.title?.contains("7") == true)

        // Numeric habit partial step (2/8 + 2 = 4/8) does NOT complete yet
        val numHabit = HabitEntity(id = 11, name = "喝水", icon = "💧", isNumeric = true, targetValue = 8, stepValue = 2, unit = "杯", createdDateIso = "2026-11-01")
        val partialStats = baseStats.copy(currentStreak = 2, todayValue = 2)
        val partialPlan = com.example.ui.habits.HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = numHabit,
            stats = partialStats,
            eventId = 101L
        )
        assertFalse(partialPlan.willComplete)
        assertNull(partialPlan.achievementEvent)

        // Numeric habit final step (6/8 + 2 = 8/8) completes and triggers all-done milestone when last habit of the day
        val finalStats = baseStats.copy(currentStreak = 2, todayValue = 6)
        val finalPlan = com.example.ui.habits.HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = numHabit,
            stats = finalStats,
            activeTodayCheckedCount = 2,
            activeTotalCount = 3,
            eventId = 102L
        )
        assertTrue(finalPlan.willComplete)
        assertEquals(3, finalPlan.projectedStreak) // partial log was not yet counted as completed today, so completing increments streak 2 -> 3
        assertTrue(finalPlan.achievementEvent?.isMilestone == true)
        assertEquals("今日习惯全部达成", finalPlan.achievementEvent?.title)
    }

    @Test
    fun calendarSearchEngine_matchesKeywordsDatesAndFilters() {
        val today = DateYmd(2026, 11, 27)
        val tomorrow = DateYmd(2026, 11, 28)
        val events = listOf(
            CalendarEventEntity(
                id = 1,
                title = "产品评审会",
                startTime = tomorrow.toMillisAt(10, 0),
                endTime = tomorrow.toMillisAt(11, 30),
                location = "3楼会议室",
                notes = "讨论 Q4 规划"
            ),
            CalendarEventEntity(
                id = 2,
                title = "每日站会",
                startTime = today.toMillisAt(9, 30),
                endTime = today.toMillisAt(9, 45),
                recurrenceRule = "FREQ=DAILY;INTERVAL=1"
            )
        )
        val tasks = listOf(
            TaskEntity(
                id = 10,
                title = "准备评审 PPT",
                content = "整理核心指标",
                dueAt = tomorrow.toMillisAt(9, 0),
                tagsCsv = "工作,评审"
            ),
            TaskEntity(
                id = 11,
                title = "已删除评审任务",
                status = TaskStatus.TRASHED,
                dueAt = tomorrow.toMillisAt(14, 0)
            )
        )

        // Keyword across both events & tasks (trashed task excluded)
        val keywordRes = com.example.ui.calendar.CalendarSearchEngine.search(
            query = "评审",
            events = events,
            tasks = tasks,
            selectedDate = today,
            today = today
        )
        assertEquals(1, keywordRes.size)
        assertEquals(tomorrow, keywordRes[0].date)
        assertEquals(2, keywordRes[0].items.size)

        // Combined date token + keyword ("11/28 站会") finds recurring event on specific date
        val combinedRes = com.example.ui.calendar.CalendarSearchEngine.search(
            query = "11/28 站会",
            events = events,
            tasks = tasks,
            selectedDate = today,
            today = today
        )
        assertEquals(1, combinedRes.size)
        assertEquals(tomorrow, combinedRes[0].date)
        assertEquals(1, combinedRes[0].items.size)

        // Relative date token ("明天") + TASKS scope returns only tomorrow's non-trashed task
        val taskOnlyRes = com.example.ui.calendar.CalendarSearchEngine.search(
            query = "明天",
            events = events,
            tasks = tasks,
            scope = com.example.ui.calendar.CalendarSearchScope.TASKS,
            selectedDate = today,
            today = today
        )
        assertEquals(1, taskOnlyRes.size)
        assertEquals(1, taskOnlyRes[0].items.size)

        // Selected-date filter excludes tomorrow's items when selectedDate = today
        val selectedDayRes = com.example.ui.calendar.CalendarSearchEngine.search(
            query = "评审",
            events = events,
            tasks = tasks,
            dateFilter = com.example.ui.calendar.CalendarDateFilter.SELECTED_DATE,
            selectedDate = today,
            today = today
        )
        assertTrue(selectedDayRes.isEmpty())
    }

    @Test
    fun dateTimeUtil_fastCivilArithmeticMatchesExactDatesAndLunar() {
        // Epoch day round-trip across leap years and century boundaries
        val samples = listOf(
            DateYmd(1900, 1, 31) to 3, // Wednesday
            DateYmd(1970, 1, 1) to 4,  // Thursday
            DateYmd(2000, 2, 29) to 2, // Leap century Tuesday
            DateYmd(2024, 2, 29) to 4, // Leap year Thursday
            DateYmd(2026, 11, 27) to 5, // Friday
            DateYmd(2100, 3, 1) to 1   // Non-leap century Monday
        )
        for ((d, expectedDow) in samples) {
            assertEquals(d, DateTimeUtil.fromEpochDay(d.toEpochDay()))
            assertEquals(expectedDow, d.dayOfWeekIso())
        }
        assertEquals(29, DateTimeUtil.daysInMonth(2024, 2))
        assertEquals(28, DateTimeUtil.daysInMonth(2026, 2))
        assertEquals(28, DateTimeUtil.daysInMonth(2100, 2))
        assertEquals(DateYmd(2026, 2, 28), DateYmd(2026, 1, 31).plusMonths(1))
        assertEquals(DateYmd(2025, 12, 31), DateYmd(2026, 1, 31).plusMonths(-1))
        assertEquals(366, DateTimeUtil.daysBetween(DateYmd(2024, 1, 1), DateYmd(2025, 1, 1)))

        // Verify LunarCalendar O(log N) binary search + decoration cache on known Spring Festival & 除夕
        val spring2026 = DateYmd(2026, 2, 17) // 2026 春节 (丙午年正月初一)
        val eve2026 = DateYmd(2026, 2, 16)    // 2026 除夕
        val lunarSpring = LunarCalendar.solarToLunar(spring2026)
        assertEquals(LunarDate(2026, 1, 1, false), lunarSpring)
        assertEquals("春节", LunarCalendar.decorate(spring2026).statutoryFestival)
        assertEquals("除夕", LunarCalendar.decorate(eve2026).traditionalFestival)
    }

    @Test
    fun focusHistoryEngine_buildsMonthlyHeatmapAndTimeline() {
        val today = DateYmd(2026, 11, 27)
        val day10 = DateYmd(2026, 11, 10)
        val day11 = DateYmd(2026, 11, 11)
        val day12 = DateYmd(2026, 11, 12)
        val octDay = DateYmd(2026, 10, 29)

        // Intensity levels calibrated against 120-min goal (t1=30, t2=66, t3=120)
        assertEquals(0, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(0, 0, 120))
        assertEquals(1, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(45, 1, 120)) // < 1 min still active -> level 1
        assertEquals(1, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(25 * 60, 1, 120))
        assertEquals(2, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(45 * 60, 1, 120))
        assertEquals(3, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(90 * 60, 2, 120))
        assertEquals(4, com.example.ui.stats.FocusHistoryEngine.computeIntensityLevel(125 * 60, 3, 120))

        val sessions = listOf(
            // Nov 10: 25 min pomodoro
            FocusSessionEntity(id = 1, mode = 0, taskTitleSnapshot = "算法复习", effectiveSeconds = 1500, startedAt = day10.toMillisAt(9, 0), finishedAt = day10.toMillisAt(9, 25), completed = true),
            // Nov 11: two sessions (afternoon added before morning to verify sorting)
            FocusSessionEntity(id = 2, mode = 1, taskTitleSnapshot = "撰写周报", effectiveSeconds = 3600, startedAt = day11.toMillisAt(14, 10), finishedAt = day11.toMillisAt(15, 10), completed = true),
            FocusSessionEntity(id = 3, mode = 0, taskTitleSnapshot = "阅读论文", effectiveSeconds = 1500, startedAt = day11.toMillisAt(8, 30), finishedAt = day11.toMillisAt(8, 55), completed = true),
            // Nov 12: 40 min countdown
            FocusSessionEntity(id = 4, mode = 2, taskTitleSnapshot = null, effectiveSeconds = 2400, startedAt = day12.toMillisAt(20, 0), finishedAt = day12.toMillisAt(20, 40), completed = true),
            // Incomplete session must be excluded
            FocusSessionEntity(id = 5, mode = 0, effectiveSeconds = 600, startedAt = day12.toMillisAt(21, 0), finishedAt = day12.toMillisAt(21, 10), completed = false),
            // Previous month session must be excluded from November heatmap
            FocusSessionEntity(id = 6, mode = 0, effectiveSeconds = 1800, startedAt = octDay.toMillisAt(10, 0), finishedAt = octDay.toMillisAt(10, 30), completed = true)
        )

        val heatmap = com.example.ui.stats.FocusHistoryEngine.buildMonthlyHeatmap(
            focusSessions = sessions,
            year = 2026,
            month = 11,
            weekStartDay = 1,
            dailyGoalMinutes = 120,
            today = today
        )
        assertEquals(2026, heatmap.year)
        assertEquals(11, heatmap.month)
        assertEquals(0, heatmap.cells.size % 7)
        assertEquals(30, heatmap.cells.count { it.inMonth })
        assertEquals(150, heatmap.totalMinutes) // 25 + 60 + 25 + 40
        assertEquals(3, heatmap.activeDays)
        assertEquals(4, heatmap.totalSessions)
        assertEquals(3, heatmap.longestStreakInMonth) // Nov 10, 11, 12
        assertEquals(day11, heatmap.peakDay?.date)
        assertEquals(3, heatmap.cells.first { it.inMonth && it.date == day11 }.level) // 85m -> level 3

        // Timeline grouping (all modes, descending date)
        val allGroups = com.example.ui.stats.FocusHistoryEngine.buildTimelineGroups(sessions, modeFilter = null)
        assertEquals(4, allGroups.size) // Nov 12, Nov 11, Nov 10, Oct 29
        assertEquals(day12, allGroups[0].date)
        assertEquals(day11, allGroups[1].date)
        assertEquals(listOf(2L, 3L), allGroups[1].sessions.map { it.id }) // descending by startedAt

        // Mode filter (stopwatch only)
        val stopwatchGroups = com.example.ui.stats.FocusHistoryEngine.buildTimelineGroups(sessions, modeFilter = 1)
        assertEquals(1, stopwatchGroups.size)
        assertEquals(1, stopwatchGroups[0].sessions.size)
        assertEquals(2L, stopwatchGroups[0].sessions[0].id)

        // Day detail returns chronological morning -> night order
        val nov11Chrono = com.example.ui.stats.FocusHistoryEngine.sessionsForDate(sessions, day11)
        assertEquals(listOf(3L, 2L), nov11Chrono.map { it.id })
        assertEquals("08:30 – 08:55", com.example.ui.stats.FocusHistoryEngine.formatTimeRange(nov11Chrono[0]))
        assertEquals("1小时", com.example.ui.stats.FocusHistoryEngine.formatDurationCn(3600))
        assertEquals("25分钟", com.example.ui.stats.FocusHistoryEngine.formatDurationCn(1500))
    }

    @Test
    fun focusGoalFilter_excludesConfiguredTasksAndKeywordsFromDailyGoalOnly() {
        val today = DateYmd(2026, 11, 28)
        val studyTask = TaskEntity(id = 101L, title = "高数复习", tagsCsv = "学习")
        val mealTask = TaskEntity(id = 102L, title = "午饭休息", tagsCsv = "吃饭,生活")
        val showerTask = TaskEntity(id = 103L, title = "晚上洗澡", tagsCsv = "日常")
        val customExcludedTask = TaskEntity(id = 104L, title = "整理书桌", tagsCsv = "杂项")
        val tasks = listOf(studyTask, mealTask, showerTask, customExcludedTask)
        val tasksById = tasks.associateBy { it.id }

        val sessions = listOf(
            // Included in goal: 30 min stopwatch on study task
            FocusSessionEntity(id = 1, taskId = 101L, taskTitleSnapshot = "高数复习", mode = 1, effectiveSeconds = 1800, startedAt = today.toMillisAt(9, 0), finishedAt = today.toMillisAt(9, 30), completed = true),
            // Excluded by tag keyword "吃饭": 25 min countdown
            FocusSessionEntity(id = 2, taskId = 102L, taskTitleSnapshot = "午饭休息", mode = 2, effectiveSeconds = 1500, startedAt = today.toMillisAt(12, 0), finishedAt = today.toMillisAt(12, 25), completed = true),
            // Excluded by title keyword "洗澡": 15 min stopwatch
            FocusSessionEntity(id = 3, taskId = 103L, taskTitleSnapshot = "晚上洗澡", mode = 1, effectiveSeconds = 900, startedAt = today.toMillisAt(21, 0), finishedAt = today.toMillisAt(21, 15), completed = true),
            // Excluded by explicit task ID: 20 min pomodoro
            FocusSessionEntity(id = 4, taskId = 104L, taskTitleSnapshot = "整理书桌", mode = 0, effectiveSeconds = 1200, startedAt = today.toMillisAt(18, 0), finishedAt = today.toMillisAt(18, 20), completed = true)
        )

        val excludedIds = setOf(104L)
        val excludedKeywords = setOf("吃饭", "洗澡", "家务")

        val breakdown = FocusGoalFilter.computeDayGoalBreakdown(
            sessions = sessions,
            date = today,
            excludedTaskIds = excludedIds,
            excludedKeywords = excludedKeywords,
            tasksById = tasksById
        )
        assertEquals(30, breakdown.goalMinutes)
        assertEquals(90, breakdown.totalMinutes)
        assertEquals(60, breakdown.excludedMinutes)
        assertEquals(3, breakdown.excludedSessionCount)

        // Overall stats uses goalMinutes for todayFocusMinutes while preserving full totalMinutes
        val overall = StatsAndAchievementEngine.computeOverall(
            tasks = tasks,
            focusSessions = sessions,
            habits = emptyList(),
            habitLogs = emptyList(),
            habitFreezes = emptyList(),
            locks = emptyList(),
            weekStartDay = 1,
            today = today,
            excludedGoalTaskIds = excludedIds,
            excludedGoalKeywords = excludedKeywords
        )
        assertEquals(30, overall.todayFocusMinutes)
        assertEquals(90, overall.todayTotalFocusMinutes)

        // Focus history timeline & monthly heatmap keep all 4 sessions (90 minutes total)
        val timeline = com.example.ui.stats.FocusHistoryEngine.buildTimelineGroups(sessions, modeFilter = null)
        assertEquals(1, timeline.size)
        assertEquals(4, timeline[0].sessions.size)
        assertEquals(90, timeline[0].totalMinutes)

        val heatmap = com.example.ui.stats.FocusHistoryEngine.buildMonthlyHeatmap(
            focusSessions = sessions,
            year = 2026,
            month = 11,
            weekStartDay = 1,
            dailyGoalMinutes = 120,
            today = today
        )
        assertEquals(90, heatmap.totalMinutes)
        assertEquals(4, heatmap.totalSessions)
    }

    @Test
    fun statsDateRangeAndFocusHistoryFilterSort_workAcrossDayWeekMonthYear() {
        val today = DateYmd(2026, 11, 28) // Saturday
        val dayRange = StatsAndAchievementEngine.resolveDateRange(StatsPeriodGranularity.DAY, 0, weekStartDay = 1, today = today)
        assertEquals(today, dayRange.startDate)
        assertEquals(today, dayRange.endDate)
        assertEquals("今天", dayRange.label)
        assertTrue(dayRange.isCurrentPeriod)

        val prevWeekRange = StatsAndAchievementEngine.resolveDateRange(StatsPeriodGranularity.WEEK, -1, weekStartDay = 1, today = today)
        assertEquals(DateYmd(2026, 11, 16), prevWeekRange.startDate)
        assertEquals(DateYmd(2026, 11, 22), prevWeekRange.endDate)
        assertEquals("上周", prevWeekRange.label)
        assertFalse(prevWeekRange.isCurrentPeriod)

        val monthRange = StatsAndAchievementEngine.resolveDateRange(StatsPeriodGranularity.MONTH, 0, weekStartDay = 1, today = today)
        assertEquals(DateYmd(2026, 11, 1), monthRange.startDate)
        assertEquals(DateYmd(2026, 11, 30), monthRange.endDate)

        val yearRange = StatsAndAchievementEngine.resolveDateRange(StatsPeriodGranularity.YEAR, 0, weekStartDay = 1, today = today)
        assertEquals(DateYmd(2026, 1, 1), yearRange.startDate)
        assertEquals(DateYmd(2026, 12, 31), yearRange.endDate)

        val studyTask = TaskEntity(
            id = 201L,
            title = "线性代数",
            tagsCsv = "学习,数学",
            status = TaskStatus.DONE,
            createdAt = today.toMillisAt(8, 0),
            completedAt = today.toMillisAt(10, 0)
        )
        val mealTask = TaskEntity(
            id = 202L,
            title = "午饭",
            tagsCsv = "生活,吃饭",
            status = TaskStatus.TODO,
            createdAt = today.toMillisAt(11, 0)
        )
        val prevMonthTask = TaskEntity(
            id = 203L,
            title = "十月总结",
            tagsCsv = "工作",
            status = TaskStatus.DONE,
            createdAt = DateYmd(2026, 10, 15).toMillisAt(9, 0),
            completedAt = DateYmd(2026, 10, 15).toMillisAt(12, 0)
        )
        val tasks = listOf(studyTask, mealTask, prevMonthTask)
        val tasksById = tasks.associateBy { it.id }

        val sessions = listOf(
            // 10 min (<15m), tagged 学习/数学, today
            FocusSessionEntity(id = 1, taskId = 201L, taskTitleSnapshot = "线性代数", mode = 0, effectiveSeconds = 600, startedAt = today.toMillisAt(8, 10), finishedAt = today.toMillisAt(8, 20), completed = true),
            // 70 min (>=60m), tagged 学习/数学, today
            FocusSessionEntity(id = 2, taskId = 201L, taskTitleSnapshot = "线性代数", mode = 1, effectiveSeconds = 4200, startedAt = today.toMillisAt(9, 0), finishedAt = today.toMillisAt(10, 10), completed = true),
            // 25 min (15..30m), tagged 生活/吃饭 (excluded from goal), today
            FocusSessionEntity(id = 3, taskId = 202L, taskTitleSnapshot = "午饭", mode = 2, effectiveSeconds = 1500, startedAt = today.toMillisAt(12, 0), finishedAt = today.toMillisAt(12, 25), completed = true),
            // 40 min (30..60m), untagged free focus, previous week
            FocusSessionEntity(id = 4, taskId = null, taskTitleSnapshot = null, mode = 0, effectiveSeconds = 2400, startedAt = DateYmd(2026, 11, 20).toMillisAt(15, 0), finishedAt = DateYmd(2026, 11, 20).toMillisAt(15, 40), completed = true),
            // 30 min, tagged 工作, October (outside November monthRange, inside yearRange)
            FocusSessionEntity(id = 5, taskId = 203L, taskTitleSnapshot = "十月总结", mode = 0, effectiveSeconds = 1800, startedAt = DateYmd(2026, 10, 15).toMillisAt(10, 0), finishedAt = DateYmd(2026, 10, 15).toMillisAt(10, 30), completed = true)
        )
        val habitLogs = listOf(
            HabitLogEntity(habitId = 1, dateIso = "2026-11-28", value = 1),
            HabitLogEntity(habitId = 2, dateIso = "2026-11-20", value = 1),
            HabitLogEntity(habitId = 1, dateIso = "2026-10-15", value = 1)
        )

        // Period snapshot for TODAY (excludes meal 25m from goalMinutes while retaining 105m totalMinutes)
        val daySnap = StatsAndAchievementEngine.computePeriodSnapshot(
            range = dayRange,
            tasks = tasks,
            focusSessions = sessions,
            habitLogs = habitLogs,
            excludedGoalKeywords = setOf("吃饭")
        )
        assertEquals(2, daySnap.createdTasks)
        assertEquals(1, daySnap.completedTasks)
        assertEquals(105, daySnap.focusTotalMinutes)
        assertEquals(80, daySnap.focusGoalMinutes)
        assertEquals(25, daySnap.focusExcludedMinutes)
        assertEquals(1, daySnap.focusPomodoros)
        assertEquals(1, daySnap.habitCheckIns)

        // Period snapshot for YEAR includes October session & habit log
        val yearSnap = StatsAndAchievementEngine.computePeriodSnapshot(
            range = yearRange,
            tasks = tasks,
            focusSessions = sessions,
            habitLogs = habitLogs,
            excludedGoalKeywords = setOf("吃饭")
        )
        assertEquals(3, yearSnap.createdTasks)
        assertEquals(2, yearSnap.completedTasks)
        assertEquals(175, yearSnap.focusTotalMinutes) // 10 + 70 + 25 + 40 + 30
        assertEquals(3, yearSnap.habitCheckIns)

        // Tag collection & frequency ordering
        val tags = com.example.ui.stats.FocusHistoryEngine.collectAvailableTags(sessions, tasksById)
        assertEquals("学习", tags[0].first)
        assertEquals(2, tags[0].second)

        // Sort by DURATION_DESC across all sessions -> 70m(id=2), 40m(id=4), 30m(id=5), 25m(id=3), 10m(id=1)
        val descSorted = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = sessions,
            tasksById = tasksById,
            sortOption = com.example.ui.stats.FocusHistorySortOption.DURATION_DESC
        )
        assertEquals(listOf(2L, 4L, 5L, 3L, 1L), descSorted.map { it.id })

        // Sort by DURATION_ASC within November -> 10m(id=1), 25m(id=3), 40m(id=4), 70m(id=2)
        val ascNov = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = sessions,
            tasksById = tasksById,
            dateRange = monthRange.startDate to monthRange.endDate,
            sortOption = com.example.ui.stats.FocusHistorySortOption.DURATION_ASC
        )
        assertEquals(listOf(1L, 3L, 4L, 2L), ascNov.map { it.id })

        // Filter by tag "学习" + duration >= 60m -> only id=2
        val filteredStudyLong = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = sessions,
            tasksById = tasksById,
            durationFilter = com.example.ui.stats.FocusDurationFilter.OVER_60,
            selectedTag = "学习"
        )
        assertEquals(listOf(2L), filteredStudyLong.map { it.id })

        // Filter by untagged -> only id=4
        val untaggedOnly = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = sessions,
            tasksById = tasksById,
            selectedTag = com.example.ui.stats.FocusHistoryEngine.TAG_FILTER_UNTAGGED
        )
        assertEquals(listOf(4L), untaggedOnly.map { it.id })
    }

    @Test
    fun taskScheduleEngine_showsTasksContinuouslyBeforeDueDateAndSortsByCreatedAndUpdated() {
        val today = DateYmd(2026, 12, 6)
        val dec5 = DateYmd(2026, 12, 5)
        val dec7 = DateYmd(2026, 12, 7)
        val dec10 = DateYmd(2026, 12, 10)
        val dec11 = DateYmd(2026, 12, 11)
        val dec4 = DateYmd(2026, 12, 4)

        val upcomingTask = TaskEntity(
            id = 1L,
            title = "提交项目方案",
            dueAt = dec10.toMillisAt(18, 0),
            isAllDay = false,
            status = TaskStatus.TODO,
            createdAt = today.toMillisAt(8, 0),
            updatedAt = today.toMillisAt(10, 0)
        )
        val overdueTask = TaskEntity(
            id = 2L,
            title = "报销发票",
            dueAt = dec4.toStartOfDayMillis(),
            isAllDay = true,
            status = TaskStatus.TODO,
            createdAt = dec4.toMillisAt(7, 0),
            updatedAt = today.toMillisAt(11, 30)
        )
        val noteItem = TaskEntity(
            id = 3L,
            title = "读书笔记",
            isNote = true,
            dueAt = null,
            status = TaskStatus.TODO,
            createdAt = dec5.toMillisAt(21, 0),
            updatedAt = today.toMillisAt(9, 15)
        )
        val completedTask = TaskEntity(
            id = 4L,
            title = "已完成任务",
            dueAt = dec10.toStartOfDayMillis(),
            isAllDay = true,
            status = TaskStatus.DONE,
            createdAt = today.toMillisAt(6, 0),
            updatedAt = today.toMillisAt(12, 0)
        )

        // Task due Dec 10 (created Dec 6) is visible on Dec 6, Dec 7, Dec 10, but NOT Dec 5 or Dec 11
        assertFalse(TaskScheduleEngine.isVisibleOnDate(upcomingTask, dec5, today))
        assertTrue(TaskScheduleEngine.isVisibleOnDate(upcomingTask, today, today))
        assertTrue(TaskScheduleEngine.isVisibleOnDate(upcomingTask, dec7, today))
        assertTrue(TaskScheduleEngine.isVisibleOnDate(upcomingTask, dec10, today))
        assertFalse(TaskScheduleEngine.isVisibleOnDate(upcomingTask, dec11, today))
        assertFalse(TaskScheduleEngine.isVisibleOnDate(completedTask, dec7, today))

        // Overdue task remains visible on today as well as its original due date
        assertTrue(TaskScheduleEngine.isVisibleOnDate(overdueTask, dec4, today))
        assertTrue(TaskScheduleEngine.isVisibleOnDate(overdueTask, today, today))
        assertFalse(TaskScheduleEngine.isVisibleOnDate(overdueTask, dec7, today))

        // Calendar range expansion includes upcomingTask on every day Dec 6..Dec 10
        val expanded = TaskScheduleEngine.expandTasksByDateInRange(
            tasks = listOf(upcomingTask, overdueTask, noteItem, completedTask),
            windowStart = dec5,
            windowEnd = dec11,
            today = today
        )
        assertTrue(expanded[dec5].isNullOrEmpty())
        assertEquals(listOf(2L, 1L), expanded[today]?.map { it.id }) // overdue dueAt earlier than dec10
        assertEquals(listOf(1L), expanded[dec7]?.map { it.id })
        assertEquals(listOf(1L), expanded[dec10]?.map { it.id })
        assertTrue(expanded[dec11].isNullOrEmpty())

        // Contextual badges clearly communicate remaining days vs due day vs overdue
        val badgeBefore = TaskScheduleEngine.formatTaskDueBadge(upcomingTask, today, today.toMillisAt(9, 0))
        assertTrue(badgeBefore!!.contains("剩4天"))
        val calSubBefore = TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec7, today)
        assertTrue(calSubBefore.contains("进行中") && calSubBefore.contains("剩3天"))
        val calSubOnDue = TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec10, today)
        assertTrue(calSubOnDue.contains("今日截止"))

        // Sorting by CREATED_AT (newest first vs oldest first) across both tasks & notes
        val all = listOf(upcomingTask, overdueTask, noteItem, completedTask)
        val byCreatedDesc = TaskScheduleEngine.sortTasks(all, TaskSortOrder.CREATED_AT, ascending = false)
        // Active TODOs first: id=1 (Dec 6 08:00), id=3 (Dec 5 21:00), id=2 (Dec 4 07:00), then DONE id=4
        assertEquals(listOf(1L, 3L, 2L, 4L), byCreatedDesc.map { it.id })

        val byCreatedAsc = TaskScheduleEngine.sortTasks(all, TaskSortOrder.CREATED_AT, ascending = true)
        assertEquals(listOf(2L, 3L, 1L, 4L), byCreatedAsc.map { it.id })

        // Sorting by UPDATED_AT (latest edited first vs earliest edited first) across both tasks & notes
        val byUpdatedDesc = TaskScheduleEngine.sortTasks(all, TaskSortOrder.UPDATED_AT, ascending = false)
        // Active TODOs first: id=2 (11:30), id=1 (10:00), id=3 (09:15), then DONE id=4
        assertEquals(listOf(2L, 1L, 3L, 4L), byUpdatedDesc.map { it.id })

        val byUpdatedAsc = TaskScheduleEngine.sortTasks(all, TaskSortOrder.UPDATED_AT, ascending = true)
        assertEquals(listOf(3L, 1L, 2L, 4L), byUpdatedAsc.map { it.id })
    }

    @Test
    fun taskReminderEngine_supportsDailyBeforeDueAndMultipleCustomDateTimes() {
        val dec6 = DateYmd(2026, 12, 6)
        val dec7 = DateYmd(2026, 12, 7)
        val dec8 = DateYmd(2026, 12, 8)
        val dec9 = DateYmd(2026, 12, 9)
        val dec10 = DateYmd(2026, 12, 10)
        val now = dec6.toMillisAt(8, 0)
        val windowEnd = dec6.plusDays(30).toEndOfDayMillis()

        val taskWithDue = TaskEntity(
            id = 50L,
            title = "准备期末答辩",
            dueAt = dec9.toMillisAt(14, 0),
            isAllDay = false,
            status = TaskStatus.TODO,
            createdAt = dec6.toMillisAt(7, 30)
        )
        val taskNoDue = TaskEntity(
            id = 51L,
            title = "联系导师",
            dueAt = null,
            status = TaskStatus.TODO,
            createdAt = dec6.toMillisAt(7, 30)
        )

        // Daily reminder at 09:00 fires on Dec 6, Dec 7, Dec 8, Dec 9 (before 14:00 due time)
        val dailyMorning = TaskReminderEngine.createDailyBeforeDue(TimeHm(9, 0))
        val morningTriggers = TaskReminderEngine.computeTriggerTimes(taskWithDue, dailyMorning, now, windowEnd)
        assertEquals(
            listOf(
                dec6.toMillisAt(9, 0),
                dec7.toMillisAt(9, 0),
                dec8.toMillisAt(9, 0),
                dec9.toMillisAt(9, 0)
            ),
            morningTriggers
        )
        assertEquals("截止前每天 09:00", TaskReminderEngine.formatLabel(dailyMorning, dec6))

        // Daily reminder at 18:00 fires Dec 6, Dec 7, Dec 8, and skips Dec 9 18:00 (after 14:00 due time)
        val dailyEvening = TaskReminderEngine.createDailyBeforeDue(TimeHm(18, 0))
        val eveningTriggers = TaskReminderEngine.computeTriggerTimes(taskWithDue, dailyEvening, now, windowEnd)
        assertEquals(
            listOf(
                dec6.toMillisAt(18, 0),
                dec7.toMillisAt(18, 0),
                dec8.toMillisAt(18, 0)
            ),
            eveningTriggers
        )

        // Multiple custom date-time reminders (with exact date + hour + minute) work even without dueAt
        val custom1 = TaskReminderEngine.createCustomDateTime(dec7.toMillisAt(10, 30))
        val custom2 = TaskReminderEngine.createCustomDateTime(dec10.toMillisAt(20, 15))
        assertEquals("2026-12-07 10:30", TaskReminderEngine.formatCustomDateTimeFull(custom1))
        assertEquals("12-07 10:30", TaskReminderEngine.formatLabel(custom1, dec6))
        assertEquals(listOf(dec7.toMillisAt(10, 30)), TaskReminderEngine.computeTriggerTimes(taskNoDue, custom1, now, windowEnd))
        assertEquals(listOf(dec10.toMillisAt(20, 15)), TaskReminderEngine.computeTriggerTimes(taskNoDue, custom2, now, windowEnd))

        // Legacy HH:mm custom reminder remains backward-compatible on due date
        val legacy = TaskReminderEntity(taskId = 50L, offsetMinutes = -1, absoluteTimeHm = "11:00")
        assertEquals(listOf(dec9.toMillisAt(11, 0)), TaskReminderEngine.computeTriggerTimes(taskWithDue, legacy, now, windowEnd))

        // Regression guard: a reminder that just fired (at now or 5s ago) must NOT be re-scheduled
        val exactFireTime = dec7.toMillisAt(10, 30)
        assertTrue(TaskReminderEngine.computeTriggerTimes(taskNoDue, custom1, exactFireTime, windowEnd).isEmpty())
        assertTrue(TaskReminderEngine.computeTriggerTimes(taskNoDue, custom1, exactFireTime + 5_000L, windowEnd).isEmpty())
        assertEquals(
            listOf(exactFireTime),
            TaskReminderEngine.computeTriggerTimes(taskNoDue, custom1, exactFireTime - 2_000L, windowEnd)
        )
    }

    @Test
    fun countdownEngine_anniversaryAgeCustomUpcomingAndTrashExclusion() {
        val today2026 = DateYmd(2026, 12, 6)

        // 1. Explicit ANNIVERSARY vs AGE vs NONE modes (auto-calculated from targetDateIso)
        val autoAnniv = CountdownEntity(
            id = 1L,
            name = "结婚纪念日",
            targetDateIso = "2024-05-20",
            repeatYearly = true,
            showAge = true,
            milestoneMode = CountdownMilestoneMode.ANNIVERSARY
        )
        val annivEval = CountdownEngine.evaluate(autoAnniv, today2026)
        assertEquals(DateYmd(2027, 5, 20), annivEval.nextSolarDate)
        assertEquals(3, annivEval.milestoneCount)
        assertEquals("第 3 周年", annivEval.milestoneLabel)

        val autoAge = CountdownEntity(
            id = 2L,
            name = "小明生日",
            targetDateIso = "2002-08-15",
            repeatYearly = true,
            showAge = true,
            milestoneMode = CountdownMilestoneMode.AGE
        )
        val ageEval = CountdownEngine.evaluate(autoAge, today2026)
        assertEquals(DateYmd(2027, 8, 15), ageEval.nextSolarDate)
        assertEquals(25, ageEval.milestoneCount)
        assertEquals("25 岁", ageEval.milestoneLabel)

        val noneMode = autoAge.copy(id = 3L, showAge = false, milestoneMode = CountdownMilestoneMode.NONE)
        assertNull(CountdownEngine.evaluate(noneMode, today2026).milestoneLabel)

        // 2. Custom upcoming count anchored to upcoming occurrence year auto-increments in subsequent years
        val customAnniv = CountdownEntity(
            id = 4L,
            name = "相识纪念日",
            targetDateIso = "2026-05-20",
            repeatYearly = true,
            showAge = true,
            milestoneMode = CountdownMilestoneMode.ANNIVERSARY,
            customMilestoneCount = 5,
            customMilestoneAnchorYear = 2027
        )
        val custom2026 = CountdownEngine.evaluate(customAnniv, today2026)
        assertEquals(5, custom2026.milestoneCount)
        assertEquals("第 5 周年", custom2026.milestoneLabel)

        // After 2027-05-20 passes, next occurrence rolls to 2028-05-20 and automatically increments to 第 6 周年
        val custom2027After = CountdownEngine.evaluate(customAnniv, DateYmd(2027, 5, 21))
        assertEquals(DateYmd(2028, 5, 20), custom2027After.nextSolarDate)
        assertEquals(6, custom2027After.milestoneCount)
        assertEquals("第 6 周年", custom2027After.milestoneLabel)

        // 3. Lunar birthday with custom upcoming age increments by lunar year
        val lunarBday = CountdownEntity(
            id = 5L,
            name = "妈妈农历生日",
            targetDateIso = "2026-12-06",
            isLunar = true,
            lunarMonth = 8,
            lunarDay = 15,
            repeatYearly = true,
            showAge = true,
            milestoneMode = CountdownMilestoneMode.AGE,
            customMilestoneCount = 52,
            customMilestoneAnchorYear = 2027
        )
        val lunarEval2026 = CountdownEngine.evaluate(lunarBday, today2026)
        assertEquals(2027, lunarEval2026.occurrenceYear)
        assertEquals("52 岁", lunarEval2026.milestoneLabel)

        val lunarEvalNextYear = CountdownEngine.evaluate(lunarBday, lunarEval2026.nextSolarDate.plusDays(1))
        assertEquals(2028, lunarEvalNextYear.occurrenceYear)
        assertEquals("53 岁", lunarEvalNextYear.milestoneLabel)

        // 4. Trashed countdowns are excluded from sortCountdowns by default
        val trashed = autoAnniv.copy(id = 6L, isTrashed = true, trashedAt = today2026.toMillisAt(10, 0))
        val sortedActive = CountdownEngine.sortCountdowns(listOf(autoAnniv, autoAge, trashed), today2026)
        assertEquals(2, sortedActive.size)
        assertFalse(sortedActive.any { it.first.id == 6L })
    }

    @Test
    fun taskScheduleEngine_calendarShowsTaskOnceOnTodayWithSmartSubtitle() {
        val dec4 = DateYmd(2026, 12, 4)
        val dec6 = DateYmd(2026, 12, 6)
        val dec7 = DateYmd(2026, 12, 7)
        val dec8 = DateYmd(2026, 12, 8)
        val dec9 = DateYmd(2026, 12, 9)
        val dec10 = DateYmd(2026, 12, 10)
        val dec11 = DateYmd(2026, 12, 11)

        val upcomingTask = TaskEntity(
            id = 101L,
            title = "提交项目方案",
            dueAt = dec10.toMillisAt(18, 0),
            isAllDay = false,
            status = TaskStatus.TODO,
            createdAt = dec6.toMillisAt(8, 0)
        )
        val overdueTask = TaskEntity(
            id = 102L,
            title = "报销差旅费",
            dueAt = dec4.toStartOfDayMillis(),
            isAllDay = true,
            status = TaskStatus.TODO,
            createdAt = dec4.toMillisAt(9, 0)
        )
        val doneTask = upcomingTask.copy(id = 103L, status = TaskStatus.DONE)
        val noteWithDue = upcomingTask.copy(id = 104L, isNote = true)

        // Calendar views group active tasks ONLY ONCE on today (never duplicated on dec7..dec10 or dec4)
        val calOnDec6 = TaskScheduleEngine.groupTasksForCalendarRange(
            tasks = listOf(upcomingTask, overdueTask, doneTask, noteWithDue),
            windowStart = dec4,
            windowEnd = dec11,
            today = dec6
        )
        assertEquals(setOf(dec6), calOnDec6.keys)
        assertEquals(listOf(102L, 101L), calOnDec6[dec6]?.map { it.id })
        assertTrue(calOnDec6[dec4].isNullOrEmpty())
        assertTrue(calOnDec6[dec7].isNullOrEmpty())
        assertTrue(calOnDec6[dec10].isNullOrEmpty())

        // Smart subtitle adapts dynamically as "today" progresses toward & past the due date
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec6, dec6, dec6.toMillisAt(9, 0)).contains("剩4天"))
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec8, dec8, dec8.toMillisAt(9, 0)).contains("后天 18:00 截止"))
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec9, dec9, dec9.toMillisAt(9, 0)).contains("明天 18:00 截止"))
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec10, dec10, dec10.toMillisAt(9, 0)).contains("今日截止 · 18:00"))
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec10, dec10, dec10.toMillisAt(19, 0)).contains("今日已逾期"))
        assertTrue(TaskScheduleEngine.formatCalendarTaskSubtitle(upcomingTask, dec11, dec11, dec11.toMillisAt(9, 0)).contains("已逾期 1天"))

        // Moving today to dec9 automatically moves the single calendar entry to dec9
        val calOnDec9 = TaskScheduleEngine.groupTasksForCalendarRange(
            tasks = listOf(upcomingTask),
            windowStart = dec4,
            windowEnd = dec11,
            today = dec9
        )
        assertEquals(setOf(dec9), calOnDec9.keys)
        assertEquals(listOf(101L), calOnDec9[dec9]?.map { it.id })
    }

    @Test
    fun taskScheduleEngine_groupsSmartViewTasksIntoDueBuckets() {
        val dec6 = DateYmd(2026, 12, 6)
        val dec5 = DateYmd(2026, 12, 5)
        val dec7 = DateYmd(2026, 12, 7)
        val dec10 = DateYmd(2026, 12, 10)
        val dec20 = DateYmd(2026, 12, 20)

        val overdue = TaskEntity(id = 1L, title = "逾期", dueAt = dec5.toStartOfDayMillis(), isAllDay = true, status = TaskStatus.TODO)
        val dueToday = TaskEntity(id = 2L, title = "今日", dueAt = dec6.toMillisAt(23, 0), isAllDay = false, status = TaskStatus.TODO)
        val dueTomorrow = TaskEntity(id = 3L, title = "明日", dueAt = dec7.toStartOfDayMillis(), isAllDay = true, status = TaskStatus.TODO)
        val dueWithin7 = TaskEntity(id = 4L, title = "七天内", dueAt = dec10.toStartOfDayMillis(), isAllDay = true, status = TaskStatus.TODO)
        val dueLater = TaskEntity(id = 5L, title = "远期", dueAt = dec20.toStartOfDayMillis(), isAllDay = true, status = TaskStatus.TODO)

        val nowMs = dec6.toMillisAt(10, 0)
        assertEquals(TaskDueBucket.OVERDUE, TaskScheduleEngine.classifyDueBucket(overdue, dec6, nowMs))
        assertEquals(TaskDueBucket.DUE_TODAY, TaskScheduleEngine.classifyDueBucket(dueToday, dec6, nowMs))
        assertEquals(TaskDueBucket.DUE_TOMORROW, TaskScheduleEngine.classifyDueBucket(dueTomorrow, dec6, nowMs))
        assertEquals(TaskDueBucket.DUE_WITHIN_7_DAYS, TaskScheduleEngine.classifyDueBucket(dueWithin7, dec6, nowMs))
        assertEquals(TaskDueBucket.UPCOMING_LATER, TaskScheduleEngine.classifyDueBucket(dueLater, dec6, nowMs))

        val todayGroups = TaskScheduleEngine.groupTasksForSmartView(
            sortedTasks = listOf(overdue, dueToday, dueTomorrow, dueWithin7, dueLater),
            smartFilterName = "TODAY",
            today = dec6,
            nowMillis = nowMs
        )
        assertEquals(
            listOf(
                TaskDueBucket.OVERDUE,
                TaskDueBucket.DUE_TODAY,
                TaskDueBucket.DUE_WITHIN_7_DAYS,
                TaskDueBucket.UPCOMING_LATER
            ),
            todayGroups.map { it.bucket }
        )
        assertEquals(listOf(1L), todayGroups[0].tasks.map { it.id })
        assertEquals(listOf(2L), todayGroups[1].tasks.map { it.id })
        assertEquals(listOf(3L, 4L), todayGroups[2].tasks.map { it.id })
        assertEquals(listOf(5L), todayGroups[3].tasks.map { it.id })

        val tomorrowGroups = TaskScheduleEngine.groupTasksForSmartView(
            sortedTasks = listOf(dueTomorrow, dueLater),
            smartFilterName = "TOMORROW",
            today = dec6,
            nowMillis = nowMs
        )
        assertEquals(listOf(TaskDueBucket.DUE_TOMORROW, TaskDueBucket.UPCOMING_LATER), tomorrowGroups.map { it.bucket })

        val next7Groups = TaskScheduleEngine.groupTasksForSmartView(
            sortedTasks = listOf(overdue, dueToday, dueTomorrow, dueWithin7, dueLater),
            smartFilterName = "NEXT_7_DAYS",
            today = dec6,
            nowMillis = nowMs
        )
        assertEquals(
            listOf(TaskDueBucket.OVERDUE, TaskDueBucket.DUE_WITHIN_7_DAYS, TaskDueBucket.UPCOMING_LATER),
            next7Groups.map { it.bucket }
        )
        assertEquals(listOf(2L, 3L, 4L), next7Groups[1].tasks.map { it.id })
    }

    @Test
    fun eventCustomDateTimeReminders_parseFormatAndSortCleanly() {
        val dec8 = DateYmd(2026, 12, 8)
        val dec10 = DateYmd(2026, 12, 10)
        val t1 = com.example.system.ReminderScheduler.formatCustomDateTimeToken(dec10, TimeHm(9, 15))
        val t2 = com.example.system.ReminderScheduler.formatCustomDateTimeToken(dec8, TimeHm(18, 30))
        assertEquals("2026-12-10 09:15", t1)
        assertEquals("2026-12-08 18:30", t2)

        val csv = "$t1, invalid-token, $t2, $t1"
        val parsedTokens = com.example.system.ReminderScheduler.parseCustomDateTimeTokens(csv)
        assertEquals(listOf("2026-12-08 18:30", "2026-12-10 09:15"), parsedTokens)

        val parsedMillis = com.example.system.ReminderScheduler.parseCustomDateTimeReminders(csv)
        assertEquals(listOf(dec8.toMillisAt(18, 30), dec10.toMillisAt(9, 15)), parsedMillis)
    }

    @Test
    fun trashedCoursesAndHabits_areExcludedFromConflictsAndStats() {
        val today = DateYmd(2026, 9, 7) // Monday of week 2 when semester starts 2026-09-01
        val activeCourse = CourseEntity(id = 1, name = "高数", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16)
        val trashedCourse = CourseEntity(id = 2, name = "已删实验", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16, isTrashed = true, trashedAt = today.toStartOfDayMillis())

        assertEquals(0, CourseScheduleEngine.findConflicts(activeCourse, listOf(trashedCourse)).size)
        val (weekNo, mondayCourses) = CourseScheduleEngine.coursesForDate(listOf(activeCourse, trashedCourse), "2026-09-01", today)
        assertEquals(2, weekNo)
        assertEquals(listOf(1L), mondayCourses.map { it.id })

        val activeHabit = HabitEntity(id = 10, name = "读书", createdDateIso = "2026-09-01")
        val archivedHabit = HabitEntity(id = 11, name = "旧跑步", isArchived = true, createdDateIso = "2026-09-01")
        val trashedHabit = HabitEntity(id = 12, name = "误建习惯", isTrashed = true, trashedAt = today.toStartOfDayMillis(), createdDateIso = "2026-09-01")
        val logs = listOf(
            HabitLogEntity(habitId = 10, dateIso = "2026-09-07", value = 1),
            HabitLogEntity(habitId = 11, dateIso = "2026-09-02", value = 1),
            HabitLogEntity(habitId = 12, dateIso = "2026-09-07", value = 1)
        )
        val overall = StatsAndAchievementEngine.computeOverall(
            tasks = emptyList(),
            focusSessions = emptyList(),
            habits = listOf(activeHabit, archivedHabit, trashedHabit),
            habitLogs = logs,
            habitFreezes = emptyList(),
            locks = emptyList(),
            weekStartDay = 1,
            today = today
        )
        assertEquals(1, overall.activeHabitsCount)
        assertEquals(1, overall.todayCheckedHabitsCount)
        // Includes active + archived check-ins, excludes trashed habit check-ins
        assertEquals(2, overall.cumulativeHabitCheckIns)
    }

    @Test
    fun dateAuditFixes_lunarOneOffCountdown_lunarDay30Recurrence_andCrossMidnightEvents() {
        // 1. Non-repeating lunar countdown stays on its anchored solar date after passing
        val lunar2026May5Solar = LunarCalendar.lunarToSolar(2026, 5, 5, isLeap = false)!!
        val oneOffLunar = CountdownEntity(
            id = 90L,
            name = "2026端午限定活动",
            targetDateIso = lunar2026May5Solar.toIsoString(),
            isLunar = true,
            lunarMonth = 5,
            lunarDay = 5,
            repeatYearly = false
        )
        val afterPassed = CountdownEngine.evaluate(oneOffLunar, lunar2026May5Solar.plusDays(10))
        assertEquals(lunar2026May5Solar, afterPassed.nextSolarDate)
        assertEquals(-10, afterPassed.daysRemaining)

        // Repeating lunar countdown rolls to next year and matches MotivationAdvancedEngine goal traction
        val repeatingLunar = oneOffLunar.copy(id = 91L, repeatYearly = true)
        val today = DateYmd(2026, 12, 13)
        val evalRep = CountdownEngine.evaluate(repeatingLunar, today)
        val traction = MotivationAdvancedEngine.computeGoalTraction(
            countdown = repeatingLunar,
            linkTag = "",
            tasks = emptyList(),
            focusSessions = emptyList(),
            weekStartDay = 1,
            today = today
        )
        assertNotNull(traction)
        assertEquals(evalRep.daysRemaining, traction!!.daysRemaining)

        // 2. LunarYearly on 腊月三十 (12-30) does NOT skip small-month years (2025/2026 腊月 only has 29 days)
        val eveDates = RecurrenceEngine.expand(
            anchorDate = DateYmd(2025, 1, 1),
            rawRule = "LUNAR:YEARLY:12-30",
            windowStart = DateYmd(2025, 1, 1),
            windowEnd = DateYmd(2028, 3, 1)
        )
        // Must produce one occurrence per lunar year: 2025-01-28 (2024腊月廿九), 2026-02-16 (2025腊月廿九), 2027-02-05 (2026腊月廿九), 2028-01-25 (2027腊月廿九)
        assertEquals(4, eveDates.size)
        assertEquals(DateYmd(2025, 1, 28), eveDates[0])
        assertEquals(DateYmd(2026, 2, 16), eveDates[1])
        assertEquals(DateYmd(2027, 2, 5), eveDates[2])

        // 3. Cross-midnight weekly recurring event (Friday 22:00 -> Saturday 06:00) resolves on Saturday
        val fri = DateYmd(2026, 12, 4) // Friday
        val sat = DateYmd(2026, 12, 5) // Saturday
        val nextSat = DateYmd(2026, 12, 12) // Next week's Saturday
        val occNextSat = RecurrenceEngine.resolveEventOccurrenceOnDate(
            startTime = fri.toMillisAt(22, 0),
            endTime = sat.toMillisAt(6, 0),
            isAllDay = false,
            recurrenceRule = "FREQ=WEEKLY;BYDAY=FR",
            exceptionDatesCsv = "",
            targetDate = nextSat
        )
        assertNotNull(occNextSat)
        assertEquals(DateYmd(2026, 12, 11).toMillisAt(22, 0), occNextSat!!.first)
        assertEquals(nextSat.toMillisAt(6, 0), occNextSat.second)
    }

    @Test
    fun courseScheduleEngine_cascadesConflictingPeriodsAndPicksDistinctColors() {
        val defaults = CourseScheduleEngine.resolvePeriodMap(emptyList())

        // 1. Extending Period 1 to 08:00-09:10 cascades P2..P4 forward with 10-min breaks, leaving P5 (14:00) untouched
        val cascaded = CourseScheduleEngine.cascadePeriodTimes(
            currentMap = defaults,
            editedPeriod = 1,
            newStartHm = "08:00",
            newEndHm = "09:10"
        )
        assertEquals(listOf(1, 2, 3, 4), cascaded.map { it.period })
        assertEquals(PeriodSlot(1, "08:00", "09:10"), cascaded[0])
        assertEquals(PeriodSlot(2, "09:20", "10:05"), cascaded[1])
        assertEquals(PeriodSlot(3, "10:15", "11:00"), cascaded[2])
        assertEquals(PeriodSlot(4, "11:10", "11:55"), cascaded[3])

        // 2. Setting Period 2 start earlier than Period 1 end (08:45) shifts Period 2 forward
        val shiftedSelf = CourseScheduleEngine.cascadePeriodTimes(
            currentMap = defaults,
            editedPeriod = 2,
            newStartHm = "08:30",
            newEndHm = "09:15"
        )
        assertEquals(1, shiftedSelf.size)
        assertEquals(PeriodSlot(2, "08:55", "09:40"), shiftedSelf[0])

        // 3. Picking distinct course color skips all active course colors and extra excluded linked colors
        val palette = listOf(0xFF111111L, 0xFF222222L, 0xFF333333L)
        val existing = listOf(
            CourseEntity(id = 1, name = "高数", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF111111L),
            CourseEntity(id = 2, name = "已删除课程", dayOfWeek = 2, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF222222L, isTrashed = true)
        )
        // Trashed course color (0xFF222222L) is available again
        assertEquals(0xFF222222L, CourseScheduleEngine.pickDistinctCourseColor(existing, palette))
        // Excluding 0xFF222222L (e.g. linked template color) selects 0xFF333333L
        assertEquals(0xFF333333L, CourseScheduleEngine.pickDistinctCourseColor(existing, palette, extraExcludedColors = setOf(0xFF222222L)))
        // When all palette colors are used, selects least-used color avoiding extraExcludedColors
        val fullExisting = listOf(
            CourseEntity(id = 1, name = "A", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF111111L),
            CourseEntity(id = 2, name = "B", dayOfWeek = 2, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF222222L),
            CourseEntity(id = 3, name = "C", dayOfWeek = 3, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF333333L)
        )
        assertEquals(0xFF222222L, CourseScheduleEngine.pickDistinctCourseColor(fullExisting, palette, extraExcludedColors = setOf(0xFF111111L)))

        // 4. Cross-name linked courses share the same explicit groupKey, display combined title, and resolve siblings regardless of title
        val sharedKey = "grp_math_101"
        val crossNameCourses = listOf(
            CourseEntity(id = 10, name = "高等数学", groupKey = sharedKey, dayOfWeek = 1, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF111111L),
            CourseEntity(id = 11, name = "高数习题课", groupKey = sharedKey, dayOfWeek = 3, startPeriod = 3, endPeriod = 4, colorArgb = 0xFF222222L),
            CourseEntity(id = 12, name = "大学英语", groupKey = "", dayOfWeek = 2, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF333333L),
            CourseEntity(id = 13, name = "大学英语", groupKey = "", dayOfWeek = 4, startPeriod = 1, endPeriod = 2, colorArgb = 0xFF111111L)
        )
        val groups = CourseScheduleEngine.groupCoursesByName(crossNameCourses)
        assertEquals(2, groups.size)
        val mathGroup = groups.first { it.groupKey == sharedKey }
        assertEquals(2, mathGroup.sessionCount)
        assertEquals(listOf("高等数学", "高数习题课"), mathGroup.distinctNames)
        assertEquals("高等数学 / 高数习题课", mathGroup.displayTitle)
        assertEquals(listOf(11L), CourseScheduleEngine.siblingCoursesOf(crossNameCourses[0], crossNameCourses).map { it.id })
        // Legacy blank-groupKey same-name courses remain grouped automatically
        val englishGroup = groups.first { it.name == "大学英语" }
        assertEquals(2, englishGroup.sessionCount)
        assertEquals(listOf(13L), CourseScheduleEngine.siblingCoursesOf(crossNameCourses[2], crossNameCourses).map { it.id })
    }

    @Test
    fun recurringCompletionLedger_preservesDailyOccurrencesAndMarksMitDone() {
        val day1 = DateYmd(2026, 12, 14)
        val day2 = DateYmd(2026, 12, 15)
        val recurringTask = TaskEntity(
            id = 42L,
            title = "每日英语阅读",
            status = TaskStatus.TODO,
            recurrenceRule = "FREQ=DAILY;INTERVAL=1",
            dueAt = day2.plusDays(1).toStartOfDayMillis(),
            completedAt = null
        )
        val recDay1Id = CompletedTaskLedger.recurringOccurrenceRecordId(42L, day1)
        val recDay2Id = CompletedTaskLedger.recurringOccurrenceRecordId(42L, day2)
        assertTrue(CompletedTaskLedger.isRecurringOccurrenceRecordId(recDay1Id))
        assertTrue(CompletedTaskLedger.isRecurringOccurrenceRecordId(recDay2Id))
        assertTrue(recDay1Id != recDay2Id)

        val records = listOf(
            CompletedTaskRecordEntity(taskId = recDay1Id, title = "每日英语阅读", createdAt = day1.toMillisAt(8, 0), completedAt = day1.toMillisAt(9, 0)),
            CompletedTaskRecordEntity(taskId = recDay2Id, title = "每日英语阅读", createdAt = day1.toMillisAt(8, 0), completedAt = day2.toMillisAt(9, 0))
        )
        // Live recurring task remains TODO, yet both distinct daily completions remain in merged ledger
        val merged = CompletedTaskLedger.mergeCompletedTasks(listOf(recurringTask), records)
        assertEquals(2, merged.size)

        // Daily MIT resolves recurring task & recurring subtask as completed when present in doneSnapshotIds
        val sub = SubtaskEntity(id = 7L, taskId = 42L, title = "精读一篇", isDone = false, recurrenceRule = "FREQ=DAILY;INTERVAL=1")
        val mitResolved = CompletedTaskLedger.resolveMitItems(
            mitIds = listOf(MitTargetId.forTask(42L), MitTargetId.forSubtask(7L)),
            tasksById = mapOf(42L to recurringTask),
            subtasksById = mapOf(7L to sub),
            doneSnapshotIds = setOf(MitTargetId.forTask(42L), MitTargetId.forSubtask(7L))
        )
        assertEquals(2, mitResolved.size)
        assertTrue(mitResolved.all { it.isDone })
    }

    @Test
    fun focusGoalFilter_subtaskInheritsParentExclusionAndParentTags() {
        val today = DateYmd(2026, 12, 15)
        val parentExcludedById = TaskEntity(id = 301L, title = "日常杂务", tagsCsv = "杂项")
        val parentExcludedByTag = TaskEntity(id = 302L, title = "家庭事务", tagsCsv = "家务,生活")
        val parentNormal = TaskEntity(id = 303L, title = "论文写作", tagsCsv = "科研")

        val subUnderExcludedId = SubtaskEntity(id = 11L, taskId = 301L, title = "核对清单")
        val subUnderExcludedTag = SubtaskEntity(id = 12L, taskId = 302L, title = "整理桌面")
        val subSelfExcluded = SubtaskEntity(id = 13L, taskId = 303L, title = "打印资料", excludeFromFocusGoal = true)
        val subIncluded = SubtaskEntity(id = 14L, taskId = 303L, title = "撰写实验章节")

        val tasksById = listOf(parentExcludedById, parentExcludedByTag, parentNormal).associateBy { it.id }
        val subtasksById = listOf(subUnderExcludedId, subUnderExcludedTag, subSelfExcluded, subIncluded).associateBy { it.id }
        val excludedIds = setOf(301L)
        val excludedKeywords = setOf("家务")

        assertEquals(11L, FocusGoalFilter.decodeSubtaskId(FocusGoalFilter.encodeSubtaskFocusId(11L)))
        assertNull(FocusGoalFilter.decodeSubtaskId(301L))

        assertTrue(FocusGoalFilter.isSubtaskExcludedFromDailyGoal(subUnderExcludedId, parentExcludedById, excludedIds, excludedKeywords))
        assertTrue(FocusGoalFilter.isSubtaskExcludedFromDailyGoal(subUnderExcludedTag, parentExcludedByTag, excludedIds, excludedKeywords))
        assertTrue(FocusGoalFilter.isSubtaskExcludedFromDailyGoal(subSelfExcluded, parentNormal, excludedIds, excludedKeywords))
        assertFalse(FocusGoalFilter.isSubtaskExcludedFromDailyGoal(subIncluded, parentNormal, excludedIds, excludedKeywords))

        val sessions = listOf(
            FocusSessionEntity(id = 1, taskId = FocusGoalFilter.encodeSubtaskFocusId(11L), taskTitleSnapshot = "核对清单", mode = 0, effectiveSeconds = 1200, startedAt = today.toMillisAt(9, 0), finishedAt = today.toMillisAt(9, 20), completed = true),
            FocusSessionEntity(id = 2, taskId = FocusGoalFilter.encodeSubtaskFocusId(12L), taskTitleSnapshot = "整理桌面", mode = 0, effectiveSeconds = 900, startedAt = today.toMillisAt(10, 0), finishedAt = today.toMillisAt(10, 15), completed = true),
            FocusSessionEntity(id = 3, taskId = FocusGoalFilter.encodeSubtaskFocusId(13L), taskTitleSnapshot = "打印资料", mode = 0, effectiveSeconds = 600, startedAt = today.toMillisAt(11, 0), finishedAt = today.toMillisAt(11, 10), completed = true),
            FocusSessionEntity(id = 4, taskId = FocusGoalFilter.encodeSubtaskFocusId(14L), taskTitleSnapshot = "撰写实验章节", mode = 0, effectiveSeconds = 1800, startedAt = today.toMillisAt(14, 0), finishedAt = today.toMillisAt(14, 30), completed = true)
        )
        val breakdown = FocusGoalFilter.computeDayGoalBreakdown(
            sessions = sessions,
            date = today,
            excludedTaskIds = excludedIds,
            excludedKeywords = excludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById
        )
        assertEquals(30, breakdown.goalMinutes)
        assertEquals(45, breakdown.excludedMinutes)
        assertEquals(75, breakdown.totalMinutes)
        assertEquals(3, breakdown.excludedSessionCount)
    }

    @Test
    fun statsEngine_excludesUncompletedPurgedHiddenTasksFromDenominator() {
        val today = DateYmd(2026, 12, 15)
        val doneTask = TaskEntity(
            id = 501L,
            title = "已完成任务",
            status = TaskStatus.DONE,
            createdAt = today.toMillisAt(8, 0),
            completedAt = today.toMillisAt(9, 0)
        )
        val purgedUncompleted = TaskEntity(
            id = 502L,
            title = "延迟清理中的未完成任务",
            status = TaskStatus.PURGED_HIDDEN,
            createdAt = today.toMillisAt(8, 30),
            completedAt = null
        )
        val purgedCompleted = TaskEntity(
            id = 503L,
            title = "延迟清理中的已完成任务",
            status = TaskStatus.PURGED_HIDDEN,
            createdAt = today.toMillisAt(8, 45),
            completedAt = today.toMillisAt(9, 30)
        )
        val tasks = listOf(doneTask, purgedUncompleted, purgedCompleted)

        val overall = StatsAndAchievementEngine.computeOverall(
            tasks = tasks,
            focusSessions = emptyList(),
            habits = emptyList(),
            habitLogs = emptyList(),
            habitFreezes = emptyList(),
            locks = emptyList(),
            weekStartDay = 1,
            today = today
        )
        // Uncompleted PURGED_HIDDEN task must NOT inflate totalTasks; completed PURGED_HIDDEN stays preserved
        assertEquals(2, overall.totalTasks)
        assertEquals(2, overall.completedTasks)
        assertEquals(100, overall.completionRatePercent)

        val dayRange = StatsAndAchievementEngine.resolveDateRange(StatsPeriodGranularity.DAY, 0, 1, today)
        val daySnap = StatsAndAchievementEngine.computePeriodSnapshot(dayRange, tasks, emptyList(), emptyList())
        assertEquals(2, daySnap.createdTasks)
        assertEquals(2, daySnap.completedTasks)
        assertEquals(100, daySnap.completionRatePercent)

        val annual = StatsAndAchievementEngine.computeAnnualReport(2026, tasks, emptyList())
        assertEquals(2, annual.createdTasks)
        assertEquals(2, annual.completedTasks)
        assertEquals(100, annual.completionRatePercent)
    }

    @Test
    fun focusHistoryEngine_extractsAndFiltersSubtaskAndParentTags() {
        val today = DateYmd(2026, 12, 15)
        val parentTask = TaskEntity(
            id = 601L,
            title = "撰写毕业论文",
            tagsCsv = "学术,论文",
            createdAt = today.toMillisAt(8, 0)
        )
        val subtask = SubtaskEntity(
            id = 701L,
            taskId = 601L,
            title = "整理参考文献",
            tagsCsv = "文献,论文",
            createdAt = today.toMillisAt(8, 30)
        )
        val tasksById = mapOf(parentTask.id to parentTask)
        val subtasksById = mapOf(subtask.id to subtask)
        val subSession = FocusSessionEntity(
            id = 91L,
            taskId = FocusGoalFilter.encodeSubtaskFocusId(subtask.id),
            taskTitleSnapshot = "整理参考文献",
            mode = 0,
            effectiveSeconds = 1500,
            startedAt = today.toMillisAt(9, 0),
            finishedAt = today.toMillisAt(9, 25),
            completed = true
        )

        val tags = com.example.ui.stats.FocusHistoryEngine.extractSessionTags(subSession, tasksById, subtasksById)
        assertEquals(listOf("文献", "论文", "学术"), tags)

        val avail = com.example.ui.stats.FocusHistoryEngine.collectAvailableTags(listOf(subSession), tasksById, subtasksById)
        assertEquals(setOf("文献", "论文", "学术"), avail.map { it.first }.toSet())

        val filteredBySubTag = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = listOf(subSession),
            tasksById = tasksById,
            subtasksById = subtasksById,
            selectedTag = "文献"
        )
        assertEquals(listOf(91L), filteredBySubTag.map { it.id })

        val filteredByParentTag = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = listOf(subSession),
            tasksById = tasksById,
            subtasksById = subtasksById,
            selectedTag = "学术"
        )
        assertEquals(listOf(91L), filteredByParentTag.map { it.id })

        val untagged = com.example.ui.stats.FocusHistoryEngine.filterAndSortSessions(
            focusSessions = listOf(subSession),
            tasksById = tasksById,
            subtasksById = subtasksById,
            selectedTag = com.example.ui.stats.FocusHistoryEngine.TAG_FILTER_UNTAGGED
        )
        assertTrue(untagged.isEmpty())
    }

    @Test
    fun taskReminderEngine_subtaskInheritsParentIsAllDayWhenNoOwnDueAt() {
        val dec15 = DateYmd(2026, 12, 15)
        val now = dec15.toMillisAt(8, 0)
        val windowEnd = dec15.toEndOfDayMillis()
        val parentDueAt = dec15.toMillisAt(15, 0) // 15:00 timed deadline
        val subtaskNoDue = SubtaskEntity(
            id = 801L,
            taskId = 602L,
            title = "核对演讲稿",
            dueAt = null,
            isAllDay = true, // default flag on subtask
            createdAt = now
        )
        val rel15 = TaskReminderEntity(taskId = 602L, offsetMinutes = 15)

        val triggers = TaskReminderEngine.computeSubtaskTriggerTimes(
            subtask = subtaskNoDue,
            parentDueAt = parentDueAt,
            reminder = rel15,
            nowMillis = now,
            windowEndMillis = windowEnd,
            parentIsAllDay = false
        )
        assertEquals(listOf(dec15.toMillisAt(14, 45)), triggers)
    }

    @Test
    fun habitStatsEngine_truncatedHistoricalFreezePreservesStreakAfterUnfreezeToday() {
        val dec11 = DateYmd(2026, 12, 11)
        val dec12 = DateYmd(2026, 12, 12)
        val dec14 = DateYmd(2026, 12, 14)
        val dec15 = DateYmd(2026, 12, 15)
        val habit = HabitEntity(
            id = 901L,
            name = "早起阅读",
            createdDateIso = "2026-12-10"
        )
        val logs = listOf(
            HabitLogEntity(habitId = 901L, dateIso = "2026-12-10", value = 1),
            HabitLogEntity(habitId = 901L, dateIso = "2026-12-11", value = 1),
            HabitLogEntity(habitId = 901L, dateIso = "2026-12-15", value = 1)
        )
        // Freeze started Dec 12 and was truncated to Dec 14 (yesterday) when unfrozen on Dec 15
        val truncatedFreeze = listOf(
            HabitFreezeEntity(id = 1L, habitId = 901L, startDateIso = dec12.toIsoString(), endDateIso = dec14.toIsoString())
        )
        val stats = HabitStatsEngine.computeStats(habit, logs, truncatedFreeze, today = dec15)
        assertFalse(stats.isTodayFrozen)
        assertTrue(stats.isTodayChecked)
        assertEquals(3, stats.currentStreak) // Dec 10, Dec 11, (Dec 12-14 frozen neutral), Dec 15 -> streak = 3
    }

    @Test
    fun countdownEngine_sortCountdownsPrioritizesPinnedBeforeRemainingDays() {
        val today = DateYmd(2026, 12, 15)
        val unpinnedSoon = CountdownEntity(id = 1L, name = "普通近期", targetDateIso = "2026-12-17", repeatYearly = false, isPinned = false)
        val pinnedLater = CountdownEntity(id = 2L, name = "置顶远期", targetDateIso = "2027-01-20", repeatYearly = false, isPinned = true)
        val pinnedPast = CountdownEntity(id = 3L, name = "置顶已过", targetDateIso = "2026-12-01", repeatYearly = false, isPinned = true)
        val unpinnedPast = CountdownEntity(id = 4L, name = "普通已过", targetDateIso = "2026-12-10", repeatYearly = false, isPinned = false)

        val sorted = CountdownEngine.sortCountdowns(
            items = listOf(unpinnedSoon, pinnedLater, unpinnedPast, pinnedPast),
            today = today
        )
        assertEquals(listOf(2L, 1L, 3L, 4L), sorted.map { it.first.id })
    }

    @Test
    fun goalTractionAndTimeCalibration_attributeSubtaskFocusSessionsToParentTask() {
        val today = DateYmd(2026, 12, 15)
        val countdown = CountdownEntity(id = 10L, name = "期末考", targetDateIso = "2027-01-10")
        val parentTask = TaskEntity(
            id = 500L,
            title = "复习线性代数",
            tagsCsv = "备考",
            status = TaskStatus.DONE,
            completedAt = today.toMillisAt(12, 0)
        )
        val sub = SubtaskEntity(
            id = 700L,
            taskId = 500L,
            title = "整理特征值例题",
            tagsCsv = "矩阵",
            isDone = true
        )
        val encodedSubId = FocusGoalFilter.encodeSubtaskFocusId(700L)
        val sessions = listOf(
            FocusSessionEntity(
                id = 1L,
                taskId = encodedSubId,
                taskTitleSnapshot = "整理特征值例题",
                mode = 0,
                effectiveSeconds = 1500,
                startedAt = today.toMillisAt(9, 0),
                finishedAt = today.toMillisAt(9, 25),
                completed = true
            ),
            FocusSessionEntity(
                id = 2L,
                taskId = 500L,
                taskTitleSnapshot = "复习线性代数",
                mode = 0,
                effectiveSeconds = 1500,
                startedAt = today.toMillisAt(10, 0),
                finishedAt = today.toMillisAt(10, 25),
                completed = true
            )
        )
        val subtasksById = mapOf(sub.id to sub)

        val tractionByParentTag = MotivationAdvancedEngine.computeGoalTraction(
            countdown = countdown,
            linkTag = "备考",
            tasks = listOf(parentTask),
            focusSessions = sessions,
            weekStartDay = 1,
            today = today,
            subtasksById = subtasksById
        )
        assertNotNull(tractionByParentTag)
        assertEquals(50, tractionByParentTag!!.weekFocusMinutes)

        val tractionBySubTag = MotivationAdvancedEngine.computeGoalTraction(
            countdown = countdown,
            linkTag = "矩阵",
            tasks = listOf(parentTask),
            focusSessions = sessions,
            weekStartDay = 1,
            today = today,
            subtasksById = subtasksById
        )
        assertNotNull(tractionBySubTag)
        assertEquals(25, tractionBySubTag!!.weekFocusMinutes)

        val calibration = MomentumProEngine.computeTimeCalibrationStats(
            tasks = listOf(parentTask),
            focusSessions = sessions,
            estimatedPomos = mapOf(500L to 2),
            subtasksById = subtasksById
        )
        assertEquals(1, calibration.sampleCount)
        assertEquals(2, calibration.totalEstimatedPomos)
        assertEquals(2, calibration.totalActualPomos)
        assertEquals(0, calibration.biasPercent)
    }

    @Test
    fun recurrenceEngine_expandsAnchorsOlderThanTenYearsAndPreservesCount() {
        val anchor2010 = DateYmd(2010, 5, 1)
        val winStart = DateYmd(2026, 5, 1)
        val winEnd = DateYmd(2026, 5, 15)

        // Yearly anchor 16 years ago must still expand in 2026
        val yearly = RecurrenceEngine.expand(
            anchorDate = anchor2010,
            rawRule = "FREQ=YEARLY",
            windowStart = winStart,
            windowEnd = winEnd
        )
        assertEquals(listOf(DateYmd(2026, 5, 1)), yearly)

        // Daily interval=3 fast-forward must preserve exact phase from 2010-05-01
        val daily3 = RecurrenceEngine.expand(
            anchorDate = anchor2010,
            rawRule = "FREQ=DAILY;INTERVAL=3",
            windowStart = winStart,
            windowEnd = DateYmd(2026, 5, 10)
        )
        assertTrue(daily3.isNotEmpty())
        daily3.forEach { d ->
            val diff = DateTimeUtil.daysBetween(anchor2010, d)
            assertEquals(0, diff % 3)
        }

        // Weekly interval=2 fast-forward from 2010 must preserve 2-week cadence
        val weeklyAnchor = DateYmd(2010, 5, 3) // Monday
        val weekly2 = RecurrenceEngine.expand(
            anchorDate = weeklyAnchor,
            rawRule = "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,FR",
            windowStart = DateYmd(2026, 5, 1),
            windowEnd = DateYmd(2026, 5, 20)
        )
        assertTrue(weekly2.isNotEmpty())
        val anchorMon = DateTimeUtil.startOfWeek(weeklyAnchor, 1)
        weekly2.forEach { d ->
            val curMon = DateTimeUtil.startOfWeek(d, 1)
            val weekDiff = DateTimeUtil.daysBetween(anchorMon, curMon) / 7
            assertEquals(0, weekDiff % 2)
        }

        // Monthly interval=2 from 2010-05-01 (even month offsets: May is month 5)
        val monthly2 = RecurrenceEngine.expand(
            anchorDate = anchor2010,
            rawRule = "FREQ=MONTHLY;INTERVAL=2",
            windowStart = DateYmd(2026, 4, 1),
            windowEnd = DateYmd(2026, 6, 30)
        )
        assertEquals(listOf(DateYmd(2026, 5, 1)), monthly2)

        // Lunar yearly anchor 16 years ago must still expand in 2026 (Spring Festival 2026-02-17)
        val lunarYearly = RecurrenceEngine.expand(
            anchorDate = DateYmd(2010, 2, 14),
            rawRule = "LUNAR:YEARLY:01-01",
            windowStart = DateYmd(2026, 1, 1),
            windowEnd = DateYmd(2026, 12, 31)
        )
        assertEquals(listOf(DateYmd(2026, 2, 17)), lunarYearly)

        // Lunar monthly anchor 16 years ago must still expand in 2026
        val lunarMonthly = RecurrenceEngine.expand(
            anchorDate = DateYmd(2010, 2, 28),
            rawRule = "LUNAR:MONTHLY:15",
            windowStart = DateYmd(2026, 1, 1),
            windowEnd = DateYmd(2026, 3, 31)
        )
        assertTrue(lunarMonthly.isNotEmpty())

        // COUNT must still count accurately from 2010 anchor (2010..2026 = 17 occurrences)
        val yearlyCount17 = RecurrenceEngine.expand(
            anchorDate = anchor2010,
            rawRule = "FREQ=YEARLY;COUNT=17",
            windowStart = winStart,
            windowEnd = winEnd
        )
        assertEquals(listOf(DateYmd(2026, 5, 1)), yearlyCount17)

        val yearlyCount16 = RecurrenceEngine.expand(
            anchorDate = anchor2010,
            rawRule = "FREQ=YEARLY;COUNT=16",
            windowStart = winStart,
            windowEnd = winEnd
        )
        assertTrue(yearlyCount16.isEmpty())
    }

    @Test
    fun taskDependencyEngine_enforcesPrerequisitesDetectsCyclesAndUnlocksOnCompletion() {
        val today = DateYmd(2026, 12, 15)
        val reviewTask = TaskEntity(id = 10L, title = "复习第1讲并刷题", status = TaskStatus.TODO)
        val nextLecture = TaskEntity(id = 20L, title = "看第2讲网课", status = TaskStatus.TODO)
        val extraQuiz = TaskEntity(id = 30L, title = "错题二刷", status = TaskStatus.TODO)
        val dailyWarmup = TaskEntity(
            id = 40L,
            title = "每日单词巩固",
            status = TaskStatus.TODO,
            recurrenceRule = "FREQ=DAILY"
        )

        // Serialization round-trip strips self-reference and duplicates
        val rawMap = mapOf(20L to listOf(10L, 20L, 10L), 30L to listOf(20L))
        val json = TaskDependencyEngine.serializePrerequisites(rawMap)
        val parsed = TaskDependencyEngine.parsePrerequisites(json)
        assertEquals(mapOf(20L to listOf(10L), 30L to listOf(20L)), parsed)

        // Cycle detection: 30 -> 20 -> 10, so 10 -> 30 or 10 -> 20 or 10 -> 10 must be rejected
        assertTrue(TaskDependencyEngine.wouldCreateCycle(10L, 10L, parsed))
        assertTrue(TaskDependencyEngine.wouldCreateCycle(10L, 20L, parsed))
        assertTrue(TaskDependencyEngine.wouldCreateCycle(10L, 30L, parsed))
        assertFalse(TaskDependencyEngine.wouldCreateCycle(30L, 10L, parsed)) // valid diamond DAG

        // While reviewTask is TODO, nextLecture is blocked and reviewTask unlocks 1 downstream task
        val initialTasks = listOf(reviewTask, nextLecture, extraQuiz, dailyWarmup)
        val byId = initialTasks.associateBy { it.id }
        val blocking = TaskDependencyEngine.blockingPrerequisites(20L, byId, parsed, emptySet(), today)
        assertEquals(listOf(10L), blocking.map { it.id })
        assertTrue(20L in TaskDependencyEngine.lockedTaskIds(initialTasks, parsed, emptySet(), today))
        assertEquals(listOf(20L), TaskDependencyEngine.downstreamDependentTasks(10L, initialTasks, parsed).map { it.id })

        // Completing reviewTask unlocks nextLecture
        val afterReviewDone = listOf(reviewTask.copy(status = TaskStatus.DONE), nextLecture, extraQuiz, dailyWarmup)
        val unlocked = TaskDependencyEngine.tasksNewlyUnlockedByCompleting(10L, afterReviewDone, parsed, emptySet(), today)
        assertEquals(listOf(20L), unlocked.map { it.id })
        assertTrue(TaskDependencyEngine.blockingPrerequisites(20L, afterReviewDone.associateBy { it.id }, parsed, emptySet(), today).isEmpty())

        // Recurring prerequisite is satisfied for today once today's recurring ledger entry exists
        val recurringMap = mapOf(20L to listOf(40L))
        assertEquals(listOf(40L), TaskDependencyEngine.blockingPrerequisites(20L, byId, recurringMap, emptySet(), today).map { it.id })
        val todayRecId = CompletedTaskLedger.recurringOccurrenceRecordId(40L, today)
        assertTrue(TaskDependencyEngine.blockingPrerequisites(20L, byId, recurringMap, setOf(todayRecId), today).isEmpty())
    }

    @Test
    fun taskDependencyEngine_supportsFullParentAndSubtaskInteroperability() {
        val today = DateYmd(2026, 12, 15)
        val p1 = TaskEntity(id = 1L, title = "高数第1章", status = TaskStatus.TODO)
        val p2 = TaskEntity(id = 2L, title = "高数第2章", status = TaskStatus.TODO)
        val p3 = TaskEntity(id = 3L, title = "阶段模考", status = TaskStatus.TODO)

        val s11 = SubtaskEntity(id = 11L, taskId = 1L, title = "第1讲复习刷题", isDone = false)
        val s12 = SubtaskEntity(id = 12L, taskId = 1L, title = "第2讲网课", isDone = false)
        val s21 = SubtaskEntity(id = 21L, taskId = 2L, title = "第2章预习", isDone = false)
        val s22 = SubtaskEntity(id = 22L, taskId = 2L, title = "第2章习题", isDone = false)

        val enc11 = FocusGoalFilter.encodeSubtaskFocusId(11L)
        val enc12 = FocusGoalFilter.encodeSubtaskFocusId(12L)
        val enc21 = FocusGoalFilter.encodeSubtaskFocusId(21L)
        val enc22 = FocusGoalFilter.encodeSubtaskFocusId(22L)

        val tasks = listOf(p1, p2, p3)
        val subtasks = listOf(s11, s12, s21, s22)
        val tasksById = tasks.associateBy { it.id }
        val subsById = subtasks.associateBy { it.id }

        // 1. Signed JSON round-trip across all 4 interoperability patterns:
        //    - Same-parent subtask -> subtask: s12 depends on s11
        //    - Cross-parent subtask -> subtask: s21 depends on s12
        //    - Parent -> other-parent's subtask: p3 depends on s22
        //    - Subtask -> other-parent: s22 depends on p1
        val prereqMap = mapOf(
            enc12 to listOf(enc11),
            enc21 to listOf(enc12),
            p3.id to listOf(enc22),
            enc22 to listOf(p1.id)
        )
        val json = TaskDependencyEngine.serializePrerequisites(prereqMap)
        val parsed = TaskDependencyEngine.parsePrerequisites(json)
        assertEquals(prereqMap, parsed)

        // 2. Own-parent & own-child links are always rejected
        assertTrue(TaskDependencyEngine.wouldCreateCycle(enc11, p1.id, parsed, subsById))
        assertTrue(TaskDependencyEngine.wouldCreateCycle(p1.id, enc11, parsed, subsById))

        // 3. Direct & cross-parent cycles and structural deadlocks are rejected:
        //    - s11 -> s12 creates sibling cycle
        assertTrue(TaskDependencyEngine.wouldCreateCycle(enc11, enc12, parsed, subsById))
        //    - s11 -> s21 creates cross-parent cycle (s21 -> s12 -> s11)
        assertTrue(TaskDependencyEngine.wouldCreateCycle(enc11, enc21, parsed, subsById))
        //    - p1 -> p3 creates structural cycle (p3 -> s22 -> p1)
        assertTrue(TaskDependencyEngine.wouldCreateCycle(p1.id, p3.id, parsed, subsById))
        //    - Cross-parent structural deadlock: if p2 depends on s11, then p1 depending on s21 must fail
        //      because s21 inherits p2's lock (s21 -> p2 -> s11 -> p1)
        val crossParentMap = mapOf(p2.id to listOf(enc11))
        assertTrue(TaskDependencyEngine.wouldCreateCycle(p1.id, enc21, crossParentMap, subsById))
        //    - Valid sibling & cross-parent links allowed
        assertFalse(TaskDependencyEngine.wouldCreateCycle(enc22, enc21, parsed, subsById))

        // 4. Blocking & lock inheritance:
        //    - s12 blocked by s11; p3 blocked by s22
        assertEquals(listOf(enc11), TaskDependencyEngine.blockingPrerequisitesForNode(enc12, tasksById, subsById, parsed, emptySet(), today).map { it.nodeId })
        assertEquals(listOf(enc22), TaskDependencyEngine.blockingPrerequisitesForNode(p3.id, tasksById, subsById, parsed, emptySet(), today).map { it.nodeId })
        //    - If p2 is locked by p1, then s21 (child of p2) inherits p1 as a blocker in addition to s12
        val mapWithParentLock = parsed + (p2.id to listOf(p1.id))
        assertEquals(
            listOf(enc12, p1.id),
            TaskDependencyEngine.blockingPrerequisitesForNode(enc21, tasksById, subsById, mapWithParentLock, emptySet(), today).map { it.nodeId }
        )

        // 5. Completing s11 unlocks s12
        val subsAfter11 = listOf(s11.copy(isDone = true), s12, s21, s22)
        val unlockedBy11 = TaskDependencyEngine.nodesNewlyUnlockedByCompleting(
            completedNodeIds = setOf(enc11),
            tasksAfterCompletion = tasks,
            subtasksAfterCompletion = subsAfter11,
            prerequisitesMap = parsed,
            completedRecordIdsAfter = emptySet(),
            today = today
        )
        assertEquals(listOf(enc12), unlockedBy11.map { it.nodeId })

        // 6. Completing parent p2 (auto-completing s21 & s22) unlocks p3 (which depended on s22)
        val tasksAfterP2 = listOf(p1, p2.copy(status = TaskStatus.DONE), p3)
        val subsAfterP2 = listOf(s11, s12, s21.copy(isDone = true), s22.copy(isDone = true))
        val unlockedByP2 = TaskDependencyEngine.nodesNewlyUnlockedByCompleting(
            completedNodeIds = setOf(p2.id, enc21, enc22),
            tasksAfterCompletion = tasksAfterP2,
            subtasksAfterCompletion = subsAfterP2,
            prerequisitesMap = parsed,
            completedRecordIdsAfter = emptySet(),
            today = today
        )
        assertEquals(listOf(p3.id), unlockedByP2.map { it.nodeId })
    }

    @Test
    fun systemCalendarSync_resolvesAllDayUtcAndRecurringDurationBounds() {
        // 1. ISO-8601 / RFC 2445 duration parser
        assertEquals(3_600_000L, com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis("P3600S"))
        assertEquals(5_400_000L, com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis("PT1H30M"))
        assertEquals(86_400_000L, com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis("P1D"))
        assertEquals(7 * 86_400_000L, com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis("P1W"))
        assertNull(com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis(null))
        assertNull(com.example.system.SystemCalendarSyncManager.parseIsoDurationMillis("PT"))

        // 2. Single-day all-day event (CalendarContract stores UTC midnight start and exclusive next-day UTC midnight end)
        val may1 = DateYmd(2026, 5, 1)
        val may2 = DateYmd(2026, 5, 2)
        val may3 = DateYmd(2026, 5, 3)
        val may1Utc = com.example.system.SystemCalendarSyncManager.dateYmdToUtcMidnightMillis(may1)
        val may2Utc = com.example.system.SystemCalendarSyncManager.dateYmdToUtcMidnightMillis(may2)
        val may3Utc = com.example.system.SystemCalendarSyncManager.dateYmdToUtcMidnightMillis(may3)

        val (singleStart, singleEnd) = com.example.system.SystemCalendarSyncManager.resolveImportedBounds(
            rawStartMs = may1Utc,
            rawEndMs = may2Utc,
            durationStr = null,
            isAllDay = true
        )
        assertEquals(may1, DateTimeUtil.fromMillis(singleStart))
        assertEquals(may1, DateTimeUtil.fromMillis(singleEnd))
        assertEquals(may1.toStartOfDayMillis(), singleStart)
        assertEquals(may1.toEndOfDayMillis(), singleEnd)

        // 3. Multi-day all-day event (May 1..May 2 inclusive -> exclusive May 3 UTC)
        val (multiStart, multiEnd) = com.example.system.SystemCalendarSyncManager.resolveImportedBounds(
            rawStartMs = may1Utc,
            rawEndMs = may3Utc,
            durationStr = null,
            isAllDay = true
        )
        assertEquals(may1, DateTimeUtil.fromMillis(multiStart))
        assertEquals(may2, DateTimeUtil.fromMillis(multiEnd))

        // 4. Recurring all-day event using DURATION="P1D" with DTEND=0
        val (recAllDayStart, recAllDayEnd) = com.example.system.SystemCalendarSyncManager.resolveImportedBounds(
            rawStartMs = may1Utc,
            rawEndMs = 0L,
            durationStr = "P1D",
            isAllDay = true
        )
        assertEquals(may1, DateTimeUtil.fromMillis(recAllDayStart))
        assertEquals(may1, DateTimeUtil.fromMillis(recAllDayEnd))

        // 5. Timed recurring event using DURATION="PT1H30M" with DTEND=0
        val timedStart = may1.toMillisAt(10, 0)
        val (timedResStart, timedResEnd) = com.example.system.SystemCalendarSyncManager.resolveImportedBounds(
            rawStartMs = timedStart,
            rawEndMs = 0L,
            durationStr = "PT1H30M",
            isAllDay = false
        )
        assertEquals(timedStart, timedResStart)
        assertEquals(timedStart + 90 * 60_000L, timedResEnd)
    }

    @Test
    fun backupExportManager_parseIcsDateTimeDistinguishesDateTimeFromDateOnly() {
        // 1. Explicit VALUE=DATE-TIME (UTC) must stay timed, not all-day
        val utcDateTime = com.example.system.BackupExportManager.parseIcsDateTime(
            "DTSTART;VALUE=DATE-TIME:20260501T093000Z"
        )
        assertNotNull(utcDateTime)
        assertFalse(utcDateTime!!.second)
        val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcDateTime.first
        }
        assertEquals(2026, utcCal.get(java.util.Calendar.YEAR))
        assertEquals(5, utcCal.get(java.util.Calendar.MONTH) + 1)
        assertEquals(1, utcCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(9, utcCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(30, utcCal.get(java.util.Calendar.MINUTE))

        // 2. Explicit TZID + VALUE=DATE-TIME must stay timed and honor timezone resolver
        val shanghaiTz = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        val tzDateTime = com.example.system.BackupExportManager.parseIcsDateTime(
            raw = "DTSTART;TZID=Asia/Shanghai;VALUE=DATE-TIME:20260501T141500",
            tzResolver = { shanghaiTz }
        )
        assertNotNull(tzDateTime)
        assertFalse(tzDateTime!!.second)
        val shCal = java.util.Calendar.getInstance(shanghaiTz).apply {
            timeInMillis = tzDateTime.first
        }
        assertEquals(14, shCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(15, shCal.get(java.util.Calendar.MINUTE))

        // 3. Explicit VALUE=DATE and bare 8-digit date remain all-day
        val explicitAllDay = com.example.system.BackupExportManager.parseIcsDateTime(
            "DTSTART;VALUE=DATE:20260501"
        )
        assertNotNull(explicitAllDay)
        assertTrue(explicitAllDay!!.second)

        val bareAllDay = com.example.system.BackupExportManager.parseIcsDateTime(
            "DTSTART:20260501"
        )
        assertNotNull(bareAllDay)
        assertTrue(bareAllDay!!.second)
    }

    @Test
    fun habitReminderWorkManager_chainedNextSlotAvoidsEarlyDriftAndDoubleFire() {
        val today = DateYmd(2026, 6, 10)
        val tomorrow = today.plusDays(1)
        val singleSlotHabit = HabitEntity(
            id = 10L,
            name = "晚间阅读",
            reminderTimeHm = "20:00",
            createdDateIso = "2026-06-01"
        )
        val scheduledToday20 = today.toMillisAt(20, 0)

        // Worker wakes up 2 seconds early at 19:59:58
        val earlyNowMs = scheduledToday20 - 2_000L
        val searchAfterEarly = com.example.system.HabitReminderWorkManager.computeChainedSearchAfterMillis(
            nowMillis = earlyNowMs,
            firedTriggerMillis = scheduledToday20
        )
        val nextForSingle = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = singleSlotHabit,
            freezes = emptyList(),
            nowMillis = searchAfterEarly,
            skipToday = false
        )
        // Must advance to tomorrow 20:00 (not re-fire today 20:00!), and delay relative to real nowMs is exact
        assertEquals(tomorrow.toMillisAt(20, 0), nextForSingle)
        val delayMs = nextForSingle!! - earlyNowMs
        assertEquals(86_400_000L + 2_000L, delayMs)

        // Consecutive 1-minute-apart reminder times ("20:00,20:01") must not be skipped
        val closeSlotHabit = singleSlotHabit.copy(id = 11L, reminderTimeHm = "20:00,20:01")
        val nextClose = com.example.system.HabitReminderWorkManager.computeNextTriggerMillis(
            habit = closeSlotHabit,
            freezes = emptyList(),
            nowMillis = searchAfterEarly,
            skipToday = false
        )
        assertEquals(today.toMillisAt(20, 1), nextClose)
    }

    @Test
    fun systemCalendarSyncManager_foldsRecurringExceptionRowsIntoMasterExDates() {
        val may1 = DateYmd(2026, 5, 1)
        val may3 = DateYmd(2026, 5, 3)
        val may5 = DateYmd(2026, 5, 5)
        val may10 = DateYmd(2026, 5, 10)
        val may12 = DateYmd(2026, 5, 12)

        val rows = listOf(
            // Rescheduled exception appearing BEFORE master in DTSTART ASC order (timed master 100)
            com.example.system.SystemCalendarSyncManager.RawSystemEventRow(
                sysId = 101L,
                sysCalId = 1L,
                title = "每日站会（改期）",
                desc = "",
                loc = "",
                rawStartMs = may1.toMillisAt(8, 0),
                rawEndMs = may1.toMillisAt(8, 30),
                durationStr = null,
                allDay = false,
                rrule = "FREQ=DAILY",
                rawExdate = null,
                isCanceled = false,
                originalId = 100L,
                originalInstanceTimeMs = may3.toMillisAt(10, 0),
                originalAllDay = false
            ),
            // Master timed recurring event (sysId = 100) with one pre-existing EXDATE (may1)
            com.example.system.SystemCalendarSyncManager.RawSystemEventRow(
                sysId = 100L,
                sysCalId = 1L,
                title = "每日站会",
                desc = "",
                loc = "",
                rawStartMs = may1.toMillisAt(10, 0),
                rawEndMs = 0L,
                durationStr = "PT30M",
                allDay = false,
                rrule = "FREQ=DAILY",
                rawExdate = "20260501T100000",
                isCanceled = false,
                originalId = null,
                originalInstanceTimeMs = null,
                originalAllDay = null
            ),
            // Canceled exception for master 100 on may5 (even with rawStartMs = 0)
            com.example.system.SystemCalendarSyncManager.RawSystemEventRow(
                sysId = 102L,
                sysCalId = 1L,
                title = "每日站会",
                desc = "",
                loc = "",
                rawStartMs = 0L,
                rawEndMs = 0L,
                durationStr = null,
                allDay = false,
                rrule = null,
                rawExdate = null,
                isCanceled = true,
                originalId = 100L,
                originalInstanceTimeMs = may5.toMillisAt(10, 0),
                originalAllDay = null
            ),
            // All-day master recurring event (sysId = 200)
            com.example.system.SystemCalendarSyncManager.RawSystemEventRow(
                sysId = 200L,
                sysCalId = 1L,
                title = "全天值日",
                desc = "",
                loc = "",
                rawStartMs = com.example.system.SystemCalendarSyncManager.dateYmdToUtcMidnightMillis(may10),
                rawEndMs = 0L,
                durationStr = "P1D",
                allDay = true,
                rrule = "FREQ=DAILY",
                rawExdate = null,
                isCanceled = false,
                originalId = null,
                originalInstanceTimeMs = null,
                originalAllDay = null
            ),
            // All-day exception converted to timed override (allDay = false, originalAllDay = true)
            com.example.system.SystemCalendarSyncManager.RawSystemEventRow(
                sysId = 201L,
                sysCalId = 1L,
                title = "值日（改为下午）",
                desc = "",
                loc = "",
                rawStartMs = may12.toMillisAt(14, 0),
                rawEndMs = may12.toMillisAt(16, 0),
                durationStr = null,
                allDay = false,
                rrule = null,
                rawExdate = null,
                isCanceled = false,
                originalId = 200L,
                originalInstanceTimeMs = com.example.system.SystemCalendarSyncManager.dateYmdToUtcMidnightMillis(may12),
                originalAllDay = true
            )
        )

        val extraByMaster = com.example.system.SystemCalendarSyncManager.buildMergedExceptionDatesByMaster(rows)
        assertEquals(setOf(may3, may5), extraByMaster[100L])
        assertEquals(setOf(may12), extraByMaster[200L])

        val baseMaster100 = com.example.system.SystemCalendarSyncManager.parseCalendarContractExDates("20260501T100000", false)
        val merged100 = com.example.system.SystemCalendarSyncManager.mergeExDatesCsv(baseMaster100, extraByMaster[100L].orEmpty())
        assertEquals(listOf(may1, may3, may5), RecurrenceEngine.parseExceptions(merged100))

        val merged200 = com.example.system.SystemCalendarSyncManager.mergeExDatesCsv("", extraByMaster[200L].orEmpty())
        assertEquals(listOf(may12), RecurrenceEngine.parseExceptions(merged200))
    }

    @Test
    fun taskScheduleEngine_swipePostpone_preservesFutureDates_andDistinguishesDeferral() {
        val today = DateYmd(2026, 6, 10)
        val tomorrow = DateYmd(2026, 6, 11)

        // 1. Undated task -> scheduled to tomorrow, all-day, NOT counted as a deferral
        val undated = TaskScheduleEngine.computeSwipePostponePlan(null, false, today)
        assertEquals(tomorrow, undated.targetDate)
        assertEquals(tomorrow.toMillisAt(9, 0), undated.targetDueAtMillis)
        assertTrue(undated.targetIsAllDay)
        assertFalse(undated.isDeferral)
        assertTrue(undated.isTomorrow)

        // 2. Overdue timed task -> moved to tomorrow preserving HH:mm, counted as deferral
        val overdue = TaskScheduleEngine.computeSwipePostponePlan(
            DateYmd(2026, 6, 8).toMillisAt(14, 30),
            false,
            today
        )
        assertEquals(tomorrow, overdue.targetDate)
        assertEquals(tomorrow.toMillisAt(14, 30), overdue.targetDueAtMillis)
        assertFalse(overdue.targetIsAllDay)
        assertTrue(overdue.isDeferral)
        assertTrue(overdue.isTomorrow)

        // 3. Today all-day task -> moved to tomorrow 09:00, counted as deferral
        val todayAllDay = TaskScheduleEngine.computeSwipePostponePlan(
            today.toMillisAt(9, 0),
            true,
            today
        )
        assertEquals(tomorrow, todayAllDay.targetDate)
        assertTrue(todayAllDay.targetIsAllDay)
        assertTrue(todayAllDay.isDeferral)
        assertTrue(todayAllDay.isTomorrow)

        // 4. Tomorrow timed task -> pushed +1 day to day-after-tomorrow preserving time
        val tomorrowTask = TaskScheduleEngine.computeSwipePostponePlan(
            tomorrow.toMillisAt(10, 15),
            false,
            today
        )
        assertEquals(DateYmd(2026, 6, 12), tomorrowTask.targetDate)
        assertEquals(DateYmd(2026, 6, 12).toMillisAt(10, 15), tomorrowTask.targetDueAtMillis)
        assertTrue(tomorrowTask.isDeferral)
        assertFalse(tomorrowTask.isTomorrow)

        // 5. Future task (+5 days) -> pushed +1 day (+6 days), NEVER pulled earlier to tomorrow
        val futureTask = TaskScheduleEngine.computeSwipePostponePlan(
            DateYmd(2026, 6, 15).toMillisAt(18, 0),
            false,
            today
        )
        assertEquals(DateYmd(2026, 6, 16), futureTask.targetDate)
        assertEquals(DateYmd(2026, 6, 16).toMillisAt(18, 0), futureTask.targetDueAtMillis)
        assertTrue(futureTask.isDeferral)
        assertFalse(futureTask.isTomorrow)
    }

    @Test
    fun momentumProEngine_weeklyChallenges_usesEffective60sForTotalAndActiveDays_andDeep5MinForMorning() {
        val mon = DateYmd(2026, 6, 8) // Monday
        val tue = DateYmd(2026, 6, 9)
        val wed = DateYmd(2026, 6, 10)
        val thu = DateYmd(2026, 6, 11)
        val fri = DateYmd(2026, 6, 12)

        val sessions = listOf(
            // 3 x 2-minute morning sessions (120s >= 60s, < 300s): count toward total mins & active days, NOT morning ≥5m
            FocusSessionEntity(id = 1, startedAt = mon.toMillisAt(9, 0), finishedAt = mon.toMillisAt(9, 2), effectiveSeconds = 120, completed = true),
            FocusSessionEntity(id = 2, startedAt = tue.toMillisAt(9, 0), finishedAt = tue.toMillisAt(9, 2), effectiveSeconds = 120, completed = true),
            FocusSessionEntity(id = 3, startedAt = wed.toMillisAt(9, 0), finishedAt = wed.toMillisAt(9, 2), effectiveSeconds = 120, completed = true),
            // 1 x 6-minute morning session (360s >= 300s): counts toward all 3 challenges
            FocusSessionEntity(id = 4, startedAt = thu.toMillisAt(10, 0), finishedAt = thu.toMillisAt(10, 6), effectiveSeconds = 360, completed = true),
            // 1 x 30-second noise session (< 60s): ignored everywhere
            FocusSessionEntity(id = 5, startedAt = fri.toMillisAt(11, 0), finishedAt = fri.toMillisAt(11, 1), effectiveSeconds = 30, completed = true)
        )

        val (_, items) = MomentumProEngine.computeWeeklyChallenges(
            today = fri,
            weekStartDay = 1,
            tasks = emptyList(),
            completedRecords = emptyList(),
            focusSessions = sessions,
            habits = emptyList(),
            habitLogs = emptyList(),
            storedWeekIso = "",
            claimedIdsCsv = ""
        )

        val focusChallenge = items.first { it.id == "wk_focus_mins" }
        val morningChallenge = items.first { it.id == "wk_morning_focus" }
        val activeDaysChallenge = items.first { it.id == "wk_active_days" }

        assertEquals(12, focusChallenge.currentValue) // (120*3 + 360) / 60 = 12 mins
        assertEquals(1, morningChallenge.currentValue) // only the 6-min session qualifies for >=5 min
        assertEquals(4, activeDaysChallenge.currentValue) // Mon, Tue, Wed, Thu (Fri 30s excluded)
    }

    @Test
    fun habitCheckInFeedbackPlanner_unscheduledRestDay_doesNotTriggerAllDoneMilestone() {
        val habit = HabitEntity(
            id = 10L,
            name = "周末跑步",
            repeatDaysCsv = "6,7",
            createdDateIso = "2026-06-01"
        )
        val stats = HabitComputedStats(
            currentStreak = 1,
            longestStreak = 1,
            totalCheckIns = 1,
            todayValue = 0,
            isTodayChecked = false,
            isTodaySkipped = false,
            isTodayFrozen = false,
            activeFreezeEndIso = null,
            cycleDaysDone = 1,
            isCycleCompleted = false
        )

        val restDayPlan = com.example.ui.habits.HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = habit,
            stats = stats,
            activeTodayCheckedCount = 1,
            activeTotalCount = 2,
            isScheduledToday = false
        )
        assertTrue(restDayPlan.willComplete)
        assertNotEquals("今日习惯全部达成", restDayPlan.achievementEvent?.title)
        assertFalse(restDayPlan.achievementEvent?.isMilestone == true)

        val scheduledPlan = com.example.ui.habits.HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = habit,
            stats = stats,
            activeTodayCheckedCount = 1,
            activeTotalCount = 2,
            isScheduledToday = true
        )
        assertTrue(scheduledPlan.willComplete)
        assertEquals("今日习惯全部达成", scheduledPlan.achievementEvent?.title)
        assertTrue(scheduledPlan.achievementEvent?.isMilestone == true)
    }
}
