package ai.antigem.ui.components

import ai.antigem.data.clipboard.SafeClipboard
import ai.antigem.data.render.ChemNotation
import ai.antigem.domain.model.ChatMessage
import ai.antigem.domain.model.MessageRole
import ai.antigem.domain.model.ToolCall
import ai.antigem.domain.model.ToolType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Date

class MarkdownParserAndSafetyTest {

    @Test
    fun replyCopyCountsVisibleTextAfterSkippingLargeAgentPayloads() = runBlocking {
        val limit = SafeClipboard.MAX_CHARS
        val payload = "x".repeat(limit + 1)
        val metadata = "<!-- thought:250 -->\n$payload\n<!-- /thought -->\n" +
            "<tool_call name=\"read_file\">$payload</tool_call>\n"
        val markdown = "**Answer**\r\n\r\n```html\r\n  <!-- tool_call:example -->\r\n```"
        val fitting = assistantReplyMarkdown(metadata + markdown, limit)
        assertEquals(markdown, fitting.text)
        assertEquals(markdown.length, fitting.length)

        val oversized = assistantReplyMarkdown(metadata + payload, limit)
        assertNull(oversized.text)
        assertEquals(payload.length, oversized.length)
    }

    @Test
    fun standaloneImagesAcceptBracketedPathsAndSeparateTitles() {
        val cases = mapOf(
            "![Proof](/storage/emulated/0/Download/chatproof.png)" to "/storage/emulated/0/Download/chatproof.png",
            "![Proof](/storage/emulated/0/Project/Ticket%20Booking/chatproof.png)" to "/storage/emulated/0/Project/Ticket Booking/chatproof.png",
            "![Proof](</storage/emulated/0/Project/Ticket Booking/chatproof.png>)" to "/storage/emulated/0/Project/Ticket Booking/chatproof.png",
            "![Proof]( </tmp/Ticket Booking/chatproof (1).PNG> )" to "/tmp/Ticket Booking/chatproof (1).PNG",
            """![Proof](/tmp/chatproof.png "t")""" to "/tmp/chatproof.png",
            """![Proof](</tmp/chat proof.png> "title (1)")""" to "/tmp/chat proof.png",
            "![Proof](</tmp/score%20+.png>)" to "/tmp/score%20+.png",
            "![Proof](<file:///tmp/Ticket%20Booking/chatproof.png>)" to "file:///tmp/Ticket%20Booking/chatproof.png",
            "![Proof](<content://media/external/images/media/123>)" to "content://media/external/images/media/123",
            "![Proof](<https://example.com/image?key=one%20two%2Bthree>)" to "https://example.com/image?key=one%20two%2Bthree",
            "![Proof](data:image/png;base64,AA==)" to "data:image/png;base64,AA=="
        )
        for ((markdown, path) in cases) {
            assertEquals(markdown, MarkdownBlock.Image("Proof", path), parseMarkdownBlocks(markdown).single())
        }
    }

    @Test
    fun standaloneVideosUseTheSameDestinationSyntax() {
        val cases = mapOf(
            "![Demo](/tmp/clip.mp4)" to "/tmp/clip.mp4",
            "![Demo](/tmp/My%20Clips/clip.mp4)" to "/tmp/My Clips/clip.mp4",
            """![Demo](</tmp/My Clips/clip (1).WEBM> "title")""" to "/tmp/My Clips/clip (1).WEBM",
            "![Demo](<https://example.com/clip.m3u8?key=one%20two>)" to "https://example.com/clip.m3u8?key=one%20two"
        )
        for ((markdown, path) in cases) {
            assertEquals(markdown, MarkdownBlock.Video("Demo", path), parseMarkdownBlocks(markdown).single())
        }
        val youtubeUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(
            MarkdownBlock.YouTubeVideo("dQw4w9WgXcQ", youtubeUrl, title = "Demo"),
            parseMarkdownBlocks("![Demo](<$youtubeUrl>)").single()
        )
    }

