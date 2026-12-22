package ai.antigem.desktop.render

import ai.antigem.desktop.profile.DesktopAppearancePrefs
import ai.antigem.desktop.theme.DesktopTheme
import ai.antigem.domain.model.ChatAttachment
import ai.antigem.domain.model.ChatMessage
import ai.antigem.domain.model.MessageRole
import ai.antigem.domain.model.ToolCall
import ai.antigem.domain.model.ToolType
import ai.antigem.i18n.L
import ai.antigem.theme.ChatType
import ai.antigem.theme.LocalChatType
import ai.antigem.ui.components.AlertType
import ai.antigem.ui.components.FileLinkHandler
import ai.antigem.ui.components.LocalChatWorkspace
import ai.antigem.ui.components.LocalFileLinkHandler
import ai.antigem.ui.components.MarkdownBlock
import ai.antigem.ui.components.StemKind
import ai.antigem.ui.components.TableAlignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalTestApi::class)
class DesktopMarkdownRenderTest {

    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun RenderHost(
        opener: DesktopExternalUrlOpener = DesktopExternalUrlOpener { true },
        fileHandler: FileLinkHandler = FileLinkHandler(),
        workspaceUri: String? = "/workspace",
        policy: DesktopRendererPolicy = DesktopRendererPolicy(),
        mediaContext: DesktopMediaContext = DesktopMediaContext(allowRemoteNetwork = false),
        content: @Composable () -> Unit,
    ) {
        DesktopTheme(DesktopAppearancePrefs(), effectsAvailableOverride = false) {
            CompositionLocalProvider(
                LocalChatType provides ChatType.answer,
                LocalDesktopExternalUrlOpener provides opener,
                LocalFileLinkHandler provides fileHandler,
                LocalChatWorkspace provides workspaceUri,
                LocalDesktopRendererPolicy provides policy,
                LocalDesktopMediaContext provides mediaContext,
            ) {
                Box(Modifier.size(900.dp, 900.dp)) {
                    content()
                }
            }
        }
    }

