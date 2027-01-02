package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.CompletedTaskRecordEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus

/**
 * Unified reference to a prerequisite or dependent node, which may be either a parent [TaskEntity]
 * (`nodeId > 0`) or a [SubtaskEntity] (`nodeId = FocusGoalFilter.encodeSubtaskFocusId(subtask.id) <= -100_000L`).
 */
@Immutable
data class PrerequisiteNodeRef(
    val nodeId: Long,
    val title: String,
    val parentTaskId: Long? = null,
    val parentTitle: String? = null
) {
    val isSubtask: Boolean
        get() = FocusGoalFilter.isEncodedSubtaskFocusId(nodeId)

    val subtaskId: Long?
        get() = FocusGoalFilter.decodeSubtaskId(nodeId)

    val displayTitle: String
        get() = title.ifBlank { if (isSubtask) "(无标题子任务)" else "(无标题)" }

    val displayLabel: String
        get() = if (isSubtask && !parentTitle.isNullOrBlank()) {
            "${displayTitle}（${parentTitle}）"
        } else {
            displayTitle
        }
}

/**
 * Pure domain engine for Task Prerequisites ("前置任务锁"):
 * Supports full interoperability across parent tasks and subtasks:
 * - Same-parent subtask -> subtask
 * - Cross-parent subtask -> subtask
 * - Parent task -> other parent's subtask
 * - Subtask -> other parent task
 * - Parent task -> parent task
 *
 * Uses signed node IDs in JSON (`taskId > 0` for parent tasks, `FocusGoalFilter.encodeSubtaskFocusId(subtaskId)`
 * for subtasks) for 100% backward compatibility with existing backups and preferences.
 */
object TaskDependencyEngine {

    private val ENTRY_REGEX = Regex("\"(-?\\d+)\"\\s*:\\s*(?:\\[([^\\]]*)\\]|(-?\\d+))")
    private val NUM_REGEX = Regex("-?\\d+")

    fun isValidNodeId(nodeId: Long): Boolean =
        nodeId > 0L || FocusGoalFilter.isEncodedSubtaskFocusId(nodeId)

    fun encodeSubtaskNodeId(subtaskId: Long): Long =
        FocusGoalFilter.encodeSubtaskFocusId(subtaskId)

    fun decodeSubtaskNodeId(nodeId: Long): Long? =
        FocusGoalFilter.decodeSubtaskId(nodeId)

