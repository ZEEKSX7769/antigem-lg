# Running command verification, 22 December 2026

The counter belongs to the selected agent and conversation. Its five-second display threshold is intentional. The observations below concern process tracking before that delay. No phone or emulator was used.

## Live evidence

Times are Unix milliseconds. The following excerpts keep only lifecycle fields. IDs, paths and command text have been shortened or replaced.

### Antigravity

The installed CLI reported 1.6.1. The existing local hub returned Gemini Helium (Low) as MODEL_PLACEHOLDER_M558. A native gRPC subscription used PROD_UI verbosity, a three-step initial page and RequestAgentStatePageUpdate with an open upper bound. The second command arrived beyond that initial page.

```text
1797922310083 step 2 GENERIC RUNNING tool_call.name=run_command generic.args.CommandLine="sleep 14 …"
1797922320090 step 2 GENERIC RUNNING task_details.id=A/task-2
1797922320095 background_tasks_update indices=[0] total_length=1 step_index=2
1797922320451 reconnect returned step 2 and slot 0 together
1797922324114 step 2 RUN_COMMAND DONE
1797922324124 background_tasks_update []
1797922327565 step 4 GENERIC RUNNING task_details.id=A/task-4
1797922327570 background_tasks_update indices=[0] total_length=1 step_index=4
1797922331704 IDLE fully_idle absent
1797922347083 background_tasks_update []
1797922350515 IDLE fully_idle=true
```

The old tracker could identify the tool by name but missed its generic command text and dropped the foreground row before the task list arrived. That gap was milliseconds in this capture. The original report of an entirely absent phone counter remains unexplained. Replay through Wire and AgyCommands retained one command across each handoff and none after each exit. Both completion files appeared. Separate simultaneous conversations showed IDLE in JetboxSubscribeToSummaries while ListBackgroundTasks still returned both commands. CancelCascadeSteps on step 2 of two identical detached commands returned CANCELED, removed only its PID and moved step 3 into slot 0. Only one completion marker was written. A separate CancelCascadeInvocation produced CANCELING, CANCELED and fully idle with no marker.

### OpenCode 2.2.7

```text
1797921928526 session.tool.progress id=B metadata.shellID=sh_B
1797921928529 session.tool.success id=B metadata.status=running metadata.shellID=sh_B
1797921942812 session.execution.succeeded
1797921948546 session.inbox.enqueued item.type=synthetic item.payload.metadata={source:shell,shellID:sh_B,state:completed}
1797921948553 shell.exited data={id:sh_B,exit:0,status:exited}
```

The old bridge waited for session.synthetic. The server emitted neither that event nor a session ID on shell.exited. The updated Go watcher followed two shells down to one and then zero, matching the completion files. A second watcher recovered the survivor through GET /api/shell and saw it exit. DELETE /api/shell/{id} returned 204 and status killed for one of two identical commands. The sibling PID survived and completed. A separate shell using an ampersand and wait exited normally without native detachment. A periodic background shell produced exit 7. The list omits foreground mode for previously unseen calls.

### Codex CLI 0.177.4, app-server

```text
1797922688703 item/started A,B commandExecution source=unifiedExecStartup status=inProgress distinct processId values
1797922689089 item/started C then item/completed C status=failed
1797922692367 turn/completed status=completed
1797922703645 item/completed B then item/completed A
```

The old transcript removed all three at or before turn completion. Kotlin replay of the captured item payloads with normalized thread and turn IDs produced two background commands, then one, then zero. Both identical periodic commands wrote completion markers. In another run thread/read omitted running items and returned them only after exit. A foreground turn/interrupt also left its shell running until a later item/completed. The separate command/exec/terminate API rejected the unified exec process ID. No PID-based kill is attempted. A declined approval had a null processId, a matching requestApproval item ID and a declined item completion. No file appeared.

## Scenario coverage

P means the relevant native lifecycle was observed with the expected outcome. R means a regression test or replay only. Partial means the scenario was exercised with the limitation described below. F means the requested capability failed. A dash means untested. These are protocol and tracker checks, not end-to-end Android results.

| Scenario | Local AGY | OpenCode | Codex |
| --- | --- | --- | --- |
| 1 Foreground 10–20 s | Partial | P | P |
| 2 Immediate | P | P | P |
| 3 Background 15–30 s | P | P | P |
| 4 Exit after answer | P | P | P |
| 5 Quiet background | P | P | P |
| 6 Periodic output | P | P | P |
| 7 Overlapping commands | P | P | P |
| 8 Identical commands | P | P | P |
| 9 Sequential calls | P | P | P |
| 10 Nonzero exit | P | P | P |
| 11 Individual stop | P | P | F |
| 12 Interrupt turn | P | P | Partial |
| 13 Foreground to background | P | P | P |
| 14 Approval | — | — | P |
| 15 Idle turn with live shell | P | P | P |
| 16 Chat switch | R | R | R |
| 17 Return after exit | Partial | Partial | Partial |
| 18 Subscription reconnect | P | P | — |
| 19 Restore live commands | P | P | F |
| 20 Completed history | P | P | P |
| 21 Missing, duplicate or reordered events | R | R | R |
| 22 Long paginated history | Partial | — | — |
| 23 Nested agent | Partial | P | — |
| 24 Concurrent conversations | P | P | — |
| 25 Stop only one sibling | P | P | F |

AGY moved longer calls into tasks after about ten seconds. The paging test crossed a deliberately small page, with larger indices covered by unit tests. Both AGY and OpenCode subagents wrote their own markers. The AGY parent also emitted a planner error. A subagent invocation is not a parent shell. Conversation returns were checked through backend state, without tapping the phone UI. Codex can retain observed items across a normal page refresh but cannot rebuild unobserved live items from saved history after a replay gap. Its turn interrupt did not guarantee shell termination.

Claude Code returned an expired OAuth session. DeepSeek Harness had no available dsh executable. Neither was live-tested. AGY Cloud was not exercised. The local on-device chat agent has no shell tools.

Phone checks still needed include badge placement and timing, the management panel, confirmation and navigation during execution, cold restoration, notification and screen-awake behavior, and long-history memory use. Use the matching bridge build for OpenCode.

## Automated verification

The final offline Gradle selection covered RunningCommandTest, AgyStreamRecoveryTest, HistoryPageTest, OpenCode tests and DshHistoryPagingTest. Of 61 tests, 59 passed. Two existing OpenCode replays skipped because their recordings were missing. The Go commands, opencode, claude, codex and dsh packages passed with the test cache disabled.

An additional broader Gradle run failed nine existing CodexTranscriptTest methods at the resource lookup on line 26. The checkout lacks the codex test recordings, including live_model_switch.jsonl and live_review.jsonl. The new command tests use inline sanitized fixtures and passed independently.
