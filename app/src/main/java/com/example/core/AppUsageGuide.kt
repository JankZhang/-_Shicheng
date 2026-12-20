package com.example.core

import androidx.compose.runtime.Immutable

enum class UsageGuideCategory(val label: String) {
    ALL("全部"),
    START_MOTIVATION("计划与防拖延"),
    TASKS_CALENDAR("任务、看板与日程"),
    FOCUS_HABITS("专注、习惯与陪伴"),
    SYSTEM_SECURITY("外观、组件与安全")
}

/**
 * Real jump destination for every Usage Guide entry so tapping an item navigates
 * directly to the feature area and shows a live step-by-step coach banner.
 */
enum class UsageGuideTarget {
    TASKS_HOME,
    TASKS_MORNING_START,
    TASKS_NOW_PICKER,
    TASKS_KANBAN,
    TASKS_QUADRANT,
    TASKS_TEMPLATES,
    TASKS_SEARCH,
    CALENDAR_MONTH,
    COURSES,
    HABITS_HOME,
    FOCUS_HOME,
    COUNTDOWN_HOME,
    STATS_OVERVIEW,
    NOTIFICATIONS,
    SETTINGS_APPEARANCE,
    SETTINGS_GESTURES_WIDGETS,
    SETTINGS_NOTIFICATIONS,
    SETTINGS_FOCUS_BLOCKER,
    SETTINGS_APP_LOCK,
    SETTINGS_BACKUP,
    SETTINGS_IMPORT_EXPORT
}

@Immutable
data class UsageGuideEntry(
    val id: String,
    val title: String,
    val summary: String,
    val detail: String,
    val category: UsageGuideCategory,
    val target: UsageGuideTarget,
    val actionLabel: String,
    val guideBannerTitle: String,
    val guideBannerSteps: String
)

/**
 * Built-in interactive usage guide catalog displayed inside "设置 → 使用指南".
 * Every entry supports jumping straight to the matching app screen or settings section
 * with a live guided coach banner.
 */
object AppUsageGuide {

    /**
     * Legacy seeded guide task titles (previously inserted into the "使用指南" task list on first launch).
     * Used strictly by the one-time migration to clean up untouched guide tasks without touching user tasks.
     */
    val legacySeededTitles: Set<String> = setOf(
        "新建任务",
        "重复与例外（三档删除范围）",
        "子任务独立日期与联动",
        "提醒与持续提醒",
        "任务模板",
        "应用锁",
        "应用屏蔽（专注时）",
        "课程表",
        "桌面小组件",
        "自动备份与一键恢复",
        "本地优先与换机迁移"
    )