    /**
     * Parses JSON `{"<nodeId>": [prereqNodeId1, prereqNodeId2]}` into a clean map.
     * Supports both positive parent task IDs and negative encoded subtask IDs.
     * Drops invalid IDs and self-references.
     */
    fun parsePrerequisites(rawJson: String?): Map<Long, List<Long>> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<Long, List<Long>>()
        for (match in ENTRY_REGEX.findAll(rawJson)) {
            val nodeId = match.groupValues[1].toLongOrNull() ?: continue
            if (!isValidNodeId(nodeId)) continue
            val arrBody = match.groupValues[2]
            val singleVal = match.groupValues[3]
            val list = mutableListOf<Long>()
            if (singleVal.isNotEmpty()) {
                val pid = singleVal.toLongOrNull() ?: 0L
                if (isValidNodeId(pid) && pid != nodeId) list.add(pid)
            } else if (arrBody.isNotBlank()) {
                for (numMatch in NUM_REGEX.findAll(arrBody)) {
                    val pid = numMatch.value.toLongOrNull() ?: continue
                    if (isValidNodeId(pid) && pid != nodeId && pid !in list) {
                        list.add(pid)
                    }
                }
            }
            if (list.isNotEmpty()) {
                result[nodeId] = list
            }
        }
        return result
    }

    fun serializePrerequisites(map: Map<Long, List<Long>>): String {
        val entries = buildList {
            map.forEach { (nodeId, prereqs) ->
                if (!isValidNodeId(nodeId)) return@forEach
                val clean = prereqs.filter { isValidNodeId(it) && it != nodeId }.distinct()
                if (clean.isNotEmpty()) {
                    add("\"$nodeId\":[${clean.joinToString(",")}]")
                }
            }
        }
        return "{${entries.joinToString(",")}}"
    }

    /**
     * Returns true if setting [nodeId] to depend on [candidatePrereqId] would create a cycle
     * or structural parent-child deadlock:
     * - Rejects self-dependency (`nodeId == candidatePrereqId`).
     * - Rejects direct own-parent / own-child links (`S -> P` or `P -> S` where `S.taskId == P`).
     * - Traverses explicit prerequisite edges, subtask lock-inheritance edges (`S -> S.taskId`),
     *   and parent completion dependency edges (`P -> external prerequisites of P's subtasks`)
     *   to prevent cross-parent deadlocks such as `P2 -> P1` combined with `S1 (under P1) -> P2`
     *   or `P1 -> S2 (under P2)` combined with `P2 -> S1 (under P1)`.
     */
    fun wouldCreateCycle(
        nodeId: Long,
        candidatePrereqId: Long,
        prerequisitesMap: Map<Long, List<Long>>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): Boolean {
        if (!isValidNodeId(nodeId) || !isValidNodeId(candidatePrereqId)) return false
        if (nodeId == candidatePrereqId) return true

        val nodeSubId = decodeSubtaskNodeId(nodeId)
        val candSubId = decodeSubtaskNodeId(candidatePrereqId)
        val nodeOwnParentId = nodeSubId?.let { subtasksById[it]?.taskId }
        val candOwnParentId = candSubId?.let { subtasksById[it]?.taskId }
        if (nodeOwnParentId != null && candidatePrereqId == nodeOwnParentId) return true
        if (candOwnParentId != null && nodeId > 0L && candOwnParentId == nodeId) return true

        // If a subtask depends on an external node (not a sibling under the same parent),
        // its parent task also effectively depends on candidatePrereqId for completion.
        val isSiblingDependency = nodeOwnParentId != null && candOwnParentId == nodeOwnParentId
        val forbiddenTargets = HashSet<Long>(2).apply {
            add(nodeId)
            if (nodeOwnParentId != null && nodeOwnParentId > 0L && !isSiblingDependency) {
                add(nodeOwnParentId)
            }
        }
        val subtasksByParent: Map<Long, List<SubtaskEntity>> = if (subtasksById.isNotEmpty()) {
            subtasksById.values.groupBy { it.taskId }
        } else {
            emptyMap()
        }

        val visited = HashSet<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(candidatePrereqId)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (!visited.add(cur)) continue
            val directPrereqs = prerequisitesMap[cur].orEmpty()
            for (p in directPrereqs) {
                if (p in forbiddenTargets) return true
                if (p !in visited) queue.add(p)
            }
            val curSubId = decodeSubtaskNodeId(cur)
            if (curSubId != null) {
                val parentId = subtasksById[curSubId]?.taskId
                if (parentId != null && parentId > 0L) {
                    if (parentId in forbiddenTargets) return true
                    if (parentId !in visited) queue.add(parentId)
                }
            } else if (cur > 0L && subtasksByParent.isNotEmpty()) {
                val children = subtasksByParent[cur].orEmpty()
                for (sub in children) {
                    val encodedSub = encodeSubtaskNodeId(sub.id)
                    val subPrereqs = prerequisitesMap[encodedSub].orEmpty()
                    for (p in subPrereqs) {
                        if (p == cur) continue
                        val pSubId = decodeSubtaskNodeId(p)
                        if (pSubId != null && subtasksById[pSubId]?.taskId == cur) continue
                        if (p in forbiddenTargets) return true
                        if (p !in visited) queue.add(p)
                    }
                }
            }
        }
        return false
    }

    fun extractCompletedRecordIds(records: List<CompletedTaskRecordEntity>): Set<Long> {
        val ids = HashSet<Long>(records.size * 2)
        records.forEach { rec ->
            ids.add(rec.taskId)
            if (rec.completedAt > 0L && rec.taskId < 0L) {
                val origTaskId = CompletedTaskLedger.decodeRecurringTaskId(rec.taskId)
                val origSubId = if (origTaskId == null) CompletedTaskLedger.decodeRecurringSubtaskId(rec.taskId) else null
                if (origTaskId != null || origSubId != null) {
                    val completedDate = DateTimeUtil.fromMillis(rec.completedAt)
                    if (origTaskId != null) {
                        ids.add(CompletedTaskLedger.recurringOccurrenceRecordId(origTaskId, completedDate))
                    }
                    if (origSubId != null) {
                        ids.add(CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(origSubId, completedDate))
                    }
                }
            }
        }
        return ids
    }

    fun resolveNodeRef(
        nodeId: Long,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): PrerequisiteNodeRef? {
        if (nodeId > 0L) {
            val task = tasksById[nodeId] ?: return null
            return PrerequisiteNodeRef(
                nodeId = task.id,
                title = task.title,
                parentTaskId = null,
                parentTitle = null
            )
        }
        val subId = decodeSubtaskNodeId(nodeId) ?: return null
        val sub = subtasksById[subId] ?: return null
        val parent = tasksById[sub.taskId]
        return PrerequisiteNodeRef(
            nodeId = nodeId,
            title = sub.title,
            parentTaskId = sub.taskId,
            parentTitle = parent?.title
        )
    }

    /**
     * Checks whether a single parent prerequisite task is considered satisfied (unblocked).
     * - Deleted / Archived / Trashed / Purged / Done tasks do NOT block.
     * - Recurring TODO tasks are considered satisfied for today once completed today
     *   (recorded in [CompletedTaskLedger]).
     */
    fun isPrerequisiteSatisfied(
        prereqTask: TaskEntity?,
        completedRecordIds: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today()
    ): Boolean {
        if (prereqTask == null) return true
        if (prereqTask.isNote) return true
        if (prereqTask.status != TaskStatus.TODO) return true
        if (!prereqTask.recurrenceRule.isNullOrBlank()) {
            val recurringTodayId = CompletedTaskLedger.recurringOccurrenceRecordId(prereqTask.id, today)
            if (recurringTodayId in completedRecordIds) return true
        }
        return false
    }

    private fun isParentActiveForSubtask(parent: TaskEntity): Boolean =
        !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)

    /**
     * Checks whether a single node (parent task or subtask) is satisfied (unblocked).
     */
    fun isNodeSatisfied(
        nodeId: Long,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordIds: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today()
    ): Boolean {
        if (nodeId > 0L) {
            return isPrerequisiteSatisfied(tasksById[nodeId], completedRecordIds, today)
        }
        val subId = decodeSubtaskNodeId(nodeId) ?: return true
        val sub = subtasksById[subId] ?: return true
        val parent = tasksById[sub.taskId] ?: return true
        if (!isParentActiveForSubtask(parent)) return true
        if (sub.isDone) return true
        if (!sub.recurrenceRule.isNullOrBlank()) {
            val recurringSubTodayId = CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(sub.id, today)
            if (recurringSubTodayId in completedRecordIds) return true
        }
        return false
    }

    /**
     * Returns all currently unfinished prerequisite nodes (parent tasks or subtasks) blocking [nodeId].
     * - When [nodeId] is a subtask, it checks BOTH its direct prerequisites AND any prerequisites
     *   inherited from its parent task (deduplicated).
     * - When [nodeId] is a parent task and [includeUndoneSubtaskPrerequisites] is true (used on completion paths),
     *   it also checks unsatisfied external prerequisites of its undone subtasks (excluding same-parent siblings
     *   that will be completed together with the parent), so completing the parent cannot bypass a locked subtask.
     * Empty list means [nodeId] is unlocked and ready to start/complete.
     */
    fun blockingPrerequisitesForNode(
        nodeId: Long,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        prerequisitesMap: Map<Long, List<Long>>,
        completedRecordIds: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today(),
        includeUndoneSubtaskPrerequisites: Boolean = false
    ): List<PrerequisiteNodeRef> {
        if (!isValidNodeId(nodeId) || prerequisitesMap.isEmpty()) return emptyList()
        val effectivePrereqIds: List<Long> = if (nodeId > 0L) {
            val target = tasksById[nodeId]
            if (target != null && (target.isNote || target.status != TaskStatus.TODO)) return emptyList()
            val ownPrereqs = prerequisitesMap[nodeId].orEmpty()
            if (!includeUndoneSubtaskPrerequisites || subtasksById.isEmpty()) {
                ownPrereqs
            } else {
                val subExternalPrereqs = mutableListOf<Long>()
                subtasksById.values.forEach { sub ->
                    if (sub.taskId != nodeId || sub.isDone) return@forEach
                    val encodedSub = encodeSubtaskNodeId(sub.id)
                    prerequisitesMap[encodedSub].orEmpty().forEach { pid ->
                        if (pid == nodeId) return@forEach
                        val pidSubId = decodeSubtaskNodeId(pid)
                        if (pidSubId != null && subtasksById[pidSubId]?.taskId == nodeId) return@forEach
                        subExternalPrereqs.add(pid)
                    }
                }
                if (subExternalPrereqs.isEmpty()) ownPrereqs
                else if (ownPrereqs.isEmpty()) subExternalPrereqs.distinct()
                else (ownPrereqs + subExternalPrereqs).distinct()
            }
        } else {
            val subId = decodeSubtaskNodeId(nodeId) ?: return emptyList()
            val sub = subtasksById[subId] ?: return emptyList()
            if (sub.isDone) return emptyList()
            val parent = tasksById[sub.taskId]
            if (parent != null && !isParentActiveForSubtask(parent)) return emptyList()
            val ownPrereqs = prerequisitesMap[nodeId].orEmpty()
            val parentPrereqs = prerequisitesMap[sub.taskId].orEmpty()
            if (ownPrereqs.isEmpty()) parentPrereqs
            else if (parentPrereqs.isEmpty()) ownPrereqs
            else (ownPrereqs + parentPrereqs).distinct()
        }
        if (effectivePrereqIds.isEmpty()) return emptyList()
        return effectivePrereqIds.mapNotNull { pid ->
            if (!isNodeSatisfied(pid, tasksById, subtasksById, completedRecordIds, today)) {
                resolveNodeRef(pid, tasksById, subtasksById)
            } else null
        }
    }

    /**
     * Legacy convenience helper returning unfinished parent-task prerequisites blocking a parent task.
     */
    fun blockingPrerequisites(
        taskId: Long,
        tasksById: Map<Long, TaskEntity>,
        prerequisitesMap: Map<Long, List<Long>>,
        completedRecordIds: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today()
    ): List<TaskEntity> {
        if (taskId <= 0L) return emptyList()
        val target = tasksById[taskId]
        if (target != null && (target.isNote || target.status != TaskStatus.TODO)) return emptyList()
        val prereqIds = prerequisitesMap[taskId].orEmpty()
        if (prereqIds.isEmpty()) return emptyList()
        return prereqIds.mapNotNull { pid ->
            if (pid <= 0L) return@mapNotNull null
            val pt = tasksById[pid]
            if (pt != null && !isPrerequisiteSatisfied(pt, completedRecordIds, today)) pt else null
        }
    }

    fun lockedTaskIds(
        tasks: List<TaskEntity>,
        prerequisitesMap: Map<Long, List<Long>>,
        completedRecordIds: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today(),
        subtasks: List<SubtaskEntity> = emptyList()
    ): Set<Long> {
        if (prerequisitesMap.isEmpty()) return emptySet()
        val byId = tasks.associateBy { it.id }
        val subsById = subtasks.associateBy { it.id }
        val locked = HashSet<Long>()
        prerequisitesMap.keys.forEach { nid ->
            if (nid > 0L && blockingPrerequisitesForNode(nid, byId, subsById, prerequisitesMap, completedRecordIds, today).isNotEmpty()) {
                locked.add(nid)
            }
        }
        return locked
    }

    /**
     * Active TODO parent tasks and undone subtasks (under active TODO parents) that directly
     * depend on [prereqNodeId].
     */
    fun downstreamDependentNodes(
        prereqNodeId: Long,
        tasks: List<TaskEntity>,
        subtasks: List<SubtaskEntity> = emptyList(),
        prerequisitesMap: Map<Long, List<Long>>
    ): List<PrerequisiteNodeRef> {
        if (!isValidNodeId(prereqNodeId) || prerequisitesMap.isEmpty()) return emptyList()
        val tasksById = tasks.associateBy { it.id }
        val subsById = subtasks.associateBy { it.id }
        return prerequisitesMap.entries.mapNotNull { (dependentId, prereqs) ->
            if (prereqNodeId !in prereqs) return@mapNotNull null
            if (dependentId > 0L) {
                val t = tasksById[dependentId] ?: return@mapNotNull null
                if (t.isNote || t.status != TaskStatus.TODO) return@mapNotNull null
                PrerequisiteNodeRef(nodeId = t.id, title = t.title)
            } else {
                val subId = decodeSubtaskNodeId(dependentId) ?: return@mapNotNull null
                val s = subsById[subId] ?: return@mapNotNull null
                if (s.isDone) return@mapNotNull null
                val p = tasksById[s.taskId] ?: return@mapNotNull null
                if (!isParentActiveForSubtask(p)) return@mapNotNull null
                PrerequisiteNodeRef(
                    nodeId = dependentId,
                    title = s.title,
                    parentTaskId = p.id,
                    parentTitle = p.title
                )
            }
        }
    }

    /**
     * Legacy helper returning active TODO parent tasks that directly depend on [prereqTaskId].
     */
    fun downstreamDependentTasks(
        prereqTaskId: Long,
        tasks: List<TaskEntity>,
        prerequisitesMap: Map<Long, List<Long>>
    ): List<TaskEntity> {
        if (prereqTaskId <= 0L || prerequisitesMap.isEmpty()) return emptyList()
        val byId = tasks.associateBy { it.id }
        return prerequisitesMap.entries.mapNotNull { (dependentId, prereqs) ->
            if (dependentId > 0L && prereqTaskId in prereqs) {
                byId[dependentId]?.takeIf { !it.isNote && it.status == TaskStatus.TODO }
            } else null
        }
    }

    /**
     * Finds active TODO parent tasks and undone subtasks that directly depended on any node in
     * [completedNodeIds] and now have ZERO remaining unfinished prerequisites.
     */
    fun nodesNewlyUnlockedByCompleting(
        completedNodeIds: Set<Long>,
        tasksAfterCompletion: List<TaskEntity>,
        subtasksAfterCompletion: List<SubtaskEntity>,
        prerequisitesMap: Map<Long, List<Long>>,
        completedRecordIdsAfter: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today()
    ): List<PrerequisiteNodeRef> {
        if (completedNodeIds.isEmpty() || prerequisitesMap.isEmpty()) return emptyList()
        val tasksById = tasksAfterCompletion.associateBy { it.id }
        val subsById = subtasksAfterCompletion.associateBy { it.id }
        return prerequisitesMap.entries.mapNotNull { (dependentId, prereqs) ->
            if (prereqs.none { it in completedNodeIds }) return@mapNotNull null
            if (dependentId in completedNodeIds) return@mapNotNull null
            val ref = if (dependentId > 0L) {
                val depTask = tasksById[dependentId] ?: return@mapNotNull null
                if (depTask.isNote || depTask.status != TaskStatus.TODO) return@mapNotNull null
                PrerequisiteNodeRef(nodeId = depTask.id, title = depTask.title)
            } else {
                val subId = decodeSubtaskNodeId(dependentId) ?: return@mapNotNull null
                val depSub = subsById[subId] ?: return@mapNotNull null
                if (depSub.isDone) return@mapNotNull null
                val parent = tasksById[depSub.taskId] ?: return@mapNotNull null
                if (!isParentActiveForSubtask(parent)) return@mapNotNull null
                PrerequisiteNodeRef(
                    nodeId = dependentId,
                    title = depSub.title,
                    parentTaskId = parent.id,
                    parentTitle = parent.title
                )
            }
            val stillBlocking = blockingPrerequisitesForNode(
                nodeId = dependentId,
                tasksById = tasksById,
                subtasksById = subsById,
                prerequisitesMap = prerequisitesMap,
                completedRecordIds = completedRecordIdsAfter,
                today = today
            )
            if (stillBlocking.isEmpty()) ref else null
        }
    }

    /**
     * Legacy helper returning parent tasks newly unlocked by completing [completedTaskId].
     */
    fun tasksNewlyUnlockedByCompleting(
        completedTaskId: Long,
        tasksAfterCompletion: List<TaskEntity>,
        prerequisitesMap: Map<Long, List<Long>>,
        completedRecordIdsAfter: Set<Long> = emptySet(),
        today: DateYmd = DateTimeUtil.today()
    ): List<TaskEntity> {
        if (completedTaskId <= 0L || prerequisitesMap.isEmpty()) return emptyList()
        val byId = tasksAfterCompletion.associateBy { it.id }
        return prerequisitesMap.entries.mapNotNull { (dependentId, prereqs) ->
            if (dependentId <= 0L || completedTaskId !in prereqs) return@mapNotNull null
            val depTask = byId[dependentId] ?: return@mapNotNull null
            if (depTask.isNote || depTask.status != TaskStatus.TODO) return@mapNotNull null
            val stillBlocking = blockingPrerequisites(
                taskId = dependentId,
                tasksById = byId,
                prerequisitesMap = prerequisitesMap,
                completedRecordIds = completedRecordIdsAfter,
                today = today
            )
            if (stillBlocking.isEmpty()) depTask else null
        }
    }
}
