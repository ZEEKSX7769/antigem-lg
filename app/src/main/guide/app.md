# Using AntiGem for Android

## Getting around
Open the sidebar from chat to see conversation history. The gear opens Settings. Use search there to find a page or jump to a particular control. Search follows the app language. The reference uses English. A result may point to a prerequisite when a feature is off.
Use the navigation pills, bottom bar or page overview to switch between chat and tools. Back follows the pages you actually visited. In a floating chat, a shortcut opens in that window.

## Bottom navigation
Open Settings → Chat & navigation → Bottom navigation. Set Navigation style to Bottom bar or Both. Choose Floating pills to turn the bar off and return to your saved pills. This setting controls the main Android window.
Under Pinned pages, choose at least three pages. You can pin every available page. Drag the handles to change their order. Try the bottom bar is a local preview.
Tap an icon to open a page. Swipe sideways to see more icons. To select by dragging, hold an icon first, slide across the row and release on the page you want.
In chat, the icons share the message box. The sidebar slides over them. Tap outside the three-dot menu to dismiss it before switching pages.
In Browser, use the upper row for browser controls and the lower row to switch app pages. Tap the tab count to see open web pages. The app icons stay below the tab overview controls.
Settings uses the full screen and hides both the bar and floating pills. Use Back to return.
To reach unpinned tools, tap with two fingers to open Pages. With TalkBack, focus a tab and choose Pages from its actions. To enable the gesture, open Settings → Chat & navigation → Navigation pills → Tap action & overview → Two-finger tap. Drag a page in the overview to change its order independently of the bar.
Turn off Hide with keyboard to keep the bar above the keyboard when space permits. Glass effects and Liquid glass follow Settings → Appearance → Glass & motion. The bar stays solid over private content and native editors, terminals and browser pages.

## Running commands
A counter above the composer shows commands running for at least five seconds in the selected chat. Tap it to see elapsed time and whether each command is in the foreground or background. When available, Stop targets that command. Stop turn interrupts the assistant and can affect other commands in the turn. A background command may keep running. Review the confirmation before proceeding.

## Chat wallpaper
Chat starts with no wallpaper. Open Settings → Appearance → Chat wallpaper and scroll below Fade. Tap a scene to apply it immediately. The selected scene has a checkmark. Choose None for a plain chat or Follow light and dark mode for Mountain Mist in light mode and Nebula in dark mode.
Use Choose picture to pick a photo. AntiGem keeps a local copy that you can select again with My picture. Adjust Fade below the preview to make text easier to read. Photos and built-in scenes have separate fade settings. Soften the picture blurs the whole photo. For blur behind the chat controls, use Settings → Appearance → Glass & motion → Glass effects on a supported device.

## Preview pet actions

Open Settings → Appearance → Pets → Customize. Under **Try action**, tap any button to preview a reaction. Tap it again to replay it, or tap another button to switch reactions. For imported pets, **What it does while agents work** also lets you preview each animation state.

## New chat, agent and project
Start a new chat with the new conversation button or the sidebar. Choose the agent before sending the first message. A conversation keeps its agent. To enable a missing one, open Settings → Agents → Manage agents. The agent picker layout is under Settings → Chat & navigation → Agent picker.
Choose the project from the header before starting. In an existing chat the project row can show status instead. Changing a folder in the editor does not move a running conversation. Check the project and execution host before suggesting file paths.

## Model, thinking, permissions and context
Tap the model name in the composer to search models, filter providers and see usage when the provider reports it. A missing model can mean the wrong agent, provider, account or an unfinished download. If an agent is busy, it may require waiting for the reply to finish before switching.
Tap the sliders beside the model name for thinking, effort, mode, permissions, context or prompts. Available controls depend on the agent and model. A two-way choice may be a switch. For agent setup use Settings at the bottom of this menu, equivalent to Settings → Agents → the current agent. Back returns to chat.
Approvals apply to the requested operation. Read the target and scope before allowing anything. A model's context window is the amount of conversation it can use. A provider's usage quota is a separate limit. Compact summarizes earlier messages and can lose detail. Preserve important instructions before compacting.

## Variables in global context
Open Settings → Agents → Global context. Under Your context, tap Add or open an entry. Place the cursor in the title or instructions, then tap Insert variable to see built-in examples and saved variables. Tap a name to insert it or replace selected text. You can also type `{{` and start a name for suggestions.
Choose Add variable in the picker to create text or a Bash script reference. Save and insert saves the variable for all entries, even if you later discard the draft. Edit or delete saved variables under Context variables.
Fill context variables applies to all regular chats. With it off, placeholders stay as written. Jarvis keeps placeholders. Tap Preview draft to see current values before saving the entry. Scripts run on send when enabled. To include a script’s output in the preview, tap Run script preview only for a script you trust. Tap Close, then Save to keep the entry.