    val entries: List<UsageGuideEntry> = listOf(
        // ==================== 计划与防拖延 ====================
        UsageGuideEntry(
            id = "today_focus_morning",
            title = "晨间启动、今日焦点与极简工作台",
            summary = "每天先定 1~3 件主线大事，一键进入只看主线的极简模式",
            detail = "在任务页顶部可打开「晨间启动」，先记录今日精力状态并挑选 1~3 件最重要的大事加入「今日焦点」卡片；点今日焦点右侧「⚡」可用 5 分钟极轻启动破冰，或直接发起焦点连跑冲刺。觉得页面信息多时，点顶栏的「极简模式」按钮，立刻隐藏其余干扰卡片，只专注眼前的今日主线。",
            category = UsageGuideCategory.START_MOTIVATION,
            target = UsageGuideTarget.TASKS_MORNING_START,
            actionLabel = "立即体验 · 打开晨间启动",
            guideBannerTitle = "晨间启动与今日焦点",
            guideBannerSteps = "先选一下此刻的精力状态，再勾 1~3 件今天最想拿下的主线任务，关闭后就会出现在任务页顶部的「今日焦点」卡片里。"
        ),
        UsageGuideEntry(
            id = "now_picker_compass",
            title = "「现在做什么？」决策罗盘与防拖延破冰",
            summary = "不知道先干嘛时，按精力与可用时间 1 秒算出当下最合适的一件事",
            detail = "点击任务页顶栏「现在做什么？」图标，选择此刻的精力（低/中/高）和手头空闲时长（10/25/45+ 分钟），系统会自动从待办中挑出最匹配的一件事。若是拖延多次的“顽固任务”，还可使用「拖延解毒剂」将第一步拆成 2 分钟微动作，降低启动门槛。",
            category = UsageGuideCategory.START_MOTIVATION,
            target = UsageGuideTarget.TASKS_NOW_PICKER,
            actionLabel = "立即体验 · 打开「现在做什么？」",
            guideBannerTitle = "「现在做什么？」决策罗盘",
            guideBannerSteps = "点选你此刻的精力状态和手头可用时长，看看为你推荐的第一件事，可直接点「5 分钟轻启动」立刻开干！"
        ),
        UsageGuideEntry(
            id = "overload_weekly_inbox",
            title = "自定义首页模块、过载预警与滑动手势",
            summary = "按需显隐首页激励卡片，左右滑任务一键破冰、顺延或移入回收站",
            detail = "点击任务页右上角 ⋮ 选择「自定义首页与手势」，可独立开关今日概览卡、目标牵引、快捷工具行、仪式条与本周 3 大主线（默认收起保持清爽），并支持左滑/右滑快捷动作（标为完成、先做 5 分钟破冰、推迟到明天或移入回收站）。为任务设置预估耗时后，若今日计划超负荷还会自动弹出「过载预警」帮你温和减负。",
            category = UsageGuideCategory.START_MOTIVATION,
            target = UsageGuideTarget.TASKS_HOME,
            actionLabel = "前往任务页体验",
            guideBannerTitle = "自定义首页与任务手势",
            guideBannerSteps = "点右上角 ⋮ 进入「自定义首页与手势」精简模块或调整左右滑动作；长按任务还能一键专注、拆解或置顶。"
        ),

        // ==================== 任务、看板与日程 ====================
        UsageGuideEntry(
            id = "kanban_vs_list",
            title = "看板视图 vs 按清单筛选（有什么区别？）",
            summary = "清单按「归属分类」装任务，看板按「执行阶段」横向推进进度",
            detail = "两者管理维度完全不同：\n• 按清单筛选（收集箱/工作/学习/生活等）：解决“这件事属于哪一类/哪个项目”，点任务页顶部「清单」按钮只看某一类里的全部待办。\n• 看板视图（待处理 / 进行中 / 等待中 / 已完成等）：解决“跨所有清单的任务目前推进到哪一步了”，把不同项目的任务放在同一排进度列里，支持列内快速新建、移动阶段与勾选完成。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.TASKS_KANBAN,
            actionLabel = "前往看板视图体验",
            guideBannerTitle = "看板视图（按进度阶段管理）",
            guideBannerSteps = "左右滑动查看不同阶段列；点各列底部可直接新建该阶段任务，点击卡片可编辑或调整所在进度列。"
        ),
        UsageGuideEntry(
            id = "quadrant_smart_tags",
            title = "四象限统一分级、清单/习惯分组拖拽与智能清单",
            summary = "重要紧急/重要/紧急/普通统一替代优先级，支持长按拖拽归组与调序",
            detail = "全应用已将「优先级」与「四象限」统一为四级：重要紧急、重要、紧急、普通；排序、模板、智能清单筛选与搜索徽章均直接使用四象限。在四象限视图中长按卡片即可拖动分级；在「清单管理」与「习惯管理」中，清单与习惯已折叠收纳在分组内，长按卡片可拖进分组，长按分组头可直接拖动调整顺序。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.TASKS_QUADRANT,
            actionLabel = "前往四象限视图",
            guideBannerTitle = "四象限统一分级",
            guideBannerSteps = "按住任意任务卡片不放，直接拖动到对应的象限格子即可调整级别；轻点卡片可打开详情或开始专注。"
        ),
        UsageGuideEntry(
            id = "subtasks_templates_recurrence",
            title = "全功能子任务、重复规则与任务模板",
            summary = "子任务独立日期提醒与计时、可视化自定义重复、固定流程一键套用模板",
            detail = "点击任意子任务可进入完整子任务详情页，独立配置截止时间、重复、多时刻提醒与专注计时。重复规则支持每天/工作日/每周多选/每月宫格/农历年度及「每 N 天/周/月/年」自定义间隔，并预览未来 3 次触发日期；删除重复任务时可选「仅这次 / 这次及以后 / 全部」。高频流程可在任务详情右上角 ⋮ 「存为模板」，下次一键复用。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.TASKS_TEMPLATES,
            actionLabel = "打开任务模板库",
            guideBannerTitle = "任务模板库",
            guideBannerSteps = "点击任意模板即可一键生成带子任务与提醒的新任务；也可以在任务详情页右上角 ⋮ 将常用任务存为模板。"
        ),
        UsageGuideEntry(
            id = "calendar_views",
            title = "四视图日历、5 分钟精准拖拽缩放与时间盒双向联动",
            summary = "日视图支持长按拖建/移位、拖底边改时长、双指捏合缩放与固定作息色带",
            detail = "内置农历、黄历宜忌与法定节假日（休/班）标注。在「日视图」长按空白时段可按 5 分钟精度框选新建；长按已有日程拖动改时间、拖动卡片底边把手改时长，双指捏合可自由缩放时间轴密度并自动记忆；从顶部「待排程任务盒」可长按任务直接拖入时间轴生成时间块（不会在月/周/日程视图重复显示），点时间块可直接完成原任务或开启专注；点右上角月亮图标可配置早中晚饭与睡眠固定作息。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.CALENDAR_MONTH,
            actionLabel = "前往日历页",
            guideBannerTitle = "四视图日历与时间轴指引",
            guideBannerSteps = "切换到「日」视图试试双指缩放时间轴、长按拖动日程、拖底边调时长，或点月亮图标配置三餐与睡眠作息。"
        ),
        UsageGuideEntry(
            id = "courses_schedule",
            title = "课程表、连堂合并与长按拖动多节新建",
            summary = "连续节次自动合并展示教室，支持左右滑切周与一键回本周",
            detail = "周课表自动合并连堂课程并显示教室地点，左右滑动切换周次，切到非本周时右下角会浮现「本周」按钮一键返回。单击空节次快速加课，长按空节次并上下拖动可直接框选多节连堂课并自动填好星期与起止节次。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.COURSES,
            actionLabel = "打开课程表",
            guideBannerTitle = "课程表操作指引",
            guideBannerSteps = "点击任意空白节次可快速添课，长按空白节次并上下拖动可直接框选多节连堂课；左右滑动切换周次。"
        ),
        UsageGuideEntry(
            id = "search_archive_trash",
            title = "全局搜索、已归档与全模块统一回收站",
            summary = "跨任务/日程/习惯/倒计时/课程秒搜，误删内容均可在回收站找回",
            detail = "点任务页顶栏搜索图标可按「全部 / 任务 / 日程 / 习惯 / 倒计时 / 课程」精准检索。「已归档」与「回收站」统一收纳在任务页左上角视图菜单中：归档用于封存历史保留记录，删除后的全模块内容都会先进入回收站，支持按模块一键还原。",
            category = UsageGuideCategory.TASKS_CALENDAR,
            target = UsageGuideTarget.TASKS_SEARCH,
            actionLabel = "打开全局搜索",
            guideBannerTitle = "全局搜索指引",
            guideBannerSteps = "输入关键词即可跨模块检索，下方标签可手动切换只搜任务、日程、习惯、倒计时或课程。"
        ),

        // ==================== 专注、习惯与陪伴 ====================
        UsageGuideEntry(
            id = "focus_flip_stake_break",
            title = "心流静默顺延、勇气押注、翻转专注与目标牵引切换",
            summary = "表盘下方胶囊一键设置连跑/押注/心流顺延，点顶部目标条随时切换牵引",
            detail = "专注页支持「番茄钟 / 正计时 / 倒计时 / 5 分钟轻启动」。表盘下方的精简胶囊可一键配置「连跑冲刺」「勇气押注」与「心流顺延」——开启心流顺延后，番茄到期不振动不弹窗、自动静默切入正计时直至你主动结算。点击顶部目标牵引条可直接切换或取消关联倒计时；开启「翻转专注」扣放手机即可自动开跑。",
            category = UsageGuideCategory.FOCUS_HABITS,
            target = UsageGuideTarget.FOCUS_HOME,
            actionLabel = "前往专注页体验",
            guideBannerTitle = "专注页核心玩法",
            guideBannerSteps = "点表盘下方小胶囊配置连跑冲刺、勇气押注或心流顺延；双击中央计时圆环可进出沉浸全屏模式！"
        ),
        UsageGuideEntry(
            id = "focus_lamp_note_sound",
            title = "书桌暖灯陪伴、给自己的纸条与双层声景",
            summary = "点亮暖光书桌氛围、写下开工鼓励便签，自由混音白噪音与轻音乐",
            detail = "在专注页下方展开「书桌暖灯陪伴与给自己的纸条」，你可以为本次专注写一张开工便签，在专注卡片与全屏专注时温暖陪伴你；双击计时区域进入全屏后，左上角可叠加两层环境声景（如雨声 + 炉火/轻音乐）并独立调音量，营造沉浸自习室氛围。",
            category = UsageGuideCategory.FOCUS_HABITS,
            target = UsageGuideTarget.FOCUS_HOME,
            actionLabel = "前往写一张纸条",
            guideBannerTitle = "书桌暖灯与给自己的纸条",
            guideBannerSteps = "向下滚动专注页即可开启「书桌暖灯陪伴」并写下「给自己的纸条」；双击计时卡片可进入全屏混音声景。"
        ),
        UsageGuideEntry(
            id = "habits_stacking_makeup",
            title = "习惯锚点叠加、近 30 天补卡与跳过/冻结",
            summary = "用「做完 A 就做 B」建立条件反射，长按卡片可撤销、加步或保护连胜",
            detail = "新建或编辑习惯时，可设置「习惯锚点」（例如“吃完早饭后 -> 背 10 个单词”），借助已有日常自然触发新习惯。习惯卡片支持长按快捷菜单：撤销今日打卡、额外加一步、跳过或冻结今日以保护连胜；点进习惯详情页，点击「近 30 天记录」任意日期方格可直接补卡或切换状态。",
            category = UsageGuideCategory.FOCUS_HABITS,
            target = UsageGuideTarget.HABITS_HOME,
            actionLabel = "前往习惯页",
            guideBannerTitle = "习惯打卡与锚点指引",
            guideBannerSteps = "点右上角或右下角新建习惯时可填「习惯锚点」；长按任意习惯卡片可撤销、跳过或冻结，点进去还能补卡。"
        ),
        UsageGuideEntry(
            id = "countdown_blueprint",
            title = "倒计时目标蓝图、周年/年龄与多天提醒",
            summary = "重要考试或里程碑一键拆解成每周待办，支持公历/农历与置顶分组",
            detail = "倒计时支持公历/农历、正计时与「周年/年龄」计数，可自由勾选当天及提前 1/3/7 天提醒，提供 9 款卡片配色风格与长按置顶。针对备考、交稿或旅行等大目标，点击倒计时卡片的「目标蓝图」即可一键生成阶段性里程碑任务，把远方日期拆成眼下每天的小步。",
            category = UsageGuideCategory.FOCUS_HABITS,
            target = UsageGuideTarget.COUNTDOWN_HOME,
            actionLabel = "前往倒计时页",
            guideBannerTitle = "倒计时与目标蓝图",
            guideBannerSteps = "点击倒计时卡片可打开「目标蓝图」一键拆解阶段任务；长按卡片可置顶、编辑或删除。"
        ),
        UsageGuideEntry(
            id = "stats_contracts_journal",
            title = "三分栏统计复盘、每周挑战、自律契约与时间胶囊",
            summary = "「数据概览 / 复盘画卷 / 成就挑战」三大子页清爽分流，告别冗长堆叠",
            detail = "在「统计与成就」选定日/周/月/年周期后，可通过顶部子页在三大板块间快速切换：「数据概览」聚焦区间统计、趋势图/热力表/年度报告与专注明细；「复盘画卷」收纳每周复盘信、月度拾光手账、时光胶囊、复盘日记墙与专注微光画卷；「成就挑战」集中呈现区间成就、每周小挑战、自律契约、成长阶位与 44 项成就奖励。",
            category = UsageGuideCategory.FOCUS_HABITS,
            target = UsageGuideTarget.STATS_OVERVIEW,
            actionLabel = "前往统计与成就",
            guideBannerTitle = "三分栏统计与复盘",
            guideBannerSteps = "先选「日/周/月/年」周期，再在「数据概览 / 复盘画卷 / 成就挑战」之间快速切换查看对应板块。"
        ),

        // ==================== 外观、组件与安全 ====================
        UsageGuideEntry(
            id = "atmosphere_themes",
            title = "8 款氛围主题与全应用楷体视觉",
            summary = "流光渐变、清润浅色与深境暗夜随心切换，支持系统明暗自动配对",
            detail = "在「外观与主题」可挑选晴空流云、落日橘海、紫藤暮霞、晨雾瓷蓝、青岚竹影、极光深海、霓虹暗涌、星夜鎏金 8 款无边框氛围主题，并可跟随系统深浅色自动配对切换。全应用统一采用柔和温润的楷体字形，兼顾长文阅读与专注时的舒适感。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_APPEARANCE,
            actionLabel = "定位到主题设置",
            guideBannerTitle = "外观与主题设置",
            guideBannerSteps = "已为你展开并定位到「外观与主题」版块，轻点任意主题卡片即可实时预览并切换。"
        ),
        UsageGuideEntry(
            id = "widgets_gestures",
            title = "8 款桌面小组件与手势/底栏定制",
            summary = "今日任务/议程/习惯/课表/番茄/倒计时/四宫格，支持桌面直接勾选与撤销",
            detail = "在手机桌面小组件库添加「拾程」任意组件后，可在此调节显示条数、默认范围、深浅色与 4 档透明度，配色自动跟随 8 套氛围主题。桌面列表支持直接滚动与勾选（带 6 秒撤销条），同时也可在此自定义底部导航栏显示模块与各项快捷手势。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_GESTURES_WIDGETS,
            actionLabel = "定位到组件与底栏设置",
            guideBannerTitle = "手势、底栏与桌面小组件",
            guideBannerSteps = "已定位到对应设置区，可自由调整桌面小组件透明度/条数，或精简底部导航栏标签。"
        ),
        UsageGuideEntry(
            id = "reminders_notifications",
            title = "准时提醒、静音强振动与通知中心直达",
            summary = "任务/子任务/日程/课程/习惯精准提醒，点通知记录直达原条目",
            detail = "支持提前提醒、每日固定时刻及多自定义时刻提醒；在「通知与准时提醒」可一键检查闹钟/通知权限并开关「静音模式下仍强振动」与每日摘要推送。点击应用内「通知中心」里的提醒记录，可直接跳转打开对应的原条目。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_NOTIFICATIONS,
            actionLabel = "定位到提醒设置",
            guideBannerTitle = "通知与准时提醒",
            guideBannerSteps = "在这里可检查精准闹钟权限、设置每日摘要时间，或开启静音强振动提醒。"
        ),
        UsageGuideEntry(
            id = "focus_blocker_shield",
            title = "专注防干扰应用屏蔽与白名单",
            summary = "专注期间自动拦截易分心应用，为必要工具放行白名单",
            detail = "开启专注应用屏蔽后，在番茄钟或专注倒计时运行期间若误点娱乐软件，会立即弹出护盾页面温柔劝返。可在白名单中勾选允许使用的词典、计算器或通讯软件。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_FOCUS_BLOCKER,
            actionLabel = "定位到防干扰设置",
            guideBannerTitle = "专注防干扰护盾",
            guideBannerSteps = "按卡片内指引授予悬浮窗/无障碍权限并配置白名单，专注时就能帮你挡住短视频与消息诱惑。"
        ),
        UsageGuideEntry(
            id = "app_lock_privacy",
            title = "指纹应用锁与内容隐私保护",
            summary = "支持指纹或系统锁屏密码解锁，后台切出超时自动上锁",
            detail = "在「应用锁与隐私」开启后，冷启动或切至后台超过设定时长将自动上锁，且锁屏期间屏蔽系统多任务缩略图截屏，安心守护个人计划、手账与时间胶囊隐私。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_APP_LOCK,
            actionLabel = "定位到应用锁设置",
            guideBannerTitle = "应用锁与隐私保护",
            guideBannerSteps = "打开应用锁开关并选择超时时间，切出软件后再回来就需要验证指纹或锁屏密码。"
        ),
        UsageGuideEntry(
            id = "backup_and_migration",
            title = "纯本地自动备份与 JSON 换机迁移",
            summary = "无需账号离线畅用，改动自动滚动保留 7 份快照，换机一键导入导出",
            detail = "拾程采用纯本地优先架构，所有数据仅保存在本机。每次改动约 30 秒后会自动创建本地备份（滚动保留 7 份），升级或导入前还会自动留存快照；换机时在「导入与导出」导出 JSON 文件并在新手机导入，即可完整迁移任务、习惯、日历、专注记录与附件。",
            category = UsageGuideCategory.SYSTEM_SECURITY,
            target = UsageGuideTarget.SETTINGS_BACKUP,
            actionLabel = "定位到备份与恢复",
            guideBannerTitle = "本地备份与一键恢复",
            guideBannerSteps = "可随时查看最近自动备份快照并一键恢复；需要换机时向下滑动到「导入与导出」即可导出 JSON。"
        )
    )
}
