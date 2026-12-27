package com.example.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import java.util.concurrent.atomic.AtomicBoolean

object NotificationChannels {
    private val initialized = AtomicBoolean(false)

    const val TASK = "shicheng_task"
    const val EVENT = "shicheng_event"
    const val HABIT = "shicheng_habit"
    const val COUNTDOWN = "shicheng_countdown"
    const val SUBTASK = "shicheng_subtask"
    const val COURSE = "shicheng_course"
    const val DAILY_DIGEST = "shicheng_daily_digest"
    const val SYSTEM = "shicheng_system"
    const val FOCUS = "shicheng_focus"
    const val FOCUS_COMPLETE = "shicheng_focus_complete"
    const val FOCUS_BLOCK_ALERT = "shicheng_focus_block_alert"
    const val ACHIEVEMENT = "shicheng_achievement"

    fun ensureAll(context: Context, force: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!force && initialized.get()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(TASK, "任务提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "任务截止与自定义时刻提醒"
                enableVibration(true)
            },
            NotificationChannel(EVENT, "日程提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "日历日程开始前提醒"
                enableVibration(true)
            },
            NotificationChannel(HABIT, "习惯打卡提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "每日习惯打卡提醒"
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 260L, 140L, 260L, 140L, 360L)
            },
            NotificationChannel(COUNTDOWN, "倒计时提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "重要日期与农历纪念日 09:00 提醒"
                enableVibration(true)
            },
            NotificationChannel(SUBTASK, "子任务提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "子任务独立日期与定时提醒"
                enableVibration(true)
            },
            NotificationChannel(COURSE, "课程提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "课前按节次开始时间提醒"
                enableVibration(true)
            },
            NotificationChannel(DAILY_DIGEST, "每日日报", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "每日到期、逾期与已完成任务摘要"
            },
            NotificationChannel(SYSTEM, "系统服务", NotificationManager.IMPORTANCE_LOW).apply {
                description = "提醒自检、备份状态与开机保护通知"
                setSound(null, null)
            },
            NotificationChannel(FOCUS, "专注进行中", NotificationManager.IMPORTANCE_LOW).apply {
                description = "专注计时常驻状态栏通知"
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(FOCUS_COMPLETE, "专注阶段结束提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "一轮专注、休息或倒计时结束时的振动与完成提醒"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 260, 140, 260, 140, 420)
            },
            NotificationChannel(FOCUS_BLOCK_ALERT, "专注屏蔽拦截提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "专注期间打开非白名单应用时的即时横幅提醒"
                enableVibration(true)
            },
            NotificationChannel(ACHIEVEMENT, "成就解锁与阶段祝福", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "达成每日/每周/每月/年度/连续/长期成就及阶段祝福时的喜悦通知"
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 120L, 90L, 180L, 90L, 260L)
            }
        )
        nm.createNotificationChannels(channels)
        initialized.set(true)
    }
}