    @Test
    fun standaloneMediaRequiresAValidDestinationAndTheWholeLine() {
        val cases = listOf(
            "![Proof](/tmp/Ticket Booking/chatproof.png)",
            "![Demo](/tmp/Ticket Booking/clip.mp4)",
            "![Proof](</tmp/chatproof.png)",
            "![Proof](</tmp/read me.txt>)",
            "![Proof](</tmp/chatproof.png>) extra text",
            "![Proof](</tmp/chatproof.png>) ![Other](</tmp/other.png>)",
            """![Proof](/tmp/chatproof.png "unclosed title)"""
        )
        for (markdown in cases) {
            assertEquals(markdown, MarkdownBlock.Paragraph(markdown), parseMarkdownBlocks(markdown).single())
        }
    }

    @Test
    fun partialStreamedFencesMatchFinalBlockTypesAndFlipCompleteFlag() {
        val unclosedCode = "```kotlin\nfun hello() = 1"
        val closedCode = "$unclosedCode\n```"
        val openCodeBlock = parseMarkdownBlocks(unclosedCode).single() as MarkdownBlock.Code
        val closedCodeBlock = parseMarkdownBlocks(closedCode).single() as MarkdownBlock.Code
        assertFalse(openCodeBlock.complete)
        assertTrue(closedCodeBlock.complete)
        assertEquals("kotlin", openCodeBlock.language)
        assertEquals(openCodeBlock.code.trimEnd(), closedCodeBlock.code.trimEnd())

        // 4-backtick outer fence containing a 3-backtick inner fence
        val nestedUnclosed = "````markdown\n```kotlin\nval x = 1\n```"
        val nestedClosed = "$nestedUnclosed\n````"
        val nestedOpen = parseMarkdownBlocks(nestedUnclosed).single() as MarkdownBlock.Code
        val nestedDone = parseMarkdownBlocks(nestedClosed).single() as MarkdownBlock.Code
        assertFalse(nestedOpen.complete)
        assertTrue(nestedDone.complete)
        assertTrue(nestedDone.code.contains("```kotlin"))

        // Partial vs closed Mermaid
        val openMermaid = parseMarkdownBlocks("```mermaid\ngraph TD\nA-->B").single() as MarkdownBlock.Mermaid
        val closedMermaid = parseMarkdownBlocks("```mermaid\ngraph TD\nA-->B\n```").single() as MarkdownBlock.Mermaid
        assertFalse(openMermaid.complete)
        assertTrue(closedMermaid.complete)
        assertEquals(openMermaid.code.trim(), closedMermaid.code.trim())

        // Partial vs closed STEM (all 5 kinds)
        for (kind in StemKind.entries) {
            val openStem = parseMarkdownBlocks("```${kind.lang}\nsample body").single() as MarkdownBlock.Stem
            val closedStem = parseMarkdownBlocks("```${kind.lang}\nsample body\n```").single() as MarkdownBlock.Stem
            assertEquals(kind, openStem.kind)
            assertEquals(kind, closedStem.kind)
            assertFalse(openStem.complete)
            assertTrue(closedStem.complete)
        }

        // Partial vs closed Math ($$, \[, ```math)
        val openDollar = parseMarkdownBlocks("$$\n\\frac{1}{2}").single() as MarkdownBlock.Math
        val closedDollar = parseMarkdownBlocks("$$\n\\frac{1}{2}\n$$").single() as MarkdownBlock.Math
        assertFalse(openDollar.complete)
        assertTrue(closedDollar.complete)

        val openBracket = parseMarkdownBlocks("\\[\nx^2 + 1").single() as MarkdownBlock.Math
        val closedBracket = parseMarkdownBlocks("\\[\nx^2 + 1\n\\]").single() as MarkdownBlock.Math
        assertFalse(openBracket.complete)
        assertTrue(closedBracket.complete)

        val openMathFence = parseMarkdownBlocks("```math\n\\sum_{i=1}^n i").single() as MarkdownBlock.Math
        val closedMathFence = parseMarkdownBlocks("```math\n\\sum_{i=1}^n i\n```").single() as MarkdownBlock.Math
        assertFalse(openMathFence.complete)
        assertTrue(closedMathFence.complete)

        // Partial vs closed single-file and multi-file InteractiveUi
        val openApp = parseMarkdownBlocks("```html_app\n<div>hi</div>").single() as MarkdownBlock.InteractiveUi
        val closedApp = parseMarkdownBlocks("```html_app\n<div>hi</div>\n```").single() as MarkdownBlock.InteractiveUi
        assertFalse(openApp.complete)
        assertTrue(closedApp.complete)

        val multiOpen = """
            ```html_app:index.html
            <div id="app"></div>
            ```
            ```js:app.js
            console.log(1)
        """.trimIndent()
        val multiClosed = "$multiOpen\n```"
        val openMultiBlock = parseMarkdownBlocks(multiOpen).single() as MarkdownBlock.InteractiveUi
        val closedMultiBlock = parseMarkdownBlocks(multiClosed).single() as MarkdownBlock.InteractiveUi
        assertFalse(openMultiBlock.complete)
        assertTrue(closedMultiBlock.complete)
        assertEquals("index.html", closedMultiBlock.entry)
        assertEquals(setOf("index.html", "app.js"), closedMultiBlock.files.keys)

        // Partial vs closed MemoryChip and Details
        val openMem = parseMarkdownBlocks("```antigem-memory\nfile: notes\n---\nhello").single() as MarkdownBlock.MemoryChip
        val closedMem = parseMarkdownBlocks("```antigem-memory\nfile: notes\n---\nhello\n```").single() as MarkdownBlock.MemoryChip
        assertFalse(openMem.complete)
        assertTrue(closedMem.complete)

        val openDetails = parseMarkdownBlocks("<details><summary>More</summary>\nHidden body").single() as MarkdownBlock.Details
        val closedDetails = parseMarkdownBlocks("<details><summary>More</summary>\nHidden body\n</details>").single() as MarkdownBlock.Details
        assertFalse(openDetails.complete)
        assertTrue(closedDetails.complete)
    }