    @Test
    fun rendersAll22MarkdownBlockSubtypesWithoutBrowserLaunches() {
        val openedUrls = mutableListOf<String>()
        val openedFiles = mutableListOf<String>()

        val allBlocks: List<MarkdownBlock> = listOf(
            MarkdownBlock.Header(1, "Phase 13 Overview"),
            MarkdownBlock.Paragraph("Plain paragraph with **bold**, `code`, `#3b82f6`, and \$E = mc^2\$."),
            MarkdownBlock.Bullet(0, "First bullet item"),
            MarkdownBlock.Numbered("1.", "First numbered item"),
            MarkdownBlock.Task(true, "Completed task"),
            MarkdownBlock.Blockquote("Quoted insight"),
            MarkdownBlock.Alert(AlertType.WARNING, "Caution", "Check your inputs"),
            MarkdownBlock.HorizontalRule,
            MarkdownBlock.Table(
                headers = listOf("Col A", "Col B"),
                rows = listOf(listOf("v1", "v2")),
                alignments = listOf(TableAlignment.LEFT, TableAlignment.RIGHT),
            ),
            MarkdownBlock.Details("Expandable section", "Hidden details text", defaultOpen = true),
            MarkdownBlock.Code("kotlin", "fun answer() = 42"),
            MarkdownBlock.Math("""\frac{\alpha + 1}{\sqrt{x}} + \ce{H2O}"""),
            MarkdownBlock.Mermaid("graph TD\nA-->B"),
            MarkdownBlock.Stem(StemKind.SMILES, "CCO"),
            MarkdownBlock.InteractiveUi(htmlCode = "<html><script>alert(1)</script></html>", title = "Demo App"),
            MarkdownBlock.MemoryChip("file: prefs\n---\nRemember desktop style", complete = true),
            MarkdownBlock.Image("Missing demo", "/nonexistent/img.png"),
            MarkdownBlock.Video("Walkthrough clip", "https://example.com/demo.mp4"),
            MarkdownBlock.YouTubeVideo("dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Demo YT"),
            MarkdownBlock.AgentThought("Let me verify the invariants.", durationMs = 1200, isStreaming = false),
            MarkdownBlock.AgentTool(ToolCall("t1", name = "shell", command = "echo ok", output = "ok", status = "SUCCESS")),
            MarkdownBlock.AgentError(title = "Notice", userMessage = "Sample error message"),
        )
        assertEquals(22, allBlocks.size)

        compose.setContent {
            RenderHost(
                opener = DesktopExternalUrlOpener { openedUrls.add(it); true },
                fileHandler = FileLinkHandler(onOpenFile = { openedFiles.add(it) }),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = allBlocks, messageKey = "all22")
                }
            }
        }
        compose.waitForIdle()

        // Zero external browser or file opens during passive rendering!
        assertTrue("Passive rendering must never open external URLs: $openedUrls", openedUrls.isEmpty())
        assertTrue("Passive rendering must never auto-open files: $openedFiles", openedFiles.isEmpty())

        compose.onNodeWithText("Phase 13 Overview").assertExists()
        compose.onNodeWithTag("desktop-math-rendered").assertExists()
        compose.onNodeWithTag("desktop-mermaid-fallback").assertExists()
        compose.onNodeWithTag("desktop-stem-fallback-smiles").assertExists()
        compose.onNodeWithTag("desktop-interactive-ui-fallback").assertExists()
        compose.onNodeWithTag("desktop-memory-chip").assertExists()
        compose.onNodeWithTag("desktop-video-card").assertExists()
        compose.onNodeWithTag("desktop-youtube-card").assertExists()
        compose.onNodeWithTag("desktop-thought-card").assertExists()
        compose.onNodeWithTag("desktop-tool-card").assertExists()
        compose.onNodeWithTag("desktop-error-card").assertExists()
    }

    @Test
    fun interactiveUiPreservesMultiFileTabsDiskPathAndIncompleteBadgeWithoutExecution() {
        val openedUrls = mutableListOf<String>()
        val openedFiles = mutableListOf<String>()

        val multiApp = MarkdownBlock.InteractiveUi(
            htmlCode = "<div id='root'></div>",
            title = "Multi App",
            entry = "index.html",
            files = linkedMapOf(
                "index.html" to "<div id='root'>Entry HTML</div>",
                "js/app.js" to "window.alert('never run');",
            ),
            complete = false,
        )
        val diskSite = MarkdownBlock.InteractiveUi(
            htmlCode = "",
            title = "Disk Site",
            sitePath = "/workspace/demo/index.html",
            complete = true,
        )

        compose.setContent {
            RenderHost(
                opener = DesktopExternalUrlOpener { openedUrls.add(it); true },
                fileHandler = FileLinkHandler(onOpenFile = { openedFiles.add(it) }),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = listOf(multiApp, diskSite), messageKey = "apps")
                }
            }
        }
        compose.waitForIdle()

        // Never executes or auto-opens
        assertTrue(openedUrls.isEmpty())
        assertTrue(openedFiles.isEmpty())

        // Shows source-only + incomplete badges and HTML-not-executed notice
        compose.onAllNodesWithText(L.desktopRender.sourceOnlyBadge).onFirst().assertExists()
        compose.onNodeWithText(L.desktopRender.incompleteBadge).assertExists()
        compose.onNodeWithText(L.desktopRender.htmlNotExecuted).assertExists()
        compose.onNodeWithText(L.desktopRender.copyAllFiles).assertExists()

        // Switch file tab to js/app.js and confirm source is shown safely
        compose.onNodeWithText("js/app.js").performClick()
        compose.onNodeWithText("window.alert('never run');", substring = true).assertExists()

        // Clicking Inspect path on disk site routes through scoped file handler only on user action
        compose.onNodeWithText(L.desktopRender.inspectPath).performClick()
        assertEquals(listOf("/workspace/demo/index.html"), openedFiles)
        assertTrue(openedUrls.isEmpty())
    }

    @Test
    fun videoAndYouTubeOpenExternalBrowserOnlyOnExplicitClickAndBlockUnsafeSchemes() {
        val openedUrls = mutableListOf<String>()

        val blocks = listOf(
            MarkdownBlock.YouTubeVideo(
                videoId = "dQw4w9WgXcQ",
                originalUrl = "javascript:alert(1)", // crafted originalUrl must be sanitized to canonical https YouTube URL
                title = "Safe YT",
            ),
            MarkdownBlock.Video("Bad JS Video", "javascript:alert(1)"),
            MarkdownBlock.Video("Safe Web Video", "https://example.com/clip.mp4"),
        )

        compose.setContent {
            RenderHost(opener = DesktopExternalUrlOpener { openedUrls.add(it); true }) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = blocks, messageKey = "media")
                }
            }
        }
        compose.waitForIdle()
        assertTrue("No URL should open before click", openedUrls.isEmpty())

        // Malicious video shows blocked notice
        compose.onNodeWithText(L.desktopRender.blockedLink, substring = true).assertExists()

        // Only 2 safe cards offer "Open in browser" (YouTube + Safe Web Video)
        val openButtons = compose.onAllNodesWithText(L.desktopRender.openInBrowser)
        openButtons.assertCountEquals(2)
        openButtons[0].performClick()
        openButtons[1].performClick()

        assertEquals(
            listOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://example.com/clip.mp4"),
            openedUrls,
        )
    }

    @Test
    fun longCodeDiffMixedRtlAndMathSourceToggleWorkCleanly() {
        val longCode = (1..25).joinToString("\n") { "val line$it = $it" }
        val diffCode = "@@ -1,2 +1,2 @@\n-oldValue\n+newValue"
        val rtlParagraph = "مرحبا بالعالم שלום עולם Mixed English 123"
        val mathExpr = """\sum_{n=1}^{\infty} \frac{1}{n^2} = \frac{\pi^2}{6}"""

        val blocks = listOf(
            MarkdownBlock.Paragraph(rtlParagraph),
            MarkdownBlock.Code("kotlin", longCode),
            MarkdownBlock.Code("diff", diffCode),
            MarkdownBlock.Math(mathExpr),
        )

        compose.setContent {
            RenderHost {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = blocks, messageKey = "rich")
                }
            }
        }
        compose.waitForIdle()

        // Mixed RTL text renders cleanly
        compose.onNodeWithText(rtlParagraph, substring = true).assertExists()

        // Long code starts collapsed at 10 lines and expands on click
        compose.onNodeWithText("val line25 = 25", substring = true).assertDoesNotExist()
        compose.onNodeWithText(L.components.codeBlock.showAllLinecountLinesHiddenlinesMore(25, 15)).performClick()
        compose.onNodeWithText("val line25 = 25", substring = true).assertExists()

        // Math renders natively and toggles to raw LaTeX source on click
        compose.onNodeWithTag("desktop-math-rendered").performScrollTo().assertExists()
        compose.onNodeWithText(L.desktopRender.showSource).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("desktop-math-source-view").assertExists()
        compose.onNodeWithText(mathExpr).assertExists()
    }

    @Test
    fun rendererFailureAndRecoveryPolicyFallbackCleanlyToCopyableSource() {
        val blocks = listOf(
            MarkdownBlock.Math("""\frac{1}{2}"""),
            MarkdownBlock.Code("kotlin", "val safe = 1"),
            MarkdownBlock.Table(listOf("H"), listOf(listOf("V")), listOf(TableAlignment.LEFT)),
        )
        val faultPolicy = DesktopRendererPolicy(
            injectFailure = { key ->
                when (key) {
                    "math" -> RuntimeException("simulated math failure")
                    "code" -> RuntimeException("simulated code highlight failure")
                    "block:Table" -> RuntimeException("simulated table crash")
                    else -> null
                }
            }
        )

        compose.setContent {
            RenderHost(policy = faultPolicy) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = blocks, messageKey = "fault")
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("desktop-math-fallback").assertExists()
        compose.onNodeWithTag("desktop-code-fallback").assertExists()
        compose.onNodeWithTag("desktop-block-fallback").assertExists()
        compose.onNodeWithText("""\frac{1}{2}""").assertExists()
        compose.onNodeWithText("val safe = 1").assertExists()
    }

    @Test
    fun richToolOutputRendersDiffFileReadAndOpensFullOutputDialog() {
        val bigOutput = (1..250).joinToString("\n") { "row-$it: output data" }
        val diffTool = ToolCall(
            id = "diff1",
            name = "edit_file",
            command = "src/App.kt",
            output = "@@ -1,2 +1,2 @@\n-val a = 1\n+val a = 2",
            status = "SUCCESS",
            toolType = ToolType.EDIT_FILE,
        )
        val hugeTool = ToolCall(
            id = "huge1",
            name = "run_command",
            command = "cat big.log",
            output = bigOutput,
            status = "SUCCESS",
            toolType = ToolType.BASH,
        )
        var openedFull by mutableStateOf<Pair<String, String>?>(null)

        compose.setContent {
            RenderHost {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(
                        blocks = listOf(MarkdownBlock.AgentTool(diffTool), MarkdownBlock.AgentTool(hugeTool)),
                        messageKey = "tools",
                        onOpenFullOutput = { title, out -> openedFull = title to out },
                    )
                }
                openedFull?.let { (title, out) ->
                    DesktopFullOutputDialog(title = title, output = out, onDismiss = { openedFull = null })
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("+val a = 2", substring = true).assertExists()
        compose.onNodeWithText(L.desktopRender.viewFullOutput).performClick()
        compose.onNodeWithText("250 rows").assertExists()
    }

    @Test
    fun sharedChatViewerAndHelpDocEnforceBrowserFreeFallbacks() {
        val openedUrls = mutableListOf<String>()
        val jsonl = """
            {"version":1,"format":"antigem_trajectory","title":"Shared Test","conversation_id":"c1"}
            {"type":"chat_message","id":"m1","role":"USER","content":"Show me a diagram"}
            {"type":"chat_message","id":"m2","role":"ASSISTANT","content":"```mermaid\nsequenceDiagram\nA->>B: Hi\n```\n```html_app\n<script>alert(1)</script>\n```"}
        """.trimIndent()
        val parsed = parseDesktopSharedChat(ByteArrayInputStream(jsonl.toByteArray(Charsets.UTF_8)))
        assertEquals("Shared Test", parsed.title)
        assertEquals(2, parsed.messages.size)

        compose.setContent {
            RenderHost(opener = DesktopExternalUrlOpener { openedUrls.add(it); true }) {
                DesktopSharedChatViewer(data = parsed)
            }
        }
        compose.waitForIdle()
        assertTrue(openedUrls.isEmpty())
        compose.onNodeWithTag("desktop-shared-chat-viewer").assertExists()
        compose.onNodeWithTag("desktop-mermaid-fallback").assertExists()
        compose.onNodeWithTag("desktop-interactive-ui-fallback").assertExists()
    }

    @Test
    fun helpMarkdownDocumentAndScopedFileDialogBlockTraversalAndPreviewInScopeMd() {
        val openedUrls = mutableListOf<String>()
        val tempDir = Files.createTempDirectory("antigem-dialog-test").toFile()
        try {
            val mdFile = File(tempDir, "GUIDE.md").apply { writeText("# Local Guide\n\n```mermaid\ngraph LR\nX-->Y\n```") }
            var previewed by mutableStateOf<Pair<String, String>?>(null)

            compose.setContent {
                RenderHost(
                    opener = DesktopExternalUrlOpener { openedUrls.add(it); true },
                    workspaceUri = tempDir.absolutePath,
                ) {
                    if (previewed == null) {
                        DesktopFileLinkDialog(
                            rawLink = "GUIDE.md",
                            workspaceUri = tempDir.absolutePath,
                            onDismiss = {},
                            onPreviewMarkdown = { path, text -> previewed = path to text },
                        )
                    } else {
                        DesktopMarkdownDocumentView(markdown = previewed!!.second, documentKey = "guide")
                    }
                }
            }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText(L.desktopRender.previewMarkdown).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(L.desktopRender.inWorkspaceScope).assertExists()
            compose.onNodeWithText(L.desktopRender.previewMarkdown).performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("desktop-markdown-document").assertExists()
            compose.onNodeWithText("Local Guide").assertExists()
            compose.onNodeWithTag("desktop-mermaid-fallback").assertExists()
            assertTrue(openedUrls.isEmpty())
            assertEquals(mdFile.absolutePath, previewed?.first)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun inlineLinksRouteSafelyAndHeavyMathOrHugeCodeFallbackCleanly() {
        val openedUrls = mutableListOf<String>()
        val openedFiles = mutableListOf<String>()
        val blocked = mutableListOf<String>()

        val safeHandler = DesktopSafeUriHandler(
            externalOpener = DesktopExternalUrlOpener { openedUrls.add(it); true },
            fileLinkHandler = FileLinkHandler(onOpenFile = { openedFiles.add(it) }),
            onBlocked = { uri, _ -> blocked.add(uri) },
        )
        safeHandler.openUri("https://example.com/docs")
        safeHandler.openUri("src/App.kt#L12")
        safeHandler.openUri("javascript:alert(1)")
        safeHandler.openUri("vbscript:msgbox(1)")
        safeHandler.openUri("data:text/html,<script>alert(1)</script>")
        safeHandler.openUri("https://user:pass@evil.example")
        assertEquals(listOf("https://example.com/docs"), openedUrls)
        assertEquals(listOf("src/App.kt#L12"), openedFiles)
        assertEquals(4, blocked.size)

        // Heavy macro math (> 8 \newcommand definitions) degrades to raw LaTeX fallback; huge >40k code renders async safely
        val heavyMath = (1..10).joinToString("\n") { """\newcommand{\m$it}{x_$it}""" } + "\n\\m1"
        val hugeCode = (1..1_200).joinToString("\n") { "val item_$it = \"${"a".repeat(30)}\"" }
        assertTrue(hugeCode.length > ai.antigem.ui.components.CodeBlockCache.ASYNC_HIGHLIGHT_CHARS)

        val blocks = listOf(
            MarkdownBlock.Paragraph("Safe [docs](https://example.com) and blocked [xss](javascript:alert(1)) and file [App.kt](src/App.kt)"),
            MarkdownBlock.Math(heavyMath),
            MarkdownBlock.Code("kotlin", hugeCode),
        )
        openedUrls.clear()
        compose.setContent {
            RenderHost(
                opener = DesktopExternalUrlOpener { openedUrls.add(it); true },
                fileHandler = FileLinkHandler(onOpenFile = { openedFiles.add(it) }),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DesktopMarkdownBlocks(blocks = blocks, messageKey = "safety")
                }
            }
        }
        compose.waitForIdle()
        assertTrue(openedUrls.isEmpty())
        compose.onNodeWithTag("desktop-math-fallback").assertExists()
        compose.onNodeWithTag("desktop-code-block").assertExists()
        compose.onNodeWithText("javascript:alert(1)", substring = true).assertExists()
    }

    @Test
    fun bareHttpAutolinkDoesNotConsumeCjkPunctuationOrAdjacentMarkdown() {
        val openedUrls = mutableListOf<String>()
        val rich = buildDesktopRichText(
            text = "- **新 PR**：https://github.com/antigem/antigem_languages/pull/113（*Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2*）",
            isDark = false,
            strikethrough = false,
            primaryColor = Color.Blue,
            baseTextColor = Color.Black,
            ink = null,
            fileLinkHandler = FileLinkHandler(),
            externalOpener = DesktopExternalUrlOpener { openedUrls.add(it); true },
        )

        val text = rich.annotated.text
        assertEquals(
            "- 新 PR：https://github.com/antigem/antigem_languages/pull/113（Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2）",
            text,
        )

        val links = rich.annotated.getLinkAnnotations(0, text.length)
        assertEquals(1, links.size)
        val linkRange = links.single()
        assertEquals(
            "https://github.com/antigem/antigem_languages/pull/113",
            text.substring(linkRange.start, linkRange.end),
        )
        linkRange.item.linkInteractionListener?.onClick(linkRange.item)
        assertEquals(listOf("https://github.com/antigem/antigem_languages/pull/113"), openedUrls)

        assertTrue(
            rich.annotated.spanStyles.any {
                it.item.fontWeight == FontWeight.Bold && text.substring(it.start, it.end) == "新 PR"
            }
        )
        assertTrue(
            rich.annotated.spanStyles.any {
                it.item.fontStyle == FontStyle.Italic &&
                    text.substring(it.start, it.end) == "Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2"
            }
        )
    }
}
