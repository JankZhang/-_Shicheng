package com.example.core

import androidx.compose.runtime.Immutable

@Immutable
data class ChangelogItem(
    val tag: String, // "新增" | "优化" | "修复"
    val detail: String
)

@Immutable
data class AppReleaseNote(
    val versionName: String,
    val versionCode: Int,
    val releaseTime: String,
    val headline: String,
    val items: List<ChangelogItem>
)

// 版本号十进制逢十进一约定：X.Y.9 -> X.(Y+1).0，X.9.9 -> (X+1).0.0（versionCode + 46 = XYZ）
object AppChangelog {
    val releases: List<AppReleaseNote> = listOf(
        AppReleaseNote(
            versionName = "2.9.2",
            versionCode = 246,
            releaseTime = "2027-01-02 05:58",
            headline = "第四十七轮全链路逻辑优化：专注小组件运行满 1 分钟停止拦截保护、子任务专注目标排除全生命周期保真、子任务顺延算法统一、放回待定草稿提醒清理、晨间暂不提示静音及议程小组件课程边界刷新",
            items = listOf(
                ChangelogItem("修复", "强化专注桌面小组件停止按钮保护：在 WidgetActionReceiver.onReceive 同步阶段实时核验已专注时长与押注状态，受保护专注运行满 60 秒或存在押注时点击「放弃/结束」改为拉起应用内专注页触发冷静挽留与「提前完成并记录」，杜绝长时间专注被静默丢弃"),
                ChangelogItem("修复", "补齐子任务专注目标排除标记的全生命周期保真：物理删除子任务、单条/批量永久删除父任务及过期清理前先将含历史专注且生效的排除子任务固化至 focusGoalExcludedTaskIds；父任务转笔记时同步保留子任务继承排除；复制任务与子任务时镜像同步排除标记至偏好存储"),
                ChangelogItem("优化", "任务编辑页子任务左滑、任务编辑页子任务长按菜单及任务主页子任务长按菜单 3 处顺延操作统一接入 TaskScheduleEngine.computeSwipePostponePlan，未来排期子任务按 +1 天顺延并动态展示目标日期，不再被反向拉回明天"),
                ChangelogItem("修复", "任务编辑页「拖延解毒 → 放回待定」同步清理本地草稿 draftReminders 中依赖截止日的提醒项，避免界面残留旧提醒或在后续点击保存时将失效提醒重新写回数据库"),
                ChangelogItem("修复", "晨间启动定时推送（RitualReminderWorker）新增 morningStartDismissedDateIso 当日校验，点击「今日暂不提示」后不再于设定时刻重复推送通知"),
                ChangelogItem("优化", "今日议程小组件（updateTodayAgenda）在开启「日历中叠加显示课程表」时同步调度课程上下课边界刷新，设置页切换课程叠加开关亦即时重算边界闹钟，仅放置议程小组件也能准点切换上课状态")
            )
        ),
        AppReleaseNote(
            versionName = "2.9.1",
            versionCode = 245,
            releaseTime = "2027-01-02 05:35",
            headline = "第四十六轮全链路逻辑优化：待赎回池全模式达标领回、备份补回今日焦点精准校准、标签大小写全实体同步、晚间零点自然语言解析修正、活跃焦点推荐与顺延计数精算及系统日历删改同步",
            items = listOf(
                ChangelogItem("修复", "补齐专注「待赎回池」拾光豆自动领回链路：正计时、无押注倒计时、切换任务自动归档及心流顺延（FLOW_OVERTIME）在有效总时长达到 10 分钟（600 秒）并以完成态落库时，统一自动领回待赎回池拾光豆并给出即时反馈"),
                ChangelogItem("修复", "校准本地备份补回已完成记录（recoverDeletedCompletedRecordsFromLocalBackups）的今日三要事（MIT）判定：新增完成时间落在今日区间的校验防止历史旧记录误入今日快照；过滤笔记并兼容已完成父任务下的未完成子任务，避免误标今日焦点全通关"),
                ChangelogItem("修复", "统一标签重命名（renameTag）与删除（deleteTag）对任务、已完成账本、子任务及任务模板 tagsCsv 的大小写匹配策略，沿用 matchIgnoreCase 并在重命名后规范去重，消除历史大小写变体残留"),
                ChangelogItem("修复", "修正批量自然语言解析（DisciplinePlusEngine）对「今晚/晚上/明晚 12 点」的时间换算：整点晚间 12 点收敛至对应当日 23:59（避免解析为已过去的当日 00:00 瞬间逾期），晚间 12 点半及之后自动顺延至次日 00:xx 并同步日期标签"),
                ChangelogItem("优化", "拆分活跃未完成焦点（activeMitTaskIdsToday / activeMitSubtaskIdsToday）用于日负荷过载评估与「现在做什么」决策推荐，避免已完成焦点子任务继续给未完成父任务叠加高权重；推荐命中带未完成焦点子任务的父任务时优先提示该焦点子任务"),
                ChangelogItem("修复", "新增 batchRescheduleTasksPreservingTimeIds / batchPostponeTasksToTomorrowIds 返回实际顺延生效的任务 ID 列表，日负荷过载横幅、任务菜单顺延明天、逾期减负及晚间收尾均仅对实际顺延成功的任务累加顺延次数"),
                ChangelogItem("优化", "系统日历同步（SystemCalendarSyncManager）补齐远端已删除或已取消（STATUS_CANCELED / DELETED=1）日程的双向状态对齐：经 CalendarContract 直接核验后，将本地未修改过的对应活跃日程安全移入回收站并自动重建提醒，同步结果提示新增已删日程移入回收站数量")
            )
        ),
        AppReleaseNote(
            versionName = "2.9.0",
            versionCode = 244,
            releaseTime = "2027-01-02 04:30",
            headline = "第四十五轮全链路逻辑优化：已完成父任务下未完成子任务的提醒、依赖锁、专注执行、桌面小组件与今日焦点快照全链路对齐",
            items = listOf(
                ChangelogItem("修复", "修正今日三要事（MIT）完成快照与子任务删除逻辑：父任务为已完成状态但子任务未完成时，移入回收站或永久删除不再将该未完成子任务误记为「今日已完成」快照；直接删除已完成子任务前先补记今日 MIT 完成快照且保留全通关态，不再误删当日已达成的通关记录"),
                ChangelogItem("修复", "统一提醒调度器（ReminderScheduler）与任务保存链路对子任务提醒的活跃判定：父任务标记完成后不再清空其下未完成子任务的提醒与延迟重响队列，闹钟重建、到期触发及通知栏「完成」按钮均持续对已完成父任务下的未完成子任务生效"),
                ChangelogItem("修复", "统一前置依赖引擎（TaskDependencyEngine）、前置选择器（PrerequisitePickerSheet）与首页解锁计数口径：已完成父任务下的未完成子任务正常参与前置满足校验、阻塞锁定、解锁计数及下游解锁提醒，且可在前置选择器中展开已完成父任务单独选用"),
                ChangelogItem("修复", "打通已完成父任务下未完成子任务的完整专注执行链路：FocusEngine、专注启动前置校验、翻转专注、任务/子任务编辑页、列表长按菜单及任务左滑均允许正常开启与续跑专注，不再被静默回落为自由专注"),
                ChangelogItem("优化", "专注绑定任务选择器（FocusBindTaskPickerSheet）与冲刺连跑配置（FocusSprintQueueSheet）支持展示含未完成子任务的已完成父任务作为可展开容器（父项本身不可选，子任务可直接选用）；专注排除页修正子任务完成态标记；专注结算栏（FocusCompletionTaskCheckOffBar）在父任务已完成但仍有未完成子任务时继续保留快捷勾选入口"),
                ChangelogItem("修复", "桌面待办小组件（ShichengWidgetListService）与四象限总览小组件（ShichengWidgets）同步纳入已完成父任务下的未完成今日焦点子任务，支持直接展示、计数、跳转编辑与勾选完成")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.9",
            versionCode = 243,
            releaseTime = "2027-01-02 03:18",
            headline = "第四十四轮全链路逻辑优化：今日焦点通关态精准校准、晨间启动子任务兼容、重复任务删除撤销补齐、标签大小写防重、习惯周期重算与详情页撤销及统计页时间范围全联动",
            items = listOf(
                ChangelogItem("修复", "收口今日三要事（MIT）全部通关状态（dailyMitClearedDateIso）维护逻辑：取消无关任务完成态不再误清今日通关标志，聚焦确认统一改由 updateDailyMit 写入并即时重算，同步补齐回收站撤销恢复（restoreUndo）、取消归档及永久删除后的全通关状态重算"),
                ChangelogItem("修复", "统一晨间启动弹窗（MorningStartSheet）、今日焦点选择器（TodayMitPickerSheet）与 CompletedTaskLedger 对子任务焦点的判定口径：当已完成或已锁定父任务下存在未完成子任务时，保留父节点展开入口并允许独立选择/保留未完成子任务焦点，避免确认晨间定调时静默丢弃"),
                ChangelogItem("修复", "重复任务范围删除（deleteRecurringTaskScope）改为返回结构化结果 RecurringTaskDeleteResult，在整条序列移入回收站的 3 条路径中均保留 TrashedTask 快照供任务主页与编辑页弹出 5 秒撤销条，同时消除退化分支的重复刷新并修正例外上限告警文案为「重复任务」"),
                ChangelogItem("修复", "标签新建（createTag）、重命名（renameTag）及任务/子任务/模板自动建标签统一采用忽略大小写唯一性并复用既有规范名称，消除大小写同名分身；对历史已存在的大小写同名标签，在重命名或删除联动智能清单与目标牵引时自动切回精确匹配，防止误覆盖或误清空"),
                ChangelogItem("修复", "编辑习惯目标天数（goalDays）、数值目标（targetValue）或打卡类型（isNumeric）时，改为按历史打卡日志从头重算周期计数与起算日（recomputeHabitCyclesFromHistory），清除目标天数时同步清空残留周期数据，收紧规则时正确回滚虚高周期"),
                ChangelogItem("优化", "习惯详情页（HabitDetailScreen）的「今日打卡/重置」与近 30 天日历格点击统一接入 vm.checkInHabitWithUndo，提供 5 秒一键撤销条，防止误点已完成的多步数值习惯导致进度被直接清零"),
                ChangelogItem("优化", "统计与复盘页统一以顶部时间范围选择器（activeRange / periodOffset）为单一时间真相源：每周复盘信与拾光画卷同步跟随所选历史周/月/日渲染，月度手账与年度报告内的上下切换按钮与顶部时间栏双向联动，消除各复盘卡片与总览视角错位")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.8",
            versionCode = 242,
            releaseTime = "2027-01-02 02:20",
            headline = "第四十三轮全链路逻辑优化：六大编辑页只读态收口、子任务安全保存与即时专注排除、标签规范化、拖延顺延校准、任务复制元数据补齐、MIT 恢复回滚及重复日程撤销",
            items = listOf(
                ChangelogItem("修复", "任务、子任务、习惯、课程、倒数日及日程六大编辑页在回收站/只读状态下统一锁定输入与属性控件（保留主任务/子任务专注统计排除开关），消除只读项误操作与静默无效编辑"),
                ChangelogItem("修复", "子任务编辑页（SubtaskEditorScreen）改为先通过 updateSubtaskDetailed 在内存校验草稿前置依赖并写库，校验拦截时停留在当前页且不污染 DataStore；专注目标排除开关同步改为即时持久化并与父任务编辑页口径对齐"),
                ChangelogItem("修复", "任务编辑页与子任务编辑页内联新建标签弹窗统一经 normalizeSmartListTag 规范化（去除首尾空白及前导 # 号）并拦截空标签，避免产生无效或重复 # 前缀的标签项"),
                ChangelogItem("修复", "任务编辑页与任务主页的「拖延解毒」弹窗一键顺延统一改由 TaskScheduleEngine.computeSwipePostponePlan 与 batchRescheduleTasksPreservingTime 执行，保留原定时段、保护未来排期不被拉回，并仅在实际更新生效后更新界面与动态日期提示"),
                ChangelogItem("修复", "复制任务（duplicateTask）同步复制预估番茄数、WOOP 计划及专注目标排除标记等任务元数据，避免副本丢失专注与执行配置"),
                ChangelogItem("修复", "从回收站恢复单个或批量任务后同步重算今日三要事（MIT）全部清空状态；若今日仍有未完成要事则清除旧的全清标记，恢复完整重算与里程碑反馈"),
                ChangelogItem("修复", "重复日程删除（deleteRecurringEventScope）整条移入回收站时返回可撤销快照，日历页提供 5 秒撤销提示与单条日程一致；同时补齐「删除本次及之后且前面无剩余实例」分支对关联任务时间盒的清理，并防止日程编辑页删除失败时误退栈")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.7",
            versionCode = 241,
            releaseTime = "2027-01-01 06:25",
            headline = "第四十二轮全链路逻辑优化：习惯打卡撤销防覆盖、批量创建清单防孤儿、子任务专注目标排除与热力图联动对齐、批量操作按视图精准适配及归档任务只读交互收口",
            items = listOf(
                ChangelogItem("修复", "撤销习惯打卡（restoreUndo HabitCheckInChange）改为基于数据库最新习惯记录仅回滚 completedCycles 与 cycleStartDateIso，保留撤销窗口期间对习惯名称、置顶、归档、回收或排序的修改，且对已归档/移入回收站的习惯不再误触发提醒重排"),
                ChangelogItem("修复", "批量创建任务（batchCreateTasks）补齐清单与分组存在性校验：目标自定义清单不存在时自动回落至收集箱并清空无效分组，分组不属于目标清单时同步清空，与单条 saveTask 保持一致彻底杜绝孤儿任务"),
                ChangelogItem("修复", "新增独立的子任务专注目标排除开关写入接口（setSubtaskFocusGoalExcluded），解除已归档/回收站/笔记父任务对切换历史专注统计排除状态的阻断；同步补齐专注月历热力图（buildMonthlyHeatmap）的 hasExclusions 判定及专注页规则角标计数对子任务排除项的统计"),
                ChangelogItem("优化", "任务列表批量操作面板按当前视图精准适配：归档视图新增「批量取消归档（恢复为待办）」并隐藏无效的批量完成/改期/四象限项，已完成视图隐藏无实际效果的批量完成与改期；批量改期与设置四象限弹窗改为按实际生效条数提示并标明跳过的笔记/非待办项"),
                ChangelogItem("优化", "归档任务详情页（TaskEditorScreen）新增顶部归档提示横幅与快捷「取消归档」入口，同步收口子任务新增、第一步拆解模板、拖拽排序、勾选反馈、长按编辑/复制/删除及「排入日程（时间盒）」入口，消除只读状态下的静默无效点击")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.6",
            versionCode = 240,
            releaseTime = "2027-01-01 05:43",
            headline = "第四十一轮全链路逻辑优化：自定义/智能清单删除防悬空、标签筛选联动与去重 # 规范化、滑动推迟未来任务保护、每周挑战专注口径对齐、2 分钟秒杀拦截保护及全屏专注/习惯小组件细节校准",
            items = listOf(
                ChangelogItem("修复", "任务保存（saveTask）发现目标 listId 对应清单已不存在时自动回落至收集箱并清理关联分组，消除孤儿任务；任务主页同步监听已加载的自定义清单与智能清单列表，当前选中的清单或智能清单被删除后自动重置回默认视图"),
                ChangelogItem("修复", "标签新建与重命名统一去除首尾空白及多余前导 # 号（避免提示中出现 ## 标签名），并在 ViewModel 中通过 renameTag / deleteTag 同步更新或清空首页当前生效的标签筛选（activeTagFilter），杜绝重命名/删除标签后任务页永久空列表"),
                ChangelogItem("修复", "任务与子任务全部 6 处滑动「推迟至明天」动作统一改由 TaskScheduleEngine.computeSwipePostponePlan 计算：已排期至明天或更晚的未来任务改为顺延 +1 天（不再被错误拉回明天），无截止日任务首次安排至明天时不再误记拖延次数"),
                ChangelogItem("修复", "每周挑战（computeWeeklyChallenges）的本周/上周累计专注分钟与自律活跃天数阈值与统计页对齐为有效专注下限（≥60 秒），同时保留「上午黄金启动」单次 ≥5 分钟的深度门槛"),
                ChangelogItem("修复", "任务编辑页「2 分钟秒杀」弹窗点击标记完成时，若校验或仓库层返回前置依赖锁定（🔒）则保留在编辑页不误退，并在成功完成时展示明确反馈；「顺势转 5 分钟」同步接入草稿前置依赖守卫（guardTaskActionWithDraftPrereqs）"),
                ChangelogItem("修复", "习惯周矩阵补卡或取消历史日期打卡（checkInHabitWithUndo）的撤销提示改为按实际日期动态展示（如「已取消 6/10 打卡」「已补打 6/10 打卡」），不再一律误显为「今日打卡」"),
                ChangelogItem("修复", "专注全屏页（FocusFullscreenOverlay）两处「+25%」推进进度触发完成校验时补齐 includeUndoneSubtaskPrerequisites = true，与普通专注页及任务列表的前置依赖拦截口径完全一致"),
                ChangelogItem("修复", "桌面习惯小组件一键打卡（handleHabitCheckIn）显式校验并透传 isScheduledToday 给反馈规划器，避免在非排期休息日打卡时误触「今日习惯全部达成」里程碑震动")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.5",
            versionCode = 239,
            releaseTime = "2027-01-01 05:12",
            headline = "第四十轮全链路逻辑优化：任务编辑页 2 分钟秒杀草稿与子任务前置保护、语音附件写库防泄漏、习惯休息日打卡里程碑校准、习惯详情页防双次退栈、日历搜索重复幽灵清理及成就/胶囊交互完善",
            items = listOf(
                ChangelogItem("修复", "任务编辑页「2 分钟秒杀」弹窗点击立即标记完成前，统一按含未完成子任务前置依赖的口径校验解锁状态，并在完成前自动持久化当前未保存草稿，彻底避免未保存编辑静默丢失及子任务受阻时仍提前退出编辑页"),
                ChangelogItem("修复", "任务语音附件录音保存（stopRecordingAndSave）改为校验 addAttachment 返回值，若父任务在录音期间已被回收、归档或删除则立即清理落盘音频文件并给出不可编辑提示，消除孤儿文件泄漏与误报成功"),
                ChangelogItem("修复", "习惯列表对「今日休息日」非排期习惯执行常规或保底打卡时，向反馈规划器透传 isScheduledToday 状态，避免误触「今日习惯全部达成」里程碑横幅与震动"),
                ChangelogItem("修复", "日历全局搜索解析重复日程代表日期（resolveRepresentativeEventDate）时不再回退伪造已排除的 anchorDate 幽灵实例，先跨窗检索真实未排除实例，整条序列均已删除时自动过滤不展示"),
                ChangelogItem("修复", "习惯详情页（HabitDetailScreen）引入单次退栈守卫 triggerBack()，消除顶栏删除按钮同步返回与退场动画期间 LaunchedEffect 监听到回收状态后再次 popBackStack() 导致的双次退栈误退下层页面"),
                ChangelogItem("修复", "成就中心嵌套子周期标签页（NestedAchievementStatRow）透传已兑现奖励状态（claimed），使周/月/年视图下子周期成就的自定义奖励徽章与主视图兑现状态保持一致"),
                ChangelogItem("修复", "子任务编辑页（SubtaskEditorScreen）拆分前置依赖基准状态 initialPrerequisiteIds，在启动专注前提前同步依赖后同步刷新基准，消除返回时误弹「放弃未保存更改？」确认框"),
                ChangelogItem("优化", "时光胶囊信件（列表封存信与读信弹窗）删除操作增加二次确认弹窗，对尚未到达拆封日期的封存信给出额外提醒，防止误触永久销毁")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.4",
            versionCode = 238,
            releaseTime = "2027-01-01 04:35",
            headline = "第三十九轮全链路逻辑优化：桌面专注小组件防覆盖保护、冲刺队列隔离清理、仪式提醒跨午夜校准、拖延急救白噪音真实启播、时间块专注时长对齐及清单删除迁移计数精准化",
            items = listOf(
                ChangelogItem("修复", "桌面「专注控制」小组件的全部快捷启动动作（番茄、5 分钟破冰、正计时、倒计时及快速专注）统一增加同步空闲态守卫与并发启动防重锁，运行中点击改为跳转专注页并刷新小组件，杜绝误覆盖进行中的专注会话或吞没押注拾光豆"),
                ChangelogItem("修复", "在连跑冲刺队列（Sprint Queue）休息阶段或单轮结算卡片期间，外部发起独立专注（番茄、倒计时、正计时或 5 分钟破冰）时自动清空旧冲刺队列状态（startTimedPhase / startStopwatch），避免独立专注错误继承上一轮连跑进度与下一项提示"),
                ChangelogItem("修复", "仪式提醒（RitualReminderWorker）补齐 WorkManager 跨午夜提前数秒唤醒的意图日期校正，并将每日提醒、周日复盘及胶囊排期的下次触发计算统一锚定于 searchAfter 所属自然日，彻底消除跨午夜早醒导致的当日漏发、短时重复调度及周复盘偏离周日漂移"),
                ChangelogItem("修复", "首页与任务编辑页「拖延急救」中的「白噪音 + 10 分钟轻番茄启动」改为通过 TaskFocusLaunchRequest.enableWhiteNoise 在专注正式启动时调用 focusEngine.toggleWhiteNoise(true) 并同步配置，真正播放送达声景且取消切换/呼吸前奏时不再误改设置"),
                ChangelogItem("修复", "日历时间块快捷面板点击「开始专注」时，若时间块时长与全局默认番茄时长不同，改为按时间块自身时长以倒计时模式启动（与任务页保持一致），不再忽略时间块规划时长"),
                ChangelogItem("修复", "删除自定义清单时的任务迁移统计（TaskDao.countTasksInList）过滤已归档、回收站及隐藏保留期任务（仅统计 TODO/DONE），消除空清单删除时误报迁移数量的问题，同时保持全量清理关联 listId/sectionId 防止悬空引用")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.3",
            versionCode = 237,
            releaseTime = "2027-01-01 04:08",
            headline = "第三十八轮全链路逻辑优化：每日日报与零点习惯提醒早醒防丢、心流顺延与离线暂停专注计时校准、重复日程截断防僵尸残留、习惯周期回滚边界对齐及目标/转笔记联动清理",
            items = listOf(
                ChangelogItem("修复", "每日日报闹钟（ReminderScheduler.rebuildAllAlarms）在系统提前唤醒触发防重过滤时，动态将候选下界提升至本次触发时刻之后并跨日推进，彻底避免次日日报闹钟漏排（同步兼容 00:00 跨日早醒场景）"),
                ChangelogItem("修复", "番茄钟或倒计时「提前完成并记录」后顺势进入心流顺延模式（FocusEngine.enterFlowtimeOvertime）时，基准时长改为优先取本次实际有效专注秒数而非强制拉高到完整预设时长，使计时界面、应用锁拦截页、结算文案与落库时长保持一致"),
                ChangelogItem("修复", "专注中途曾暂停并在后台被杀离线到期后恢复（FocusEngine.restoreRuntimeSnapshot）时，改为按最后恢复时刻与剩余有效时长推算真实结束时间戳（兼容系统时间回拨保护），避免忽略暂停耗时导致跨午夜专注错误归属到前一天"),
                ChangelogItem("修复", "习惯定时提醒（HabitReminderWorker.doWork）对 00:00 等午夜节点被 WorkManager 提前数秒唤醒的场景，改为以意图触发时刻所属自然日评估当日打卡/冻结/跳过状态，且仅在链式排期的目标日与当日一致时才透传 skipToday，防止前一天打卡状态串日导致零点漏发及新一天全部提醒被误跳过"),
                ChangelogItem("修复", "对重复日程执行「删除此实例及以后」（deleteRecurringEventScope）时，截断规则后主动校验此前是否仍存在有效未例外实例，若已无剩余实例则直接移入回收站，杜绝首实例晚于锚点日时残留不可见且无法恢复的僵尸日程"),
                ChangelogItem("修复", "习惯取消历史打卡触发周期回滚（rollbackHabitCycleIfNeeded）时，补齐不早于习惯创建日（createdDateIso）的下界过滤，与 HabitStatsEngine 及正向周期推进口径保持严格一致，消除创建日前补卡导致的周期数回退失真"),
                ChangelogItem("优化", "编辑习惯修改数值目标或打卡模式（saveHabit）时纳入提醒重排判定，若当日因此达标立即撤回已弹出通知与挂起推迟任务；任务转为笔记（saveTask）前同步核对历史专注引用（getDistinctFocusSessionTaskIdsOnce），保留仍有历史专注记录的任务排除标记以防统计口径突增")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.2",
            versionCode = 236,
            releaseTime = "2026-12-31 06:28",
            headline = "第三十七轮全链路逻辑优化：重复父任务防二次推进独立重复子任务、小组件撤销精准回滚防误伤同日记录、习惯提醒今日完成/跳过调度与预览对齐、系统日历重复日程单次例外解析",
            items = listOf(
                ChangelogItem("修复", "勾选完成重复父任务（toggleTaskCompletionInternal）时，自动跳过截止日已超前于父任务当期日期（subDate > curDate）的独立重复子任务，不再对其二次推进排期、误清未来闹钟或伪造未来期次的完成记录，彻底避免周期跳期与下游依赖提前解锁"),
                ChangelogItem("修复", "桌面小组件撤销任务或子任务完成（restoreTaskSnapshotForUndo / restoreSubtaskSnapshotForUndo）时，优先仅删除当次对应的完成记录（completedRecordIdToDelete / previousDueAt），仅在无具体期次信息时回落清理今日记录；撤销前核对子任务排期是否实际变化并查库确认今日重复完成记录是否仍存在（getCompletedTaskRecordById），杜绝误删同日已完成记录、今日 MIT 完成快照与每周三件大事联动状态"),
                ChangelogItem("修复", "习惯提醒单条/全量同步（HabitReminderWorkManager.syncHabit / syncAll）统一查询当日打卡与跳过日志并透传 skipToday，同时在今日打卡达成、数值增量达标、切换今日跳过及撤销习惯记录后同步重排提醒队列；习惯详情页提醒卡片（HabitDetailReminderCard）补齐「今日已跳过」状态感知与次日预览文案"),
                ChangelogItem("优化", "系统日历同步（SystemCalendarSyncManager.syncNow）新增解析重复日程的单次修改与单次取消例外行（ORIGINAL_ID / ORIGINAL_INSTANCE_TIME / ORIGINAL_ALL_DAY），自动将例外日期按全天 UTC / 定时本地时区折算并合并入主日程的 exceptionDatesCsv（保留农历规则保护），同时清除独立修改例外行的冗余重复规则，消除单次改动或取消后在拾程日历中重复或幽灵显示的问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.1",
            versionCode = 235,
            releaseTime = "2026-12-31 05:35",
            headline = "第三十六轮全链路逻辑优化：应用锁系统凭据防回锁、时光胶囊上限分层保护、重复规则 RFC 5545 导出与农历结束条件、历史专注排除保留、父子前置依赖锁与晚间复盘/微件分母校准",
            items = listOf(
                ChangelogItem("修复", "应用锁开启「立即锁定」（超时为 0 分钟）并使用系统 PIN / 图案 / 密码（DEVICE_CREDENTIAL）解锁时，拉起系统验证页不再刷新后台时间戳（onStop 处于锁定态时跳过记录），解锁成功后同步清零后台计时，彻底消除「验证通过瞬间再次回锁」死循环"),
                ChangelogItem("修复", "时光胶囊（MomentumProEngine.serializeTimeCapsules）升级 40 封上限截断策略为优先保留全部未启封胶囊、再按启封时间保留最新已启封胶囊，并在封存入口（addTimeCapsule）对未启封胶囊达 40 封上限时拦截并给出明确提示，杜绝新封存胶囊静默丢失"),
                ChangelogItem("修复", "统一新增 RFC 5545 重复规则格式化器（RecurrenceEngine.formatRruleForRfc5545），在系统日历双向写回与 ICS 文件导出时将内部 UNTIL=YYYY-MM-DD 转换为全天 YYYYMMDD 或定时事件 UTC YYYYMMDDTHHMMSSZ 格式，避免第三方日历拒绝或丢弃截止日期"),
                ChangelogItem("优化", "重复规则选择器（RecurrencePickerDialog）新增「农历每月（自定义日期）」独立预设，并为农历每年与农历每月补齐「永不结束 / 按次数 / 截止日期」编辑能力，重新打开带截止条件或经「删除此后全部」截断的农历规则时完整保留原边界，不再静默丢失或被重置为公历"),
                ChangelogItem("修复", "永久删除任务、子任务或清理过期隐藏项时，自动核对历史专注记录（getDistinctFocusSessionTaskIdsOnce），对仍有历史专注会话引用的已删任务/子任务 ID 保留其在「不计入今日专注目标」排除集合中的配置，避免历史专注统计口径突增失真"),
                ChangelogItem("修复", "完成父任务（含任务勾选、批量完成、进度推至 100%、多米诺推倒及通知栏快捷完成）时同步校验其未完成子任务的外部前置依赖（includeUndoneSubtaskPrerequisites），防止勾选父任务绕过已锁定子任务；同步强化环路检测（wouldCreateCycle），拦截父子跨依赖造成的完成死锁"),
                ChangelogItem("修复", "晚间轻复盘总结（computeDailyWindDownSummary）与桌面习惯小组件打卡反馈（handleHabitCheckIn）的今日习惯分母统一排除今日已冻结或已跳过的未打卡习惯，与 App 内习惯页及微件列表保持完全一致，确保当日全清与里程碑反馈准确触发")
            )
        ),
        AppReleaseNote(
            versionName = "2.8.0",
            versionCode = 234,
            releaseTime = "2026-12-31 04:38",
            headline = "第三十五轮全链路逻辑优化：离线专注结算去重、重启推迟/追提醒重建、系统日历双向同步并发加固、备份恢复洁净重置、习惯跨周期撤销重算及专注盾/快捷磁贴/MIT 状态闭环",
            items = listOf(
                ChangelogItem("修复", "专注引擎后台离线到期恢复（restoreRuntimeSnapshot）改为在启动结算前立即同步清除运行快照，并在写库与发放押注拾光豆前通过数据库查询（findCompletedFocusSession）按模式与起止时间做幂等去重，彻底杜绝极速重启或双恢复导致的重复专注记录与双倍押注发豆"),
                ChangelogItem("优化", "数据库升级至 v12（MIGRATION_11_12），为 scheduled_alarms 持久化通知渠道、标题、正文与跳转路由；设备重启或全量重排提醒（rebuildAllAlarms）时自动清理已过期或原对象失效的旧推迟/追提醒记录，并完整重建尚未到点的稍后提醒与 10 分钟追提醒闹钟"),
                ChangelogItem("修复", "系统日历双向同步（SystemCalendarSyncManager）过滤已取消（STATUS_CANCELED）远端日程并在更新本地或写回远端时引入 syncMutex 互斥锁、updatedAt 并发复核及局部安全更新（updateEventSyncTimestampIfUnchanged / unlinkSystemEventIfMatching），防止写回覆盖并发编辑；永久删除或清空日程回收站时同步删除远端双向日历事件，避免误删重拉"),
                ChangelogItem("修复", "JSON 备份恢复（BackupExportManager）落库后自动清空时间胶囊已提醒去重缓存（clearNotifiedCapsuleIds），旧版缺失的用户数据/实体关联/账本与仪式感偏好项统一回落至干净默认值（AppPreferences）而非继承当前设备残留数据，并在备份与导入计数中补齐活跃习惯、倒计时与课程统计"),
                ChangelogItem("修复", "习惯取消打卡后的周期回滚（rollbackHabitCycleIfNeeded）改为按全部有效打卡记录时间顺序重算已完成周期数与当前周期起始日，修复取消更早历史周期内打卡时周期数未同步回退的问题"),
                ChangelogItem("修复", "应用锁专注遮罩盾（FocusOverlayShield.show）在主线程真正挂载悬浮窗前二次复核 focusState.isBlockingEligible 状态，避免专注刚好结束或取消时的异步切线程延迟导致遮罩残留"),
                ChangelogItem("修复", "系统快捷设置「快速专注」磁贴（FocusQuickTileService）将 IDLE 分支的异步启动统一收口至单一 pendingClickJob 串行协程中并通过 startPomodoroAndWait 等待实际启动完成再刷新磁贴，消除快速连点造成的竞态重复触发"),
                ChangelogItem("修复", "任务归档、单条移入回收站及批量移入回收站后实时重算当日 MIT 全部清空达成态（recomputeDailyMitClearedState），同时校准任务首页的清空回补判定（纳入今日已完成但随后移入回收站的 MIT 快照），确保「今日要事已清零」横幅与成就状态始终准确")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.9",
            versionCode = 233,
            releaseTime = "2026-12-31 04:05",
            headline = "第三十四轮全链路逻辑优化：附件裁剪防误删、专注押注冻结防双花、备份恢复线程安全与小组件撤销清理、离线专注恢复加固、日历搜索交集修复及年报日记墙异步化",
            items = listOf(
                ChangelogItem("修复", "图片附件裁剪（ImageCropScreen）与仓库更新（updateAttachment）改为返回布尔结果并校验父任务可编辑状态：若父任务已移入回收站或附件失效，自动回滚清理新裁剪文件并保留原图，避免静默失败后误删原图与遗留孤儿文件"),
                ChangelogItem("修复", "专注押注（拾光豆）进行中余额实时冻结（activeHeldStakeBeans 计入 rewardWalletFlow、犒劳小店兑换与印章解锁校验），并在番茄钟/倒计时各类启动入口启动前通过数据库权威余额二次复核押注额，彻底杜绝进行中双花透支及余额不足误开跑"),
                ChangelogItem("修复", "备份恢复前置/后置回调（onBeforeRestore / onRestored）支持挂起并显式切回主线程执行 FocusEngine 重置与声景重载，消除 IO 线程并发修改主线程专有字段的竞态风险；恢复前同步取消并清空桌面小组件 6.5 秒任务撤销条，防止旧库 ID 误写新数据"),
                ChangelogItem("优化", "专注引擎后台被杀后的离线到时恢复（restoreRuntimeSnapshot）补齐 phaseCompleting 并发保护、异步落库完成后再清除运行快照（附带 sessionGeneration 校验），并在连跑休息离线到期后复核下一项任务的有效性与前置依赖锁"),
                ChangelogItem("修复", "日历搜索（CalendarSearchEngine）在开启「仅选中日」筛选并输入其他日期关键词时，日程分支同步执行日期交集校验，与任务搜索分支保持严格一致的 AND 过滤语义"),
                ChangelogItem("修复", "倒计时桌面小组件配置页（CountdownWidgetConfigActivity）加载活跃倒计时后自动识别原绑定已删或回收站中的失效 ID 并回退为「自动跟随」模式，附带明确提示且防止点击应用时回写失效 ID"),
                ChangelogItem("修复", "桌面习惯小组件点击打卡（handleHabitCheckIn）先校验习惯未归档/未进回收站并待 repository.checkInHabit 实际返回 CHECKED_IN 后再触发震动反馈，消除过期小组件视图误震动；同步将小组件快捷倒计时切换为 startCountdownAndWait"),
                ChangelogItem("优化", "统计页「年」视图的拾光复盘日记墙改为折叠态门控 + Dispatchers.Default 异步构建（produceState），并将关键词搜索过滤从全年重计算中解耦，避免主线程卡顿掉帧")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.8",
            versionCode = 232,
            releaseTime = "2026-12-31 03:35",
            headline = "第三十三轮全链路逻辑优化：习惯追提醒深度撤销闭环、多模块旧提醒排期即时清理、日历时间盒无痕移除防复活、任务回收站与笔记编辑守卫、月度热力表目标排除同步及桌面微件口径校准",
            items = listOf(
                ChangelogItem("修复", "深链进入习惯详情（ROUTE_HABIT_DETAIL）时同步撤销挂起的 10 分钟 WorkManager 推迟任务与状态栏旧通知；设置页关闭「未处理时 10 分钟追提醒」时（cancelAllRetryAlarms）一并清理全部习惯推迟队列（cancelAllSnoozes），避免关闭开关后旧推迟提醒继续响铃"),
                ChangelogItem("修复", "修改或关闭倒计时、课程、关联课组、全局节次作息时间及习惯提醒时间/重复星期时，统一补齐对应来源的旧提醒取消与重排通知（onSourceInvalidated / onSourceRescheduled），彻底消除已修改排期残留的 10 分钟补提醒与推迟任务"),
                ChangelogItem("修复", "从日历单独移除任务时间盒日程（保留原任务）或删除单个时间盒时改为直接物理删除并支持撤销恢复，清空日程回收站同步清理历史遗留孤儿时间盒，杜绝回收站不可见的永久僵尸记录及日后恢复原任务时误复活已删时间盒"),
                ChangelogItem("优化", "任务编辑页（TaskEditorScreen）补全回收站只读守卫（禁用保存/复制/存模板、屏蔽子任务增删排序与附件增删裁剪）并在笔记模式下隐藏截止日期/重复/提醒入口；仓库层为子任务与附件增删改补齐父任务状态校验，同步置灰回收站课程底部「保存并继续添加」按钮"),
                ChangelogItem("修复", "月度专注热力表（MonthlyFocusHeatmapCard / FocusHistoryEngine.buildMonthlyHeatmap）接入「不计入今日专注目标」任务与关键词排除规则，使热力表等级及达标深绿判定与周趋势图、单日详情保持一致"),
                ChangelogItem("优化", "桌面「今日习惯」与「四宫格总览」微件分母统一排除今日已冻结或已跳过的未打卡习惯，与 App 内习惯页达成率口径完全对齐"),
                ChangelogItem("修复", "桌面微件点击勾选失效子任务（ACTION_TOGGLE_SUBTASK）时通过实际状态变更结果校验是否成功，父任务已进回收站/归档/转笔记等非前置锁拦截时正确弹出 Toast 提示而不再误弹「已完成 · 撤销」条")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.7",
            versionCode = 231,
            releaseTime = "2026-12-30 03:20",
            headline = "第三十二轮全链路逻辑优化：习惯多时段提醒撤销重排与旧通知实时撤回、习惯目标修改多周期追平、笔记休眠子任务全面静默、智能清单口径统一、删子任务释放 MIT 坑位及专注通知栏提前完成回执",
            items = listOf(
                ChangelogItem("修复", "习惯今日打卡达标、跳过或冻结时即时撤回状态栏旧提醒通知与挂起的稍后提醒（cancelSnoozeAndNotification），同时保留次日正常日程；撤销今日打卡或取消跳过时自动重排恢复当天剩余的多个提醒时段；为数值习惯加次与冻结补齐归档/回收站守卫并合并同日重叠冻结区间"),
                ChangelogItem("修复", "任务转为笔记（isNote = true）后，在全局子任务搜索 SQL（searchSubtasks）、搜索聚合（searchAll）、标签页统计（TagsScreen）及首页标签筛选中统一排除休眠子任务，杜绝已隐藏子任务继续泄露与虚增标签计数"),
                ChangelogItem("优化", "智能清单匹配引擎（matchesSmartList）在「未完成 / 已完成」状态过滤中明确排除笔记类型，并在首页智能清单视图与智能清单管理页计数中同步纳入非笔记任务的子任务独立标签，统一全端过滤口径"),
                ChangelogItem("优化", "编辑已有习惯调整目标天数（goalDays）、数值目标（targetValue）或打卡模式后，自动重算周期完成进度并触发成就评估；同步将周期推进（advanceHabitCycleIfCompleted）升级为多轮追平循环，跨多周期调低目标时可一次性精准结算"),
                ChangelogItem("修复", "删除子任务（deleteSubtask）时同步将其负 ID 从今日焦点（MIT）列表与完成快照中移除并重算当日全部完成状态（recomputeDailyMitClearedState），避免删除已钉选子任务后全天占用 1 个 MIT 名额"),
                ChangelogItem("修复", "仓库层模板转存、保存、套用（saveTaskAsTemplate / saveTemplate / createTaskFromTemplate）及批量移动清单（batchMoveTasksToList）统一将默认收集箱实体 ID（isDefault == true）或失效清单 ID 归一化为 null，并跳过延迟彻底清理期任务"),
                ChangelogItem("优化", "从系统通知栏快捷点击「提前完成」专注或倒计时（ACTION_COMPLETE_EARLY）满 1 分钟结算后，自动发送一条包含实际记录时长及拾光豆退回/赎回摘要的结果通知，支持一键连跑下一项、开启休息或进入专注页查看")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.6",
            versionCode = 230,
            releaseTime = "2026-12-30 02:50",
            headline = "第三十一轮全链路逻辑优化：专注续跑与启动绑定校验、归档/回收站/笔记任务多入口写保护、历史专注标签及目标关键词快照兜底、子任务标签统计筛选打通及收集箱清单归属归一化",
            items = listOf(
                ChangelogItem("修复", "专注完成页「再专注 +10分」接入前置与任务存活校验（continueCountdownFromCompletion），并在通用专注启动前置入口（requestFocusLaunchWithPrelude）预检绑定任务与子任务有效性，目标失效、归档、移入回收站或受前置依赖锁定时自动解绑并平滑降级为自由专注"),
                ChangelogItem("修复", "仓库层进度递增（bumpTaskProgress）与子任务更新（updateSubtask）补齐归档、回收站、隐藏清理期与笔记父任务写保护；专注完成勾销条及全屏专注子任务面板同步过滤已失效/归档/回收站/笔记任务，彻底杜绝幽灵写操作"),
                ChangelogItem("优化", "子任务编辑页（SubtaskEditorScreen）补齐父任务已归档与父任务为笔记的只读守卫：禁用完成勾选与保存修改、隐藏编辑菜单、展示上下文提示横幅并支持在归档横幅中一键「取消归档」"),
                ChangelogItem("修复", "专注历史时间轴、单日专注明细、周趋势与每日专注目标排除关键词规则（FocusGoalFilter / FocusHistoryEngine）在原任务彻底删除后自动回退读取 completed_task_records 历史账本，保留历史专注标签展示、标签筛选与关键词过滤一致性"),
                ChangelogItem("优化", "标签管理页（TagsScreen）与任务首页（TasksHomeScreen）标签筛选统一纳入子任务独立标签：标签卡片统计自动合并活跃父任务下子任务的独立标签并标注「含 X 条子任务」，点击标签筛选同步命中携带该标签的子任务所属卡片"),
                ChangelogItem("修复", "保存或批量创建任务时自动将默认「收集箱」清单 ID（isDefault == true）归一化为 null 并清理无效分组，同步收口收集箱/搜索/任务编辑页的默认清单预选逻辑，消除收集箱任务归属 ID 分裂导致的清单统计与过滤偏差")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.5",
            versionCode = 229,
            releaseTime = "2026-12-30 02:20",
            headline = "第三十轮全链路逻辑优化：专注跳过休息解绑校准、系统日历隐藏清理期防复活、JSON 备份恢复池无损闭环、标签全账本联动、任务前置保存修复及习惯跳过/冻结即时成就结算",
            items = listOf(
                ChangelogItem("修复", "专注引擎「跳过休息」自动续接下一轮番茄钟（skipBreakAndWait）时，若原绑定任务已完成、失效或受前置依赖锁定，彻底清除底层 boundTaskId 切换为自由专注，不再错误回退保留失效任务 ID"),
                ChangelogItem("修复", "系统日历同步（syncNow）在识别本地已同步日程时纳入处于回收站延迟清理期（purgedAt != null）的隐藏日程，避免已删系统日程在下次同步时复活为重复活跃日程"),
                ChangelogItem("修复", "JSON 全量备份（writeBackupSnapshot）同步导出隐藏待清理期内的任务、日程、习惯、倒计时与课程主表记录，确保备份恢复后延迟清理恢复池不丢失且杜绝子任务/提醒/附件/习惯日志产生永久孤儿数据；同时导出与导入可见计数严格排除隐藏项"),
                ChangelogItem("修复", "重命名或删除标签时，在同一事务内同步更新历史已完成账本（completed_task_records）与隐藏待清理任务中的标签字段，保持目标牵引、周/月报及统计标签分布一致且恢复旧数据时不再回弹失效标签"),
                ChangelogItem("修复", "任务编辑页通过快捷操作（开始专注、2 分钟秒杀、排入时间块）即时同步前置依赖后，若再次改回原值并点击「保存」，改为对比实时持久化值 savedTaskDirectPrereqs，避免前置依赖还原被静默跳过"),
                ChangelogItem("优化", "执行习惯「今日跳过（toggleSkipHabit）」或「冻结（freezeHabit）」后同步触发成就重算（evaluateAndLockAchievements），确保剩余习惯满足当日「习惯全勤」时即时解锁并发送成就通知")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.4",
            versionCode = 228,
            releaseTime = "2026-12-30 01:55",
            headline = "第二十九轮全链路逻辑优化：日历搜索去重时间盒、桌面小组件焦点子任务精准展示、习惯详情与全量编辑页回收站守卫及复制任务闹钟即时注册",
            items = listOf(
                ChangelogItem("修复", "日历搜索（CalendarSearchEngine 与 CalendarScreen）统一过滤任务时间盒镜像日程，避免已排时间盒的任务在搜索结果中同时作为「任务」与「日程」重复出现"),
                ChangelogItem("优化", "今日待办桌面小组件展示「焦点子任务（MIT）」行时，排序与右侧元数据全面改用子任务自身的截止时间、逾期状态与优先级，不再混入父任务子任务完成进度或父任务截止信息"),
                ChangelogItem("修复", "习惯详情页（HabitDetailScreen）监听当前习惯移入回收站后自动退出，杜绝从编辑页删除返回详情页后的僵尸交互；直达回收站中的习惯详情页时隐藏活跃操作与提醒配置，改以回收站恢复/彻底删除提示横幅接管"),
                ChangelogItem("修复", "统一补齐习惯、倒计时、课程、日程、任务及子任务 6 类编辑页对延迟彻底清理（purgedAt / PURGED_HIDDEN）与回收站状态（isTrashed / TRASHED）的加载守卫，防止失效深链误插新记录或在回收站状态下继续保存修改"),
                ChangelogItem("修复", "复制任务（duplicateTask）与复制子任务（duplicateSubtask）放宽闹钟调度触发条件，确保无独立截止日期但含自定义时间提醒或继承父任务截止日期的副本立即可触发闹钟同步")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.3",
            versionCode = 227,
            releaseTime = "2026-12-30 01:15",
            headline = "第二十八轮全链路逻辑优化：任务转笔记焦点/多米诺净空、重复任务新建统计校准、连跑前置锁体验升级、临期里程碑防超期及倒计时牵引即时解绑",
            items = listOf(
                ChangelogItem("修复", "任务转为笔记保存时，自动从「今日焦点（MIT）」队列及快照移除自身与子任务并重算全清达标状态，同时清理指向该任务的「明早第一颗多米诺」绑定；MIT 解析与全清判定统一过滤笔记类型，杜绝残留笔记卡死全清达标"),
                ChangelogItem("修复", "统计页「本周 / 本月 / 年度 / 自定义周期」新建任务数口径排除重复任务打卡生成的负 ID 历史快照记录，避免每日重复任务每次打卡都被重复计为新建任务"),
                ChangelogItem("优化", "专注任务连跑配置页（FocusSprintQueueSheet）接入前置依赖锁态标识，自动跳过锁定项的默认预选并在首项受锁时保持弹窗不丢失勾选；一键 MIT 连跑自动跳过外部锁定项并支持队列内「先前置、后依赖」顺序串联"),
                ChangelogItem("修复", "倒计时「拆解阶段里程碑计划包」针对 0–2 天内临期目标自动压缩排期以确保所有阶段任务截止日不晚于目标日；已过期的非重复倒计时不再生成越期任务或默认钉选目标牵引"),
                ChangelogItem("修复", "开启回收站延迟清理（默认 7 天）时，永久删除倒计时或清空倒计时回收站立即解绑首页目标牵引（pinnedGoalCountdownId）；专注页「切换目标牵引」弹窗同步校验活跃倒计时，消除失效取消按钮残留")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.2",
            versionCode = 226,
            releaseTime = "2026-12-29 05:10",
            headline = "第二十七轮全链路逻辑优化：后台专注绑定与通知保活加固、微启动续接修复、深夜时间盒防倒排、小组件子任务精准直达及任务转笔记状态净空",
            items = listOf(
                ChangelogItem("修复", "在 FocusEngine 中统一封装绑定任务/子任务有效性及前置依赖校验（resolveRunnableBoundTask），全面覆盖下拉快捷磁贴、桌面专注小组件各启动入口及番茄休息结束后的自动/手动续接链路；原绑定任务失效或受锁时按场景拦截或平滑降级为自由专注并给出提示"),
                ChangelogItem("修复", "专注通知栏操作接收器（FocusNotificationActionReceiver）接入 goAsync() 协程保活与超时兜底，防止后台点击通知按钮时写库或结算被系统中断；桌面专注小组件结束/关闭专注改为等待落库完成后再刷新小组件与四象限中枢统计"),
                ChangelogItem("修复", "5 分钟微启动（isMicroStart）进行中满 1 分钟触发「提前完成」时，保留「顺势开启番茄钟」的下一阶段续接建议，与自然倒计时结束体验保持一致"),
                ChangelogItem("修复", "修复日历时间盒「排入空闲」（findNextFreeTimeboxSlot）在深夜 21:00–23:55 已被占满或超过 22:00 时错误回退到已过时间（如 21:00 / 22:00）的问题，优先扫描 23:00–23:55 空档并始终基于当前取整时间向后排程"),
                ChangelogItem("修复", "今日待办桌面小组件中「焦点子任务（MIT）」行主体深链改为直达子任务编辑页（ROUTE_SUBTASK_EDITOR），与条目展示及右侧勾选行为保持一致"),
                ChangelogItem("优化", "任务编辑页编辑已有任务时，将子任务快捷输入框中未点击「+」的草稿文本纳入未保存变更提醒，并在点击「保存」时一并自动创建为子任务"),
                ChangelogItem("修复", "将已有任务切换为「笔记」保存时，自动清空截止时间、重复规则、提醒与完成进度，并同步清理关联的日视图时间盒事件、已完成记录、今日焦点/每周三件事快照及预计番茄、WOOP、前置依赖、拖延计数等任务专属配置")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.1",
            versionCode = 225,
            releaseTime = "2026-12-29 04:05",
            headline = "第二十六轮全链路逻辑优化：搜索联动刷新与归档保护、决策指南前置过滤、专注记录无损编辑、扣屏专注防误触、时间块保留期闭环及 ICS/时光胶囊精准同步",
            items = listOf(
                ChangelogItem("修复", "全局搜索页拦截已归档父任务的子任务快捷勾选并补齐触控热区；从搜索结果跳转编辑任务、子任务、日程、习惯、倒计时或课程后返回，以及勾选子任务触发父任务状态变化时，自动刷新搜索列表"),
                ChangelogItem("优化", "「现在做什么？」决策引擎（pickBestTaskForNow）接入前置依赖过滤，同时排除被前置任务锁定的任务与子任务；当剩余待办均处于前置锁定状态时给出明确解锁提示"),
                ChangelogItem("修复", "批量清除任务截止时间（「移入待定」）时同步清空遗留的重复例外日期（exceptionDatesCsv）；周计划弹窗中将逾期任务推迟到后续日期时同步计入「拖延雷达」推迟次数"),
                ChangelogItem("优化", "专注历史记录编辑弹窗仅在用户确实修改时长时才重算 effectiveSeconds 与开始时间，避免仅改绑任务时截断真实秒数或丢失暂停间隙；编辑弹窗与手动补录弹窗均新增近期已完成任务及子任务关联选项"),
                ChangelogItem("修复", "「扣屏专注（Flip-to-Focus）」在打开专注弹窗/底部表单或存在待确认专注前奏引导时暂停自动触发，防止配置时误开计时；扣屏启动前自动校验已绑定任务/子任务是否失效，失效时自动解绑并提示"),
                ChangelogItem("修复", "任务归档、移入回收站及永久删除路径全面补齐关联时间块日程的闹钟/通知失效清理；开启回收站清除后隐藏保留期（trashPurgeDelayDays > 0）或软删除时保留关联时间块状态，从回收站或保留期找回任务时同步恢复时间块，且清空日程回收站不误删任务时间块"),
                ChangelogItem("修复", "ICS 日历导入支持解析 RFC 5545 STATUS:CANCELLED：带 RECURRENCE-ID 的单次取消仅记入主日程例外日期而不生成幽灵日程，独立已取消日程自动跳过并在导入结果弹窗中展示数量"),
                ChangelogItem("优化", "新增时光胶囊专属深链路由（ROUTE_TIME_CAPSULES），点击「时光胶囊已可拆封」通知后自动切至统计页「复盘画卷 · 月度视图」并展开时光胶囊卡片")
            )
        ),
        AppReleaseNote(
            versionName = "2.7.0",
            versionCode = 224,
            releaseTime = "2026-12-29 03:30",
            headline = "第二十五轮全链路逻辑优化：改期追提醒彻底清理、连跑竞态与前置锁加固、专注目标排除双向对齐及多模块只读/防误操作守卫",
            items = listOf(
                ChangelogItem("修复", "任务、子任务与日程在编辑改期、批量推迟或清除截止时间后，自动取消已排队的 10 分钟持久追提醒/稍后提醒闹钟并撤销状态栏旧通知；清除截止日期（含批量清除与任务/子任务编辑页快捷清除）时同步清理依赖截止时间的相对提醒与截止前每日提醒"),
                ChangelogItem("修复", "专注「连跑下一项」、跳过休息与确认下一阶段新增挂起等待接口供桌面小组件与快捷磁贴等待就绪后再刷新，消除切项瞬间的「已暂停 00:00」错态并立即停止完成铃声；连跑推进前自动跳过已完成、已归档、回收站或受前置任务锁阻塞的队列项并给出提示"),
                ChangelogItem("修复", "首页「批量录入」与倒计时「目标蓝图拆解」生成带截止日期的任务时统一套用用户的默认提醒设置"),
                ChangelogItem("修复", "首页「拖延急救」点击「先做 5 分钟」或「白噪音轻番茄」改为先校验前置任务锁，被拦截时不再提前清零拖延计数或误开全局白噪音"),
                ChangelogItem("修复", "子任务编辑页属性栏、任务编辑页及首页长按菜单的专注/推迟动作统一校验所属父任务为活跃待办（TODO）；日历时间盒操作弹窗区分已归档/回收站关联任务，屏蔽完成与专注并提供一键恢复待办入口"),
                ChangelogItem("优化", "已归档习惯在详情页进入只读暂停态，拦截今日打卡、近 30 天补卡、跳过与冻结操作，并在顶部提供一键「恢复习惯」入口"),
                ChangelogItem("优化", "子任务编辑页「不计目标」纳入草稿态受未保存提示保护，避免放弃编辑时静默写入；专注页与设置页「今日专注目标排除规则」弹窗支持展示、统计与取消已排除的子任务并同步更新数据库标记"),
                ChangelogItem("修复", "系统日历双向同步在回写失败时自动检测远端日程是否已被删除，若远端已不存在则自动解除失效同步关联并保留本地副本，杜绝反复报错刷屏"),
                ChangelogItem("优化", "习惯周矩阵视图点击补卡/取消接入与列表页一致的 Snackbar 撤销保护；课程编辑页切换关联上课时段前检查未保存改动并弹窗确认")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.9",
            versionCode = 223,
            releaseTime = "2026-12-29 02:55",
            headline = "第二十四轮全链路逻辑优化：欢迎回来冷启动同步、任务与专注链路净化、日历空闲推荐实时化、周规划与模板提醒管理完善",
            items = listOf(
                ChangelogItem("修复", "「欢迎回来」弹窗（WelcomeBackSheet）等待任务库首帧数据加载完成后再评估，并实时绑定最新逾期任务数，消除冷启动时逾期数偶发显示为 0 的竞态问题"),
                ChangelogItem("修复", "任务首页长按无截止日期子任务选择「推迟至明天」时正确补设全天标记（isAllDay = true），与任务编辑页保持一致"),
                ChangelogItem("修复", "目标牵引关联标签与倒计时目标蓝图在输入、保存及统计引擎全链路统一剥离前导 # 号，避免手输「#标签」导致匹配失效"),
                ChangelogItem("修复", "「明日第一颗多米诺」自由文本卡片启动专注时传入 null 而非 0L，并在 FocusEngine 统一净化非法绑定任务 ID，避免污染专注记录统计"),
                ChangelogItem("优化", "日历日视图「待排程任务盒」展开查看今日时按分钟自动刷新当前时间推荐空闲时段，并在点击「排入空闲」时即时重算最新时段，杜绝排入已过时间"),
                ChangelogItem("优化", "「每周 2 分钟规划仪式」切换步骤或直接完成时自动提交输入框中未点击添加的周目标草稿，同时候选待办补齐按关联任务 ID 去重"),
                ChangelogItem("优化", "模板编辑器新增已保存的指定时间/每日提醒可视化展示与一键移除，切为「不设截止」时按规则保留独立的指定日期提醒，并将默认收集箱及失效清单 ID 规范化为收集箱"),
                ChangelogItem("修复", "课程编辑页在编辑已有同组关联课程并清空「教师」字段时，正确同步清空至同组其他课节，同时保留新增课节留空不误清的保护")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.8",
            versionCode = 222,
            releaseTime = "2026-12-29 02:25",
            headline = "第二十三轮全链路逻辑优化：摘要去重统计、重复日程拆分闭环、习惯保底撤销与冻结保护、看板/批量创建默认配置对齐及专注体验细节完善",
            items = listOf(
                ChangelogItem("修复", "每日提醒摘要（Daily Digest）在统计「今日待办」时剔除今日已过期的定时任务，避免同一任务在「今日待办」与「已逾期」中被重复计数"),
                ChangelogItem("修复", "编辑单个重复日程实例时自动隐藏重复规则设置并在界面与仓库层强制剥离 recurrenceRule，防止拆出嵌套重复序列；重复日程按范围删除后依据实际结果精准提示并跳过已移入回收站父日程的写回"),
                ChangelogItem("修复", "从归档恢复任务（restoreArchivedTask）同步回滚「本周三件事（Weekly Big 3）」关联状态并重算成就，与取消完成链路保持完全一致"),
                ChangelogItem("优化", "习惯「保底打卡」纳入可撤销链路（UndoSnackbar）并接入里程碑祝贺与礼花震动反馈，习惯串联弹窗按实际打卡结果触发反馈；今日已跳过习惯隐藏保底按钮，详情页与仓库层补齐冻结期间禁止标记跳过保护"),
                ChangelogItem("优化", "看板快捷新建任务完整套用默认清单、默认优先级/四象限与默认提醒偏移；批量新建任务（BatchTaskQuickAddSheet）同步为带截止日期的任务自动写入默认提醒"),
                ChangelogItem("修复", "子任务编辑页右上角菜单点击「开始专注」前先同步草稿前置依赖；长按子任务「推迟至明天」在原无截止日期时正确保持全天语义（isAllDay = true）"),
                ChangelogItem("优化", "常用命名计时器启动改为走统一专注前奏链路（支持静心呼吸前奏并记录计时器名称），不再覆盖全局默认倒计时时长；专注页强力屏蔽状态提示随「休息期间继续屏蔽」开关实时同步")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.7",
            versionCode = 221,
            releaseTime = "2026-12-29 00:55",
            headline = "第二十二轮全链路逻辑优化：四象限口径统一、多星期重复展开补全、系统日历与 ICS 例外同步闭环、仪式提醒去重与智能清单升级",
            items = listOf(
                ChangelogItem("修复", "四象限视图（QuadrantScreen）统一改用 task.effectiveQuadrant() 进行分桶与拖拽判定，同步在倒计时目标蓝图创建任务时显式写入对应象限，消除与编辑页/看板归属不一致的问题"),
                ChangelogItem("修复", "重复规则引擎（RecurrenceEngine.expand）完整支持月度/年度多星期 BYDAY 组合 BYSETPOS（如每月首个/最后一个工作日）及无序号 BYDAY 展开，与详情规则摘要和外部日历日期完全对齐"),
                ChangelogItem("优化", "系统日历双向同步（SystemCalendarSyncManager）补齐 CalendarContract.Events.EXDATE 双向解析与写回；在日视图拖拽/缩放拆分、编辑页拆分保存、单次删除与截断路径上同步写回父重复日程，并在拆分仓库方法中补齐父日程旧闹钟失效"),
                ChangelogItem("修复", "ICS 导入支持识别 RECURRENCE-ID 单次改期覆盖实例（不再被 UID 查重误杀，且不依赖先后顺序自动将原定日期并入主序列例外）；ICS 导出对非全天日程/任务按精确时刻输出 UTC DATE-TIME 格式 EXDATE"),
                ChangelogItem("优化", "晚间收尾提醒（RitualReminderWorker）发送前校验当日复盘记录避免提前复盘后重复推送；时光胶囊拆封提醒拆分为独立定时任务（KIND_CAPSULE，不再强依赖晨晚提醒开关），并对同日到期的多封胶囊进行汇总提醒"),
                ChangelogItem("优化", "智能清单统一筛选口径（排除笔记干扰、规范化去除前导 # 并改为精确标签匹配，与标签重命名/删除联动对齐），补全「有截止日期」选项、已有标签快捷点选、点击编辑及实时命中数展示")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.6",
            versionCode = 220,
            releaseTime = "2026-12-28 23:10",
            headline = "第二十一轮全链路逻辑优化：连跑冲刺跨休息自动推进、防干扰护盾多阶段文案校准、小组件与通知栏动作闭环",
            items = listOf(
                ChangelogItem("修复", "连跑冲刺（Sprint Queue）在休息自然结束、跳过休息、待确认开启下一轮及后台冷启动恢复休息后自动推进至队列下一项并更新绑定任务，不再重复上一项已跑任务；完成通知、桌面专注小组件与系统快捷磁贴同步支持「连跑下一项」动作"),
                ChangelogItem("修复", "专注防干扰全屏拦截页（FocusBlockedActivity）与悬浮护盾（FocusOverlayShield）改为按当前阶段及「休息仍防干扰」设置动态展示解除提示，并在休息、正计时与心流顺延阶段准确展示放松提示或实时累计专注的预计拾光豆"),
                ChangelogItem("修复", "桌面小组件撤销任务完成（restoreTaskSnapshotForUndo）与任务编辑页直接切换完成状态保存（saveTask）同步更新/回滚「本周三件事（Weekly Big 3）」关联项及今日焦点 MIT 完成快照"),
                ChangelogItem("修复", "四合一总览小组件（QuadHubWidgetProvider）纳入今日焦点 MIT 关联任务（含子任务所属父任务），与「今日任务」小组件今日待办计数口径完全一致"),
                ChangelogItem("优化", "桌面「专注控制」小组件点击「⚡ 先做5分」时保留当前已绑定任务并补齐前置任务依赖锁校验，倒计时启动动作（ACTION_FOCUS_START_COUNTDOWN）改为读取专用的 focusCountdownMinutes 偏好时长"),
                ChangelogItem("修复", "通知栏习惯「一键打卡」先执行 checkInHabit 并依据返回结果决定是否触发完成震动，处于假期冻结期时给出轻提示；子任务通知「标记完成」补齐父任务未完成状态校验，避免误改已移入回收站或归档父任务下的子任务")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.5",
            versionCode = 219,
            releaseTime = "2026-12-28 21:50",
            headline = "第二十轮全链路逻辑优化：隐藏保留期任务防泄漏、习惯跳过态串联对齐、定时顺延保时刻、蓝图批处理与契约/胶囊/周主线细节闭环",
            items = listOf(
                ChangelogItem("修复", "任务完成状态切换（toggleTaskCompletionInternal）入口拦截 PURGED_HIDDEN 任务防止误复活；同步在日历全局搜索、专注目标排除规则与今日焦点 MIT 选择器中过滤隐藏保留期任务（排除规则同步过滤已归档任务）"),
                ChangelogItem("修复", "习惯串联连打条（HabitStackRoutineBar）与串联连打流（HabitStackingFlowSheet）排除当日已跳过（isTodaySkipped）的习惯，确保主动跳过后仍可正常通关并领取 +5 拾光豆"),
                ChangelogItem("优化", "新增保留原时刻与全天属性的通用改期接口 batchRescheduleTasksPreservingTime，任务长按顺延、逾期减负、晚间收尾、周计划排期、首页与详情页拖延急救及久别回归等 8 处顺延/改期入口均完整保留定时任务原本的具体钟点"),
                ChangelogItem("优化", "倒计时里程碑蓝图计划包（GoalBlueprintSheet）改用 batchCreateTasks 与 setTaskEstimatedPomodorosBatch 单事务批处理落库，消除逐条写库带来的多次闹钟重排与小组件刷新"),
                ChangelogItem("修复", "时光胶囊写信弹窗改用自动标题追踪机制，修复二次切换拆封日期芯片时自动标题失效的问题，同时避免误覆盖用户手动输入的自定义标题"),
                ChangelogItem("修复", "自律契约（DisciplineContract）归档时持久化实际点亮天数 completedLitDays，已履约纪念墙展示并重新分享纪念书时保留真实点亮成绩"),
                ChangelogItem("优化", "周计划弹窗（WeeklyPlanningSheet）点击保存或进入下一步时自动吸纳未点「添加」的输入文本，并打通本周 3 大主线 linkedTaskId 与关联任务完成状态的双向联动")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.4",
            versionCode = 218,
            releaseTime = "2026-12-28 20:45",
            headline = "第十九轮全链路逻辑优化：专注中断与押注结算对齐、后台休息恢复、小组件跳过态与跨月护盾/ICS/日历同步完善",
            items = listOf(
                ChangelogItem("修复", "专注页改为从实时状态流派生去抖的 canRecordStop 标志，修复无押注倒计时 1 秒误显「结束并记录」以及正计时始终只显示「结束」的文案失真问题"),
                ChangelogItem("修复", "专注中途切换任务（archiveCurrentSessionBeforeSwitch）与提前结束（finishEarly）统一完成/中断判定规则，防止中断番茄钟或带押注倒计时被误记为已完成；同步在任务切换弹窗与冷静放弃弹窗（FocusCalmAbortDialog）补齐押注扣没风险提示及倒计时标题区分"),
                ChangelogItem("修复", "短休息/长休息在后台进程被回收期间自然到期后，冷启动恢复为休息结束待确认状态并完整保留番茄计数、绑定任务与冲刺队列上下文"),
                ChangelogItem("修复", "从本地备份恢复已删已完成记录时兼容负数子任务 MIT ID 的完成态判定并纳入重复子任务完成记录，防止误判今日三件大事已清零或遗漏前置依赖记录"),
                ChangelogItem("修复", "重复父任务完成推进时将同步推进或完结的重复子任务一并纳入下游解锁检测，补齐「🔓 已解锁」提示"),
                ChangelogItem("优化", "桌面「今日习惯」小组件完整支持今日跳过（isTodaySkipped）状态，将其归入已处理分组、从「仅看未打卡」筛选中排除并展示跳过标识与文案"),
                ChangelogItem("修复", "「昨日漏卡」提示在今日非打卡休息日或今日已跳过后自动隐藏，不再干扰休息日与主动跳过场景"),
                ChangelogItem("修复", "自律连胜保护盾在每月 1 号挽回上月末尾（昨日）连胜时改按昨日所属月份剩余额度校验，消除跨月免费白嫖与绕过月度上限的口径漏洞"),
                ChangelogItem("优化", "ICS 日历导入支持 RFC 5545 标准 DURATION 属性推算全天与定时日程结束时间，ICS 导出对 LUNAR: 农历规则前缀改为忽略首尾空白与大小写判断"),
                ChangelogItem("优化", "日历日视图拖拽/缩放拆分重复日程及任务首页、任务编辑页、日视图三处快捷时间盒排程保存后补齐系统日历写回同步（writeBackIfEnabled）")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.3",
            versionCode = 217,
            releaseTime = "2026-12-28 18:15",
            headline = "第十八轮全链路逻辑优化：子任务 MIT 联动与小组件勾选、重复任务跳过重置、NLP 标题防污染、习惯提醒与时间校准精度升级",
            items = listOf(
                ChangelogItem("修复", "完成、移入回收站或永久删除父任务时同步更新其下今日 MIT 子任务的完成快照，撤销完成时同步清除对应子任务快照，确保今日要事进度与全清状态准确"),
                ChangelogItem("修复", "跳过或删除当前重复任务单次实例（scope=0）推进到下一次时，同步将任务 progress 与非重复子任务的完成态/进度归零并刷新提醒"),
                ChangelogItem("修复", "批量速添自然语言解析改用隐含时段标记处理「明早 / 明晚 / 今晚」，未跟具体钟点时不再向任务标题残留「上午 / 晚上」字样"),
                ChangelogItem("修复", "无截止时间模板保存（saveTemplate）保留合法的自定义日期时间提醒（OFFSET_CUSTOM_DATETIME），与模板套用和由任务另存为模板保持一致"),
                ChangelogItem("优化", "桌面「今日任务」小组件中由子任务 MIT 驱动的行改为勾选对应子任务并支持 6.5 秒快捷撤销（含重复子任务完成记录回滚），避免误勾直接完结整个父任务"),
                ChangelogItem("修复", "习惯提醒调度在今日已跳过（isTodaySkipped）时跳过当日剩余时段，并在存在超过 30 天的有限期冻结时自动跨过冻结期定位解冻后的首个提醒，避免提醒链断裂"),
                ChangelogItem("修复", "数值型习惯额外加一（incrementNumericHabitExtra）补齐冻结期拦截与目标周期达标自动推进校验"),
                ChangelogItem("修复", "时间感校准统计（computeTimeCalibrationStats）按重复任务实际完成次数乘以单次预估番茄数，消除重复任务累计实际投入与单次预估错配带来的偏差"),
                ChangelogItem("修复", "自律契约进度（evaluateContractProgress）对未来日期在 dayStatuses 中同步屏蔽点亮状态，确保日历点亮视图与 litDaysCount 口径一致"),
                ChangelogItem("修复", "重复规则解析（RecurrenceEngine）放行 BYSETPOS 的 -5..-1 负序值，并补齐每月第 N/倒数第 N 个星期几及负序号的中文可读摘要"),
                ChangelogItem("修复", "永久删除、清空回收站或到期清理倒数日时自动清理悬空的目标牵引绑定（pinnedGoalCountdownId），避免失效倒数日残留")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.2",
            versionCode = 216,
            releaseTime = "2026-12-28 04:40",
            headline = "第十七轮全链路逻辑优化：单次农历倒数日精准解析、系统日历农历拉取保护、专注护盾自动消隐与子任务/搜索健壮性完善",
            items = listOf(
                ChangelogItem("修复", "单次农历倒数日（isLunar && !repeatYearly）在新建或修改农历月/日时自动按所选农历重新定位最近公历日期，同时对未修改的历史单次农历记录保留原有锚点日期与闰月显示"),
                ChangelogItem("修复", "系统日历双向拉取同步时检测到本地事件为农历重复规则（LUNAR:），保留本地起止时间、全天标记与农历重复规则，避免远端公历时间覆盖本地农历日程"),
                ChangelogItem("优化", "专注防干扰护盾补齐自动取消与消隐闭环：回到拾程、桌面或白名单应用以及息屏时立即取消 160ms 悬浮层兜底并关闭护盾，同时排除通知栏/输入法等瞬态系统窗口防止绕过"),
                ChangelogItem("修复", "晚间收心复盘（MotivationEngine）与专注历史时间线/标签筛选（FocusHistoryEngine）补齐 60 秒有效专注门槛（EFFECTIVE_FOCUS_MIN_SECONDS），对齐全应用统计口径"),
                ChangelogItem("修复", "ICS 日历导入去重仅统计有效日程的 UID，排除已移入回收站或待清理的历史记录，确保误删后的 ICS 日程可重新导入"),
                ChangelogItem("修复", "复制任务与复制子任务时将副本子任务 progress 重置为 0 并刷新时间戳，避免新副本残留旧进度百分比"),
                ChangelogItem("优化", "子任务更新（updateSubtask）补齐标签规范化、缺失标签自动注册到标签表以及四象限与优先级双向归一化，与主任务保存逻辑完全一致"),
                ChangelogItem("修复", "拆分重复日程单次实例时清空 systemCalendarId/lastSyncedAt 并校验 endTime ≥ startTime；日程/课程/倒数日/习惯编辑器的回收站及课程「保存并继续添加」按钮补齐防连点与保存态保护"),
                ChangelogItem("优化", "全局子任务搜索在 SQL 层联表排除已归档/回收站/待清理父任务后再应用 LIMIT 100，并新增子任务标签（tagsCsv）关键字匹配")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.1",
            versionCode = 215,
            releaseTime = "2026-12-28 03:55",
            headline = "第十六轮全链路逻辑优化：成就与全周期专注口径闭环、小组件定时逾期识别、模板数据规范化及交互防连点",
            items = listOf(
                ChangelogItem("修复", "成就系统每日活动索引与徽章计算（AchievementEngine）补齐 60 秒有效专注门槛过滤，防止不足 1 分钟的记录累计番茄数、活跃日或解锁成就"),
                ChangelogItem("修复", "年度报告、周专注趋势、日/周/月/年周期快照、目标牵引卡、周报复盘信及专注页近 7 天柱状图全部补齐 EFFECTIVE_FOCUS_MIN_SECONDS 过滤，黄金时段复用统一常量"),
                ChangelogItem("优化", "桌面「今日任务」与「今日议程」小组件统一改用 TaskScheduleEngine.isTaskOverdue，精准识别今天已过时间点的定时任务并高亮/置顶显示"),
                ChangelogItem("修复", "今日 MIT 子任务解析改用 sub.effectivePriority() 读取真实优先级，避免仅设四象限的子任务错误回退到父任务优先级"),
                ChangelogItem("修复", "任务模板保存与套用补齐四象限/优先级双向归一化、自动注册新标签到标签表，并在无截止时间模板套用时跳过依赖截止时间的无效提醒"),
                ChangelogItem("优化", "专注记录编辑抽屉改为显式 1–600 分钟合法范围校验并补齐保存/删除防连点保护与加减步进器 48dp 触控热区；模板列表「套用」按钮补齐防连点禁用")
            )
        ),
        AppReleaseNote(
            versionName = "2.6.0",
            versionCode = 214,
            releaseTime = "2026-12-28 03:30",
            headline = "第十五轮全链路逻辑优化：专注与逾期统计口径全面对齐、子任务番茄归并、农历进度环精度修正与通知/防连点完善",
            items = listOf(
                ChangelogItem("修复", "每日专注目标统计（FocusGoalFilter.computeDayGoalBreakdown）与自律连胜计算（MotivationEngine.computeDisciplineStreak）补齐 60 秒有效专注门槛过滤，避免不足 1 分钟的记录计入目标时长、专注小组件或连胜"),
                ChangelogItem("优化", "「此刻做什么」推荐、任务首页逾期列表（含逾期减压与周计划）及智能清单逾期筛选统一改用 TaskScheduleEngine.isTaskOverdue，补全今日已过时间点的定时任务并在任务页按分钟自动刷新"),
                ChangelogItem("修复", "任务首页卡片已完成番茄数自动解码并归并子任务专注记录，确保子任务番茄计入父任务 🍅 进度"),
                ChangelogItem("优化", "时光胶囊拆封提醒按胶囊 ID 持久化去重且仅在通知实际送达后标记，避免未拆封前每天早晚重复推送"),
                ChangelogItem("修复", "农历年度重复倒数日改按相邻两年农历真实间隔天数（354/355 或含闰月 383/384 天）计算进度环分母，修正公历 365/366 天带来的比例偏差"),
                ChangelogItem("修复", "手动补录专注弹窗、任务模板编辑器与专注杂念便签弹窗补齐提交中禁用与防连点保护，防止快速双击产生重复写入"),
                ChangelogItem("优化", "统一将任务页、统计页、今日已做时间线、成长段位与奖励钱包中的 60 秒专注门槛常量切换为 FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.9",
            versionCode = 213,
            releaseTime = "2026-12-27 05:35",
            headline = "第十四轮全链路逻辑优化：课程分组与重复子任务凭证修复、农历日历回写保护、口径统一及全应用 48dp 无障碍热区补齐",
            items = listOf(
                ChangelogItem("修复", "修复课程分组键前缀误写（\"grp:\" → \"grp_\"），确保课程组统一编辑与移入回收站精准匹配真实分组键"),
                ChangelogItem("修复", "重复父任务推进时为带独立重复规则的子任务补写完成记录，避免依赖该重复子任务的任务当日仍保持锁定"),
                ChangelogItem("修复", "系统日历回写检测到本地事件采用农历重复规则（LUNAR:）时保留远端既有 RRULE/时长字段，避免清空系统日历重复规则"),
                ChangelogItem("优化", "通知栏快捷完成改为透传并返回锁定/推进提示文案，且在竞态拦截时自动重新同步提醒调度（同时保持提前取消旧闹钟以保护重复任务新周期提醒）"),
                ChangelogItem("修复", "重复规则 BYDAY 序号增加 -5..5 且非 0 范围校验，拒绝 0MO/6MO 等无效规则；ICS 导入将空白 RRULE 归一化为 null"),
                ChangelogItem("修复", "时间感校准统计（TimeCalibrationStats）解码负数重复任务完成记录并按父任务 ID 去重，正确纳入已推进重复任务的预估与实际番茄对比"),
                ChangelogItem("优化", "统一将小组件排序、MIT/多米诺/晨间启动/周计划候选、专注冲刺队列、全局搜索与日历搜索徽标/强调色以及 CSV 导出中的优先级读取切换为 effectivePriority()"),
                ChangelogItem("优化", "统一专注有效时长与日期边界口径：单日时间线、标签汇总、桌面专注小组件今日番茄数均按 EFFECTIVE_FOCUS_MIN_SECONDS 过滤并限定今日上下界，习惯统计 totalCheckIns 排除未来日期打卡"),
                ChangelogItem("优化", "每日简报与回归欢迎的逾期计数统一复用 TaskScheduleEngine.isTaskOverdue，补全今日已过时间点的非全天任务"),
                ChangelogItem("修复", "习惯、课程与倒计时编辑器补齐 isSaving 防连点保护并禁用保存中按钮，防止快速连点产生重复记录；FocusEngine 缓存番茄时长避免休息阶段停止重置时闪现休息时长"),
                ChangelogItem("优化", "全面移除任务、四象限、看板、日历、专注、习惯、课表、倒计时、统计与设置等页面中 IconButton 小于 48.dp 的尺寸覆盖，保持视觉图标大小不变并恢复完整无障碍触控热区")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.8",
            versionCode = 212,
            releaseTime = "2026-12-27 05:10",
            headline = "第十三轮全链路逻辑优化：小组件与奖励状态准确性、重复规则严格校验、批量创建与异步专注起步优化",
            items = listOf(
                ChangelogItem("修复", "小组件列表任务显示改用 effectivePriority()，并补齐明日重复日程预览的例外日期过滤"),
                ChangelogItem("修复", "奖励钱包读取改为每次直接等待最新流值（rewardWalletFlow.first()），避免使用过期快照"),
                ChangelogItem("修复", "日程编辑器调整拆分重复实例转为忙碌时段的处理顺序，并补齐跨天时长截断提示；拆分重复日程时增加例外日期上限校验"),
                ChangelogItem("优化", "FocusHistoryEngine 月度热力图补齐 60 秒有效时长过滤，时间范围格式化统一复用 DateTimeUtil"),
                ChangelogItem("修复", "子任务编辑器增加 isSaving 防连点保护；小组件快捷勾选任务增加非笔记校验，并与快捷磁贴统一使用 startPomodoroAndWait 与 onStarted 回调"),
                ChangelogItem("优化", "RecurrenceEngine 支持大小写不敏感 RRULE: 前缀、拒绝冲突的 BYDAY 序号，并在 truncateUntil 结果为空时返回空串"),
                ChangelogItem("优化", "批量速添任务改用 batchCreateTasks 与 setTaskEstimatedPomodorosBatch 事务批处理；CountdownEngine 年度进度按闰年实际天数计算"),
                ChangelogItem("优化", "TaskScheduleEngine 改用 DateTimeUtil 替代 Calendar.getInstance() 并规范到期排序常量命名；移除使用引导横幅关闭按钮过小的尺寸限制")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.7",
            versionCode = 211,
            releaseTime = "2026-12-27",
            headline = "第十二轮逻辑优化（版本补录）",
            items = listOf(
                ChangelogItem("优化", "历史全链路逻辑优化轮次补录（原会话明细已压缩，仅补齐版本号序列以与实际迭代次数保持一致）")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.6",
            versionCode = 210,
            releaseTime = "2026-12-27",
            headline = "第十一轮逻辑优化（版本补录）",
            items = listOf(
                ChangelogItem("优化", "历史全链路逻辑优化轮次补录（原会话明细已压缩，仅补齐版本号序列以与实际迭代次数保持一致）")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.5",
            versionCode = 209,
            releaseTime = "2026-12-27",
            headline = "第十轮逻辑优化（版本补录）",
            items = listOf(
                ChangelogItem("优化", "历史全链路逻辑优化轮次补录（原会话明细已压缩，仅补齐版本号序列以与实际迭代次数保持一致）")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.4",
            versionCode = 208,
            releaseTime = "2026-12-27",
            headline = "第九轮合并优化（1–18 项，版本补录）",
            items = listOf(
                ChangelogItem("优化", "历史 1–18 项合并优化轮次补录（原会话明细已压缩，仅补齐版本号序列以与实际迭代次数保持一致）")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.3",
            versionCode = 207,
            releaseTime = "2026-12-27 01:30",
            headline = "第八轮全链路逻辑优化：核心引擎零分配与缓存、专注低耗原生计时通知、主线程 I/O 全面异步化及列表/搜索精准减负",
            items = listOf(
                ChangelogItem("优化", "DateYmd/TimeHm 解析改为纯字符零分配解析并复用单次 Calendar 格式化；重复日程引擎支持 maxResults 提前终止与 O(1) 第 N 周几定位；农历与老黄历引入 LRU 缓存、节气年度缓存及前缀和 O(1) 换算"),
                ChangelogItem("优化", "统计与成就页在后台共享单次 DailyActivityIndex，消除周期切换重复构建与全量历史扫描；习惯、任务排期、前置依赖、成长体系与复盘引擎改用 epochDay 整数数组、单遍窗口过滤与静态排序比较器"),
                ChangelogItem("优化", "专注前台通知改用系统原生 Chronometer 计时并缓存 PendingIntent/通道状态，彻底消除每秒通知 IPC 刷新；白噪音合成器改用 2D 旋转振荡器与 Padé 快速双曲正切进一步降低音频线程耗电；分享卡片与屏蔽罩缓存楷体字体并自动回收清理旧图"),
                ChangelogItem("优化", "闹钟调度取消时同步清理签名缓存并预解析课程周次位掩码；每日日报与晚间仪式按开关门控查库，跳过习惯全史重算；习惯通知操作改用无碰撞分区请求码并预解析冻结区间；快捷磁贴缓存图标并按状态差分刷新"),
                ChangelogItem("优化", "本地备份列表、崩溃报告读写、权限快照查询及语音附件录制/播放全部移出主线程至 Dispatchers.IO，增加防重入守卫与离页未保存孤立录音自动清理"),
                ChangelogItem("优化", "日历搜索先用非日期关键词预筛跳过无效重复展开并缓存高亮与时间文本；全局搜索改为仅在提交/点选历史或结果时记录搜索历史，避免输入中间态污染；首页、习惯、课表、看板、倒计时与专注近 7 日图表均改为按可见性门控、预分组与单遍桶统计")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.2",
            versionCode = 206,
            releaseTime = "2026-12-26 23:50",
            headline = "第七轮全链路逻辑优化：小组件单次查库缓存与闹钟门控、音频DSP降耗、系统日历精准差分及高频计算零分配",
            items = listOf(
                ChangelogItem("优化", "桌面可滚动列表小组件（今日任务/议程/习惯/课程）引入短 TTL 一次性消费缓存，消除刷新后 RemoteViewsFactory 二次全表查库与重复构建，并移除内部 Calendar.getInstance() 分配"),
                ChangelogItem("优化", "专注白噪音合成器预计算和弦频率表、采用递推乘法衰减包络与精确三角恒等式谐波及分支索引回绕，显著降低 44.1kHz 音频线程 CPU 与电量占用"),
                ChangelogItem("优化", "系统日历同步在更新前比对实际同步字段避免无变更重复写库与虚增计数，仅在导入/更新时触发全量闹钟重建，全天日期 UTC 换算改用零分配 epochDay 计算"),
                ChangelogItem("优化", "WidgetMidnightScheduler 按实际活跃小组件门控午夜与课程上下课精确闹钟，无对应小组件时跳过查库并自动取消闹钟，并补齐 onDisabled 清理逻辑"),
                ChangelogItem("优化", "回收站清空、永久删除与批量任务/习惯操作精准区分是否影响提醒，避免无意义全量闹钟重建；批量永久删除改用分块批量清理关联时间块，批量移动跳过冗余分组全表扫描"),
                ChangelogItem("优化", "月视图 Canvas 绘制将 nativeCanvas 与徽标宽度预缓存提升至循环外；日历课程范围展开预解析节次时间、学期周一与按星期分桶周次位掩码；习惯统计改用 epochDay 整数索引消除逐日字符串分配"),
                ChangelogItem("优化", "自律连胜计算改用 epochDay 集合与原生 LongArray 排序消除 ISO 字符串往返转换；每日负载评估合并为单遍日程展开消除重复 RRULE/农历计算"),
                ChangelogItem("优化", "ICS 日历导入时间解析替换为纯数字切片解析，彻底消除批量导入中每条日程的 SimpleDateFormat 实例化开销")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.1",
            versionCode = 205,
            releaseTime = "2026-12-26 23:10",
            headline = "第六轮全链路逻辑优化：专注节能与通道幂等、热路径正则/时间零分配及仓储/闹钟事务批处理",
            items = listOf(
                ChangelogItem("优化", "NotificationChannels.ensureAll 增加进程级原子初始化守卫，消除专注期间每秒重复构建 12 个通知通道及跨进程注册开销"),
                ChangelogItem("优化", "FocusEngine 与专注屏蔽无障碍服务按相关偏好切片去重订阅，专注计时循环对齐整秒边界减少约 75% 协程唤醒，熄屏及无障碍已连接时自动降频 UsageStats 轮询"),
                ChangelogItem("优化", "翻转专注重力/加速度传感器采样率由 SENSOR_DELAY_GAME 降至 SENSOR_DELAY_NORMAL（并适配低通滤波系数），大幅降低静置期间传感器功耗"),
                ChangelogItem("优化", "ShichengViewModel.goalTractionInfo 未置顶目标倒计时时立即短路返回，并对 subtasksById 按列表引用缓存复用"),
                ChangelogItem("优化", "将重复规则、日历搜索、批量自然语言解析、附件命名及自定义提醒中的热路径 Regex 提升为静态常量，自定义日程提醒改为单次解析；DateTimeUtil 改用线程局部 Calendar 格式化消除 SimpleDateFormat 重复分配"),
                ChangelogItem("优化", "toggleTaskCompletionInternal 取消完成时跳过前置依赖解析；batchCompleteTasks 无依赖时按目标 ID 分片查询，多轮解锁仅在子任务实际变动时重载子任务表"),
                ChangelogItem("优化", "课程联动编辑与分组共享更新补齐提醒字段差异比对；purgeExpiredHiddenItems 合并为单事务批量 SQL 删除并改用无闹钟重建回调"),
                ChangelogItem("优化", "ReminderScheduler.rebuildAllAlarms 将闹钟表的批量删除与写入合并为单次 Room 事务提交，减少逐行落盘次数")
            )
        ),
        AppReleaseNote(
            versionName = "2.5.0",
            versionCode = 204,
            releaseTime = "2026-12-20 06:52",
            headline = "第五轮全链路逻辑优化：成就索引复用、备份导入解耦与流式编码、多端提醒差分及偏好解析缓存",
            items = listOf(
                ChangelogItem("优化", "AchievementEngine 支持复用预构建 DailyActivityIndex，evaluateAndLockAchievements 单次扫描同时供统计快照与解锁评估使用，消除双倍全量历史扫描"),
                ChangelogItem("优化", "备份导入将附件 Base64 解码与写盘移出数据库写事务并提前缓存规范目录路径（失败时自动回滚清理新建文件），同时先写 completedTaskRecords 跳过重复 upsert"),
                ChangelogItem("优化", "备份导出附件改用 Base64OutputStream 分块流式编码，降低大附件一次性 readBytes 带来的内存峰值"),
                ChangelogItem("优化", "updateSubtask 改为仅在勾选完成时读取并解析前置依赖图，并对提醒相关字段做差异比对，非提醒变更改用无闹钟重建回调"),
                ChangelogItem("优化", "saveEvent、saveHabit、saveCountdown、saveCourse、duplicateTask 与 duplicateSubtask 补齐提醒字段差异比对，编辑非提醒属性不再无条件重建系统闹钟与习惯 Worker"),
                ChangelogItem("优化", "PreferencesRepository 对枚举、设置分区顺序/展开集合、成就奖励 JSON 与高频 CSV/集合字段增加基于原始值的轻量缓存，减少轻量 UI 键变动时的重复解析"),
                ChangelogItem("优化", "renameTag / deleteTag 解析 CSV 前增加子串预筛短路；deleteTaskPermanently 将关联时间块清理并入同一事务并引入 deleteEventsByIds 批量 SQL 删除")
            )
        ),
        AppReleaseNote(
            versionName = "2.4.9",
            versionCode = 203,
            releaseTime = "2026-12-20 06:42",
            headline = "第四轮全链路逻辑优化：仪式提醒差分调度、任务保存智能差分、批量查询与索引缓存复用",
            items = listOf(
                ChangelogItem("优化", "仪式提醒调度引入内存签名差分与首次校准守卫，设置页与晚间收尾弹窗改按类型调用 syncKind，避免修改单一开关或时间时重排其余未变更任务"),
                ChangelogItem("优化", "全局搜索补查父任务改用分批 IN 查询消除 N+1，通知中心批量已读/删除改用分片 SQL 批量操作，模板创建任务改用 getListById 主键直查清单"),
                ChangelogItem("优化", "saveTask 复用单次标签快照消除 N+1 查询，仅在提醒列表实际变化时重建提醒记录，且仅当标题、时间、状态、类型、重复规则、例外日期或提醒变更时才重建系统闹钟"),
                ChangelogItem("优化", "专注记录增改删、手动补录专注、习惯跳过与任务存为模板等不影响提醒的变更统一改用无闹钟重建回调"),
                ChangelogItem("优化", "updateSubtask 在未触发周期推进时复用并原地修补前置依赖快照，省去写入后的第二次三表全扫"),
                ChangelogItem("优化", "ViewModel 前置依赖校验按列表引用缓存 tasksById、subtasksById 与 completedRecordIds，避免每次点击重复分配索引映射"),
                ChangelogItem("优化", "专注页与全屏专注层复用 subtasksById 与 subtasksByTask 实现 O(1) 查找，通知中心复用 unreadCount 并在稳态下复用 visibleNotifications 过滤结果"),
                ChangelogItem("优化", "将日历页预计番茄数、全屏专注页 WOOP 计划及任务编辑页拖延计数 JSON 解析提升至外层缓存复用")
            )
        ),
        AppReleaseNote(
            versionName = "2.4.8",
            versionCode = 202,
            releaseTime = "2026-12-20 06:30",
            headline = "第三轮全链路逻辑优化：习惯提醒差分调度、批量 SQL 查询、无闹钟回调与界面缓存复用",
            items = listOf(
                ChangelogItem("优化", "习惯提醒 WorkManager 调度引入内存签名差分比对与首次全量校准守卫，跳过未变更习惯的重复入队/取消并自动清理已删除习惯的孤儿任务"),
                ChangelogItem("优化", "新增任务/子任务/附件分批 IN 查询（每批 500 项）及回收站/可清理已完成任务 ID 专属 SQL 查询，消除批量改期、延期、移入清单、删除、回收站恢复、排序与过期清理中的 N+1 逐条查询，并避免批量创建重复读取标签表"),
                ChangelogItem("优化", "批量/单个更新象限、进度未满 100%、移入清单、新增子任务、习惯打卡/撤销/额外累加等不影响提醒的变更统一改用无闹钟重建回调，进一步减少系统闹钟与 WorkManager 无效抖动"),
                ChangelogItem("优化", "新增 addSubtasksBatch 单事务批量创建子任务接口，新建任务页保存时批量写入待办子任务并复用已构建的 allSubtasksById 映射"),
                ChangelogItem("优化", "桌面小组件习惯打卡反馈优先仅查询目标习惯及其日志与冻结记录，仅在未打卡且未冻结时按当日日期单天查询习惯日志，告别全表扫描 habit_logs"),
                ChangelogItem("优化", "从本地备份补录已完成任务记录时改为内存收集后单事务批量写入，降低磁盘事务提交次数"),
                ChangelogItem("优化", "任务首页缓存标签解析并复用 estimatedPomosMap，任务卡片缓存显示标签，习惯页复用 habitStatsById 冻结状态，日历页合并 eventsByDate 与 overviewEventsByDate 为单次遍历")
            )
        ),
        AppReleaseNote(
            versionName = "2.4.7",
            versionCode = 201,
            releaseTime = "2026-12-20 06:20",
            headline = "第二轮全链路逻辑优化：共享小组件快照、精准查询、事务批处理、原子备份与依赖缓存",
            items = listOf(
                ChangelogItem("优化", "清单/分组/标签/看板/模板/附件/忙碌时段/置顶与命名计时器等不影响提醒的变更统一改用无闹钟重建回调，减少系统闹钟无谓刷新"),
                ChangelogItem("优化", "桌面小组件刷新引入按需懒加载的共享数据快照，一次全量刷新及多实例渲染每张数据表最多查询一次"),
                ChangelogItem("优化", "系统日历同步改为预加载本地映射与单事务批量写入，并在双向回写时复用快照且跳过刚被远端覆盖的记录"),
                ChangelogItem("优化", "本地自动备份与导入/升级前快照改为临时文件写完后原子替换以防半截损坏，并为备份列表增加基于路径与文件信息的元数据缓存"),
                ChangelogItem("优化", "统计页复用后台计算的累计完成数，并将「拾光复盘日记墙」改为展开后在后台线程聚合、搜索时仅做内存过滤"),
                ChangelogItem("优化", "犒劳商店自定义项增删与周焦点三件事勾选全部改用原子化 DataStore 事务写入，消除并发状态覆盖风险"),
                ChangelogItem("优化", "新增删除清单计数与各模块回收站专属 SQL 查询，提醒校验改按主键直查子任务，隐藏清理项删除合并为分表批量事务"),
                ChangelogItem("优化", "任务完成解锁检测复用已加载的前置依赖快照，ViewModel 缓存前置关系解析结果，编辑页统一提升任务/子任务/依赖映射避免逐行重复解析"),
                ChangelogItem("优化", "成就锁定与祝贺通知合并为单次事务写入，并移除无调用的旧版死代码方法")
            )
        ),
        AppReleaseNote(
            versionName = "2.4.6",
            versionCode = 200,
            releaseTime = "2026-12-20 06:00",
            headline = "全链路逻辑与性能优化：批处理事务、原子写入、差异化闹钟调度与统计去重",
            items = listOf(
                ChangelogItem("优化", "批处理任务完成、延期明天、一键批量创建与永久删除/清空回收站统一复用单次快照、批量事务与集中后置回调，避免循环读写数据库与重复评估成就"),
                ChangelogItem("优化", "任务时间盒查询改为 SQL 精准过滤，并仅在影响提醒的字段变更时触发闹钟重建；置顶、看板列切换与手动排序不再无谓重建系统闹钟"),
                ChangelogItem("优化", "「不做什么」守戒契约与「时光胶囊」全部改为原子化 DataStore 事务写入，并保留超过 180 条时的历史守成归档统计，避免并发快照互相覆盖"),
                ChangelogItem("优化", "习惯统计引擎预解析重复周期与冻结区间，习惯页统一共享一份 habitStatsById 计算结果，消除多处重复遍历与未缓存计算"),
                ChangelogItem("优化", "任务首页复用预计番茄数解析结果及任务/子任务索引映射，并拆分今日汇总的已完成与待办切片，降低编辑待办时的无效重算"),
                ChangelogItem("优化", "闹钟调度引入签名差分比对，仅取消过期/变更的主闹钟并仅注册新增/变更项，减少系统 AlarmManager 无效抖动")
            )
        ),
        AppReleaseNote(
            versionName = "2.4.5",
            versionCode = 199,
            releaseTime = "2026-12-20 05:36",
            headline = "第六轮深度排查修复：滑动手势实时同步、奖励防重复领取、推迟全天标记、标签统计与专注编辑补全",
            items = listOf(
                ChangelogItem("修复", "修复任务列表、展开子任务、详情页子任务与通知中心共 6 处滑动手势捕获过期状态的问题，确保修改手势设置后即时生效且不再用旧快照覆盖最新编辑或已读状态"),
                ChangelogItem("修复", "将自律契约达标归档与发放 50 拾光豆合并为单次原子事务并增加按钮防连点保护，同时修正周挑战重复点击时误弹领取提示的问题"),
                ChangelogItem("修复", "收集箱闪电整理清零奖励改为每日仅发放一次（幂等去重），并为完成按钮增加防连点保护"),
                ChangelogItem("修复", "修复滑动「推迟明天」与「今日负荷一键减负」未正确处理全天标记的问题：无日期任务/子任务顺延至明天时设为全天，已有具体时间的任务保留原时刻顺延至次日"),
                ChangelogItem("修复", "修复「标签管理」页任务计数未过滤回收站、已归档与隐藏清理任务的问题，并区分展示待办与已完成数量"),
                ChangelogItem("修复", "优化「编辑专注记录」弹窗的关联任务栏：固定保留原关联任务不受 24 条上限截断，并支持显示与重选原关联子任务及已删除任务的快照标题")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.9",
            versionCode = 193,
            releaseTime = "2026-12-16 02:00",
            headline = "第二轮全量体检修复：应用锁安全加固、提醒零碰撞、ICS 与备份无损兼容及专注/日程细节修复",
            items = listOf(
                ChangelogItem("修复", "修复 Android 7–10（API 24–29）启用或解锁应用锁时因生物识别认证组合不兼容导致的闪退与不可用问题"),
                ChangelogItem("修复", "加固应用锁隐私保护：开启应用锁期间始终保持防截屏/防后台明文缩略图标记，且外部文本分享需完成解锁后才写入收集箱"),
                ChangelogItem("修复", "彻底消除提醒通知「忽略/划掉」PendingIntent 碰撞及主提醒与稍后/追提醒闹钟 RequestCode 碰撞，防止多提醒并存时误操作其他任务或静默覆盖"),
                ChangelogItem("修复", "修复重复任务选择「删除此实例及以后」时错误标记为已完成并伪造拾光豆与成就统计的问题；修复任务移入回收站后点撤销无法恢复关联日视图时间盒的问题"),
                ChangelogItem("修复", "修复 ICS 日历导入未隔离 VALARM 嵌套块、忽略 TZID 时区、漏折行 Tab 与反转义顺序错误 4 项协议缺陷，并在 ICS 导出中过滤内部时间盒日程块防止重复导出"),
                ChangelogItem("修复", "修复日程编辑页日期滚轮内「全天」开关不生效及修改全天结束日期误存为当日 00:00 的问题"),
                ChangelogItem("修复", "修复专注提前完成/自动结束的异步竞态与心流超时丢弃押注结算提示，加固白噪音引擎启停线程同步避免叠音与资源泄漏"),
                ChangelogItem("修复", "修复 JSON 备份恢复漏同步 autoNlpOnSave、清空专注白名单无法还原及附件恢复路径清洗与同毫秒覆盖风险"),
                ChangelogItem("修复", "修复习惯补打历史卡触发周期推进时新周期起点错推至明天、专注连跑冲刺选择子任务未精确绑定子任务 ID 以及同时刻仪式提醒互相取消的问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.8",
            versionCode = 192,
            releaseTime = "2026-12-15 19:45",
            headline = "全面深度体检修复：专注计时、提醒可靠性、系统日历同步、备份恢复与前置锁全链路加固",
            items = listOf(
                ChangelogItem("修复", "修复专注拦截告警与番茄完成通知共用通知 ID（9002）互相顶掉的问题，以及停止专注后立刻重启新番茄可能被异步收尾覆盖回空闲态的竞态 Bug"),
                ChangelogItem("修复", "修复心流顺延阶段切换其他专注任务时可能重复统计基础时长的问题"),
                ChangelogItem("修复", "修复系统日历同步中全天日程因 UTC 零点偏移多占一天、重复日程导入缺少 DURATION 解析以及双向回写重复日程同时写入 DTEND 与 RRULE 导致回写失败的问题"),
                ChangelogItem("修复", "修复导入 JSON 备份恢复前未先清理旧系统闹钟与习惯提醒任务导致残留幽灵提醒、以及恢复/开机/定期自检后未同步重建晨间与晚间仪式提醒的问题"),
                ChangelogItem("修复", "全面封堵「前置任务锁」6 处边界漏洞：已完成任务被取消前置后仍可正常反勾选；通知栏快捷完成、桌面小组件、批量多选、专注完成页子任务/推进 25% 进度、扣屏专注、命名计时器与快捷磁贴均严格遵守前置锁并给出准确提示；延时彻底清理回收站同步清除残留前置关系"),
                ChangelogItem("修复", "修复普通非重复子任务勾选完成后未立即撤销旧通知与追提醒、提醒「稍后提醒」与 10 分钟追提醒重复响铃及广播未等落库即结束的问题"),
                ChangelogItem("修复", "修复并发重建闹钟竞态、晨间/晚间仪式提醒状态栏小图标异常与锁屏隐私遮罩缺失，以及修改学期开学日期、晚间收尾时间、日历叠加课表开关后提醒/小组件未即时同步的问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.7",
            versionCode = 191,
            releaseTime = "2026-12-15 18:35",
            headline = "提醒追提醒支持自由开关与划掉/点开自动停，任务页「批量多选」移入右上角三点菜单",
            items = listOf(
                ChangelogItem("新增", "提醒设置新增「未处理时 10 分钟追提醒」开关（默认关闭，到点仅提醒 1 次；开启后未处理时每隔 10 分钟补提醒 1 次、最多共 3 次），关闭时立即取消待触发的追提醒并同步纳入 JSON 备份恢复"),
                ChangelogItem("优化", "划掉系统通知或点开通知进入对应页面时，自动停止后续 10 分钟追提醒且不再误删同一任务未来的其他提醒，无需专门展开通知点「忽略」"),
                ChangelogItem("优化", "将任务页「批量多选」入口从单条任务长按菜单移至右上角三点菜单顶部，让单条任务长按菜单更聚焦于当前任务操作")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.6",
            versionCode = 190,
            releaseTime = "2026-12-15 18:15",
            headline = "修复任务/子任务/日程提醒到点后 30 秒内反复振动发通知的问题",
            items = listOf(
                ChangelogItem("修复", "修复提醒到点触发后重建闹钟队列时把 30 秒内刚触发过的提醒再次推后 5 秒重排，导致 30 秒内连续响铃振动 6～7 次并在通知中心产生重复记录的 Bug"),
                ChangelogItem("优化", "为所有任务、子任务、日程、倒计时与课程提醒增加严格未来时间窗口校验、刚触发时刻排除与重复广播去重保护，确保准点只响 1 次")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.5",
            versionCode = 189,
            releaseTime = "2026-12-15 17:55",
            headline = "「前置任务锁」全面升级：父任务与子任务互通全支持",
            items = listOf(
                ChangelogItem("新增", "前置任务锁全面打通父任务与子任务：支持同父任务的子任务之间、跨父任务的子任务之间、父任务与其他父任务的子任务之间任意双向关联"),
                ChangelogItem("新增", "子任务详情页新增「前置任务」设置入口与锁状态横幅；全新统一前置选择器自动将同父任务兄弟子任务置顶，并支持展开选择任意其他父任务及其子任务、跨层级实时搜索与结构性防死锁校验"),
                ChangelogItem("新增", "任务列表展开子任务与任务编辑页子任务列表均展示锁定图标、「先完成：…」提示与「完成后解锁 X 项」标识；锁定弹窗支持直接跳转子任务详情或一键对前置子任务开启专注"),
                ChangelogItem("优化", "父任务锁定状态自动继承至其下所有子任务，且完成父任务同步完成子任务时会自动触发对应下游节点解锁；删除子任务或父任务时自动清理残留前置关系，并与本地 JSON 备份完全向后兼容")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.4",
            versionCode = 188,
            releaseTime = "2026-12-15 16:15",
            headline = "新增「前置任务锁」防逃避复习巩固，优化番茄钟完成页按钮排版不再挤压换行",
            items = listOf(
                ChangelogItem("新增", "任务编辑页新增「前置任务」设置（支持多选、搜索与防循环依赖校验）：被锁定的任务在完成所有前置任务前无法开启专注、2 分钟秒杀、连跑冲刺或勾选完成"),
                ChangelogItem("新增", "任务列表与编辑页清晰展示前置锁定状态及「完成后解锁 X 项」激励提示；尝试开启已锁定任务时弹出前置锁引导弹窗，支持一键直达「去专注前置任务」，前置完成后自动解锁并弹出解锁提示"),
                ChangelogItem("优化", "「现在做什么？」自动跳过未解锁任务并优先引导完成前置巩固；前置任务关系同步纳入本地 JSON 备份与恢复"),
                ChangelogItem("优化", "优化专注页与全屏专注页完成阶段按钮排布，收紧内边距并优先保障「结束本轮」单行完整显示，彻底解决被「开始短休息」挤压折行的问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.3",
            versionCode = 187,
            releaseTime = "2026-12-15 08:12",
            headline = "全天日程提醒基准校准、桌面专注小组件与通知栏增强、超 10 年重复规则展开优化及标签级联同步",
            items = listOf(
                ChangelogItem("修复", "全天日程的相对提醒基准由当日 00:00 校准为 09:00，与全天任务保持一致，不再在午夜惊扰"),
                ChangelogItem("修复", "桌面「番茄控制」小组件在心流顺延（FLOW_OVERTIME）阶段改为正向计时并隐藏倒计时进度条，休息暂停态次按钮统一为「跳过」，番茄满 1 分钟点结束自动跳转专注页确认"),
                ChangelogItem("优化", "重复规则展开移除 10 年硬性上限并对无 COUNT 限制的公历/农历规则增加快进游标，起始日期距今超 10 年的生日、纪念日等长期重复项也能高效准确展开"),
                ChangelogItem("修复", "拆分多日全天重复日程单次实例时保留原始天数跨度，不再被截断为单日"),
                ChangelogItem("优化", "重命名或删除标签时，同步级联更新动态智能清单标签筛选条件及置顶倒计时目标关联标签"),
                ChangelogItem("新增", "专注常驻通知栏在番茄运行满 1 分钟后提供独立的「提前完成」与「放弃」快捷操作，并在心流顺延与正/倒计时模式下展示精准操作文案")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.2",
            versionCode = 186,
            releaseTime = "2026-12-15 07:35",
            headline = "统一全屏与非全屏专注结束文案，新增番茄钟提前完成并记录时长与奖励能力",
            items = listOf(
                ChangelogItem("优化", "统一全屏与非全屏专注页暂停后的结束按钮文案（番茄钟为「结束」，心流顺延为「结算心流」，正/倒计时为「结束并记录」）"),
                ChangelogItem("新增", "番茄钟专注满 1 分钟后提前完成任务，可在结束弹窗选择「已完成，提前结束并记录」，将已专注时长完整计入当日专注、统计与目标牵引")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.1",
            versionCode = 185,
            releaseTime = "2026-12-15 06:50",
            headline = "习惯解冻连胜保护、倒计时置顶排序统一、子任务专注归属目标牵引与时间校准",
            items = listOf(
                ChangelogItem("修复", "习惯提前解除冻结时自动截断保留历史冻结区间，避免误删过往冻结保护而打断连续打卡连胜"),
                ChangelogItem("修复", "统一倒计时置顶项优先排序口径，并使子任务产生的专注记录同步归属到父任务标签的目标牵引与时间估算校准统计")
            )
        ),
        AppReleaseNote(
            versionName = "2.3.0",
            versionCode = 184,
            releaseTime = "2026-12-15 06:00",
            headline = "子任务专注标签筛选继承、无独立截止子任务提醒口径校准与多项核心逻辑细节优化",
            items = listOf(
                ChangelogItem("修复", "专注历史明细按标签筛选时，子任务专注记录自动合并提取自身及父任务标签，不再被归为无标签"),
                ChangelogItem("修复", "未单独设置截止时间的子任务继承父任务截止时间计算相对提醒时，同步继承父任务的全天/精准时刻属性")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.9",
            versionCode = 183,
            releaseTime = "2026-12-15 05:06",
            headline = "重复任务/子任务完成闭环、子任务专注继承父任务排除规则与课程提醒/统计口径修正",
            items = listOf(
                ChangelogItem("修复", "勾选完成重复任务推进至下一次时，同步记入永久完成台账（按日独立留档），使今日已完成、连击、光豆、成就、每日焦点（MIT）与统计完整计入，且支持小组件撤销回滚"),
                ChangelogItem("优化", "为子任务计时专注时，自动继承所属父任务的「不计专注目标」开关及父任务标题/标签的关键词排除规则，专注页、统计页、成就与桌面小组件全链路口径一致"),
                ChangelogItem("修复", "修正连堂课程通知提醒的下课时间显示为结束节次（endPeriod）的下课时间，单节课程精简展示为「第X节」"),
                ChangelogItem("修复", "统计与成就、周期快照及年度报告的总任务分母自动剔除处于延迟清理期（隐藏保留）的未完成任务，避免拉低完成率"),
                ChangelogItem("新增", "为设有独立重复规则的子任务直接打勾完成时，自动推进至下一次截止时间、保持待办状态并计入今日焦点达成，同时弹出下一次日期提示"),
                ChangelogItem("优化", "任务页「批量快速录入」默认归属清单与单条新建保持完全一致：具体清单优先继承当前清单，收集箱归入收集箱，智能视图回落至设置中的默认清单")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.8",
            versionCode = 182,
            releaseTime = "2026-12-14 21:54",
            headline = "课程表支持不同名课程自由关联与解绑，新建任务直显「计入/不计专注目标」切换",
            items = listOf(
                ChangelogItem("新增", "课程表升级为基于关联分组（groupKey）管理，支持将不同名称的课程（如「高等数学」与「高数习题课」）自由关联为同一组，并支持在编辑页随时点选关联或解除关联"),
                ChangelogItem("优化", "关联课程管理与列表卡片同步展示各时段独立名称与配色，统一修改弹窗新增「统一名称」「统一颜色」独立开关，避免误覆盖各时段自定义命名与配色"),
                ChangelogItem("优化", "任务编辑页属性胶囊栏在「新建任务」时也直接显示「计入专注目标 / 不计专注目标」开关（无需先保存再重新打开编辑）")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.7",
            versionCode = 181,
            releaseTime = "2026-12-14 20:36",
            headline = "清单筛选新建默认继承、课程表起止时间与冲突自动顺延、课程配色自动避重及今日完成率口径修正",
            items = listOf(
                ChangelogItem("优化", "在任务页按具体清单（或收集箱）筛选时，点击新建任务自动默认归属到当前选定清单，减少重复切换"),
                ChangelogItem("新增", "课程表左侧节次轴同时展示每节课的上课与下课时间；自定义作息时间若与前后节次发生冲突，自动顺延冲突节次并在保存前实时预览"),
                ChangelogItem("优化", "新建课程提供直达配色选择与 18 色色板，默认颜色自动避开课表已有课程配色；关联同一门课的不同时段同样默认独立配色，互不覆盖"),
                ChangelogItem("修复", "修正任务首页顶部进度卡（统计与成就入口）任务完成率分母口径，仅统计已逾期与今日截止的待办任务，不再误计入未来 7 天及更远日期的任务")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.6",
            versionCode = 180,
            releaseTime = "2026-12-14 05:42",
            headline = "专注切换防误覆盖保护、日历时间块托盘适配子任务焦点、离页省电休眠与四象限/看板直达专注",
            items = listOf(
                ChangelogItem("新增", "正在专注期间从外部（任务页/编辑页/日历/四象限/看板）发起新任务专注时，弹出防误覆盖确认框，支持「保存已专注时长并切换」或「继续当前专注」，不再误丢计时进度"),
                ChangelogItem("优化", "日历日视图「待排程任务盒」同步解析子任务今日焦点，命中子任务焦点的任务自动置顶并标注「子焦点」及对应子任务标题"),
                ChangelogItem("优化", "日历日视图当前时间红线与专注页休息阶段「4-7-8 呼吸恢复卡」接入标签激活状态，切离对应页面后自动暂停定时刷新与脉冲动画，进一步省电降耗"),
                ChangelogItem("新增", "四象限与看板页任务卡片补齐快捷「专注」按钮，统一接入防误覆盖确认与 10 秒静启动模式，打通全应用所有任务视图的专注闭环")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.5",
            versionCode = 179,
            releaseTime = "2026-12-14 05:08",
            headline = "修复翻转专注检测灵敏度偏低与来回翻转仅首轮振动的问题",
            items = listOf(
                ChangelogItem("修复", "改用硬件重力融合传感器（无重力传感器时自动降级为低通滤波加速度计），放宽扣屏倾角容差并拉宽回滞区间，解决桌面落振、镜头凸起或手部轻微倾斜导致检测反复被打断的问题"),
                ChangelogItem("优化", "将翻转启动确认延迟由 1.2 秒缩短至 0.5 秒，并补齐暂停态扣屏自动恢复、手动计时后首次扣屏锁定以及抬起倒计时内扣回桌面的全场景清晰振动反馈")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.4",
            versionCode = 178,
            releaseTime = "2026-12-14 04:45",
            headline = "全入口任务专注统一触发静启动、翻转专注强振动反馈与按页省电监听、小组件与专注弹窗适配子任务",
            items = listOf(
                ChangelogItem("修复", "打通任务首页、任务/子任务编辑页、日历日程、5 分钟微启动及连跑冲刺等全部专注启动入口，开启「10 秒静启动呼吸前奏」后均可一致触发静启动模式"),
                ChangelogItem("优化", "增强「翻转专注」扣屏触发振动为双脉冲强振（采用闹钟级触感通道，避免扣屏或静音时被系统忽略），并补充抬起暂停单振确认；同时仅在专注页激活或翻转会话运行期间监听传感器，更省电防误触"),
                ChangelogItem("新增", "桌面「今日任务」小组件及专注页「连跑冲刺队列」「绑定专注任务」弹窗全面适配子任务今日焦点，支持展开任务直选子任务并自动高亮置顶"),
                ChangelogItem("优化", "倒计时页筛选模式（全部/周年/年龄）升级为跨重启持久记忆并纳入本地备份，支持按返回键一键回到「全部」；任务首页顶部问候卡在切离任务页时自动暂停后台定时刷新")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.3",
            versionCode = 177,
            releaseTime = "2026-12-14 03:05",
            headline = "日历顶栏精简与固定作息迁移至设置、今日焦点支持选择与操作子任务",
            items = listOf(
                ChangelogItem("优化", "精简日历页顶栏：移除与设置项重复的「叠加显示课程表」开关，并将「固定作息时间」设置统一迁移至设置 → 日历与日程展示板块（同步支持设置页关键词搜索）"),
                ChangelogItem("新增", "「今日焦点」全面支持选择子任务：在定目标弹窗与晨间 30 秒定调中均可展开任务直接勾选子任务，首页卡片、桌面小组件、晚间收尾统计、5 分钟微启动与连跑冲刺均同步适配")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.2",
            versionCode = 176,
            releaseTime = "2026-12-14 02:35",
            headline = "跨标签返回键误拦截修复、任务与课表分层返回、课程编辑页精简统一、统计按需减负与搜索交互增强",
            items = listOf(
                ChangelogItem("修复", "修复常驻后台主页面（日历、习惯、设置、任务）在非激活状态下误拦截系统返回键的问题，彻底消除切换底部标签后返回键偶发失灵"),
                ChangelogItem("优化", "补全任务首页与课程表分层返回体验：任务首页按返回逐层退出多选、清除标签筛选并返回「今天」，课程表「全部课程」视图按返回先回周课表网格"),
                ChangelogItem("优化", "精简改造课程编辑页为顶部实时课表预览 + 横向快捷属性胶囊 + 弹窗细调风格，至此全应用 6 大编辑页交互完全统一"),
                ChangelogItem("优化", "统计页拆分区间与全局统计计算键并按分页按需计算，避免切换日/周/月/年时重复重算；持久化记住统计周期与分页选择（并纳入本地备份恢复），支持按返回键收起热力图日期详情"),
                ChangelogItem("新增", "全局搜索结果中命中的子任务支持直接点击勾选完成或直达子任务编辑页；按键盘搜索键自动收起输入法，搜索历史支持单条独立删除")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.1",
            versionCode = 175,
            releaseTime = "2026-12-14 02:00",
            headline = "全量备份补齐、日历内置搜索上线、倒计时编辑页精简统一、返回键层级与深层性能收窄",
            items = listOf(
                ChangelogItem("优化", "本地 JSON 备份与恢复补全首页模块显隐、日视图缩放密度、今日三件大事置顶、各项视图记忆状态以及回收站彻底清理时间戳，换机或恢复可 100% 还原当前布局与习惯"),
                ChangelogItem("新增", "日历页顶栏正式接入内置日程/任务关键词搜索入口（支持按日程/任务/选中日筛选并一键跳转目标日期，按返回键一键收起）"),
                ChangelogItem("优化", "精简倒计时编辑页为紧凑快捷属性按钮栏 + 弹窗交互风格，顶部保留实时卡片预览，实现全应用编辑体验完全统一"),
                ChangelogItem("优化", "优化日历与习惯页返回键层次：日历日/周/日程视图按返回先回月视图，习惯已归档/周矩阵模式按返回先回常规列表"),
                ChangelogItem("优化", "日历视图模式、专注页当前标签、习惯页筛选与周矩阵模式、倒计时排序与往期折叠状态均升级为跨重启持久记忆"),
                ChangelogItem("优化", "深度收窄专注页每秒计时重绘范围（表盘与桌搭独立刷新）并按视图拆分任务首页次要模块数据监听，日常滑动与专注计时更流畅省电")
            )
        ),
        AppReleaseNote(
            versionName = "2.2.0",
            versionCode = 174,
            releaseTime = "2026-12-13 19:20",
            headline = "全局性能流畅度优化、跨重启状态记忆补齐、编辑页快捷栏风格统一与交互收口",
            items = listOf(
                ChangelogItem("优化", "移除应用最外层框架中多余的专注计时监听，消除专注运行期间每秒触发全应用重绘的性能与耗电开销"),
                ChangelogItem("优化", "习惯分组的展开/折叠状态、专注「倒计时」自定义时长以及课程表「隐周末」开关均升级为持久化记忆，切换页面或重启应用后不再重置"),
                ChangelogItem("优化", "日程编辑页与习惯编辑页同步为紧凑快捷属性按钮栏 + 弹窗交互风格，并与任务/子任务编辑页统一视觉体验"),
                ChangelogItem("新增", "新建任务时现支持直接预填子任务列表，点击保存时自动一并创建"),
                ChangelogItem("新增", "习惯编辑页与倒计时编辑页顶部补充「移入回收站」快捷按钮（支持撤销）；任务首页批量多选模式支持系统返回键直接退出"),
                ChangelogItem("修复", "彻底收口任务详情页与子任务详情页对已完成、已归档或回收站条目的「开始专注」入口，并统一子任务保存按钮样式")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.9",
            versionCode = 173,
            releaseTime = "2026-12-13 04:55",
            headline = "全量排查并修复农历倒计时、重复规则、全局搜索、桌面小组件、提醒与 ICS 导入导出中的多处日期计算问题",
            items = listOf(
                ChangelogItem("修复", "修复农历倒计时关闭「每年重复」后仍自动跳到下一年、无法显示已过天数的问题，保存单次农历倒计时时自动锚定对应公历日期"),
                ChangelogItem("修复", "修复农历重复规则（如农历腊月三十/每月三十）遇到农历小月（29 天）时整年或整月漏算的问题，现自动顺延回落至廿九"),
                ChangelogItem("修复", "修复全局搜索中的倒计时卡片仅展示创建时阳历日期的问题，现统一实时计算农历标签、下次公历日期与准确剩余天数并按临近度排序"),
                ChangelogItem("修复", "修复专注页「切换目标牵引」列表与时光胶囊「拆封日期」选项未按真实下次倒计时日期排序的问题"),
                ChangelogItem("修复", "修复桌面「今日议程 / 效率中枢」小组件与每日日报在跨日/跨午夜重复日程上的漏计与进行中/已结束状态误判问题"),
                ChangelogItem("修复", "修复 ICS 日历导出/导入全天日程时未按 RFC 5545 排他结束日期换算导致单日全天日程导入后多出 1 天的问题，以及提前多天日程提醒与倒计时提醒校验边界"),
                ChangelogItem("修复", "修复系统切换时区后日期工具底层日历缓存未同步刷新时区的潜在漂移问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.8",
            versionCode = 172,
            releaseTime = "2026-12-13 04:45",
            headline = "修复农历与每年重复倒计时在首页目标牵引条及专注目标选择器中的剩余天数不一致问题",
            items = listOf(
                ChangelogItem("修复", "统一首页与专注页「倒计时目标牵引条」及目标选择弹窗的日期计算引擎，彻底修复农历倒计时（如农历生日）按阳历基准日期误算导致剩余天数与倒计时页不一致的问题")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.7",
            versionCode = 171,
            releaseTime = "2026-12-13 04:30",
            headline = "子任务编辑页同步极简快捷栏、任务首页展开子任务支持独立快捷操作并持久记忆展开状态、日历双击日期直达日视图",
            items = listOf(
                ChangelogItem("优化", "子任务编辑页全面同步父任务的紧凑快捷按钮栏设计（截止日期、重复、提醒、带色四象限、标签、进度、专注与专注目标），点按即弹对应设置窗口"),
                ChangelogItem("新增", "任务首页展开后的子任务现支持独立的左右滑动快捷操作与长按底部菜单（完成、开始专注、5 分钟微启动、推迟至明天、编辑、复制、删除）"),
                ChangelogItem("优化", "任务首页子任务的展开/折叠状态现已持久化记忆，切换页面、返回任务页或重启应用后均保持原展开状态"),
                ChangelogItem("优化", "移除日历月视图、周视图与日程视图中的「日视图 ›」快捷按钮，改为直接双击对应日期即可无延迟一键跳转至当天日视图")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.6",
            versionCode = 170,
            releaseTime = "2026-12-13 04:18",
            headline = "子任务卡片焕新与任务页原地展开折叠、任务编辑页去冗余并支持四象限着色、左上角拾程图标一键切换纯净极简心流",
            items = listOf(
                ChangelogItem("优化", "任务编辑页子任务卡片移除右侧冗余按钮，全面升级为与父任务一致的质感卡片（含四象限色条、动效勾选圈、截止时间与标签胶囊，继续支持左/右滑、长按菜单与左侧拖拽排序）"),
                ChangelogItem("新增", "任务首页中含子任务的父任务卡片新增进度展开/折叠按钮，可直接在列表原地展开查看、勾选或点进子任务"),
                ChangelogItem("优化", "精简任务编辑页标题区，移除标题下方的标签/番茄快捷填入与实时智能识别条；四象限快捷按钮与选择弹窗同步呈现对应象限主题色"),
                ChangelogItem("优化", "点击任务页左上角「拾程」图标即可一键切换「极简心流」模式；切换后左上角图标与标题同步变为「极简心流」，并自动隐藏顶栏右侧全部操作图标与模式说明卡片")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.5",
            versionCode = 169,
            releaseTime = "2026-12-13 03:58",
            headline = "任务编辑页紧凑快捷按钮化、子任务完整支持左右滑与长按菜单、禁用非待办任务滑动误触及专注表盘极简统一",
            items = listOf(
                ChangelogItem("新增", "父任务下的子任务现完整支持左右滑动快捷操作（同步遵循滑动手势配置）与长按底部操作菜单（标记完成、开始专注、5分钟微启动、推迟至明天、编辑、复制、删除），同时保留左侧把手拖拽调序"),
                ChangelogItem("修复", "修复已完成、已归档与回收站内的任务仍可触发左右滑动快捷操作（甚至发起专注）的问题，现仅对未完成待办任务开放滑动手势"),
                ChangelogItem("优化", "重构任务编辑页布局：将所属清单、截止日期、重复规则、提醒、四象限、标签、预估番茄、进度、卡点预案与专注目标收纳为紧凑快捷按钮栏，点按即弹出对应设置窗口，大幅精简纵向层级"),
                ChangelogItem("优化", "移除番茄钟表盘上的「点击调时长」文字提示保持极简观感，并将倒计时模式统一升级为待机点击表盘数字弹窗调时长（移除下方冗余预设行）")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.4",
            versionCode = 168,
            releaseTime = "2026-12-13 03:35",
            headline = "任务与子任务长按拖拽排序、智能解析支持年月日及快捷填入按钮、修复番茄时长切换弹窗与通知批量管理",
            items = listOf(
                ChangelogItem("优化", "任务列表（手动排序模式）与任务编辑页子任务均移除上下箭头按钮，全面升级为原生「长按拖拽」跟手排序并实时震动反馈与持久保存"),
                ChangelogItem("新增", "任务标题实时智能识别现已完整支持年/月/日解析（如「2027年3月15日」「明年5月」「下个月」「月底」「年底」），并在标题框下方新增「# 标签」「🍅 番茄」一键快捷填入按钮"),
                ChangelogItem("修复", "修复专注页番茄钟待机时点击表盘数字无反应的问题，现点击即可弹出快捷时长切换面板"),
                ChangelogItem("新增", "通知中心移除卡片表面冗余删除图标（单条继续支持左滑删除与撤销），并新增「多选」与长按进入批量编辑模式，支持批量标记已读与批量删除")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.3",
            versionCode = 167,
            releaseTime = "2026-12-13 03:12",
            headline = "8 项全应用体验打磨：习惯已归档入口与周矩阵滑动翻周、课程表跟手翻页与隐周末、子任务调序、单条任务实时智能解析、日程视图筛选直达、番茄快捷切时长、倒计时已过去折叠与通知未读筛选左滑删除",
            items = listOf(
                ChangelogItem("新增", "习惯页筛选栏在存在已归档习惯时自动显示「已归档 (N)」标签，支持直接查看与一键恢复；「周矩阵」视图升级为原生跟手左右滑动翻周"),
                ChangelogItem("优化", "课程表周视图升级为原生跟手横向翻页（HorizontalPager），顶栏新增「隐周末 / 含周末」切换开关让周一至周五更宽敞，并在今日列柔和突出「上课中」与「下节」课程"),
                ChangelogItem("新增", "任务编辑页子任务卡片新增「调序」模式，支持自由上下调整子任务顺序并持久保存；同步清理编辑页与子任务摘要中最后的残余「优先级」旧文案"),
                ChangelogItem("新增", "新建/编辑任务标题框支持实时自然语言识别（如输入「明天 15:00 交报告 #工作 2番茄」），自动浮现智能识别胶囊一键填入截止时间、标签、四象限与预估番茄"),
                ChangelogItem("优化", "日历「日程」视图新增顶部类型筛选（全部 / 日程 / 任务 / 课程 / 占用）、日期标题右侧「日视图 ›」一键直达当日时间轴，并同步展示与编辑当日占用时段"),
                ChangelogItem("新增", "专注页番茄钟待机时点击表盘数字即可弹出快捷时长切换面板（15–90 分钟一键点选或自定义分钟），免去频繁进入设置页"),
                ChangelogItem("优化", "倒计时页将已过去的一次性事件自动折叠收纳至底部「已过去 (N)」分组，主视野始终聚焦即将到来的重要节点"),
                ChangelogItem("新增", "通知中心新增「仅看未读」筛选芯片，并支持左滑单条删除（带撤销提示）")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.2",
            versionCode = 166,
            releaseTime = "2026-12-13 02:20",
            headline = "任务批量操作底部菜单化、全屏专注子任务胶囊防遮挡、日历顶栏防截断与浮动「今日」按钮、占用时段融入日程编辑及日视图去黄历",
            items = listOf(
                ChangelogItem("优化", "任务批量多选顶栏改用清晰的「批量操作」按钮，点击后弹出与长按任务一致的带文字说明底部操作面板（标记完成、修改截止日期、设置四象限、移动到清单、移入回收站），告别纯图标盲猜"),
                ChangelogItem("修复", "修复全屏专注页「子任务 X/Y」胶囊与左上角声景/白噪音胶囊重叠的问题，现与底部「记杂念」胶囊并排居中展示，横竖屏均清爽不遮挡"),
                ChangelogItem("优化", "精简日历顶栏按钮以彻底解决左上角日期标题显示不全的问题；「今日」快捷按钮改为与课程表一致的浮动按钮，仅在非当天时浮现于新建按钮上方，当天自动隐藏"),
                ChangelogItem("优化", "将「占用时段」整合进新建日程与日程编辑页顶部的「日程 / 占用时段」切换栏，支持统一创建或将日程直接转为占用时段"),
                ChangelogItem("优化", "日历「日视图」移除黄历展开卡片，时间轴视野更专注清爽")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.1",
            versionCode = 165,
            releaseTime = "2026-12-13 01:55",
            headline = "看板跨列拖拽、任务批量改期与一键时间盒、习惯 7 日周矩阵、周视图跟手翻页、全屏专注子任务清单与防烧屏护眼、统计异步懒加载全面上线",
            items = listOf(
                ChangelogItem("新增", "看板视图全面升级：支持长按任务卡片直接跨列拖拽移动（含边缘自动横滚与高亮目标列）、支持看板列左右调序，卡片左侧新增四象限色条与分级徽章"),
                ChangelogItem("新增", "任务多选工具栏新增「批量改日期」（今天/明天/下周一/清除）与「批量设四象限」快捷操作，批量排程一步到位"),
                ChangelogItem("新增", "任务长按菜单与任务详情页新增一键「排入日程（时间盒）」，自动避开已有日程与忙碌段推荐最近空闲时段并支持分钟级滚轮微调；全局搜索同步过滤任务时间块避免重复结果"),
                ChangelogItem("新增", "习惯打卡顶栏新增「周矩阵 / 今日」一键切换，以 7 日交互圆点矩阵展示近一周打卡热态，支持点击历史格直接补卡或取消，并可前后翻周回溯"),
                ChangelogItem("优化", "日历周视图升级为原生跟手横向翻页（HorizontalPager）；月视图与周视图日期标题右侧新增「日视图 ›」快捷胶囊，一键直达当日时间轴"),
                ChangelogItem("优化", "统计与成就页将全部核心汇总与子页分析迁至后台线程异步计算并按当前子页懒加载，切页与切换日/周/月/年周期全程丝滑不卡顿"),
                ChangelogItem("新增", "全屏沉浸专注升级：绑定含子任务的目标时顶部出现「子任务 X/Y」悬浮胶囊，可展开清单直接勾选进度；运行 6 秒后自动隐藏顶部与底部控件（轻触屏幕显隐），暗夜模式每分钟微幅像素漂移保护 OLED 屏幕"),
                ChangelogItem("优化", "清理子任务编辑页与设置检索中的残余「优先级」旧文案，全应用统一使用「四象限」")
            )
        ),
        AppReleaseNote(
            versionName = "2.1.0",
            versionCode = 164,
            releaseTime = "2026-12-13 01:20",
            headline = "全应用体验深度打磨：可定制清爽首页、四象限全面统一、日视图拖拽调时长与双指缩放、时间盒双向联动、统计页三分栏与后台计算提速",
            items = listOf(
                ChangelogItem("新增", "任务首页「自定义首页与手势」：支持独立显隐今日概览卡、目标牵引、快捷工具行、仪式条与本周 3 大主线（默认收起更清爽）；左右滑动手势新增「先做 5 分钟破冰」与「推迟明天」"),
                ChangelogItem("优化", "全面统一「优先级」与「四象限」：排序方式、任务模板、默认分级设置、动态智能清单筛选、全局搜索徽章与分享卡片全部统一使用「重要紧急 / 重要 / 紧急 / 普通」"),
                ChangelogItem("新增", "日历日视图深度交互升级：新增卡片底边把手拖动调整日程时长（5 分钟精度）、双指捏合自由缩放时间轴密度并自动记忆；「占用时段」升级为分钟级滚轮选时并支持点击编辑与确认删除"),
                ChangelogItem("新增", "时间盒任务↔日程双向联动与全局去重：任务改名/删除同步更新对应时间块，原任务完成后时间块自动灰显划线，点击时间块弹出快捷面板可一键完成任务或启动专注；月/周/日程视图、小组件、系统日历同步、负荷估算与回收站均不再重复显示任务时间块"),
                ChangelogItem("优化", "统计与成就页重构为「数据概览 / 复盘画卷 / 成就挑战」三大子页分流展示，告别长页面堆叠；专注页点击顶部目标牵引条可直接弹出目标切换面板，随时更换或取消牵引"),
                ChangelogItem("优化", "清单与习惯管理全面精简化并支持分组折叠收纳、长按拖入分组与长按拖拽调整分组顺序；专注勇气押注、心流顺延与习惯连打精简为胶囊按钮，收起冗长说明文字"),
                ChangelogItem("优化", "将拾光豆钱包、连续自律与目标牵引迁移至 ViewModel 后台线程共享缓存，大幅减少多页面切换时的重复计算")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.9",
            versionCode = 163,
            releaseTime = "2026-12-12 00:40",
            headline = "12 项自律激励与防拖延系统全面上线：脑暴批量建任务、今日不做清单、明早多米诺、2 分钟秒杀、拖延情绪处方、WOOP 预案、心流顺延、入静前奏、专注连击、温柔回归、纪念印章与复盘日记墙",
            items = listOf(
                ChangelogItem("新增", "多行脑暴批量建任务：长按任务页右下角「+」、在「新建任务」顶栏点「批量录入」或任务页右上角菜单「多行脑暴批量录入」均可唤起，一行一条想法自动解析日期、时间、#标签、优先级（!!!/高优先）与预估番茄数并一键批量入库"),
                ChangelogItem("新增", "「今日不做清单（Not-To-Do）」正向克制契约：在任务页立下今天不碰的诱惑（如「22 点前不刷短视频」），晚间守戒打勾即奖 +8 拾光豆并记入「今日战果流」"),
                ChangelogItem("新增", "睡前锁定「明早第一颗多米诺骨牌」：在晚间收尾指定明天醒来最先推倒的一件事及 3 分钟起步动作，次日首页置顶呈现并支持一键直启 5 分钟微专注"),
                ChangelogItem("新增", "「⚡ 2 分钟极速秒杀」微倒计时：点开任务编辑页、长按任务卡片顶部快捷栏、「现在做什么？」推荐卡、收集箱清零或拖延急救均可一键唤起 120 秒清爽倒计时，随手秒杀微小琐事"),
                ChangelogItem("新增", "拖延情绪对症急救与「卡点预案（WOOP）」：点开任务编辑页、长按任务卡片顶部快捷栏、「现在做什么？」或顺延徽章均可一键进入拖延急救，按太难、完美主义、无聊、太累 4 种阻力开具对症处方；任务内可提前写下 WOOP 障碍预案，专注中途点放弃时自动弹出提醒"),
                ChangelogItem("新增", "专注「心流顺延模式（Flowtime）」+「10 秒入静呼吸前奏」+「当日专注连击加成」：专注页表盘下方及专注设置均可一键开启「心流自动顺延」，开启后到 00:00 不振动、不弹窗、不断拦截，自动静默切入 +MM:SS 正计时直至你主动结算并按比例推荐休息；同步支持 10 秒深呼吸启动前奏与当日专注连击加成（+3/+5/+8 拾光豆，日上限 +30 豆）"),
                ChangelogItem("新增", "「温柔回归模式」：若间隔 3 天及以上再次回到拾程，弹出无愧疚的温柔回归弹窗，一键将堆积的过期任务温柔顺延至今日或收回收集箱，零压力重启自律"),
                ChangelogItem("新增", "「拾光纪念印章馆」与「拾光复盘日记墙」：犒劳小店新增 10 枚东方朱砂/青黛纪念印章（如闻鸡起舞、心如止水、知行合一），刻章佩戴后自动落款到晚间战报与月度拾光手账分享长图；统计页月/年视图专属上线可搜索的「拾光复盘日记墙」")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.8",
            versionCode = 162,
            releaseTime = "2026-12-11 04:36",
            headline = "修复旧版已删今日焦点导致选择器显示 3/3 占位，并新增本地历史备份一键补回奖励与焦点记录",
            items = listOf(
                ChangelogItem("修复", "修复在旧版本中已彻底删除今日焦点任务后，首页显示 0/0 但进入「定下今日焦点 / 晨间定调」弹窗时仍残留失效任务 ID 占用 3/3 名额的问题，现自动过滤已失效任务 ID"),
                ChangelogItem("新增", "在「设置 → 纯本地自动备份与一键恢复」的「从备份/快照恢复」与「回收站清除后隐藏保留期」中新增「扫描本地历史备份 · 补回已删任务奖励与焦点」按钮：不回滚当前数据即可无损从历史自动备份补回旧版已删已完成任务的拾光豆、成就统计与今日焦点通关记录")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.7",
            versionCode = 161,
            releaseTime = "2026-12-11 02:25",
            headline = "今日焦点删任务后稳固折叠归位、删已完成任务永久保留拾光豆与成就、回收站清除延迟隐藏保护期",
            items = listOf(
                ChangelogItem("修复", "今日焦点全部完成后，即使将这 3 个已完成任务移入回收站或清理删除，今日焦点依然保持通关状态并自动折叠收纳在「今日战果流」正上方，不再弹回页面顶部，且当日锁定名额与已完成快照照常保留"),
                ChangelogItem("修复", "新增永久完成任务台账（Completed Task Ledger）：删除或清理已完成任务后，已获得的拾光豆、终身/阶段成就进度、连续自律、成长阶位、今日战果流、周挑战、自律契约与各类数据统计均永久保留不会回退（仅主动取消勾选改回未完成时才会撤回）"),
                ChangelogItem("新增", "回收站清除新增「延迟隐藏保护期」（默认 7 天，可在「设置 → 数据与备份 → 回收站清除后隐藏保留期」自定义 0–90 天）：从回收站清除任务、日程、习惯、倒计时或课程后先全面隐藏并停止提醒，到期自动彻底清理；保留期内随时可查看倒计时、一键找回或手动立即清理")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.6",
            versionCode = 160,
            releaseTime = "2026-12-11 00:25",
            headline = "习惯完整达标判定、课程表长按拖选周次、今日焦点通关自动折叠归位与动态闪烁自律火苗",
            items = listOf(
                ChangelogItem("修复", "习惯打卡完成判定全面校准：数值/多次型习惯现在必须达到完整每日目标后才计为一次完成，并触发连胜、拾光豆、成就、今日战果、周挑战与自律契约结算，不再在第一次半途点击时提前发放奖励"),
                ChangelogItem("优化", "课程表上课周次去除冗杂的「1–XX周」预设按钮，新增「全选」并支持在周次格子上「长按后拖动」快速连选或取消连续周次（带实时范围提示与轻振反馈）"),
                ChangelogItem("修复", "修复课程表上课周次「单周 / 双周」只选中前 15 周的问题，现按当前可见周次全范围精准筛选单双周"),
                ChangelogItem("优化", "「今日焦点」全部完成后自动折叠并收纳到「今日战果流」正上方，后续再次进入首页默认保持折叠，不遮挡顶部核心任务视野"),
                ChangelogItem("优化", "「连续自律 / 拾光豆 / 今日收尾」移至「今日战果流」下方并升级为宽舒双行布局，彻底解决窄屏省略号截断；自律火苗新增「未点亮 / 已点亮」双态，点亮后呈现真实摇曳闪烁的多层火焰与上升火星效果")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.5",
            versionCode = 159,
            releaseTime = "2026-12-10 23:40",
            headline = "全应用楷体覆盖、窄屏精细适配、可跳转使用指南、视图×清单组合筛选、任意不规律课程周次与同名课程关联",
            items = listOf(
                ChangelogItem("新增", "课程表支持任意不规律上课周次（如 1–4、7、9–12 周独立点选）与同学期「同名课程关联」：课程列表中同名课程聚合为类似父子任务的分组，支持一键新增关联时段、切换编辑及统一同步名称/教师/颜色/提醒"),
                ChangelogItem("优化", "全应用字体统一切换为楷体并补齐主题、卡片与自定义文本样式覆盖；使用指南升级为可点击直达各功能区的交互式引导，新手指导页支持上下顺滑滚动"),
                ChangelogItem("优化", "窄屏体验深度打磨：优化「现在做什么？」状态选择、任务页顶栏「今天 X 项」、今日焦点标题、今日战果流「今日已积累 X 拾光豆」以及「书桌暖灯与给自己的纸条」卡片排版"),
                ChangelogItem("优化", "首页五大主页面右下角新建按钮统一为简洁纯「+」圆角方形悬浮按钮；「今日焦点」当天确认后将「调整」与「晨间 30 秒定调」收纳至长按菜单，并按已完成数量锁定剩余可调整名额（3 件全部完成后当日锁定）"),
                ChangelogItem("修复", "任务页「智能视图」与「清单」改为正交组合筛选不再互相覆盖；统计与成就页按当前视图精准隔离对应板块；提醒定期自检改为静默后台同步，不再频繁弹出干扰通知")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.4",
            versionCode = 158,
            releaseTime = "2026-12-10 16:30",
            headline = "单卡决策指南针、倒计时目标蓝图、超载预警与时间校准、翻转专注、勇气押注、科学微休息、书桌暖灯、自律契约、时光胶囊与极简工作台",
            items = listOf(
                ChangelogItem("新增", "首页顶栏「现在做什么？」单卡决策指南针：输入当前空档（5/15/30/60 分钟）与精力状态，系统仅推送 1 张最匹配任务卡并支持一键直启专注，彻底告别选择瘫痪"),
                ChangelogItem("新增", "倒计时大目标「一键生成阶段里程碑计划包」：长按倒计时可按备考冲刺、论文/项目交付、技能精进或体能/作品冲刺 4 套模板，自动按倒计时跨度生成筑基/推进/冲刺分期任务并可顺手设为目标牵引"),
                ChangelogItem("新增", "「今日计划超载预警」与统计页「时间估算校准」：自动对比今日待办预估耗时与可用空闲预算，超载时一键温和减负；并在统计页对比预估番茄与实际消耗，帮你逐步克服规划谬误"),
                ChangelogItem("新增", "「翻转手机即专注」（零额外权限加速度计感应）：在专注设置开启后，将手机屏幕朝下扣在桌面 1.2 秒即轻振启动计时；专注中拿起手机将触发 8 秒温和倒数提醒并自动轻暂停"),
                ChangelogItem("新增", "专注「拾光豆勇气押注」：开跑前可自愿押注 5/10/20 拾光豆，完成即收获 +50% 勇气加成；若中途放弃则暂存「待赎回池」，下次完成 1 轮 ≥10 分钟专注即可全额领回"),
                ChangelogItem("新增", "「防滑坡科学微休息」+ 休息期继续拦截 + 双轨环境音混音：休息阶段展示 4-7-8 呼吸光晕与离屏微动作清单，可选在休息期继续拦截分心应用；专注声景支持叠加第二层环境音并独立调音量"),
                ChangelogItem("新增", "「书桌暖灯陪伴」与「给自己的纸条」：全屏专注页按专注进度呈现柔和离线书桌陪伴语，自定义纸条同步展示在全屏专注与应用屏蔽拦截页，温柔提醒自己为何出发"),
                ChangelogItem("新增", "统计页新增「本周自适应小挑战」与「7 / 14 / 21 天自律契约」：根据上周节奏动态生成 3 项周挑战领拾光豆；签下短期契约逐日点亮网格，达标收获 +50 豆与可分享纪念证书"),
                ChangelogItem("新增", "统计页上线「月度拾光手账」与「写给未来自己的时光胶囊」：将每月专注化为具象成果比喻并支持长图分享；封存写给 30/60/90 天后或目标日的信件，到期推送通知拆封并对比今昔成长"),
                ChangelogItem("新增", "首页顶栏「极简工作台」一键切换：低能量或想专注执行时一键收起次要激励横幅，仅保留核心待办与今日焦点，清爽零干扰")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.3",
            versionCode = 157,
            releaseTime = "2026-12-10 15:40",
            headline = "收集箱闪电整理、本周三大主线、隐性拖延解毒卡、专注自动勿扰、习惯串联连打、定时仪式提醒与永久成长阶位",
            items = listOf(
                ChangelogItem("新增", "收集箱「1 分钟闪电整理（Inbox Zero）」卡片流：逐条快决排到今天、排到明天、归入清单、2 分钟完成或放弃，清空收集箱自动奖励拾光豆"),
                ChangelogItem("新增", "首页「本周 3 大主线（Weekly Big 3）」置顶条与「2 分钟本周规划仪式」：3 步完成上周扫尾、选定本周核心目标与周一至周日快速落位"),
                ChangelogItem("新增", "「隐性拖延雷达」与 3 选 1「拖延解毒卡」：自动统计反复顺延次数，顺延达 3 次的任务显示 🐢 提示徽章，点击即可一键拆出 2 分钟第一步、先做 5 分钟破冰或坦然减负放回待定"),
                ChangelogItem("新增", "专注深度护航升级：新增「专注时自动开启系统勿扰 (DND)」（休息或结束自动恢复）；应用屏蔽拦截页实时展示当前任务、本轮一句话小目标、剩余倒计时与预计拾光豆奖励"),
                ChangelogItem("新增", "习惯「串联流程连打（Habit Stacking）」：支持将习惯归入晨间 / 午间 / 晚间时段，顶部一键开启多米诺式顺序打卡引导，通关全套流程额外奖励拾光豆"),
                ChangelogItem("新增", "首页「今日」底部新增可展开的「今日战果流（Done List）」，按时间轴呈现今天完成的任务、专注、习惯与拾光豆，并支持随时记入「计划外小胜利」"),
                ChangelogItem("新增", "后台定时仪式提醒与「连胜断签急救」推送（均可在设置-通知中独立开关与调时段）：晨间定调提醒、晚间收尾与断签保火苗提醒、周日复盘信送达通知，点击通知直达对应弹窗"),
                ChangelogItem("优化", "桌面小组件升级为「自律动力主控台」：今日任务小组件置顶高亮 ⭐ 今日焦点并显示 🔥 自律连胜天数；四宫格与番茄控制小组件支持桌面一键「⚡ 先做 5 分」破冰专注"),
                ChangelogItem("新增", "统计页上线永不归零的「拾光成长阶位（Lv.1~Lv.10）」与「我的自律里程碑」墙：记录首次连续 7 天、专注 10/100 小时等真实达成日期，花掉拾光豆永不影响成长等级")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.2",
            versionCode = 156,
            releaseTime = "2026-12-10 09:05",
            headline = "晨间定调、时间盒排程、专注连跑、习惯防断锚点、拾光豆犒劳小店与每周复盘信",
            items = listOf(
                ChangelogItem("新增", "首页「晨间 30 秒定调」引导卡与抽屉：自动评估今日日程与课程空档负载，选择今日精力档位（低电节能 / 稳步推进 / 精力充沛）并快速选定今日核心主线，一键开启第一项微专注"),
                ChangelogItem("新增", "日历「日视图」顶部新增「时间盒排程」任务托盘，一键自动搜寻当日无冲突空闲时段，将待办按预估时长直接排入时间轴日程"),
                ChangelogItem("新增", "任务编辑页新增「预估番茄数」设置并在任务卡展示 🍅 完成/预估进度；专注前支持写下「本轮一句话小目标」，清晰锚定当下输出"),
                ChangelogItem("新增", "专注页与今日焦点卡新增「任务连跑（冲刺串烧）」队列：一口气串联多项任务顺序专注，每轮完成后 5 秒自动衔接下一项任务，避免切换空档刷手机走神"),
                ChangelogItem("新增", "习惯编辑与打卡新增「如果…就…」行为触发锚点、「低电量保底打卡」按钮与「绝不连断两天」昨日漏签温和提醒，大幅降低习惯中途放弃率"),
                ChangelogItem("新增", "「拾光豆与我的犒劳小店」系统（首页连胜条与统计页均可直达）：完成任务、专注番茄、习惯打卡与晚间复盘自动累积拾光豆，自由自定义犒劳清单并无负罪感兑换奖励"),
                ChangelogItem("新增", "倒计时长按菜单新增「设为首页 & 专注目标牵引」：可将重要考试/里程碑钉选为首页与专注页顶部牵引条，实时联动统计本周关联标签的专注分钟与完成任务数"),
                ChangelogItem("新增", "统计页全新上线「每周复盘信」与「个人黄金时段画像」：自动对比上周专注与任务变化、提炼专属高效时段与下周建议，并支持一键生成每周复盘信分享长图")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.1",
            versionCode = 155,
            releaseTime = "2026-12-09 07:05",
            headline = "反拖延与自律动力全面进化：今日三件事、先做 5 分钟破冰、自律连胜保护盾、晚间收尾仪式与拾光画卷",
            items = listOf(
                ChangelogItem("新增", "首页「今日」视图新增「今日焦点（最多 3 件大事）」置顶定调卡，支持快速挑选或新建主线任务、圆环进度追踪、一键勾选完成与「⚡ 5分」极轻启动"),
                ChangelogItem("新增", "首页「已逾期」分组新增「一键减负」轻装重启面板（批量顺延到今天 / 顺延到明天 / 取消截止日放回待定），任务长按菜单亦新增「顺延到明天」快捷操作"),
                ChangelogItem("新增", "反拖延「先做 5 分钟」微启动模式：可在任务长按菜单、专注模式选择器、今日焦点卡与专注页一键开启，5 分钟达成后自动引导顺势续跑番茄钟或加时 10 分钟"),
                ChangelogItem("新增", "任务编辑页子任务为空时新增「最小第一步」破冰引导与 3 套一键拆解模板（写作/总结、学习/复习、办事/项目），帮你把模糊大任务秒拆成可执行小步骤"),
                ChangelogItem("新增", "专注中与全屏专注页新增「记杂念」便签（不中断计时，随手存入收集箱 #杂念）；单轮专注结束时可直接一键标记关联任务完成、勾选首条未完成子任务或推进进度 +25%"),
                ChangelogItem("新增", "番茄钟中途点击放弃时新增「冷静 5 秒」温和挽留与分心原因快速记录（可随时关闭），并在统计页新增「专注中断复盘」分布图与针对性改进建议"),
                ChangelogItem("新增", "首页新增全应用低门槛「自律连胜火苗」与宽容「连胜保护盾」（每月自动赠送 2 张、自然累计每满 7 天再赠 1 张），支持一键挽回昨日断签或开启今日休整护盾"),
                ChangelogItem("新增", "首页顶栏新增「今日 30 秒收尾仪式」，一屏回顾今日战果、一键将未完成任务顺延到明天、记录 1~5 星评分与一句话复盘，并支持生成每日战报长图分享"),
                ChangelogItem("新增", "专注页与统计页全新上线「拾光画卷」成长可视化画布，按晨曦/白昼/薄暮/夜色将每次专注化作东方水墨微光轨迹，让每一分坚持都清晰可见")
            )
        ),
        AppReleaseNote(
            versionName = "2.0.0",
            versionCode = 154,
            releaseTime = "2026-12-09 06:35",
            headline = "系统快捷闭环与效率大升级：通知栏直控、控制中心磁贴、桌面习惯捷径、模板完整编辑与子任务全局搜索",
            items = listOf(
                ChangelogItem("新增", "通知栏快捷操作补齐：任务与子任务到期提醒新增一键「标记完成」（支持周期任务自动顺延）；专注进行中常驻通知新增「暂停 / 继续」「跳过休息」「结束」，阶段完成通知新增「开始休息 / 下一轮专注」与「结束本轮」"),
                ChangelogItem("新增", "系统下拉控制中心新增「快速专注」与「速记任务」两个快捷磁贴，任意页面下拉即可一键启停番茄钟、查看实时剩余时间或秒开新建任务"),
                ChangelogItem("新增", "长按桌面应用图标快捷方式补齐第 4 项「习惯打卡」，直达今日习惯列表"),
                ChangelogItem("优化", "任务模板页支持直接「新建模板」与点击卡片「完整编辑」模板内容（标题、备注、清单、优先级、四象限、截止时间、标签、提醒及可排序子任务清单）"),
                ChangelogItem("优化", "全局搜索现已覆盖子任务标题与备注，命中的任务卡片内联高亮展示子任务预览与标签命中，并新增「全部状态 / 仅未完成 / 子任务命中」快捷筛选")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.9",
            versionCode = 153,
            releaseTime = "2026-12-09 06:05",
            headline = "桌面小组件 10 项深度体验升级：原生省电计时、上下课精准刷新、桌面撤销、倒计时配色配置与四宫格增强",
            items = listOf(
                ChangelogItem("优化", "「番茄控制」改用系统原生 Chronometer 驱动秒级计时，大幅降低后台刷新频率与耗电，并让进度条同步跟随当前 8 套氛围主题主色"),
                ChangelogItem("新增", "「今日课程」自动按上下课时间节点预约精准单次刷新，打铃即刻切换上课中/下节/已下课状态；桌面点击交互改为按需定向刷新并支持系统深浅色切换即时同步"),
                ChangelogItem("新增", "「今日任务」勾选完成后弹出 6 秒防误触「撤销」条（兼容重复任务回滚）；「全部待办」覆盖无截止日期任务并展示子任务进度（如 2/5）"),
                ChangelogItem("新增", "「今日议程」支持顶栏「今天 / 明天」切换并高亮进行中、置灰已结束日程；「今日习惯」改为未打卡优先排序，新增「未打卡 / 全部」筛选芯片与顶栏快捷新建按钮"),
                ChangelogItem("新增", "「倒计时」支持原生配置页（可长按小组件编辑），自由点选绑定事件并可选同步 9 款倒计时专属卡片配色风格"),
                ChangelogItem("优化", "「四宫格」左上角对齐「今日待办」口径并新增专注目标进度条与一键刷新按钮；放大窄屏桌面勾选框与翻页热区，补齐全部 8 款小组件最小缩放尺寸并强化 35% 极透背景文字清晰度")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.8",
            versionCode = 152,
            releaseTime = "2026-12-09 05:43",
            headline = "精简设置页桌面小组件区块，移除冗余的应用内加桌卡片、已添加数量与加桌引导弹窗",
            items = listOf(
                ChangelogItem("优化", "移除设置页「桌面小组件」应用内点击添加卡片、已添加数量角标、系统拦截返回桌面引导弹窗及对应权限声明，保留小组件条数、任务范围、主题与背景透明度设置")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.7",
            versionCode = 151,
            releaseTime = "2026-12-09 05:22",
            headline = "修复 OriginOS 6 原子组件/小组件库中找不到小组件的问题，并优化桌面临时拦截引导",
            items = listOf(
                ChangelogItem("修复", "移除会导致未上架 vivo 平台的应用在 OriginOS 6 桌面组件库被过滤隐藏的 vivo_widget 声明，恢复全部 8 款标准 Android 桌面小组件正常显示"),
                ChangelogItem("优化", "改用全平台通用的不可变回调与精简参数发起加桌请求；在 OriginOS 6 等限制侧载应用直达加桌的桌面上更快弹出带「返回桌面」按钮的清晰添加指引")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.6",
            versionCode = 150,
            releaseTime = "2026-12-09 05:15",
            headline = "适配 vivo / iQOO OriginOS 原子组件标识，优化系统桌面拦截时的直达返回桌面引导",
            items = listOf(
                ChangelogItem("优化", "为全部 8 款桌面小组件补齐 vivo OriginOS 原子组件官方 meta-data 声明，并改用前台 Activity 上下文与兼容参数发起加桌请求"),
                ChangelogItem("修复", "修复部分系统桌面瞬时拦截加桌请求导致未弹出引导提示的问题，并在拦截弹窗中新增「返回桌面」直达按钮与 OriginOS 长按图标添加指引")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.5",
            versionCode = 149,
            releaseTime = "2026-12-09 05:05",
            headline = "修复设置页一键添加桌面小组件在部分系统桌面未生效或被静默拦截的问题",
            items = listOf(
                ChangelogItem("修复", "补齐桌面快捷方式权限声明（INSTALL_SHORTCUT），并为 requestPinAppWidget 传入真实预览视图与添加完成回调，修复部分系统桌面静默忽略添加请求的问题"),
                ChangelogItem("优化", "设置页小组件卡片实时显示桌面已添加数量；若系统桌面拦截直达添加，将自动检测并弹出引导对话框，支持一键跳转开启「桌面快捷方式」权限")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.4",
            versionCode = 148,
            releaseTime = "2026-12-09 01:55",
            headline = "桌面小组件全面升级：可滚动列表、透明度与主题联动、番茄/倒计时/快捷栏/四宫格增强与跨零点刷新",
            items = listOf(
                ChangelogItem("修复", "统一数据口径：「今日习惯」过滤非今日排期习惯并遵循展示条数设置；「今日任务」默认聚焦今日及逾期并支持顶栏快捷切换「今日 / 近7天 / 全部」及优先级着色；「今日议程」同步叠加课程表；「今日课程」遵循条数设置并高亮上课中/下节状态及明日课程预览"),
                ChangelogItem("新增", "列表类小组件升级为可滚动列表，并拆分「左侧勾选/打卡」与「点击标题直达详情编辑」，彻底告别误触与截断"),
                ChangelogItem("新增", "「番茄控制」新增阶段完成确认按钮、绑定任务与进度条、今日专注分钟/目标进度以及闲置时一键启动番茄钟/正计时/倒计时"),
                ChangelogItem("新增", "「倒计时」支持在组件顶栏左右切换并按实例独立记忆绑定的倒计时；「快捷栏」升级为任务/日程/专注/倒计时多入口；「四宫格」新增底部今日成就与连胜条直达统计页"),
                ChangelogItem("新增", "所有小组件支持桌面拉伸尺寸自适应（窄屏不挤压）、4 档背景透明度调节、跟随 8 套氛围主题主色按钮、每日 00:00 跨零点自动刷新，以及设置页点击一键添加到桌面")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.3",
            versionCode = 147,
            releaseTime = "2026-12-09 01:35",
            headline = "44 项多维成就与自定义奖励、阶段/全满贯祝福动效通知、跨区间成就看板与统计视图精准精简",
            items = listOf(
                ChangelogItem("优化", "精简重复规则预设列表，移除已被全自定义「每周 / 每月 / 每年」覆盖的「每月最后一天」与「农历每月十五」冗余选项（旧数据仍完全兼容）"),
                ChangelogItem("新增", "全新升级 6 大类共 44 项成就体系（长期积累 / 每日 / 每周 / 每月 / 年度 / 连续完成），每项成就均可点击设置专属个人奖励（支持快捷预设、标记已兑现与 JSON 换机备份恢复）"),
                ChangelogItem("新增", "达成任意成就时触发全应用内烟花粒子动效横幅与系统通知（同步写入通知中心「成就」分类，点击直达统计页），并自动提示你的专属奖励"),
                ChangelogItem("新增", "为长期积累成就新增 25% / 50% / 75% / 100% 阶段祝福及「全成就大满贯」盛大烟花祝福弹窗，支持随时点击重温祝福动画并设置里程碑奖励"),
                ChangelogItem("新增", "统计页各视图新增本区间与跨层级成就统计：周视图可查看每日成就本周 7 天打卡点阵，月视图可查看周成就各周达成与日成就累计天数，年视图可查看月成就 12 个月点阵及周/日成就全年达成"),
                ChangelogItem("优化", "统计与成就页按当前视图精准筛选展示板块：日视图聚焦当日统计与明细，周视图专属周度专注趋势，月视图专属月度专注热力表，年视图专属年度报告，不再混杂无关周期图表")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.2",
            versionCode = 146,
            releaseTime = "2026-12-09 01:10",
            headline = "统计与成就页改版为折叠板块，专注记录编辑标识更直观，重复规则全面升级竖排调数器与可视化自定义",
            items = listOf(
                ChangelogItem("优化", "「统计与成就」8 大核心板块改版为与设置页一致的可折叠卡片（默认收起并展示关键汇总徽章），顶栏新增「全部展开 / 全部收起」快捷按钮"),
                ChangelogItem("优化", "为「专注历史明细」与「月度专注热力表」单日复盘中的每条专注记录新增精致编辑铅笔图标，点击即可打开「编辑专注记录」修改时长、关联任务或删除"),
                ChangelogItem("优化", "重复规则中「每年第N个星期X」「农历每年（自定义月日）」「每年」与「自定义间隔」全部改用竖排调数器（＋ / 数值 / −），彻底告别窄屏手机文字挤压与截断"),
                ChangelogItem("新增", "「每周」「每月」「每年」摆脱仅按创建日的限制，升级为自由选择星期（可多选周一至周日）、每月 1–31 日宫格与公历指定月日"),
                ChangelogItem("优化", "将原本需要手写 RRULE 语法的「自定义规则」重构为直观易上手的「自定义间隔」可视化配置（每 N 天/周/月/年、具体星期/日期以及永不结束/按次数/截止日期）")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.1",
            versionCode = 145,
            releaseTime = "2026-12-09 00:35",
            headline = "7 项体验与完整性精进：倒计时多天提前提醒、日历一键勾选与周视图联动、红线实时刷新及窄屏适配",
            items = listOf(
                ChangelogItem("新增", "倒计时编辑页升级为多天提前提醒（当天 / 提前 1 天 / 提前 3 天 / 提前 7 天，每天 09:00 推送），并完成 Room v7 无损迁移"),
                ChangelogItem("新增", "日历月视图、周视图与日程列表中的任务卡片支持左侧圆形复选框一键勾选完成（支持底部撤销）；日历周视图补齐空状态引导、点击顶部 7 天条自动定位对应日期，以及日程卡片直接删除操作"),
                ChangelogItem("优化", "日历日视图「当前时间红线」与任务首页问候语改为按分钟自动实时刷新，长时间停留页面也能准确推进"),
                ChangelogItem("优化", "优化窄屏手机排版适配：日历顶栏日期标题自适应压缩与弹性占位，专注页顶栏图标紧凑排布，倒计时快捷时长条支持横向滑动防截断"),
                ChangelogItem("优化", "补全 JSON 本地备份与换机迁移范围：新增倒计时多天提醒、静音强振动开关以及专注声景音轨/音量/后台延续设置，恢复后立即生效"),
                ChangelogItem("优化", "将统计页专注记录编辑弹窗中的最后一处描边删除按钮统一为无边框柔和错误色阶按钮，并清理课程表与空备份弹窗中的残留引导文案")
            )
        ),
        AppReleaseNote(
            versionName = "1.9.0",
            versionCode = 144,
            releaseTime = "2026-12-08 23:20",
            headline = "窄屏拖动浮窗适配、全界面极简去提示与底部六页零残留切页重铸",
            items = listOf(
                ChangelogItem("修复", "修复窄屏手机在课程表周视图长按拖动选节时文字被截断的问题：列内改为紧凑节次数字（如 1–4），并在网格上方新增通栏悬浮实时胶囊展示星期、节次与具体作息时间"),
                ChangelogItem("优化", "全面清理课程表、日历日视图、专注页、全屏专注、倒计时、习惯、四象限、统计复盘与设置排序页等功能界面中的操作提示文字，全部统一整理收录至「新手引导」与「设置 → 使用指南」，界面更纯粹清爽"),
                ChangelogItem("优化", "重构底部六大主页面切换引擎：启动后错峰静默预热其余主页面布局，升级为先快退后缓入的 Material Fade-Through 离屏合成过渡，彻底消除首次切换时的页面残留与掉帧感")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.9",
            versionCode = 143,
            releaseTime = "2026-12-08 18:45",
            headline = "课程表与日历日视图支持长按拖动框选长时段课程与日程",
            items = listOf(
                ChangelogItem("新增", "课程表周视图支持在空白节次长按并上下拖动，实时高亮预览连堂节次范围（如第 1–4 节），配合边缘自动滚动与细腻触感反馈，松手直达新建课程并自动预填对应星期与起止节次"),
                ChangelogItem("新增", "日历「日视图」支持在空白时间轴长按并上下拖动框选长时段日程（30 分钟精度吸附，实时显示起止时间与总时长，如 09:00–12:30），拖动时智能锁定翻页并支持上下边缘自动滚动，松手直接预填起止时间进入新建日程页"),
                ChangelogItem("优化", "保留单点空白节次/小时格快速创建与长按已有课程呼出快捷菜单的原有交互，避免手势冲突")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.8",
            versionCode = 142,
            releaseTime = "2026-12-08 18:15",
            headline = "7 项体验精进：专注记录编辑删除、声景音量与后台延续、日历日视图升级与叠加课表、通知直达与习惯排序",
            items = listOf(
                ChangelogItem("优化", "全面清零看板、模板、全局搜索、清单管理、智能清单、标签管理与四象限待分配区的旧版描边/投影卡片，并去掉通知中心未读描边改用柔和色阶底色；启动页配色与光晕现在自动联动当前氛围主题"),
                ChangelogItem("新增", "统计页「专注历史时间轴」与「单日综合复盘」支持点击任意专注记录修改时长或重新关联任务，也支持删除记录并在 Snackbar 一键撤销"),
                ChangelogItem("新增", "专注声景（白噪音与轻音乐）新增 0%–100% 独立平滑音量滑块与「退出全屏继续播放」开关，并在专注页顶栏提供便捷声景入口"),
                ChangelogItem("新增", "日历「日视图」打开时自动定位至当前时间前 1 小时（非今天默认 08:00），点击任意空白小时格即可直接新建该时段日程；日历顶栏与设置页新增「叠加显示课程表」开关，在月/周/日/日程四视图中同步展示排课"),
                ChangelogItem("新增", "通知中心记录保存直达路由（Room v6 无损迁移），点击提醒消息可直接跳转至对应任务、子任务、日程、课程、倒计时或习惯详情"),
                ChangelogItem("新增", "习惯页顶栏新增「排序」入口，支持按早中晚作息顺序自定义排列习惯并持久保存"),
                ChangelogItem("优化", "优化统计页热力图标题徽章、单日复盘完成任务计数与目标达成绿在深色主题下的对比度表现")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.7",
            versionCode = 141,
            releaseTime = "2026-12-08 17:55",
            headline = "8 项体验精进：子任务直达提醒、习惯置顶与撤销打卡、任务一键专注、连堂课表升级及单日综合复盘",
            items = listOf(
                ChangelogItem("修复", "修复子任务提醒通知点击后仍跳转父任务的问题，现在点击通知可直达对应「子任务详情页」"),
                ChangelogItem("新增", "习惯页支持长按呼出快捷操作菜单（置顶、一键撤销今日打卡、数值习惯额外加一步、跳过/冻结今日、编辑、归档与删除），新增「已置顶」金琥珀高亮分组与无边框色阶卡片（Room v5 无损迁移，支持备份还原）"),
                ChangelogItem("新增", "任务长按快捷菜单新增「开始专注」入口，可直接选择番茄钟、正计时或倒计时并跳转专注页"),
                ChangelogItem("优化", "课程表「全部课程」列表统一为无边框色阶卡片并改用长按操作菜单；周视图升级为连堂合并课程块并展示教室地点，支持左右滑动切换周次，点击任意空节次即可直接新建对应时间课程"),
                ChangelogItem("新增", "「设置 → 通知与准时提醒」新增「静音模式下提醒仍强振动」总开关（默认开启），任务、子任务、日程、课程与倒计时提醒在静音模式下同样触发闹钟级触觉振动"),
                ChangelogItem("优化", "8 款桌面小组件配色自动跟随当前应用氛围主题，置顶任务、习惯与倒计时在桌面小组件中显示醒目琥珀色「[置顶]」标识"),
                ChangelogItem("优化", "全屏专注右上角新增一键暗夜切换与退出全屏按钮，底部操作区新增「提前结束」按钮，与左上角白噪音开关及选曲完美配合"),
                ChangelogItem("新增", "统计页「专注热力图」单日弹窗升级为单日综合复盘，点击任意日期可同步查看当日专注时长、目标进度、已完成任务明细与习惯打卡记录")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.6",
            versionCode = 140,
            releaseTime = "2026-12-08 09:20",
            headline = "深色模式文字可读性全面修复、专注黑夜模式直切深色主题、全功能子任务详情与独立计时及丝滑页面过渡",
            items = listOf(
                ChangelogItem("修复", "修复深色模式下部分半透明卡片与容器内文字仍显示为黑色导致难以辨认的问题，全局提供与当前主题同步的默认内容色"),
                ChangelogItem("优化", "专注模式「黑夜」开关改为直接将整个软件平滑切换为深色主题（再点切回浅色主题），与设置页主题状态完全同步"),
                ChangelogItem("修复", "优化主题分类筛选栏（全部 / 流光渐变 / 清润浅色 / 深境暗夜）比例与排版，彻底解决「深境暗夜」按钮被挤出屏幕的问题"),
                ChangelogItem("优化", "重构任务编辑、四象限、看板、模板、课程表等二级弹出页面的过渡动画，配备独立氛围背景与流畅缓动曲线，消除页面重叠发硬感"),
                ChangelogItem("修复", "修复任务卡片未左滑时右侧隐约露出红色删除底色的问题，仅在真正滑动时才显示操作背景"),
                ChangelogItem("新增", "升级全新「子任务详情页」（Room v4 无损迁移）：除清单与分组保持与父任务一致外，支持独立备注、截止日期、重复规则、多时刻提醒、优先级、四象限、完成进度、标签、复制/删除，以及独立「开始专注」计时与「不计入今日专注目标」开关")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.5",
            versionCode = 139,
            releaseTime = "2026-12-08 08:45",
            headline = "无边框柔光色调美学、8 款氛围渐变主题、零闪烁多场景过渡动效与新版新手引导",
            items = listOf(
                ChangelogItem("新增", "全新推出「氛围主题工坊」：提供晴空流云、落日橘海、紫藤暮霞（流光渐变），晨雾瓷蓝、青岚竹影（清润浅色），以及极光深海、霓虹暗涌、星夜鎏金（深境暗夜）共 8 款主题，并支持「跟随系统深浅自动配对」与全局流光背景平滑过渡"),
                ChangelogItem("优化", "全应用彻底移除生硬边框线与描边按钮，统一采用柔和色阶与明暗过渡区分层级、卡片、筛选胶囊与选中状态，界面更轻盈通透"),
                ChangelogItem("优化", "重构底部 5 大主页面切换机制为可打断的独立通道微缩放淡入过渡，彻底消除快速切换时的闪屏刺眼；并为编辑页、全局搜索、统计/四象限/看板/课程表、详情页与日历四视图分别匹配差异化零卡顿过渡动效"),
                ChangelogItem("优化", "精简设置页、任务页、专注页、课程表与筛选区多余的功能解释文案，升级 5 页互动式新手引导（含手势速查与实时主题挑选）及「使用指南 → 主题与手势」全量说明")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.4",
            versionCode = 138,
            releaseTime = "2026-12-08 06:00",
            headline = "日历性能重铸与日视图滑动翻页、习惯每日多时刻静音可震提醒、通知中心去重精简",
            items = listOf(
                ChangelogItem("优化", "彻底重构日历月视图与收起周栏为单节点原生 Canvas 渲染引擎，配合后台预热缓存与半年期事件索引分桶，大幅降低切入日历与左右滑动切月的主线程开销，首帧切换与翻页更轻快跟手"),
                ChangelogItem("新增", "日历「日视图」新增左右手势滑动切换前一天 / 后一天，与月视图、周视图保持一致的跟手翻页体验"),
                ChangelogItem("优化", "移除日历左上角日期标题右侧的下拉小箭头，视觉更简洁纯粹；同步在「设置 → 使用指南」中明确说明点击左上角日期即可跨月/指定日期快捷跳转"),
                ChangelogItem("新增", "习惯每日定时提醒升级支持添加多个时刻（最多 12 个），可在习惯详情页与编辑页自由增删或通过快捷时刻多选配置，同一天未完成前按顺序依次提醒"),
                ChangelogItem("修复", "习惯打卡提醒触发时新增闹钟级通道振动（USAGE_ALARM），即使手机处于静音模式也能清晰振感提醒；同时不再将习惯提醒重复写入应用内通知中心")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.3",
            versionCode = 137,
            releaseTime = "2026-12-08 05:25",
            headline = "界面大瘦身与交互重构：任务三键弹窗筛选、全局搜索/归档/回收站统一收纳、倒计时长按菜单与课程表悬浮「本周」",
            items = listOf(
                ChangelogItem("优化", "倒计时卡片移除右下角常驻置顶/删除按钮，改为长按卡片呼出操作菜单；已置顶卡片独立分组展示，并辅以金琥珀边框与「置顶」角标清晰区分，同时移除冗余的「置顶」筛选标签"),
                ChangelogItem("优化", "任务页移除顶栏重复排序按钮及三点菜单中的「统计与成就」入口，并将原三行横向筛选栏精简为「视图 / 清单 / 排序」三个按钮，点击弹出底部选择面板；任务列表卡片不再展示新建/编辑时间（详情页保留查看）"),
                ChangelogItem("优化", "将分散在日历、习惯、倒计时、课程表的搜索、已归档与回收站统一整合至任务页，进入「全局搜索」「已归档」或「回收站」后可手动切换筛选模块范围（任务 / 日程 / 习惯 / 倒计时 / 课程）"),
                ChangelogItem("优化", "课程表移除开学栏「-1周 / 设为本周 / +1周」与行内「回到本周」，确保「全部课程」按钮不再被挤压；切换到非本周时，右下角加号上方自动浮现「本周」快捷返回按钮"),
                ChangelogItem("优化", "日历左上角标题快捷跳转全面适配月、周、日、日程四大视图，点击即可通过滚轮快速跨年月或直达指定日期")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.2",
            versionCode = 136,
            releaseTime = "2026-12-07 07:15",
            headline = "全链路体验精进：提醒/同步/小组件精准度修复、全应用滚轮统一、设置搜索与专注补录上线",
            items = listOf(
                ChangelogItem("修复", "修复子任务提醒通知点击后无法正确打开父任务详情的问题；将滚动精确闹钟并发队列上限由 5 条提升至 20 条，并将今日日程、今日应打卡习惯与课程纳入每日摘要"),
                ChangelogItem("修复", "修复 ICS 导出、CSV 任务导出与系统日历双向同步未过滤回收站项的问题；JSON 备份升级至 Schema v3，支持完整备份与恢复可移植偏好设置，CSV 补充任务类型、所属清单与创建/编辑时间"),
                ChangelogItem("修复", "修复「今日日程」与「四合一中枢」桌面小组件遗漏跨天进行中日程、排序偏差及将休息日习惯计入今日待打卡的问题"),
                ChangelogItem("优化", "统一全应用时间与日期滚轮：设置页「每日摘要时间」、课程表「作息节次时间」与「学期开学周一」全部升级为丝滑滚轮选择"),
                ChangelogItem("新增", "全局搜索新增课程表检索、紧凑顶栏搜索框自动聚焦、自动换行历史标签及任务状态徽章；任务模板删除新增二次确认防误删"),
                ChangelogItem("优化", "习惯页按今日排期精准统计打卡进度，新增「全部进行中 / 今日应打卡」筛选与「今日休息」标识，打卡支持底部 Snackbar 一键撤销"),
                ChangelogItem("新增", "专注页顶栏新增「手动补录专注」（支持线下阅读/自习等补录与绑定任务）及一键直达「番茄钟与专注屏蔽设置」快捷入口"),
                ChangelogItem("新增", "设置页新增顶栏关键词搜索（自动展开匹配版块）与「全部展开 / 全部收起」一键切换；日历顶部年月标题支持点击呼出滚轮快速跨年/跨月跳转")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.1",
            versionCode = 135,
            releaseTime = "2026-12-07 01:30",
            headline = "精简日历与倒计时搜索入口为顶栏图标，移除任务与日历分享，将番茄钟设置收纳至设置页",
            items = listOf(
                ChangelogItem("优化", "日历与倒计时页面取消常驻大搜索框，统一改为与任务页一致的顶栏搜索图标按钮，点击后在顶栏展开搜索，大幅提升主视图空间利用率"),
                ChangelogItem("优化", "移除任务列表、任务详情页与日历页中的分享按钮及菜单入口，界面更清爽纯粹"),
                ChangelogItem("优化", "将专注页的「番茄钟与专注屏蔽设置」（专注/短休/长休时长调节、极简黑夜、振动提醒与自动流转开关等）整体收纳至「设置 → 番茄钟与专注屏蔽设置」，专注页回归沉浸计时体验")
            )
        ),
        AppReleaseNote(
            versionName = "1.8.0",
            versionCode = 134,
            releaseTime = "2026-12-06 23:55",
            headline = "全局跨日自动刷新、任务智能分桶、五大模块全回收站、编辑防误退与交互体验全面焕新",
            items = listOf(
                ChangelogItem("新增", "全应用接入统一午夜/回前台自动日期同步（任务、日历、专注、习惯、倒计时、课程表与统计全链路实时跨日刷新，彻底告别跨零点停留在昨天）"),
                ChangelogItem("新增", "日程、习惯、课程表三大模块同步补齐专属「回收站」（与任务、倒计时齐平）：删除安全移入回收站并支持底部撤销、单条恢复、彻底删除与一键清空，并自动从列表、日历、搜索、提醒、统计与课程冲突检测中排除"),
                ChangelogItem("优化", "任务「今天 / 明天 / 7 天」智能视图保留截止前持续可见，并按「已逾期 / 今日截止 / 明日截止 / 未来 7 天内到期 / 提前进行中」自动分组展示，轻重缓急一目了然"),
                ChangelogItem("新增", "全部 5 大编辑页（任务、日程、习惯、倒计时、课程表）统一接入「未保存修改防误退保护」，系统返回或左上角返回时若存在未保存改动将弹出贴心确认提示"),
                ChangelogItem("优化", "升级日程编辑页（自适应换行提醒标签 + 多条具体日期时刻自定义提醒并接入准时闹钟）、课程编辑页（星期自适应换行 + 节次/周次步进器 + 顶栏删除）与习惯编辑页（星期自适应换行 + 数字键盘）"),
                ChangelogItem("新增", "倒计时列表新增搜索框、按「全部 / 置顶 / 周年 / 年龄」筛选与多维排序；倒计时编辑页 9 款卡片样式上方新增实时卡片预览；看板视图新增各列「＋」快捷建任务与卡片一键勾选完成"),
                ChangelogItem("优化", "同步完善「设置 → 使用指南」内容，优化横屏/大屏左侧导航栏与编辑页居中排版，拆分重构日历核心视图模块并清理残留自然语言解析死代码")
            )
        ),
        AppReleaseNote(
            versionName = "1.7.3",
            versionCode = 133,
            releaseTime = "2026-12-06 20:30",
            headline = "日历月视图支持上下滑动收起为单行周栏，日历各视图任务改为仅在当天智能展示一条",
            items = listOf(
                ChangelogItem("优化", "日历月视图新增手势联动收起与展开：向上滑动日程列表（或上滑月历、点击收起手柄）时，月日历平滑收起为与周视图风格一致的单行周栏（支持左右滑动切周），大幅释放下方日程浏览空间；滑回顶部下拉或点击即可恢复完整月历"),
                ChangelogItem("优化", "日历的月/周/日/日程视图中，设有截止日期的待办任务不再在截止前的每一天重复生成多条，而是仅在「当天」智能展示一条，并根据当天距截止日期的剩余天数实时动态提示「进行中（剩 N 天）/ 后天截止 / 明天截止 / 今日截止 / 已逾期」；任务栏仍保留截止前每天持续提醒展示")
            )
        ),
        AppReleaseNote(
            versionName = "1.7.2",
            versionCode = 132,
            releaseTime = "2026-12-06 14:05",
            headline = "倒计时支持独立选择周年/年龄、自定义即将到来的最近一次序号，并新增倒计时回收站",
            items = listOf(
                ChangelogItem("新增", "编辑倒计时时可明确选择「不显示 / 显示周年 / 显示年龄」，卡片与桌面小组件分别清晰呈现「第 N 周年」或「N 岁」"),
                ChangelogItem("新增", "选择周年或年龄后，支持直接自定义即将到来的最近一次是第几周年或多少岁（公历与农历均支持），每年重复的倒计时次年将自动递增 +1，也可随时一键恢复自动计算"),
                ChangelogItem("新增", "倒计时新增专属「回收站」，删除倒计时将先移入回收站并暂停提醒与小组件展示，支持撤销、单条恢复、彻底删除与一键清空回收站")
            )
        ),
        AppReleaseNote(
            versionName = "1.7.1",
            versionCode = 131,
            releaseTime = "2026-12-06 13:50",
            headline = "任务提醒支持截止前每天定时提醒与多条具体日期时间提醒，精简移除识别日期功能",
            items = listOf(
                ChangelogItem("新增", "编辑任务提醒新增「截止前每天提醒」，可设定一个或多个固定时刻，在任务截止日期前每天按时提醒"),
                ChangelogItem("优化", "自定义提醒时间升级为与截止时间一致的「年 / 月 / 日 / 时 / 分」五列滚轮选择，支持自由添加、调整与移除多条自定义日期时间提醒，按钮文案精简为「添加」"),
                ChangelogItem("优化", "移除任务与日程编辑页的「识别日期」按钮及设置中的自动识别自然语言日期开关，编辑界面更纯粹利落")
            )
        ),
        AppReleaseNote(
            versionName = "1.7.0",
            versionCode = 130,
            releaseTime = "2026-12-06 08:55",
            headline = "截止日期前持续显示、任务/笔记新建与最新编辑时间记录及排序、提醒滚轮时间选择",
            items = listOf(
                ChangelogItem("优化", "设定截止日期的未完成任务将在截止日之前的每一天持续展示（覆盖任务栏「今天 / 明天 / 7天」、日历月/周/日/日程视图及今日桌面小组件），并清晰标注距离截止还剩几天或逾期状态，不再仅在截止当天才出现"),
                ChangelogItem("新增", "为每条任务与笔记准确记录并展示「新建时间」与「最新编辑时间」（子任务、提醒与附件变更同步刷新编辑时间），任务栏新增快捷排序条与升降序切换，支持一键分别按「新建时间」和「最新编辑时间」排序"),
                ChangelogItem("优化", "重构编辑任务时的自定义提醒时刻与子任务独立提醒时刻选择器，替换为与设置截止时间完全一致的「时 / 分」双列滚轮弹窗，告别手动输入 HH:mm 格式")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.9",
            versionCode = 129,
            releaseTime = "2026-11-28 08:55",
            headline = "全组件专属矢量图标体系统一焕新，彻底告别重复使用应用图标",
            items = listOf(
                ChangelogItem("新增", "为此前默认复用应用图标的系统组件与外部入口全面配齐专属矢量图标：分享建任务、划词建任务、专注防干扰无障碍服务与拦截页（同步替换拦截护盾原 emoji）、专注前台计时服务、准时提醒调度与系统时间校准组件"),
                ChangelogItem("新增", "为 5 类通知场景设计统一 24dp 单色状态栏矢量图标（任务/日程提醒、每日摘要、专注计时、习惯打卡、防干扰拦截），状态栏一眼区分来源"),
                ChangelogItem("优化", "以拾程「瓷白钴蓝」视觉体系与高分辨率 96dp 矢量基准统一重绘全部 8 款桌面小组件图标与 3 项桌面快捷方式图标，完善四宫格预览卡片矢量徽章，并在「设置 → 手势、底栏与桌面小组件」新增图标一览，确保任意屏幕尺寸与密度下清晰锐利")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.8",
            versionCode = 128,
            releaseTime = "2026-11-28 08:05",
            headline = "将全部使用指南收纳至「设置 → 使用指南」专属版块，还你清爽任务列表",
            items = listOf(
                ChangelogItem("新增", "在「设置」中新增独立可折叠的「使用指南」版块，按「全部 / 任务与日程 / 专注与习惯 / 安全与数据」分类展示 12 篇功能说明（含「已归档与回收站的区别」），支持点击展开详阅与自定义排序"),
                ChangelogItem("优化", "不再在首次启动时向任务列表写入 11 条示例指南任务，并安全自动清理旧版未改动过的「使用指南」预设任务与空清单（如在其中建过个人任务则完整保留）")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.7",
            versionCode = 127,
            releaseTime = "2026-11-28 07:45",
            headline = "修复习惯打卡在 Android 14/15 及 OriginOS 下振动无反应的问题，精简新建任务页",
            items = listOf(
                ChangelogItem("修复", "重构习惯打卡触觉引擎，全面切换为 VibratorManager 并行马达 + 闹钟级通道（USAGE_ALARM）与硬件默认满幅脉冲（单次 85ms / 达成双段 / 里程碑三段），彻底解决静音、勿扰、省电或关闭通知/系统触感导致完全不振动的问题，并同步修复桌面小组件与通知栏打卡振动"),
                ChangelogItem("优化", "在「设置 → 提醒与通知」新增一键跳转系统「声音与振动」设置快捷入口，便于排查系统级全局静音开关"),
                ChangelogItem("优化", "移除新建/编辑任务界面的系统语音识别按钮及相关服务声明，界面更简洁（任务详情内的语音备忘录附件不受影响）")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.6",
            versionCode = 126,
            releaseTime = "2026-11-28 07:10",
            headline = "习惯打卡清晰触感振动与桌面小组件联动、统计页日/周/月/年区间筛选与全局转屏确认按钮",
            items = listOf(
                ChangelogItem("优化", "全面升级习惯打卡触觉振动体验：采用清晰分明的通知级触觉波形并支持在「设置 → 提醒与通知」独立开关与一键试震，桌面「今日习惯」小组件直接打卡同步触发振动反馈"),
                ChangelogItem("新增", "统计与成就页新增「日 / 周 / 月 / 年」日期区间选择器与区间数据看板，联动周度趋势图与月度热力表；专注历史明细支持按时间/时长排序以及按时长区间、模式与任务标签筛选"),
                ChangelogItem("优化", "将全屏专注同款高辨识度角落金边脉冲旋转确认按钮扩展至除全屏专注外的全应用所有页面（任务、日历、习惯、倒计时、统计、设置及各二级页面），横竖屏切换体验全局一致")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.5",
            versionCode = 125,
            releaseTime = "2026-11-28 05:50",
            headline = "任务专注支持正计时与倒计时、今日专注目标排除规则、窄屏附件优化与专属小组件图标",
            items = listOf(
                ChangelogItem("新增", "任务专注全面支持「番茄钟」「正计时」「倒计时（快捷档位/自定义分钟）」三种模式，可在任务详情直接选择模式开始专注，或在专注页点按任务标签随时关联与切换任务"),
                ChangelogItem("新增", "新增「不计入今日专注目标」设置（支持按吃饭、洗澡、家务等关键词自动匹配或按单条任务独立勾选），此类专注照常计入历史时间轴与月度热力表，但自动从今日专注目标进度中排除"),
                ChangelogItem("优化", "重构任务详情附件区「图片 / 文件 / 语音」按钮为三等分自适应图文磁贴，彻底解决窄屏手机下语音按钮被挤压错位的问题"),
                ChangelogItem("优化", "为全部 8 款桌面小组件与 3 项桌面快捷方式重绘专属功能图标与原生小组件预览卡片，并在组件顶部展示对应图标徽章，告别统一应用图标")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.4",
            versionCode = 124,
            releaseTime = "2026-11-27 08:08",
            headline = "统计页新增 GitHub 风格月度专注热力表与专注历史时间轴",
            items = listOf(
                ChangelogItem("新增", "统计与成就页新增「月度专注热力表」，按每日专注时长呈现 5 阶热力方块并展示当月累计时长、专注天数与月内连胜，点击任意日期方格即可展开当天专注详情弹窗并支持逐日翻看"),
                ChangelogItem("新增", "统计与成就页新增「专注历史明细」垂直时间轴，按日期分组展示每轮专注的精准起止时段（如 14:00 – 14:25）、专注时长、模式标签与关联任务，支持按番茄/正计时/倒计时筛选")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.3",
            versionCode = 123,
            releaseTime = "2026-11-27 07:25",
            headline = "全面优化日历月/周/日/日程视图切换流畅度，消除周期切换卡顿",
            items = listOf(
                ChangelogItem("优化", "重构日期算术引擎为 O(1) 零分配纯整数公历算法，并引入农历前缀表二分查找与按日缓存，大幅降低月视图与农历黄历主线程计算开销"),
                ChangelogItem("优化", "移除周/日/日程视图切换时的双份整页重挂载动画与黄历卡片双层重绘，改为轻量 GPU 位移过渡并拆分可跳过重组的月历单元格，消除点击左上角箭头切换周期时的明显卡顿与标题栏抖动")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.2",
            versionCode = 122,
            releaseTime = "2026-11-27 05:53",
            headline = "日历页新增关键字与日期搜索框，快速定位日程与任务",
            items = listOf(
                ChangelogItem("新增", "日历页面顶部新增实时搜索框，支持按关键字（标题、备注、地点、标签）及具体或相对日期（如 11/28、11月28日、明天、11/28 开会）快速检索日程与任务，并高亮匹配词"),
                ChangelogItem("新增", "搜索结果按日期清晰分组，支持按「全部 / 日程 / 任务」与「仅选中日」筛选，点击结果可直接编辑，点击定位按钮即可一键跳转至日历对应日期")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.1",
            versionCode = 121,
            releaseTime = "2026-11-27 05:32",
            headline = "习惯打卡新增轻微触觉振动反馈与成就达成动画",
            items = listOf(
                ChangelogItem("新增", "点击完成习惯打卡时触发细腻轻微的触觉振动反馈（支持里程碑连胜与数值型习惯步进微震），兼顾列表打卡、详情页打卡与近 30 天补卡"),
                ChangelogItem("新增", "打卡完成瞬间在习惯徽章周围绽放柔和星光波纹，并在顶部弹出短暂的「成就达成」动画横幅（自动识别连胜里程碑与今日全部达成，约 1.7 秒后平滑退场）")
            )
        ),
        AppReleaseNote(
            versionName = "1.6.0",
            versionCode = 120,
            releaseTime = "2026-11-27 05:24",
            headline = "设置页升级为单页可折叠小版块列表，支持自定义排序与默认展开",
            items = listOf(
                ChangelogItem("优化", "取消原有四大分类标签页，将全部 13 个设置小版块整合到设置同一页内，默认仅展示清爽的版块名称与图标，点击任意小版块标题即可平滑展开查看全部配置项"),
                ChangelogItem("新增", "设置页右上角新增「排序与展开」管理面板，支持拖动手柄或点击上下箭头自由调整全部小版块顺序，并可勾选需要「默认展开」直接展示的小版块（自动持久化保存，支持一键全展/全收/重置）")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.9",
            versionCode = 119,
            releaseTime = "2026-11-27 04:58",
            headline = "统计与成就页新增交互式「周度专注趋势」图表",
            items = listOf(
                ChangelogItem("新增", "统计页新增「周度专注趋势」卡片，采用原生 Compose 高帧率平滑单调曲线面积图（支持一键切换柱状分布图）、虚线网格、每日目标参考线与本周累计/日均/单日峰值汇总"),
                ChangelogItem("新增", "支持点按或横向拖动图表查看周一至周日每一天的精准专注分钟数、番茄数与达标状态，并支持切换回顾上周及历史各周专注趋势")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.8",
            versionCode = 118,
            releaseTime = "2026-11-27 04:50",
            headline = "修复专注竖屏时长标签竖排错乱，非全屏专注统一高辨识度旋转切换按钮",
            items = listOf(
                ChangelogItem("修复", "重构番茄钟「专注时长」「短休时长」「长休时长」三联调节卡片布局（标题/数值/加减按钮分层排布），彻底解决手机竖屏宽度下文字被挤压成单字竖排的问题"),
                ChangelogItem("优化", "非全屏专注页接入与全屏专注完全一致的物理方向监听与角落金边脉冲旋转确认按钮（54dp 悬浮圆钮），旋转手机时在对应角落醒目弹出，替代系统极小旋转角标，更醒目易点且与全屏无缝衔接")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.7",
            versionCode = 117,
            releaseTime = "2026-11-27 04:28",
            headline = "修复番茄钟专注/短休/长休时长步进错位并支持点按快捷设时",
            items = listOf(
                ChangelogItem("修复", "修复专注与长休时长减至最短 1 分钟后再点加号出现 6、11、16 等非 5 分钟整数倍错位的问题，现在加减严格对齐 5 分钟整档（1 ↔ 5 ↔ 10 ↔ 15…），且已偏移数值也会在加减时自动回归整档"),
                ChangelogItem("新增", "点击专注、短休或长休中间数字可直接弹出快捷选时弹窗，支持常用档位一键点选与自定义任意分钟数输入，并在到达上下限时自动灰显禁用对应加减按钮")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.6",
            versionCode = 116,
            releaseTime = "2026-11-27 04:15",
            headline = "四象限支持长按拖动任务卡片直接切换所属象限",
            items = listOf(
                ChangelogItem("新增", "四象限界面内已分配象限与「未分配象限」中的待办任务均支持长按卡片拖动，直接拖放到目标象限即可即时切换归属，并支持将象限内任务拖回未分配区"),
                ChangelogItem("新增", "拖动时提供跟手浮层卡片、目标象限高亮边框与微弹动效、触觉震动反馈及松手目标预览；当未分配列表向下滚动后拖动任务，顶部自动滑出快捷四象限拖放区便于一步归类"),
                ChangelogItem("优化", "优化四象限 2×2 卡片均衡高度与内部滚动布局，完整保留点击打开详情与快捷分配按钮，兼顾手势拖拽与点按操作")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.5",
            versionCode = 115,
            releaseTime = "2026-11-27 03:55",
            headline = "任务新增「回收站」功能，误删任务随时一键恢复",
            items = listOf(
                ChangelogItem("新增", "任务删除（含左滑删除、详情页删除、批量删除与清理已完成任务）默认安全移入「回收站」，完整保留子任务、提醒与附件，并同步取消生效中的通知提醒"),
                ChangelogItem("新增", "任务筛选栏与右上角 ⋮ 菜单均新增「回收站」入口及实时角标计数，支持单条或长按多选「一键恢复」「彻底删除」以及「清空回收站」"),
                ChangelogItem("优化", "回收站内任务支持点开查看详情并从顶部提示条直接恢复；同时自动从统计成就、搜索、日历、小组件与 ICS 导出中排除回收站任务")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.4",
            versionCode = 114,
            releaseTime = "2026-11-27 01:45",
            headline = "日历左右手势滑动切月、节假日徽章升级与每日农历宜忌建议",
            items = listOf(
                ChangelogItem("新增", "月视图日历卡片接入原生横向翻页手势（HorizontalPager），手指左右滑动即可跟手流畅切换上/下月（周视图同步支持左右滑动切周）"),
                ChangelogItem("新增", "内置离线传统黄历引擎（干支年/月/日柱、建除十二神、二十八宿与冲煞），在月/周/日视图选中任意日期时即时展示当天农历宜忌与黄历提点卡片"),
                ChangelogItem("优化", "全面升级日历格子农历显示与节假日标记：「休 / 班」采用高辨识度角标胶囊，补充常见公历节日标记，法定休假日附带柔光底色一眼可辨")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.3",
            versionCode = 113,
            releaseTime = "2026-11-27 01:25",
            headline = "专注与休息结束新增节律振动提醒与手动确认流转",
            items = listOf(
                ChangelogItem("新增", "一轮番茄专注、休息或倒计时结束时自动触发专属节律振动（专注完成三段振动、休息结束双段轻振）与高优先级完成通知提醒，并支持在番茄配置中随时开关"),
                ChangelogItem("优化", "「自动开始休息」与「休息后自动开始下一轮专注」默认关闭，阶段结束后停留在完成确认状态，由你手动点击「开始短/长休息」「开始下一轮专注」或「结束本轮」"),
                ChangelogItem("优化", "全屏专注页与极简黑夜主题同步支持完成确认状态展示与一键流转，阶段完成时自动柔和提亮以便清晰操作")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.2",
            versionCode = 112,
            releaseTime = "2026-11-25 20:05",
            headline = "习惯详情页每日定时提醒配置与 WorkManager 本地通知引擎",
            items = listOf(
                ChangelogItem("新增", "习惯详情页新增「每日定时提醒」配置卡片，支持一键开关、Material 3 24 小时制时钟精确选时、常用快捷时刻以及下次提醒倒计时预览"),
                ChangelogItem("新增", "接入独立 WorkManager 链式定时调度引擎（HabitReminderWorker），按习惯维度独立精准触发本地打卡通知，智能避开已完成、跳过与假期冻结日期，并在重启或改时后自动同步"),
                ChangelogItem("优化", "习惯打卡通知新增「立即打卡」与「10 分钟后再提醒」快捷操作，习惯列表与新建/编辑页同步升级提醒时刻展示与选时体验")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.1",
            versionCode = 111,
            releaseTime = "2026-11-25 19:45",
            headline = "日历日期块全面接入实时农历日期与完整二十四节气",
            items = listOf(
                ChangelogItem("新增", "内置高精度天文算法引擎，支持 1900–2100 年完整二十四节气（UTC+8 北京时间）精准实时计算"),
                ChangelogItem("新增", "日历月视图与周视图每个日期块下方均新增一行小号文字，实时展示农历日期（初一标示农历月份与微下划线）、二十四节气（青绿柔光胶囊高亮）及传统/法定节日"),
                ChangelogItem("优化", "选中日期详情栏、日视图顶部、日程视图分组标题及今日首页卡片同步展示节气与节日徽章，并支持跨午夜自动实时刷新今日定位")
            )
        ),
        AppReleaseNote(
            versionName = "1.5.0",
            versionCode = 110,
            releaseTime = "2026-11-25 07:25",
            headline = "番茄专注「极简黑夜」低光护眼主题与丝滑习惯详情转场",
            items = listOf(
                ChangelogItem("新增", "番茄专注新增「极简黑夜」主题（顶栏一键切换），进入专注状态后自动沉降至纯黑 OLED 背景并柔和降低表盘、数字、底栏及辅助卡片对比度，显著减少屏幕光对专注力的干扰；全屏专注同步联动"),
                ChangelogItem("优化", "彻底重构习惯详情页进入过渡：首帧直接复用内存实时流消除闪烁与重排，底栏采用无重排滑出层叠，搭配 M3 柔和微缩放浮现动效，进入与返回均顺滑自然")
            )
        ),
        AppReleaseNote(
            versionName = "1.4.4",
            versionCode = 109,
            releaseTime = "2026-11-25 06:33",
            headline = "习惯打卡满额锁定完成，防止多点误归零",
            items = listOf(
                ChangelogItem("修复", "修复习惯打卡（含数值累加型与单次打卡型）点满目标后再多点一下直接归零的问题，现在达成目标后立即标记为「✓ 已完成」并锁定不可再误点"),
                ChangelogItem("优化", "如需撤销误打卡，可点击进入该习惯详情页手动选择「重置今日打卡」或调整近 30 天记录")
            )
        ),
        AppReleaseNote(
            versionName = "1.4.3",
            versionCode = 108,
            releaseTime = "2026-11-24 04:15",
            headline = "修复全应用顶部双重留白，各板块布局更紧凑利落",
            items = listOf(
                ChangelogItem("修复", "修复根容器与各页面顶栏重复叠加状态栏内边距（StatusBar WindowInsets）导致的顶部大段空白问题，全部大板块与二级页面整体上移对齐"),
                ChangelogItem("优化", "收紧六大主板块顶栏高度与首屏上边距，同时移除任务页通知横幅隐藏时的占位空隙，屏效与视觉节奏更饱满")
            )
        ),
        AppReleaseNote(
            versionName = "1.4.2",
            versionCode = 107,
            releaseTime = "2026-11-24 03:45",
            headline = "全屏专注支持双击退出，界面更极致纯净",
            items = listOf(
                ChangelogItem("优化", "移除全屏专注界面的「退出全屏」按钮，改为双击全屏空白或表盘区域即可直接退出全屏，与双击进入全屏形成统一手势")
            )
        ),
        AppReleaseNote(
            versionName = "1.4.1",
            versionCode = 106,
            releaseTime = "2026-11-24 03:30",
            headline = "双击进入全屏专注与 5 首立体声治愈声景",
            items = listOf(
                ChangelogItem("优化", "专注页去除顶栏全屏按钮与声音按钮，改为双击计时卡片即可直接进入全屏专注，非全屏页面更清爽纯净"),
                ChangelogItem("优化", "将声音开关与选曲面板完整收纳至全屏专注内部，退出全屏时自动静音，避免后台残留播放"),
                ChangelogItem("新增", "重构 44.1kHz 立体声混响合成引擎，彻底告别刺耳杂音，内置「星夜钢琴」「月光八音盒」「空谷颂钵」「深夜细雨」「潮汐海风」5 首舒缓曲目与自然声景，支持无缝切换与偏好记忆")
            )
        ),
        AppReleaseNote(
            versionName = "1.4.0",
            versionCode = 105,
            releaseTime = "2026-11-23 20:50",
            headline = "专属启动动效、屏蔽直跳返回页、底栏丝滑切换与更新日志",
            items = listOf(
                ChangelogItem("新增", "定制冷启动品牌动画，启动瞬间平滑承接本地偏好加载与资源预热"),
                ChangelogItem("新增", "正式建立版本迭代号与「更新日志」页面，完整记录每次版本号、更新时间与改动明细"),
                ChangelogItem("优化", "专注屏蔽升级「使用情况 + 显示在其他应用上层」双持久授权，授权一次永久生效，切到非白名单应用时直接跳转拦截返回页（含原生全屏护盾兜底）"),
                ChangelogItem("优化", "重构底部导航为常驻保活切换架构，并引入后台降采样图片缓存，消除主线程解码与日历重建导致的切页卡顿")
            )
        ),
        AppReleaseNote(
            versionName = "1.3.0",
            versionCode = 104,
            releaseTime = "2026-11-23 06:05",
            headline = "冷启动零闪屏、清后台专注续航与屏蔽精准度重构",
            items = listOf(
                ChangelogItem("修复", "冷启动不再因本地偏好尚未读取完成而短暂闪现新手引导"),
                ChangelogItem("新增", "专注计时运行快照持久化，暂停或专注中划掉后台重新打开后完整保留进度"),
                ChangelogItem("优化", "引入使用情况访问持久权限作为专注屏蔽主引擎，无需每次重新开启无障碍"),
                ChangelogItem("修复", "修复专注暂停后仍在屏蔽、切换应用数秒延迟，以及误拦截「Android 系统」等非桌面系统组件的问题")
            )
        ),
        AppReleaseNote(
            versionName = "1.2.1",
            versionCode = 103,
            releaseTime = "2026-11-21 05:45",
            headline = "专注白名单应用图标与 120fps 流畅度优化",
            items = listOf(
                ChangelogItem("新增", "应用屏蔽白名单支持异步加载真实应用图标与内存缓存，附带实时搜索、分类筛选与一键恢复默认"),
                ChangelogItem("优化", "采用轻量固定高度列表行与本地乐观即时切换，彻底消除白名单滑动卡顿与点击延迟")
            )
        ),
        AppReleaseNote(
            versionName = "1.2.0",
            versionCode = 102,
            releaseTime = "2026-11-21 04:30",
            headline = "真全屏专注转屏确认、全应用返回状态保留与 M3 转场",
            items = listOf(
                ChangelogItem("优化", "专注真全屏覆层彻底隐藏底栏与系统栏，进入即锁定方向，旋转后在对应角落弹出动效确认按钮，点按后才切换横竖屏"),
                ChangelogItem("修复", "修复日历日视图编辑日程返回重置为月视图的问题，并同步修复全应用 9 个页面的返回状态保留"),
                ChangelogItem("新增", "全场景接入 Material 3 Emphasized Shared Axis X/Y/Z 方向感知过渡动画")
            )
        ),
        AppReleaseNote(
            versionName = "1.1.0",
            versionCode = 101,
            releaseTime = "2026-11-20 18:20",
            headline = "视觉美学与交互动效全面精修",
            items = listOf(
                ChangelogItem("优化", "重绘专属应用图标与多套氛围视觉卡片，升级深蓝/青绿/琥珀三色主题与字体层级"),
                ChangelogItem("新增", "任务完成勾选烟花动效、呼吸感专注表盘、弹簧按压缩放与习惯进度环微交互")
            )
        ),
        AppReleaseNote(
            versionName = "1.0.0",
            versionCode = 100,
            releaseTime = "2026-11-19 12:00",
            headline = "拾程首个正式版上线",
            items = listOf(
                ChangelogItem("新增", "纯本地优先个人规划工具：任务清单、四象限/看板、公农历日历、习惯打卡、番茄专注、课程表与倒计时"),
                ChangelogItem("新增", "本地自动备份与快照恢复、ICS/CSV 导入导出、应用锁及 8 款高频桌面小组件")
            )
        )
    )
}