    @Test
    fun chemNotationExpandsFormulasAndUnits() {
        val water = ChemNotation.expand("""\ce{H2O}""")
        assertTrue(water.contains("H") && water.contains("2") && water.contains("O"))
        assertFalse(water.contains("\\ce{"))

        val rxn = ChemNotation.expand("""\ce{2 H2 + O2 ->[cat] 2 H2O}""")
        assertTrue(rxn.contains("\\xrightarrow"))
        assertFalse(rxn.contains("\\ce{"))

        val unit = ChemNotation.expand("""\pu{9.81 m/s^2}""")
        assertTrue(unit.contains("9.81"))
        assertFalse(unit.contains("\\pu{"))
    }

    @Test
    fun byteLruCacheEnforcesBudgetAndEvictsEldest() {
        val cache = ByteLruCache<String, String>(100) { k, v -> (k.length + v.length) * 2 }
        cache.put("a", "1234567890") // 22 bytes
        cache.put("b", "1234567890") // 44 bytes
        cache.put("c", "1234567890") // 66 bytes
        assertEquals("1234567890", cache.get("a")) // touch "a" -> "b" is now eldest
        cache.put("d", "x".repeat(25)) // 52 bytes -> exceeds 100 -> evicts "b"
        assertNull(cache.get("b"))
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("d"))
        assertTrue(cache.sizeBytes() <= 100L)

        // Entry larger than maxBytes is not retained
        cache.put("huge", "z".repeat(200))
        assertNull(cache.get("huge"))

