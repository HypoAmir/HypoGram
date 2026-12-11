# HypoGram theme system — implementation contract

## Goal

Themes are presentation packages, not color presets. A selected theme may provide its own screen composition and navigation while all themes continue to use the same Telegram account, MTProto, chat, message, media, and storage logic.

## Separation of responsibilities

- **Domain/data layer:** accounts, dialogs, messages, media, calls, notifications, persistence, and network operations. Theme code must not fork or duplicate these behaviors.
- **Theme registry:** stable theme IDs, display names, preview metadata, default theme, and migration/fallback handling.
- **Design tokens:** colors, typography, spacing, corner radii, elevation, blur/material parameters, icon treatment, and motion settings.
- **Layout providers:** screen-level composition for the chat list, conversation, profile, settings, and navigation shell. A provider can choose a distinct structure, not merely substitute colors.
- **Shared interaction contracts:** actions such as opening a chat, sending a message, attaching media, navigating back, opening a profile, and changing settings remain routed to shared application logic.

## Theme contract

Each theme should define:

1. A unique stable ID that is never derived from its translated display name.
2. A token set with light/dark and contrast-aware values where appropriate.
3. Layout variants for the main navigation shell, chat list, conversation, profile, and settings.
4. Message-bubble geometry and grouping rules without changing message semantics.
5. Typography, iconography, animation, and touch-feedback rules.
6. A preview/thumbnail and a fallback path if an optional asset is missing.

Theme selection must be persisted per installation (not per chat) and applied without resetting account state, draft messages, scroll position, or current navigation destination. Unknown or removed theme IDs must fall back to the default theme safely.

## Initial visual directions

### Liquid Glass

Translucent layered surfaces, restrained blur/refraction, fine highlights, floating navigation, depth-aware cards, and fluid but short transitions. Blur must have a low-cost fallback and must respect reduced-motion settings.

### Minimal Dark

A compact, high-contrast dark interface with flat surfaces, restrained separators, dense chat rows, minimal decoration, and fast transitions. This is the performance baseline.

### Cyberpunk

A more angular layout with high-contrast neon accents, technical typography, compact status indicators, and deliberate glow used only for emphasis. Avoid persistent animated backgrounds that waste battery.

### Royal

A formal, editorial composition with deep jewel tones, warm metallic accents, elegant typography, generous spacing, and carefully framed profile/details surfaces.

### Pure Light

A bright, calm layout with clear hierarchy, neutral surfaces, subtle dividers, accessible contrast, and minimal shadows. It should remain readable in direct sunlight.

### Aurora

A soft atmospheric composition using layered gradients, cool luminous accents, rounded panels, and gentle transitions. Background effects must not reduce text contrast.

## Performance and accessibility gates

- Preserve readable contrast for message text, timestamps, links, and disabled states.
- Support Android font scaling and display cutouts/insets.
- Respect system reduced-motion preferences; provide a static mode.
- Do not require real-time blur for any theme to function.
- Avoid expensive per-row rendering and repeated allocation in long chat lists.
- Test theme switching with large dialog lists, media-heavy chats, multiple accounts, and an active call.
- Missing theme assets or malformed stored settings must never prevent the app from opening.

## Delivery sequence

1. Inventory existing Telegram screen entry points and shared navigation actions.
2. Introduce stable theme IDs, registry, persisted selection, and a default fallback.
3. Extract reusable tokens and screen contracts without changing behavior.
4. Implement Minimal Dark as the baseline and Liquid Glass as the first distinct layout.
5. Add Pure Light, then Cyberpunk, Royal, and Aurora.
6. Add screenshot/regression checks for the core screens and verify performance on lower-end devices.

Do not start a full UI rewrite before the existing build is reproducible and the shared screen/action contracts are mapped.

## Implementation status

- [x] Stable IDs and a persistent per-installation selection registry are implemented in `HypoGramThemeManager`.
- [x] Connect the registry to a visible six-option theme picker in Settings.
- [x] Add an initial six-theme color-token palette to Telegram's central color lookup for core backgrounds, action bars, text, accent colors, dividers, and chat bubbles.
- [x] Expand shared color-token coverage across the main application chrome: dialogs, chat list, profile, action bars, group creation, media player, pickers, and common chat surfaces.
- [x] Add palette fallback mappings for the remaining registered Telegram color tokens, preserving semantic success/error/poll-result colors.
- [x] Match the theme-picker refresh notification to LaunchActivity's required argument contract.
- [ ] Audit specialized drawable/painter color paths and verify live refresh behavior across every screen.
- [x] Add an initial layered gradient, translucent stroke, and elevation treatment to Liquid Glass theme-picker cards.
- [x] Activate Telegram's native blur/liquid-glass flags when Liquid Glass is selected, preserving and restoring the previous user flags when leaving it.
- [x] Give each theme-picker card its own palette preview; the Liquid Glass card no longer depends on which theme is currently selected.
- [ ] Extend native glass hosts to additional application surfaces and complete performance checks.
- [ ] Implement distinct screen layouts and navigation providers.
- [ ] Add visual regression and performance checks.

The registry and Settings picker are deliberately independent of Telegram account/network state. The selected ID is cached for low-overhead color lookups. The palette integration now maps 850 of the 867 registered Telegram color keys to the selected theme's palette, spanning common dialogs, chat list, profile, action bars, group creation, media player, pickers, text/accent colors, separators, chat surfaces, and specialized UI tokens. Semantic success/error and poll-result colors are intentionally left to Telegram's semantic defaults; the wallpaper offset is not a color token. The ResourcesProvider color lookup path also consults the HypoGram palette after compact-mode overrides, so custom provider-backed screens receive the same base palette. Theme switching posts Telegram's theme-change notification with the arguments required by LaunchActivity, then requests a system-bar refresh. This is a broad shared-color pass, not a claim that every specialized drawable or custom-painted component has been audited or visually regression-tested. It does not yet provide distinct screen layouts, app-wide glass materials, custom typography, or complete component coverage. The Liquid Glass picker cards have a layered-gradient/stroke/elevation treatment, but this is not system-wide blur or refraction. Selecting Liquid Glass now enables Telegram's existing `FLAG_CHAT_BLUR` and `FLAG_LIQUID_GLASS` settings and stores the prior values so they are restored when switching to another HypoGram theme. The native glass engine can therefore render its existing glass hosts; blur requires Android 12+ and the refractive RuntimeShader path requires Android 13+. This does not create glass hosts on screens that do not already use Telegram's glass infrastructure, and the theme-picker cards remain palette previews rather than live backdrop captures. The six themes must not be described as fully implemented until the remaining specialized drawable audit, additional glass-host integration, distinct screen layouts, and visual/performance checks are complete.
