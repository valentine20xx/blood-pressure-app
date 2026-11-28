package dev.bplog.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.bplog.app.R
import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.ui.theme.CategoryGrade1
import dev.bplog.app.ui.theme.CategoryGrade2
import dev.bplog.app.ui.theme.CategoryGrade3
import dev.bplog.app.ui.theme.CategoryHighNormal
import dev.bplog.app.ui.theme.CategoryNormal
import dev.bplog.app.ui.theme.CategoryOptimal

/**
 * Shows a category as text plus a distinct icon. Color is only an extra signal (FR-012).
 */
@Composable
fun CategoryChip(category: BpCategory, modifier: Modifier = Modifier) {
    val label = categoryLabel(category)
    val description = stringResource(R.string.category_content_description, label)
    val tint = categoryTint(category)
    Surface(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun categoryLabel(category: BpCategory): String = when (category) {
    is BpCategory.IsolatedSystolic -> stringResource(R.string.category_isolated_systolic, category.grade)
    else -> stringResource(categoryLabelRes(category))
}

@StringRes
private fun categoryLabelRes(category: BpCategory): Int = when (category) {
    BpCategory.Optimal -> R.string.category_optimal
    BpCategory.Normal -> R.string.category_normal
    BpCategory.HighNormal -> R.string.category_high_normal
    BpCategory.Grade1 -> R.string.category_grade_1
    BpCategory.Grade2 -> R.string.category_grade_2
    BpCategory.Grade3 -> R.string.category_grade_3
    is BpCategory.IsolatedSystolic -> R.string.category_isolated_systolic
}

private fun gradeOf(category: BpCategory): Int = when (category) {
    BpCategory.Optimal -> -2
    BpCategory.Normal -> -1
    BpCategory.HighNormal -> 0
    BpCategory.Grade1 -> 1
    BpCategory.Grade2 -> 2
    BpCategory.Grade3 -> 3
    is BpCategory.IsolatedSystolic -> category.grade
}

private fun categoryIcon(category: BpCategory): ImageVector = when (gradeOf(category)) {
    -2 -> Icons.Filled.CheckCircle
    -1 -> Icons.Filled.Check
    0 -> Icons.AutoMirrored.Filled.TrendingUp
    1 -> Icons.Filled.PriorityHigh
    2 -> Icons.Filled.ReportProblem
    else -> Icons.Filled.Error
}

private fun categoryTint(category: BpCategory): Color = when (gradeOf(category)) {
    -2 -> CategoryOptimal
    -1 -> CategoryNormal
    0 -> CategoryHighNormal
    1 -> CategoryGrade1
    2 -> CategoryGrade2
    else -> CategoryGrade3
}