## Which agent to configure
Antigravity uses the agy hub. Check the account, CLI and connection. Its cloud chats run on a separate machine. A phone file path alone cannot give that machine a file.
Claude Code uses the Claude CLI. Check sign-in or provider credentials, chat defaults, permission rules and memory in its own settings.
Codex has account, usage, providers and permission settings. Plan mode and reasoning effort, when offered, are in the sliders menu.
OpenCode uses its own server and providers. Build and Plan are modes inside OpenCode. They do not switch the chat to a different coding agent.
DeepSeek Harness uses dsh and its own installation, providers and permissions. It is unavailable on x86_64 builds.
On-device runs downloaded models locally. Check the runtime and installed model first. Chat settings in the sliders menu opens generation controls. Settings opens the full On-device page. On-device lacks coding-agent tools, shell access and live account information.

## Codex cannot find OpenSSL on this phone
If Codex runs in Termux and reports a missing `libssl.so.4` or `libcrypto.so.4`, open Settings → Agents → Codex → Account & CLI and tap Check for updates. This requests both OpenSSL and Codex even if Codex is already current. You can also run `pkg install openssl codex` in the phone's Termux terminal.

## Sending and revisiting work
Use + for attachments or type @ to find a project file. Check that uploads finish. A file reference requires access from the agent's machine. A copied attachment and a link to a project file have different lifetimes.
While an answer is running, queue controls can hold a follow-up. Sending now can interrupt the current turn depending on the agent. Stop affects the running work. Review the queue separately. Use the prompt list to revisit earlier questions.
Conversation history, model context, agent memory and project files are separate. For persistent instructions look under Settings → Agents → Global context. Agent memory and Teams member knowledge have their own scopes. Project checkpoints concern files. Before restoring one, review the affected files and preserve later work.

## Skills, slash commands, plugins and MCP
A skill supplies instructions. An MCP server exposes tools. A plugin can bundle capabilities. Installing a skill alone cannot grant camera, filesystem, browser or shell access.
Type / at the start of a message. For help with the app, tap /antigem at the top of the list and enter your question. Browse the sections below for the active agent's commands, skills and app shortcuts, or continue typing a name to search across sections. Exact names appear first. Use /plu: to browse enabled AntiGem plugins and their skills. Manage text expansions under Settings → Extensions → Custom commands.
If a tool is missing, check the active agent's MCP page, whether the server is enabled and connected, and any required Android permission. Refresh tools or start a fresh chat after setup if needed. A browser tool controls the supported browser. Android Automation controls the phone through separate permissions.
Settings → Extensions → Agent tools groups shortcuts by enabled agent. Use it to compare MCP servers, skills and supported plugins across agents. Configuring one agent does not automatically configure the rest.

## Examples of common requests
“Where can I change Codex approvals?” For the current chat use the sliders menu and look for Permissions. For new chats open Settings → Agents → Codex → Permissions → Approvals.
“How can I get a different default answer style?” For shared instructions see Settings → Agents → Global context. For one tool or agent, check its own instructions and defaults first. For a reusable prompt you choose when to run, create a custom command.
“Where do I change the icons above chat?” Open Settings → Chat & navigation → Header shortcuts. To change the floating handles instead, open Navigation pills in that same category.
“Why is Thinking missing?” Check the model and agent first. Compatible controls can be called Thinking or Effort. Check the sliders menu, then look for a model that supports the desired option.

## Files, IDE, terminal and Run
Use Files to browse folders and the IDE to edit a project, search files and review Git changes. Save editor buffers before comparing them with on-disk results. Run keeps a folder's commands and output together. For an interactive shell use Terminal.
Check where agents run under Settings → Connections → Where agents run. The phone's Termux environment, an Ubuntu chroot, a connected PC and a remote server can have different home directories, packages and file paths. The terminal connection can also differ from the chat host. Installing a tool on one machine does not install it on another.
To work with an existing PC session, use Settings → Connections → Connect to PC. For terminal-only access, look for Terminal connection. For keyboard layout, extra keys and shortcuts use Settings → Terminal → Keyboard & shortcuts.
Check Git identity and account sign-in separately. A successful sign-in does not select a repository, branch or commit author. Review the diff before committing, especially when the agent and editor have both modified a file.

## Android device tools
Open Settings → Device tools for ADB Connect, Shizuku-Next, Android Automation, Android Development, VPN, Network Interceptor and REA. Availability depends on the build and device. ADB Connect concerns shell access. Android Automation has its own permission and setup steps. Prefer the least access required for the task.
Android Development concerns building apps. REA handles inspection of app packages. Network Interceptor concerns traffic inspection. Captures can contain private data. Avoid asking for unredacted captures, tokens or logs.

## Shizuku-Next without root
Open Settings → Device tools → Shizuku-Next to check whether the Shizuku-Next app is installed, whether its service is running and whether AntiGem is allowed. This build bundles Shizuku-Next v14.0.44-next. Tap Install bundled Shizuku-Next; if Android says AntiGem may not install unknown apps, allow it in the settings that open and tap Install bundled Shizuku-Next again to hand the APK to the system installer. Start Shizuku-Next in its own app after each reboot, then tap Allow AntiGem here. Tap Run id to test that commands run through the service. Open Shizuku-Next opens the app, its App info when it is frozen or off, or the bundled installer when it is missing. Prefer ADB or root when already configured and leave Shizuku-Next off if it is not needed.

