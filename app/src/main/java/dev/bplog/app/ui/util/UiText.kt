package dev.bplog.app.ui.util

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Text that may come from a resource, resolved only in the UI (android-presentation-mvi skill).
 * Arguments may themselves be [UiText]; they are resolved first. Data classes so tests can
 * compare values.
 */
sealed interface UiText {
    data class DynamicString(val value: String) : UiText
    data class StringResource(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class PluralResource(@PluralsRes val id: Int, val quantity: Int, val args: List<Any> = emptyList()) : UiText

    fun asString(context: Context): String = when (this) {
        is DynamicString -> value
        is StringResource -> context.getString(id, *resolve(args, context))
        is PluralResource -> context.resources.getQuantityString(id, quantity, *resolve(args, context))
    }

    @Composable
    fun asString(): String = asString(LocalContext.current)

    private fun resolve(args: List<Any>, context: Context): Array<Any> =
        args.map { if (it is UiText) it.asString(context) else it }.toTypedArray()
}
