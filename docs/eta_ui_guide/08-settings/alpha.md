# 8.alpha · One choice at a time

[Phase 8](../08-settings.md) · [Design rules for all Settings](design.md) · [Interactive design study](alpha-preview.html) · [Progress](../PROGRESS.md)

**17 December 2026 · Design and source review only.** Follow-up to 8.3 and 8.4, before 8.5. This is the target for Appearance and Chat & navigation, including every child, picker and shared shortcut below. The Android implementation and device review are pending. Preserve the remaining 8.4 work on Languages and Home screen.

**Try the [six screen studies](alpha-preview.html).** Choose a page, change the text or font target, compare a solid menu with and without motion, or move Teams in the list. The study groups selected screens for comparison. The route map below is the production navigation proposal. Sample fonts, CSS blur, simplified controls and move arrows illustrate the decisions. The study makes no device changes.

**The first tap should be obvious.** In Appearance, a person looking for a different chat font should see **Custom fonts** immediately. On that page they choose **Chat**, see a short sample, then choose a face. They should never have to identify a simulated conversation, scan four explanations or open a font menu to discover Import.

## What the source explains

Paths below start at [ui/settings](../../../app/src/main/java/ai/antigem/ui/settings) unless linked elsewhere. [ChatSettingsContent.kt](../../../app/src/main/java/ai/antigem/ui/settings/ChatSettingsContent.kt), [SettingsSection.kt](../../../app/src/main/java/ai/antigem/ui/settings/SettingsSection.kt) and [SettingsDirectories.kt](../../../app/src/main/java/ai/antigem/ui/settings/home/SettingsDirectories.kt) define the current routes and shortcuts.

