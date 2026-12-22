package ai.antigem.data.agent

import ai.antigem.data.agent.agy.AgyCommands
import ai.antigem.data.agent.codex.CodexProcesses
import ai.antigem.data.agent.codex.CodexTranscript
import ai.antigem.data.agent.dsh.DshCommands
import ai.antigem.data.agent.opencode.OpenCodeTranscript
import ai.antigem.domain.model.AgentKind
import exa.language_server_pb.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunningCommandTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test fun visibilityChangesWithoutAnotherServerEvent() = runTest {
        val command = RunningCommand(AgentKind.DSH, "chat", "job", "sleep", 1_000L, true)
        val rows = flowOf(listOf(command)).afterCommandDelay { currentTime + 1_000L }.toList()
        assertEquals(listOf(emptyList(), listOf(command)), rows)
        assertEquals(5_000L, currentTime)
    }

    @Test fun agyTaskSurvivesPagingAndLateListCannotUndoExit() {
        val live = AgyCommands()
        live.select("a")
        val task = TaskSnapshot(task_id = "task-3", tool_name = "run_command", step_index = 7,
            start_time = Timestamp(seconds = 10))
        val page = AgentStateUpdate(conversation_id = "a", main_trajectory_update = TrajectoryUpdate(
            steps_update = StepsUpdate(indices = listOf(990), steps = listOf(Step()), total_length = 991)))
        val token = requireNotNull(live.accept("a", page, true))
        live.snapshot("a", token, listOf(task, task.copy(task_id = "other", tool_name = "subagent")))
        assertEquals(10_000L, live.commands.value.single().startedAtMs)
        val pending = requireNotNull(live.accept("a", page, true))
        assertEquals("task-3", live.commands.value.single().id)
        live.accept("a", page.copy(background_tasks_update = BackgroundTasksUpdate(total_length = 0)), false)
        live.snapshot("a", pending, listOf(task))
        assertTrue(live.commands.value.isEmpty())
    }

    @Test fun agyDetachmentKeepsOneCommandAndAbsoluteStep() {
        val live = AgyCommands()
        live.select("a")
        val step = Step(type = CortexStepType.CORTEX_STEP_TYPE_RUN_COMMAND,
            status = CortexStepStatus.CORTEX_STEP_STATUS_RUNNING,
            metadata = CortexStepMetadata(started_at = Timestamp(seconds = 3)),
            run_command = CortexStepRunCommand(command_line = "npm run dev"))
        val frame = AgentStateUpdate(conversation_id = "a", status = CascadeRunStatus.CASCADE_RUN_STATUS_RUNNING,
            main_trajectory_update = TrajectoryUpdate(steps_update =
                StepsUpdate(indices = listOf(587), steps = listOf(step), total_length = 588)))
        live.accept("a", frame, true)
        assertEquals(587, live.commands.value.single().stepIndex)
        val task = TaskSnapshot(task_id = "one", tool_name = "run_command", step_index = 587)
        val finished = step.copy(status = CortexStepStatus.CORTEX_STEP_STATUS_DONE)
        live.accept("a", frame.copy(main_trajectory_update = TrajectoryUpdate(steps_update =
            StepsUpdate(indices = listOf(587), steps = listOf(finished), total_length = 588)),
            background_tasks_update = BackgroundTasksUpdate(
            indices = listOf(0), total_length = 1, background_tasks = listOf(BackgroundTask(task_snapshot = task)))), false)
        val detached = live.commands.value.single()
        assertTrue(detached.isBackground)
        assertEquals(3_000L, detached.startedAtMs)
        assertEquals(RunningCommandKillScope.COMMAND, detached.killScope)
    }

    @Test fun dshSettlementWinsOverInFlightSnapshot() = runTest {
        val live = DshCommands()
        live.select("a")
        val job = json("""{"jobId":"j","label":"sleep"}""")
        live.event("a", "job/registered", job, 100L)
        live.event("a", "turn/end", null, null)
        assertTrue(live.commands.value.single().isBackground)
        live.refresh("a", { false }) {
            live.event("a", "job/settled", job, 200L)
            listOf(json("""{"id":"j","label":"sleep"}"""))
        }
        assertTrue(live.commands.value.isEmpty())
        live.select("b")
        live.event("a", "job/registered", job, 300L)
        assertTrue(live.commands.value.isEmpty())
    }

    @Test fun codexInterruptedTurnDoesNotReviveOnHistoryLoad() {
        val chat = CodexTranscript("thread")
        val item = """{"id":"c","type":"commandExecution","command":"sleep 30","status":"inProgress"}"""
        val turn = json("""{"id":"t","status":"inProgress","items":[$item]}""")
        chat.loadHistory(listOf(turn), active = true)
        val first = chat.runningCommands(emptySet()).single()
        assertTrue(chat.runningCommands(setOf("c")).isEmpty())
        chat.loadHistory(listOf(turn), active = true)
        assertEquals(first, chat.runningCommands(emptySet()).single())
        chat.loadHistory(listOf(turn), active = false)
        assertTrue(chat.runningCommands(emptySet()).isEmpty())
    }

    @Test fun agyGenericCommandHandsOffBeforeTaskListAndExitsWhileIdle() {
        val live = AgyCommands()
        live.select("a")
        val step = Step(type = CortexStepType.CORTEX_STEP_TYPE_GENERIC,
            status = CortexStepStatus.CORTEX_STEP_STATUS_RUNNING,
            metadata = CortexStepMetadata(started_at = Timestamp(seconds = 12),
                tool_call = ChatToolCall(id = "call_1", name = "run_command")),
            generic = CortexStepGeneric(args = mapOf("CommandLine" to "sleep 14", "WaitMsBeforeAsync" to "10000")))
        fun frame(value: Step) = AgentStateUpdate(conversation_id = "a", status = CascadeRunStatus.CASCADE_RUN_STATUS_RUNNING,
            main_trajectory_update = TrajectoryUpdate(steps_update =
                StepsUpdate(indices = listOf(2), steps = listOf(value), total_length = 3)))
        live.accept("a", frame(step.copy(status = CortexStepStatus.CORTEX_STEP_STATUS_PENDING)), true)
        assertTrue(live.commands.value.isEmpty())
        live.accept("a", frame(step), false)
        assertEquals("sleep 14", live.commands.value.single().command)
        live.accept("a", AgentStateUpdate(conversation_id = "a"), false)
        assertEquals("call_1", live.commands.value.single().id)
        val task = TaskSnapshot(task_id = "a/task-2", tool_name = "run_command", step_index = 2)
        live.accept("a", frame(step.copy(task_details = TaskDetails(id = task.task_id))), false)
        assertTrue(live.commands.value.single().isBackground)
        val idle = AgentStateUpdate(conversation_id = "a", status = CascadeRunStatus.CASCADE_RUN_STATUS_IDLE)
        val snapshot = idle.copy(background_tasks_update = BackgroundTasksUpdate(indices = listOf(0),
            total_length = 1, background_tasks = listOf(BackgroundTask(task_snapshot = task, step = step))))
        live.accept("a", snapshot, false)
        live.disconnected("a")
        live.accept("a", snapshot, true)
        live.accept("a", idle, false)
        assertEquals(12_000L, live.commands.value.single().startedAtMs)
        live.accept("a", idle.copy(background_tasks_update = BackgroundTasksUpdate()), false)
        assertTrue(live.commands.value.isEmpty())
    }

    @Test fun agyMissedLaunchRequestsOneAuthoritativeListAndSwitchInvalidatesIt() {
        val live = AgyCommands()
        live.select("a")
        val step = Step(type = CortexStepType.CORTEX_STEP_TYPE_GENERIC,
            status = CortexStepStatus.CORTEX_STEP_STATUS_RUNNING,
            task_details = TaskDetails(id = "a/task-8"),
            generic = CortexStepGeneric(args = mapOf("CommandLine" to "sleep 18")))
        val frame = AgentStateUpdate(conversation_id = "a", status = CascadeRunStatus.CASCADE_RUN_STATUS_RUNNING,
            main_trajectory_update = TrajectoryUpdate(steps_update =
                StepsUpdate(indices = listOf(8), steps = listOf(step), total_length = 9)))
        val token = requireNotNull(live.accept("a", frame, false))
        val task = TaskSnapshot(task_id = "a/task-8", tool_name = "run_command", step_index = 8)
        live.snapshot("a", token, listOf(task))
        assertEquals("a/task-8", live.commands.value.single().id)
        assertEquals(null, live.accept("a", frame, false))
        val pending = requireNotNull(live.accept("a", frame, true))
        live.select("b")
        live.snapshot("a", pending, listOf(task))
        assertTrue(live.commands.value.isEmpty())
    }

    @Test fun openCodeInboxSettlesOriginalShellCard() {
        val chat = OpenCodeTranscript("s")
        chat.apply("session.execution.started", json("""{"sessionID":"s"}"""))
        chat.apply("session.step.started", json("""{"sessionID":"s","assistantMessageID":"m"}"""))
        chat.apply("session.tool.called", json("""{"assistantMessageID":"m","name":"shell","id":"c","input":{"command":"sleep 20"}}"""))
        chat.apply("session.tool.success", json("""{"assistantMessageID":"m","id":"c","metadata":{"status":"running","shellID":"sh_7"}}"""))
        val result = json("""{"inboxID":"msg_2","sessionID":"s","item":{"type":"synthetic","payload":{
            "text":"<shell id=\"sh_7\" state=\"completed\">\ndone\n</shell>",
            "metadata":{"source":"shell","shellID":"sh_7","state":"completed","exit":0}}}}""")
        assertTrue(chat.apply("session.inbox.enqueued", result))
        val shell = chat.toChatMessages("s").flatMap { it.toolCalls }.single { it.name == "shell" }
        assertTrue(shell.output, shell.output.endsWith("Exit code 0\ndone"))
    }

    @Test fun openCodeShellIdentitySurvivesDetachment() {
        fun decode(extra: String) = decodeBridgeCommands(
            """[{"call":"c","label":"sleep 20","shell":"sh_7","started":1000$extra}]""", AgentKind.OPENCODE, "s").single()
        val foreground = decode("")
        val background = decode(""","task":"sh_7"""")
        assertEquals(foreground.copy(isBackground = true), background)
        assertEquals(RunningCommandKillScope.COMMAND, background.killScope)
        assertEquals("sh_7", foreground.id)
        assertTrue(decodeBridgeCommands("[]", AgentKind.OPENCODE, "s").isEmpty())
    }

    @Test fun codexDeclinedApprovalNeverDetaches() {
        val chat = CodexTranscript("chat")
        val processes = CodexProcesses()
        fun event(method: String, payload: String) {
            val data = json(payload)
            processes.accept("chat", method, data)
            chat.apply(method, data)
        }
        event("turn/started", """{"turn":{"id":"t","status":"inProgress"}}""")
        val item = """{"turnId":"t","item":{"id":"exec-1","type":"commandExecution","command":"touch onlytest",
            "processId":null,"source":"agent","status":"inProgress"}}"""
        event("item/started", item)
        assertTrue(chat.runningCommands(setOf("exec-1")).isEmpty())
        event("item/completed", item.replace("inProgress", "declined"))
        event("turn/completed", """{"turn":{"id":"t","status":"completed"}}""")
        assertTrue(chat.runningCommands(emptySet()).isEmpty())
        assertTrue(processes.background("chat").isEmpty())
    }

    @Test fun codexUnifiedExecOutlivesIdleAndInterruptUntilItemCompletion() {
        val processes = CodexProcesses()
        fun item(id: String, status: String) = json("""{"turnId":"t","item":{"id":"$id","type":"commandExecution",
            "source":"unifiedExecStartup","processId":"83647","command":"sleep 20","status":"$status"}}""")
        for (id in listOf("a", "b", "a")) processes.accept("chat", "item/started", item(id, "inProgress"))
        processes.accept("chat", "item/completed", item("b", "failed"))
        processes.accept("chat", "turn/completed", json("""{"turn":{"id":"t","status":"interrupted"}}"""))
        assertTrue(processes.background("other").isEmpty())
        val row = processes.background("chat").single()
        assertEquals("a", row.id)
        assertEquals(RunningCommandKillScope.NONE, row.killScope)
        processes.accept("chat", "item/completed", item("a", "completed"))
        assertTrue(processes.background("chat").isEmpty())
    }
}