        cache.trimToSize(40)
        assertTrue(cache.sizeBytes() <= 40L)
        cache.evictAll()
        assertEquals(0L, cache.sizeBytes())
        assertEquals(0, cache.count())
    }

    @Test
    fun truncationHelpersHandleHugeInputsAndSurrogatePairs() {
        val longLine = "a".repeat(5_000)
        val preview = toolOutputPreview(longLine)
        assertTrue(preview.shortened)
        assertEquals(1, preview.shownLines)
        assertTrue(preview.text.length <= 2_005)
        assertTrue(preview.text.endsWith("…"))

        val rows = toolOutputRows("b".repeat(9_000))
        assertEquals(3, rows.size)
        assertEquals(4_000, rows[0].length)
        assertEquals(4_000, rows[1].length)
        assertEquals(1_000, rows[2].length)

        // Surrogate pair right at cut boundary must not be split into an orphan high surrogate
        val emoji = "\uD83D\uDE80" // 🚀 (2 chars)
        val prefixWithBoundaryEmoji = "x".repeat(9) + emoji + "y".repeat(20)
        val capped = capErrorText(prefixWithBoundaryEmoji, 10)
        assertFalse(capped.substringBefore('\n').any { Character.isHighSurrogate(it) || Character.isLowSurrogate(it) })
    }

    @Test
    fun safeLinkPolicyBlocksMaliciousLinksAndAllowsSafeTargets() {
        assertEquals(SafeLinkPolicy.LinkKind.WEB, SafeLinkPolicy.classify("https://example.com/docs?q=1").kind)
        assertEquals(SafeLinkPolicy.LinkKind.WEB, SafeLinkPolicy.classify("http://localhost:8080/health").kind)
        assertEquals(SafeLinkPolicy.LinkKind.FILE, SafeLinkPolicy.classify("src/Main.kt#L12").kind)
        assertEquals(SafeLinkPolicy.LinkKind.FILE, SafeLinkPolicy.classify("file:///workspace/README.md").kind)
        assertEquals(SafeLinkPolicy.LinkKind.FILE, SafeLinkPolicy.classify("C:\\repo\\app.kt").kind)
        assertEquals(SafeLinkPolicy.LinkKind.CONVERSATION, SafeLinkPolicy.classify("conversation://conv-123").kind)

        val malicious = listOf(
            "javascript:alert(1)",
            "JAVASCRIPT:void(0)",
            "vbscript:msgbox(1)",
            "data:text/html,<script>alert(1)</script>",
            "blob:https://example.com/uuid",
            "intent://scan/#Intent;end",
            "smb://evil.local/share",
            "https://user:pass@evil.example/login",
            "https://example.com/\nInjected",
            "https://example.com/path%00.png",
            "//evil.example/protocol-relative",
            "file:no-slashes.txt",
            "conversation://../../bad?x=1",
        )
        for (bad in malicious) {
            val result = SafeLinkPolicy.classify(bad)
            assertEquals("Expected BLOCKED for $bad", SafeLinkPolicy.LinkKind.BLOCKED, result.kind)
        }

        // BiDi override characters are stripped from labels
        val spoofed = "report\u202Egpj.exe"
        assertFalse(SafeLinkPolicy.sanitizeDisplayLabel(spoofed).contains('\u202E'))

        // YouTube canonical URL refuses non-YouTube or javascript originalUrl
        val craftedYt = MarkdownBlock.YouTubeVideo(
            videoId = "dQw4w9WgXcQ",
            originalUrl = "javascript:alert(1)",
        )
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", SafeLinkPolicy.canonicalYouTubeUrl(craftedYt))
        val badIdYt = MarkdownBlock.YouTubeVideo(videoId = "../bad", originalUrl = "javascript:alert(1)")
        assertNull(SafeLinkPolicy.canonicalYouTubeUrl(badIdYt))

        // Anti-spoofing display label shows actual target filename
        val label = SafeLinkPolicy.safeFileDisplayLabel("innocent.txt", "scripts/deploy.sh")
        assertTrue(label.contains("deploy.sh"))
    }

    @Test
    fun scopedFileLinkRouterEnforcesWorkspaceContainmentAndSymlinks() {
        val tempRoot = Files.createTempDirectory("antigem-scope-root").toFile()
        val outsideDir = Files.createTempDirectory("antigem-scope-outside").toFile()
        try {
            val insideFile = File(tempRoot, "docs/guide.md").apply {
                parentFile?.mkdirs()
                writeText("# Hello")
            }
            val outsideFile = File(outsideDir, "secret.txt").apply {
                writeText("secret")
            }

            // No active workspace -> default deny
            val noWs = ScopedFileLinkRouter.route("docs/guide.md", null)
            assertTrue(noWs is ScopedFileRoute.OutOfScope)

            // Valid relative file in scope
            val rel = ScopedFileLinkRouter.route("docs/guide.md#L10", tempRoot.absolutePath)
            assertTrue(rel is ScopedFileRoute.InScope)
            assertEquals("docs/guide.md", (rel as ScopedFileRoute.InScope).relativePath)
            assertEquals("L10", rel.lineFragment)

            // Valid absolute file:// URI in scope
            val abs = ScopedFileLinkRouter.route("file://${insideFile.absolutePath}", tempRoot.absolutePath)
            assertTrue(abs is ScopedFileRoute.InScope)

            // Traversal escaping workspace -> blocked
            val traversal = ScopedFileLinkRouter.route("../../etc/passwd", tempRoot.absolutePath)
            assertTrue(traversal is ScopedFileRoute.OutOfScope)

            // Direct outside absolute path -> blocked
            val outside = ScopedFileLinkRouter.route(outsideFile.absolutePath, tempRoot.absolutePath)
            assertTrue(outside is ScopedFileRoute.OutOfScope)

            // Malicious scheme -> Invalid
            val jsScheme = ScopedFileLinkRouter.route("javascript:alert(1)", tempRoot.absolutePath)
            assertTrue(jsScheme is ScopedFileRoute.Invalid)

            // Symlink inside workspace pointing outside -> blocked
            val escapeLink = File(tempRoot, "docs/escape.txt").toPath()
            runCatching { Files.createSymbolicLink(escapeLink, outsideFile.toPath()) }.onSuccess {
                val symlinkRoute = ScopedFileLinkRouter.route("docs/escape.txt", tempRoot.absolutePath, checkSymlinks = true)
                assertTrue("Expected symlink escape to be OutOfScope, got $symlinkRoute", symlinkRoute is ScopedFileRoute.OutOfScope)
            }
        } finally {
            tempRoot.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }

    @Test
    fun conversationExportEscapesHtmlScriptsAndIncludesCsp() {
        val xssMsg = ChatMessage(
            id = "m1",
            conversationId = "c<script>alert(1)</script>",
            role = MessageRole.ASSISTANT,
            content = "Look:\n```html_app\n<script>alert('xss')</script>\n```\n<img src=x onerror=alert(1)>",
            toolCalls = listOf(
                ToolCall(
                    id = "t1",
                    name = "run<script>",
                    command = "echo <img onerror=1>",
                    output = "<script>boom()</script>",
                    status = "OK\"><script>x</script>",
                    toolType = ToolType.BASH,
                )
            ),
        )
        val html = ConversationExportCore.generateHtml(
            title = "Chat <script>bad()</script>",
            conversationId = xssMsg.conversationId,
            messages = listOf(xssMsg),
            now = Date(0),
        )
        assertTrue(html.contains("Content-Security-Policy"))
        assertTrue(html.contains("default-src 'none'"))
        assertFalse("Raw <script> tag must never appear in exported HTML", html.contains("<script>"))
        assertFalse("Raw <img tag must never appear in exported HTML", html.contains("<img src=x"))
        assertTrue(html.contains("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;"))

        val md = ConversationExportCore.generateMarkdown("Demo", "conv-1", listOf(xssMsg), now = Date(0))
        assertTrue(md.contains("# Demo"))
        assertTrue(md.contains("```html_app"))
    }

    @Test
    fun bareHttpAutolinksStopBeforeCjkFullwidthPunctuationAndMarkdownTokens() {
        fun bareUrlsIn(input: String): List<Pair<String, String>> {
            val matcher = INLINE_MARKDOWN_PATTERN.matcher(input)
            val urls = mutableListOf<Pair<String, String>>()
            while (matcher.find()) {
                val full = matcher.group()
                if (full.startsWith("http://", ignoreCase = true) || full.startsWith("https://", ignoreCase = true)) {
                    urls.add(splitBareUrlTrailing(full))
                }
            }
            return urls
        }

        // Exact issue #431 reproduction: bare URL between fullwidth colon and fullwidth paren + italic text
        val prLine = "- **新 PR**：https://github.com/antigem/antigem_languages/pull/113（*Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2*）"
        val prMatcher = INLINE_MARKDOWN_PATTERN.matcher(prLine)
        assertTrue(prMatcher.find())
        assertEquals("**新 PR**", prMatcher.group(21))
        assertEquals("新 PR", prMatcher.group(22))
        assertTrue(prMatcher.find())
        assertEquals("https://github.com/antigem/antigem_languages/pull/113", prMatcher.group())
        assertTrue(prMatcher.find())
        assertEquals("*Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2*", prMatcher.group(39))
        assertEquals("Update Chinese (Simplified) (zh-Hans) for v3.0.0-beta.2", prMatcher.group(40))
        assertFalse(prMatcher.find())

        // CJK text and fullwidth/Unicode punctuation immediately after bare URLs
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("https://example.com，详情见下文"))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("https://example.com。"))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("访问https://example.com查看详情"))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("詳細はhttps://example.comを見てください"))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("https://example.com에서 확인"))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("“https://example.com”…"))
        assertEquals(
            listOf("https://example.com" to "", "https://example.org" to ""),
            bareUrlsIn("https://example.com、https://example.org【说明】")
        )

        // Adjacent Markdown emphasis / strikethrough tokens remain intact
        val boldAdjacent = INLINE_MARKDOWN_PATTERN.matcher("https://example.com**bold**")
        assertTrue(boldAdjacent.find())
        assertEquals("https://example.com", boldAdjacent.group())
        assertTrue(boldAdjacent.find())
        assertEquals("**bold**", boldAdjacent.group(21))
        assertFalse(boldAdjacent.find())

        val italicAdjacent = INLINE_MARKDOWN_PATTERN.matcher("https://example.com*italic*")
        assertTrue(italicAdjacent.find())
        assertEquals("https://example.com", italicAdjacent.group())
        assertTrue(italicAdjacent.find())
        assertEquals("*italic*", italicAdjacent.group(39))
        assertFalse(italicAdjacent.find())

        val strikeAdjacent = INLINE_MARKDOWN_PATTERN.matcher("https://example.com/~user~~strike~~")
        assertTrue(strikeAdjacent.find())
        assertEquals("https://example.com/~user", strikeAdjacent.group())
        assertTrue(strikeAdjacent.find())
        assertEquals("~~strike~~", strikeAdjacent.group(29))
        assertFalse(strikeAdjacent.find())

        val parenItalic = INLINE_MARKDOWN_PATTERN.matcher("https://example.com(*Update*)")
        assertTrue(parenItalic.find())
        assertEquals("https://example.com" to "(", splitBareUrlTrailing(parenItalic.group()))
        assertTrue(parenItalic.find())
        assertEquals("*Update*", parenItalic.group(39))
        assertFalse(parenItalic.find())

        // Wrapped emphasis keeps bold/italic/strike outer token and clean inner URL
        val boldWrapped = INLINE_MARKDOWN_PATTERN.matcher("**https://example.com**")
        assertTrue(boldWrapped.find())
        assertEquals("**https://example.com**", boldWrapped.group(21))
        assertEquals("https://example.com", boldWrapped.group(22))
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn(checkNotNull(boldWrapped.group(22))))

        // Unmatched trailing Markdown delimiters are excluded/trimmed
        assertEquals(listOf("https://example.com" to ""), bareUrlsIn("https://example.com**"))
        assertEquals(
            listOf("https://github.com/antigem/antigem_languages/pull/113" to "__"),
            bareUrlsIn("https://github.com/antigem/antigem_languages/pull/113__")
        )
        assertEquals(listOf("https://example.com/a" to "~"), bareUrlsIn("https://example.com/a~"))

        // Balanced ASCII brackets (Wikipedia-style URLs), IPv6, percent-encoded IRIs, and unmatched brackets
        assertEquals(
            listOf("https://en.wikipedia.org/wiki/Kotlin_(programming_language)" to ""),
            bareUrlsIn("https://en.wikipedia.org/wiki/Kotlin_(programming_language)")
        )
        assertEquals(
            listOf("https://en.wikipedia.org/wiki/Kotlin_(programming_language)" to ")."),
            bareUrlsIn("(https://en.wikipedia.org/wiki/Kotlin_(programming_language)).")
        )
        assertEquals(listOf("https://example.com" to "("), bareUrlsIn("https://example.com(说明)"))
        assertEquals(listOf("https://example.com" to ")("), bareUrlsIn("(https://example.com)(说明)"))
        assertEquals(listOf("https://example.com" to "]"), bareUrlsIn("[https://example.com]"))
        assertEquals(listOf("https://example.com" to "}"), bareUrlsIn("{https://example.com}"))
        assertEquals(listOf("https://example.com/users/{id}" to ""), bareUrlsIn("https://example.com/users/{id}"))
        assertEquals(
            listOf("http://[::1]:8080/api?a=1&b=2#sec" to ""),
            bareUrlsIn("http://[::1]:8080/api?a=1&b=2#sec")
        )
        assertEquals(
            listOf("https://zh.wikipedia.org/wiki/%E4%B8%AD%E6%96%87" to ""),
            bareUrlsIn("https://zh.wikipedia.org/wiki/%E4%B8%AD%E6%96%87。")
        )
        assertEquals("https://" to "...", splitBareUrlTrailing("https://..."))
    }
}