## VPN and app updates
Open Settings → Device tools → VPN to route chosen apps through AntiGem's built-in tunnel without root. Choose apps, then tap Start VPN. The first start asks for Android's VPN permission and turns on the Network Interceptor engine, downloading it first if needed; progress shows on the page and in a notification. Stop VPN ends the tunnel. Another VPN turns off while this tunnel runs. Some banking and payment apps block VPN connections. HTTPS decryption needs the Network Interceptor certificate, shown further down the VPN page.
App updates download with a progress notification showing the app's name and percentage. Open the notification, or the update dialog, to hand the downloaded APK to Android's package installer. If Android asks, allow AntiGem to install unknown apps first. On MIUI, install from the notification's system installer rather than a shell package command.

## Network Interceptor after an update
If you see “Unknown option: serve”, update AntiGem and open Settings → Device tools → Network Interceptor. Tap Download, Start engine or Try again, whichever appears. At startup AntiGem checks the engine and replaces an outdated or damaged copy. A download may require internet access. You can keep your app data.
In AntiGem's terminal, the engine command is `antigem-netcap`. Another package can provide `netcap`.

## Browser, notes, private data and mini apps
Use Browser for websites and previews. For a quick interactive result in a chat, use a playground. For a reusable installable experience, open Mini Apps from the chat drawer. A mini app, an app plugin and a web page in a chat have different permissions.
Notes and to-dos are for everyday material. Private Space has separate protection. Never request passwords, API keys, recovery phrases or one-time codes in a chat. Direct the user to the relevant credential field.

## Voice, Jarvis and Teams
Read aloud plays an answer. Dictation turns speech into a draft. Live calls depend on agent and account support. Jarvis has separate voice, listening, wake and task preferences. When audio is missing check the relevant voice profile, quiet mode, microphone permission and playback route.
Open Settings → Read aloud → Voice engine to choose on-device neural voices, Android's device voice or an online service. On-device neural voices need no key or connection: Arabic uses Kareem, English uses Amy, and Automatic picks by the text. The first playback unpacks the chosen voice model on the phone, so allow a moment. Tap Test voice to hear a sample. New installs start with on-device neural voices and keep an existing choice. Jarvis has its own voice profile under Settings → Jarvis.
Teams groups AI members with roles, tasks and their own conversations. Member preferences and knowledge can differ from an ordinary chat. Jarvis can coordinate tasks when its tools are configured. Never assume a task finished without a result.

## Pronunciation cards
A reply can show a pronunciation card when an agent sends a pronunciation code block with JSON such as {"word":"wild-life","respelling":"WYLD LYFE","language":"en-US"}, or with lines like wild-life | WYLD LYFE | en-US. The card shows the word, its uppercase respelling and controls.
Tap Play to hear the word with the current read-aloud voice; tap Pause to hold it, Resume to continue, and tap the speed chip (×1) to cycle playback speeds. Copy copies the uppercase respelling. Tap Practice with your voice, allow microphone access and say the word: AntiGem uses Android speech recognition, shows what it heard and says whether to try again. Tap Add to flashcards to save the word on this phone; tap In flashcards to review or remove saved cards. Practice needs a microphone, speech recognition and RECORD_AUDIO permission. Flashcards stay on this phone and are not synced.

## Inspect a team member’s work
In a group, team or side chat, tap the activity row above the composer to follow the current member. Tap the work summary under a new reply to see the steps recorded for that reply. Expand a tool to see its command and result. Thinking appears only when the agent provides it.
Choose Open full chat for a read-only view of the member’s session. Expand the group in the chat drawer to open a member directly or revisit Earlier sessions. Use Older messages, Newer messages and Latest to move through history. Previous steps and Next steps move within long pages. For a large result, use View output when available. Older replies without a work link can still be explored through the drawer.

## Missing options, errors and recovery
First identify the agent, model, connection and exact message. Check whether the relevant agent or feature is enabled. Some controls depend on installed components, the CPU architecture, release channel, account, permissions or server mode.
For display issues check Appearance for themes, fonts, text size and glass effects. Chat & navigation controls message details, shortcuts and layout. A solid menu can be a device fallback.
For recovery, open Settings → Data & recovery. Project checkpoints help restore project files. Backups concern the supported environment. Protection contains safeguards against accidental data loss. Confirm which data and which host are involved before choosing a recovery method.
For connection problems distinguish the IDE bridge, the agent process and the provider. A working terminal does not establish that the model is authenticated. Check About & help for app information, updates and troubleshooting. Avoid recommending a reset or reinstall as a first step. Check what a backup includes before removing any data.