| Finding in the current implementation | Decision |
| --- | --- |
| `SettingsRows.kt` forks on `home`. Nested lists get a 32 dp tinted `SettingsTile`, 20 dp symbol, different chevron, 56 dp minimum and optional second line. Even title-only Chat links use that branch. | Promote the home layout to the only destination row. Separate navigation from control values and record metadata. Delete the tile path after migrating its callers. |
| `SettingsHome.kt` alone applies the black-surface override and adds 4 dp to the list’s 12 dp. `SettingsCards.kt` defaults to 18 dp corners. `SettingsForm` adds a gap per part and a grouped row can add another. Some pages draw their own low or transparent surfaces. | Share the [exact home grid and color resolver](design.md#match-home-exactly). Centralize horizontal padding in the Settings list/form or scroll wrapper. Remove compensating home padding in the same change. Keep header, vertical insets and scroll tracking intact. |
| `AppearancePage.kt` shows a project, simulated menu, conversation, input, send arrow and Chat/New chat selector **before** its links. It observes pet state for a subtitle and scrolls back to the sample on switch changes. | Remove that entire opening block, its scroll requests, sample-only subscriptions and switch rows. Keep the real examples at their controls. |
| `ThemesPage.kt` shows two named landscapes for one decision. `TextSizePage.kt` stacks two controls, samples, instructions and chips. `CustomFontsPage.kt` repeats four sample cards and mixes file actions with families in a menu whose presentation changes with option count. | Keep Theme as the benchmark. Show one text target or font target at a time. Use visible, separately named file actions. |
| `chat/ChatNavigationPage.kt` reuses an unlabeled low-surface sample. `JumpButtonPage.kt` leaves most controls on the canvas. `ChatHeaderIconsCard.kt` nests a border around each checkbox and uses small arrow controls. `PillPages.kt` puts multiple tasks in one padded surface. | Assign each page an accurate, labeled example. Give related controls one shared card. Use one selection and reorder pattern. |
| Some settings work differently from their samples. The header estimates capacity with `(maxWidth - 150.dp) / 32.dp`. The actual header reserves a scaled center and overflow. The sidebar example puts identical agent marks before both titles. The drawer places markers after the title and also changes secondary details. | Derive samples from the same pure presentation rules as the live surfaces. Use two distinguishable synthetic examples and include the disabled state. |

## Appearance

`APPEARANCE` opens with two cards. No hero, selector, values, artwork, enabled indicators or floating footer action. Each line below represents an unboxed icon, title and chevron. Use the same title and icon for repeated destinations.

```text
Appearance                           Chat & navigation

╭──────────────────────────╮          Messages
│ Theme & colors         › │          ╭──────────────────────────╮
│ Text size              › │          │ Message details        › │
│ Custom fonts           › │          │ Agent steps            › │
│ Glass & motion         › │          │ Links                  › │
╰──────────────────────────╯          │ Math & diagrams        › │
                                      │ Message queue          › │
╭──────────────────────────╮          ╰──────────────────────────╯
│ Pets                   › │          Layout
╰──────────────────────────╯          ╭──────────────────────────╮
                                      │ Header shortcuts       › │
                                      │ Agent picker           › │
                                      │ Sidebar                › │
                                      │ Jump to bottom         › │
                                      │ Navigation pills       › │
                                      ╰──────────────────────────╯
                                      Shortcuts
                                      ╭──────────────────────────╮
                                      │ Text size              › │
                                      │ Notifications & alerts › │
                                      │ Custom commands        › │
                                      ╰──────────────────────────╯
```

Remove **Customize chat controls** from Appearance. Chat & navigation is its immediate sibling on home. Preserve old direct entries and search routes. Merge the single Sending row into Messages. All new labels and route names below are proposals. Keep established IDs where indicated.

### Theme & colors · THEMES

Retain the Light and Dark landscapes as selectable cards. Keep System in the existing mode choice and show the resolved appearance without implying a manual override. Preserve the swatches, Monet switch and conditional palette, accent and pure-black choices. Change only surrounding card defaults and accessible selection cues. `ThemeGallery.kt` also serves the drawer. Leave its scope, onboarding, the featured Theme shortcut and saved colors intact. Back returns to the actual caller.

### Text size · TEXT_SIZE

**First view.** A single in-card App / Chat selector, a bounded **Preview**, then one size control. Appearance opens App, the Chat shortcut opens Chat, and search selects the target owning the row. Preserve the last selected target during the visit. Labels should read **App text size** or **Chat text size**, with the percentage aligned at the end.

- **App.** Use a two-line Settings title/body specimen, without a fake chevron. Range 75–130%. Show Reset and Apply in the same card. Reset sets the draft to 100%. Enable Apply only for a change. Indicate the restart next to Apply. Preserve pending edits when changing targets or rotating, and the existing one-time recreation and return to Appearance.
- **Chat.** Keep a short user line, reply and monospace example. Range 75–160%. Move the five named presets into one checked choice in the same card. Retain 85, 100, 115, 130 and 150%, and display Custom for other values. Preview continuously, write once on release or a preset tap. No extra Apply.
- **Slider design.** Replace the stock stepped track with a smooth, rounded primary fill, quiet unfilled track, circular thumb and a single reference mark at 100%. Proposed starting sizes are 6 dp track and 20 dp thumb in a 48 dp touch lane. A small A and large A at the ends are unboxed, labeled one-percent decrement/increment buttons. Keep the percentage width stable. Hide the field of tick dots and redundant endpoint text. No snapping past 99% or 101%. Keep tap, drag, keyboard, TalkBack range and single-step adjustment. At narrow widths move the label above the lane.
- **Shared behavior.** Preserve `AppFontScale.forMessages`, Android scaling and the 8.3 local draft fix. Never rescale the surrounding editor during the drag. Use the same track for other settings with their own units, increments, limits and commit rules. Large text must grow the sample without moving the thumb under the pointer during a gesture.

### Custom fonts · CUSTOM_FONTS

Use a **single target selector** in a card. Show App, Chat, Terminal and Code editor together, with one checkmark. Use a 2 × 2 arrangement when the labels will not fit across, and a single column for very large text. These are choices on this page. Keep the selected target visible in the editor heading. No four simultaneous samples.

1. **Preview.** App shows a menu title and line of prose. Chat shows a short message and fixed JetBrains Mono code. Terminal shows a prompt with aligned columns. Code editor shows two numbered, indented lines. Use the real target family and its own viewport colors. Field labels and recovery actions stay legible if a file has missing glyphs.
2. **Choose a face.** Show the selected target’s compatible families as checked rows, each name rendered in its family with a consistent short specimen. One tap selects immediately. App and Chat retain Default, Serif, Mono and JetBrains options. Terminal and Code editor offer fixed-width options. Show the imported filename as a choice only when present. Keep the proportional-width warning beside the affected sample. Preserve font sizes, zoom and running sessions.
3. **Files.** A separate card says **Import font** or **Replace font**, then **Remove imported font** only when applicable. Name the target in confirmations. Preserve the one launcher per visit, saved target, cancellation, busy and failure states. Selection of a built-in must leave the saved file intact. Respect `CustomFonts.kt` and `ThemeTerminal` semantics for following `~/.termux/font.ttf`, resume refresh, replacement and confirmed removal. Returning from a picker can only change the initiating target.
4. **Search.** Keep the four existing target anchors. A hit for Terminal font selects Terminal before focusing the real control. Switch targets locally without stacking four identical pages. Keep debug, picker and reset text out of the resting page.

### Glass & motion · proposed GLASS_MOTION

Give this one dedicated page. The preview card shows two overlapping bands of the current theme behind a small, sharply labeled panel. One band crosses its edge so the blur is legible without reading a paragraph. **Try menu** opens a local, dismissible example from its value anchor. Show the same content, geometry and type with glass off. Nothing opens automatically.

| Card | Control | Behavior |
| --- | --- | --- |
| Material | Glass effects | Keep the global `chat_effects` choice and current migration. Turn off all live capture immediately when disabled. No separate Settings switch. |
| Material | Blur strength | A short three-stop slider, Light / Standard / Strong, with a clear selected label. Standard matches the current appearance. Update the sample locally during drag, persist on release, keep the last level while off. Hide when off and route search to the switch. |
| Motion | Menu animations | Independent switch for anchored dropdowns and action menus in Settings and chat, including the agent picker where hosted. A supported phone can show the same opening and closing motion on a solid surface. Do not change page transitions, keyboard, pet motion or haptics. |

**Why the motion looks different today.** [ModernUi.kt](../../../app/src/main/java/ai/antigem/theme/ModernUi.kt) supplies the request and capability check. `SettingsScaffold.kt` and [ChatBackdrop.kt](../../../app/src/main/java/ai/antigem/ui/components/ChatBackdrop.kt) supply `LocalChatLive` and the scene. With glass off, [ChatMenuHost.kt](../../../app/src/main/java/ai/antigem/ui/components/ChatMenuHost.kt) measures the anchor but skips the glass anchor. The popup falls through to `SolidMenu` instead of `GlassDropdownPopup` or `GlassTransformPopup`. Solid already scales from 0.82 and fades over short tweens. The richer handoff disappears. There is no independent preference today. This explains a change in feel. A complete loss of motion on a specific phone still needs reproduction.

**Resolve motion and material separately.** Store strength and menu motion separately from the existing boolean. Proposed defaults are Standard and animation on for capable devices, with a conservative off default on low-RAM devices. Never infer a saved motion preference from a saved glass preference.

| Effective conditions | Backing | Opening and closing |
| --- | --- | --- |
| Capable, glass on, motion on | Live at chosen strength | Anchored expansion and reversal |
| Capable, glass off, motion on | Opaque, zero capture | Same anchor, geometry, expansion and reversal |
| Capable, motion off | Follow glass independently | Immediate final placement and dismissal |
| Older unsupported device | Solid, glass unavailable with a short reason | Automatic lightweight fallback with motion off |
| Temporary window acceleration loss | Solid, retain user choices | Use the capable device’s solid path when safe |
| Android animation scale zero | Follow glass independently | Immediate regardless of saved motion, keep the saved choice |

- Retain the lazy API 33+, accelerated window, runtime shader and edit-mode gates. Keep API 24 safe. Do not initialize unsupported classes from the example. Preserve low-RAM glass defaults, the solid drawer and native content fallback.
- Share logical anchor, measured value bounds, placement, transform progress and focus restoration. Keep the same selected row and list position through a change. If the pinned library couples motion and blur, use the existing host’s measured panel with separate backing and transform. Never allocate a dummy backdrop to get motion. Avoid two simultaneous animations. Preserve compact/history placement, IME, RTL, outside tap, Escape, Back, cancellation and exactly one callback even during reversal.
- Map one strength to the **actual blur** of progressive bands and sampled panels. Start with `ChatBackdrop.kt`, `ChatGlass.kt`, `ComposerEditor.kt`, `SettingsHeader.kt` and the menu/sheet host. Check the pinned library’s exposed radius/material hooks before fixing numeric levels. The Settings title’s `titleBlurRadius = 0.dp` protects foreground text. Leave it sharp. No alpha-only imitation, compounded blur passes or change to the taller editor. Reuse the resolver for onboarding consumers. Record any library-limited surface in the implementation log.
- Remove the old Appearance switch and `GlassSample` after moving ownership. With glass off, the example must release its own capture too. With animation off, **Try menu** still opens and dismisses.

### Welcome artwork retirement

Remove the Chat / New chat sample selector and its search entry, **Welcome artwork**, the Appearance subtitle mention and the `NewChatEmblem` call in [ChatScreen.kt](../../../app/src/main/java/ai/antigem/ui/chat/ChatScreen.kt). Remove obsolete emblem-only spacing and re-center the normal prompt in the available empty state. Retire unused rendering and `ModernUi.artwork` accessors when unreferenced. Leave `chat_welcome_art` dormant on disk for now. Old true and false values both yield a clean empty chat. Keep the useful prompt, project/agent selection, keyboard clearance, drafts, authentication, offline, Jarvis and loading states. Preserve onboarding branding and the Theme landscapes. Do not revive wallpaper controls.

## Pets inside Appearance

[PetDestination.kt](../../../app/src/main/java/ai/antigem/ui/settings/appearance/PetDestination.kt) owns the route split. Draw the chosen pet only on relevant pages. Use `SettingsPetSample.kt` for bounded content with a still fallback. Load only visible assets and stop movement when hidden. No pet service, external overlay or agent run from a preview.

| Page and source | Current friction → planned first view and controls |
| --- | --- |
| `PETS` · `PetDestination.kt` | The active pet competes with six summaries and store counts. Keep a compact current pet card with Show pet, conditional Show now and Customize. Give a missing pack a route to the collection. Two title-only cards lead to My pets / Add a pet / Pet store and Behavior / Outside the app / Power. Put update counts inside the store. |
| `MY_PETS` · `PetCollection.kt` | Built-ins and packs have separate card implementations, tint and several targets. Unify the thumbnail, name, selected check and Use action. Tap the record for details. Group Add and Store links. Preserve collection position, stable IDs and local packs absent from the catalog. |
| `PET_EDIT` · `PetDetails.kt` | Stage, try chips, colors and actions have different surfaces. One named stage with always-visible **Try action** buttons for speech, tap, work and mood. Group imported animation states separately. Follow with Use, name, supported colors and Reset look in cards. Retain active state. |
| `PET_EDIT` imported variant | Keep `pack:` identity. Lead with the same stage. Separate Look (style, hue, saturation, brightness, speed, mirror, reset) from a **State animations** editor for own/borrowed mappings. Identify the global work animation scope. Group source, notes, export, Store and confirmed delete. Preserve selection repair and missing-pack recovery. |
| `PET_ADD` · `AddPetPage.kt` | Replace emoji tiles and paragraphs with a card of Import pack, Create with AI and Pet store. Preview an inspected ZIP only after selection. Keep manifest, warnings, collision review, cancellation, cleanup, success and failure. The AI dialog shows the idea, agent and prompt preview, prerequisites, Copy and explicit Start chat. Only Start chat may open a draft. |
| `PET_STORE` · `PetStoreScreen.kt` | Move source administration and repository/share actions out of the browse area into a Sources sheet. Keep All / Installed / Updates, source filter, refresh and failures in cards. Thumbnails are the preview. Detail shows art, author, versions, source and stats, with the relevant Get, Update, Replace, Use or Customize action. Preserve progress, Add source, repository links, confirmation for replacement/removal and offline local access. |
| `PET_BEHAVIOR` · `PetBehavior.kt` | The size sample is far from activity and feedback. Use an in-card selector for Size & visibility, Activity, Speech & feedback with one stage above the active group. Show scale, opacity, keyboard hiding, frequency, wander, sleep, agent reactions, speech, bubble time, effects and haptics in their respective groups. Put Reset in its own action row. Confirm its global scope and retain looks, names, selection and packs. |
| `PET_OUTSIDE` · `PetBehavior.kt` | Replace a stack of status lines with a small window illustration and the effective state. Group Show outside and conditional Allow, then when to show and double-tap behavior. Explain permission before leaving, refresh on resume and show a real error if launch fails. |
| `PET_POWER` · `PetBehavior.kt` | Replace dense preset paragraphs with checked choices and one short consequence for the selection. A small idle → moving → still timeline previews the configured behavior. Group stillness, idle/movement frame rates and work animation. Retain Saver, Balanced, Lively, Always, custom values, screen rate and relevant power warnings. |

## Chat & navigation

Every editing page below gets an example. Start `CHAT_NAVIGATION` with the links in the [opening layout](#appearance). Below them, a single compact **Layout preview** draws the current shortcut strip, sidebar marker, jump position and pill placement as a diagram, with no transcript or input. Use synthetic geometry, short labels and no tap targets. The narrower Navigation pills directory gets a similar key for the switcher only. This keeps the first screen clear and gives the two directories a visual reference.

### Messages

| Page | What the preview shows | What the person changes |
| --- | --- | --- |
| **Message details** · `MESSAGE_DETAILS` | A short reply and the same metric order as [TokenUsageDropdown.kt](../../../app/src/main/java/ai/antigem/ui/components/TokenUsageDropdown.kt). Use synthetic input/output, cache, time and optional price. With stats off, the reply remains and the metrics disappear. | Combine the two separate cards into one. Show message stats, then Show reply cost. Retain the stored cost choice while stats are off. Give the disabled reason there. Only show cost for a priced reply. Preserve the real details sheet. |
| **Agent steps** · `AGENT_STEPS` | Three invented consecutive steps fold or expand as the threshold changes. Above three, keep the three visible and indicate when folding starts. Offer a labeled local **Try expanding** when folded. Reset trial expansion when the rule changes. | Group steps and conditional Fold after in one card. Preserve 0–6, including the real single-step behavior at 0/1 from `ChatFeedCache.kt`. Use meaningful labels for thresholds, keep the two existing Jarvis keys and redirect hidden search hits. |
| **Links** · `CHAT_LINKS` | Replace the blue, apparently tappable URL with an inert domain → destination strip. Show a choice prompt, an in-app frame or external browser symbol and name. Never launch a URL. | Show Ask, In app and External browser as three checked rows in one card. Show the saved selection only after load. Preserve the existing link preference and actual handling rules. |
| **Math & diagrams** · `STEM_RENDERING` | The chemical equation now represents every library. Use a small labeled example for the last chosen format with plain and enabled representations. A disabled or unavailable library shows source text. Use lightweight local drawings. Real rendering stays in the explicitly opened guide. | Split `StemRenderingScreen.kt` into built-in and bundle-dependent groups. Keep chemical equations, molecules, function plots, interactive geometry, physics, TikZ and Mermaid mapped by `RenderComponent.fromBundle`. Put **Offline bundle** and **Agent instructions** on separate task pages. Put **Syntax & examples** in the links card. |
| **Offline bundle** · proposed `STEM_BUNDLE` | A storage breakdown with real known download/cache sizes and current availability. Show unknown sizes honestly. | Keep download, unpack, cancel, retry, cache clearing and confirmed removal, plus errors and progress. Disabled library results explain the dependency and link here without starting a download. Preserve the existing `RenderBundle` job across navigation. |
| **Agent instructions** · proposed `STEM_INSTRUCTIONS` | Show the exact text the agent would receive inside a read-only expandable card, with an explicit off state. | Keep the opt-in and its scope together. Preserve the original injection logic and selectable text. Opening a preview must never change global context. |
| **Syntax & examples** · existing `StemGuideDialog` | First show the selected format’s syntax, with its local result or a reason it cannot render. | Keep the guide distinct from the library controls, group the examples and preserve Close/Back, scroll, text selection and local fallback. Defer heavy examples until requested. |
| **Message queue** · `MESSAGE_QUEUE` | Replace the single low-surface page with a small sequence. A running reply is followed by a pending sample, then Manual or the chosen wait. Show no queued sample when off. Reflect delay while dragging. | Card 1 enables the queue. Card 2 holds automatic delivery and delay (0–10 s, write on release). In manual mode show just the relevant dependency. Card 3 groups persistence and pause after error/stop. These still apply in manual mode. Keep `MessageQueueManager` and the Agents link. Never enqueue a real message. |

### Layout

**Header shortcuts · CHAT_HEADER.** More is fixed at the end and excluded from the reorder list. New chat is the default shortcut. Only the first eligible shortcut can sit beside More. Put the remaining enabled actions in More in order, with New chat always available there when absent from the header. Retain the shown and available cards, touch, keyboard and accessible reordering. Keep the saved order independent of screen width.

The preview contains a menu glyph, title, project and agent context, and only the shortcuts that fit. Extract the pure sizing and overflow decision from [ChatHeader.kt](../../../app/src/main/java/ai/antigem/ui/chat/ChatHeader.kt) and the eligibility rules in `ChatScreen.kt`. Compute at the actual target window width and scale the miniature to fit. Respect Notes/Files availability, floating Run restrictions, compact and TalkBack layouts, explicit New chat, More and overflow. Show overflowed names as a read-only legend when needed. No real project menu or running task.

**Agent picker · proposed AGENT_PICKER.** Move `settings.modern.picker` out of the reorder list. Offer Compact and Row as labeled, selectable miniature examples, like Theme. Use the same synthetic agents in each. Show the active mark and enough of the surrounding header to identify the control. Preserve `ModernUi.compact`, selection and all agent availability rules. No sample agent switch.

**Sidebar · CHAT_SIDEBAR.** Use a single solid excerpt with a filter menu fragment and two differently named sessions, one agent and one team. Filter icon color changes only the menu fragment. Show markers at the trailing side and project/time details according to [ChatHistoryDrawer.kt](../../../app/src/main/java/ai/antigem/ui/drawer/ChatHistoryDrawer.kt) and [ChatHistoryFilters.kt](../../../app/src/main/java/ai/antigem/ui/drawer/ChatHistoryFilters.kt). Titles only is the default. Put Filter icons (color/monochrome) and Session markers (hidden/name/mono/color) together inside one card. Keep selection, status and real team data out of the example.

**Jump to bottom · CHAT_JUMP.** Remove the opening paragraph and the nested scrolling mock chat. Show a bounded diagram with a bottom input baseline, line silhouettes and the arrow. Use the real [jump placement](../../../app/src/main/java/ai/antigem/ui/chat/ChatJumpButton.kt) rules. Put the Active / Idle trial inside the preview card, with **Try fade** for one local cycle when enabled. Keep the preview in view while adjusting.

| Card | Controls |
| --- | --- |
| Position | Left / Center / Right, conditional side distance and bottom gap (0–48 dp in 2 dp steps). Left and right are physical, including in RTL. |
| Visibility | Background opacity 50–100%, idle opacity 25–100%, both in 5% steps. Fade after Never or 0.5–10 seconds by half seconds. Show an accurate idle state only when delay is positive and idle opacity is below 100%. |
| Actions | Reset to the existing defaults and Done to return. Preserve immediate writes. Never imply Done saves a draft. |

### Navigation pills

`FLOATING_PILLS` stays a four-link card. Below it, show a compact labeled diagram of the selected handle and what tapping it opens. `chat/PillPages.kt` and `SwitcherOverviewSettings.kt` currently mix a draggable 132 dp canvas, inline icon tiles, repeated size examples and custom choice rows. Retain one example per page. Reserve dragging for the position trial. Remove the page-local terracotta styling from Settings controls.

| Page | Preview and control groups |
| --- | --- |
| **Handle & size** · `PILL_HANDLE` | Show the collapsed and open states for the current style. Offer Floating / Right edge as visual choices. Show the matching size control. Floating exposes a checked symbol picker with unboxed icons. Only when the icon panel is used, show vertical/horizontal orientation and auto-collapse (Never, 3, 5, 10, 15 s). When the switcher opens overview directly, put the reason with the hidden-control dependency and a clean link to Page overview. |
| **Pages & order** · `PILL_PAGES` | Render the selected pages in the real order and orientation. Indicate overflow instead of silently cutting off after six icons. Separate Shown and Available cards with single-toggle rows and enabled-only handles. Include Chat, IDE, Terminal, Browser, Notes, Files, Run, Private, Teams and conditional Network. Keep at least one enabled page. Retain Network’s saved slot while unavailable. Measure row bounds when dragging across wrapped labels. Restore focus by ID after moves. |
| **Page overview** · `PILL_OVERVIEW` | When off, show the ordinary switcher. When enabled, show which handle opens the overview and use labeled selectable Large cards / Fit screen / List thumbnails. Use neutral page silhouettes, never screenshots. Group access (existing or own pill and conditional size), layout, remember scroll and two-finger tap. Keep independent settings when hidden. |
| **Position & lock** · `PILL_POSITION` | Show the saved spot against the editor baseline. Label the local drag as a trial. A lock prevents trial movement and the right-edge handle moves vertically only. Provide equivalent directional controls. Group keep above editor, position lock, visible lock control, long-press and conditional duration. Keep a usable unlock path. Only the explicit Reset position action changes real coordinates to right center. |

### Shared destinations

Keep a single owner and actual-caller Back for each link. Avoid introducing a second Settings copy or duplicate search hits.

- **Text size** opens `TEXT_SIZE` with Chat selected. Preserve the App draft and all controls described above.
- **Notifications & alerts** opens `NOTIFICATIONS`. `NotificationsPage.kt` and `ui/attention/ChatAlertsSettings.kt` already provide an event sample. Label it and reflect enabled events and banner state without dispatching anything. Group Events, Presentation and Vibration in matching cards. Separate real Android channel status from the title-only system link. Refresh on resume. Keep both vibration choices and the Teams / Jarvis tasks links. Eligibility never guarantees a pop-up.
- **Custom commands** opens `SLASH_COMMANDS`. `CustomSlashCommandsScreen.kt` currently places introductory prose and Add/Restore buttons directly on the page. Start with a synthetic command → expansion example. Put Add and Restore inside cards. Keep the list compact, with a built-in indicator where necessary. In Create/Edit, group name, description, expansion, plugin and skill choices. Show a local substitution example, keep edit/delete and confirmation behavior and localize the hardcoded deletion question. Never execute the command.

**Later pages.** The same rules already apply to future work on [Agents](agents.md) and [Teams](assistants.md). `ui/agents/AgentsSetupUi.kt` places the restart action outside the selector. `ui/teams/TeamsSettings.kt` mixes a two-line Open Teams link, bare settings and model cards. When their phases arrive, group the controls and restart action, retain confirmations and make the link title-only. Notifications’ Teams and Jarvis links remain links. Keep the full backend and page redesigns in their existing phases.

## Implementation order and handoff

| Slice | Change as one unit | Visible exit condition |
| --- | --- | --- |
| α1 · Shared rows and cards | Promote home defaults in `SettingsCards`, `SettingsRows`, `SettingsHomeIcons`, `SettingsScaffold`, `SettingsForm` and `SettingsChoices`. Migrate `SettingsHome`, directories and shared links. Audit all callers before dropping `value` or `home`. Move meaningful statuses to a control or record. | Home is unchanged. Child navigation has identical alignment and fill. No orphan controls, decorative tiles or link summaries. |
| α2 · Appearance | Replace the directory, remove welcome artwork in both windows, preserve Theme and move glass into its own routed page with the existing switch. | Both Theme entry points work. Appearance opens with five links. No stale welcome entry. |
| α3 · Typography | Implement the shared slider, target selectors and font actions with search, saved state and picker returns. | One sample and one target at a time. App and Chat keep different commit rules. |
| α4 · Glass & motion | Add level and motion persistence, separate popup geometry from paint, and wire the real example and capability states. | A solid menu can still expand. Glass can appear without motion. Off leaves no sampled layers. |
| α5 · Messages | Migrate details, steps, links, queue and the three rendering tasks with the guide. | Each change has one accurate outcome and every dependency is reachable. |
| α6 · Layout | Split shortcuts and picker, share header calculations, match the drawer, group Jump and migrate all four pill editors. | The example matches the effective layout, including overflow, RTL and lock. |
| α7 · Pets and shared links | Migrate all Pet routes and dialogs. Finish the Notifications and Commands entry surfaces with their canonical owners. | Pack, permission, command and notification returns preserve the caller. No feature was duplicated. |
| α8 · Review | Review both windows against [design rules](design.md), [navigation cases](navigation.md#return-cases) and [acceptance](acceptance.md). Record evidence and remaining issues in [Progress](../PROGRESS.md). | Separate source completion from device results. Resume 8.5 only when requested. |

### Route and search safeguards

- Register new destination IDs, parent paths, localized titles and eligibility in `SettingsSection.kt`, `navigation/SettingsRoute.kt` where necessary, `ChatSettingsContent.kt`, directories and the search data/session. New pages should ship with their content. Use a visit-local selector for text, fonts and pet behavior. Resolve it before the search list index and keep picker/permission state outside recyclable rows.
- Preserve all static row keys, Jarvis mappings and direct callers. Tag new or moved static controls at their actual location per [AGENTS.md](../../../AGENTS.md). Page links and user records stay untagged. Keep hints for search. Handle duplicate page/row titles once. Use `searchDependency` for hidden choices and focus the prerequisite without enabling it.
- Extend `SettingsSearchIndex.byId` for old Appearance glass hits → `GLASS_MOTION`, picker hits from Appearance / Chat / Header → `AGENT_PICKER`, and moved bundle/instruction keys → their new destinations. Old Appearance art and sample recents fall back to Appearance or expire. Keep `CHAT_JUMP/settings.dialog.livePreview` intact. Retain aliases for STEM, blur, floating switcher and previous labels. Migrate `en.json` text in the same slice.
- Preserve the actual caller in both windows, including drawer, floating, shortcuts, search and data-backed pet IDs. Restore drafts, scroll, keyboard and focus. Constrain expensive work to a visible settled visit. A covered page must never start a job or receive a second Back.

### Future phone review

These are acceptance scenarios for authorized implementation work. No checks have been run for this plan.

1. Compare Home → Appearance → Custom fonts and Home → Chat & navigation → Navigation pills → Pages & order in Light, Dark, pure black and a tinted Monet scheme. Look for a change in gutter, tint, icon box, missing group, doubled gap or second line.
2. Ask someone to change only chat type, then only the terminal font. They should find the correct target on first sight, recognize the preview and never mistake it for a conversation. Try 99/100/101%, a preset, recreation, picker cancellation and terminal replacement cancellation.
3. Try all four glass/motion combinations and each strength in a supported window. Repeat with Android motion off, an unsupported phone and a temporarily unaccelerated window. Check focus, anchor, menu reversal and capture release. Reopen an empty chat with both historical artwork values.
4. Compare each chat example with its real counterpart using synthetic data. Include missing price, step threshold 3/4, disabled bundle, manual queue, narrow header overflow, team/agent markers, physical jump edges in RTL, locked pill, disabled Network and the last enabled page.
5. Follow old search recents and each new shortcut. Return from Android permission settings, an interrupted download, a missing pet and a canceled edit. Repeat with large fonts, keyboard, TalkBack and split/floating windows. No preview should send anything or change a real conversation.

### Reference

Compared [Mangi-11/Eta at 0fbbd4b](https://github.com/Mangi-11/Eta/tree/0fbbd4b0b1a3559815bbc3f2cb830db529775e95/app/src/main/kotlin/io/github/mangi/eta/ui) (GPLv3), locally in `.references/Eta/`. `screens/settings/SettingsScreen.kt` groups preferences and sometimes uses summaries. `AppearanceSettingsScreen.kt` pairs selectable theme previews and keeps slider changes local until release. `app/AgentAppShell.kt`, `components/TopBarBackdrop.kt`, `AgentModelPicker.kt`, `GlassBackdrop.kt`, `chat/AgentChatBody.kt` and `chat/AgentChatInputBar.kt` inform backdrop ownership and anchor behavior. AntiGem’s home grid, title-only navigation, independent menu motion, adjustable blur, target selectors and synthetic previews are local decisions. Retain the real project and agent controls and taller editor.
