package dev.bplog.app.debug

import dev.bplog.app.AppContainer

/**
 * A developer-only action shown in the History menu of debug builds. Release builds provide an
 * empty `DebugTools.items` (src/release), so none of this code ships (plan.md "Structure Decision").
 */
data class DebugItem(val label: String, val run: suspend (AppContainer) -> Unit)
