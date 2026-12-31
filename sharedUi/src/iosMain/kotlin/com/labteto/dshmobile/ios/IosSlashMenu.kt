package com.labteto.dshmobile.ios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.core.wire.dto.CommandDescriptor
import com.labteto.dshmobile.core.wire.dto.SkillEntry
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_composer_attach
import com.labteto.dshmobile.shared.resources.chat_composer_attach_file
import com.labteto.dshmobile.shared.resources.chat_composer_commands
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.clickable
import com.labteto.dshmobile.ui.theme.DsShapes
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import org.jetbrains.compose.resources.stringResource

/** The `/token` under the cursor, when the draft is a slash line being typed. */
internal data class IosSlashQuery(val query: String)

/**
 * The slash line being typed, or null. Mirrors the Android menu: the menu opens only when the
 * slash is the first character and the cursor is still inside the token.
 */
internal fun iosActiveSlash(text: String, cursor: Int): IosSlashQuery? {
    if (!text.startsWith("/")) return null
    val head = text.take(cursor.coerceIn(0, text.length))
    if (head.any { it.isWhitespace() }) return null
    if (text.length > head.length && !text[head.length].isWhitespace()) return null
    return IosSlashQuery(head.drop(1))
}

/** One row: a host command or a skill, both invoked as `/name`. */
internal sealed interface IosSlashRow {
    val name: String
    val description: String

    data class Command(val descriptor: CommandDescriptor) : IosSlashRow {
        override val name get() = descriptor.name
        override val description get() = descriptor.description
    }

    data class Skill(val entry: SkillEntry) : IosSlashRow {
        override val name get() = entry.name
        override val description get() = entry.description
    }
}

/** Commands first, then skills; name-prefix matches before name-substring matches. */
internal fun iosSlashRows(
    query: String,
    commands: List<CommandDescriptor>,
    skills: List<SkillEntry>,
): List<IosSlashRow> {
    val q = query.lowercase()
    fun rank(name: String): Int = when {
        q.isEmpty() -> 0
        name.lowercase().startsWith(q) -> 0
        name.lowercase().contains(q) -> 1
        else -> -1
    }
    val rows = commands.map { IosSlashRow.Command(it) } + skills.map { IosSlashRow.Skill(it) }
    return rows.map { it to rank(it.name) }
        .filter { it.second >= 0 }
        .sortedBy { it.second }
        .map { it.first }
}

@Composable
internal fun IosSlashMenu(
    query: IosSlashQuery,
    commands: List<CommandDescriptor>,
    skills: List<SkillEntry>,
    onPick: (IosSlashRow) -> Unit,
) {
    val rows = remember(query.query, commands, skills) { iosSlashRows(query.query, commands, skills) }
    if (rows.isEmpty()) return
    val colors = DsTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DsSpacing.medium),
        shape = DsShapes.block,
        color = colors.bgLayer2,
        border = BorderStroke(1.dp, colors.borderL1),
    ) {
        IosSlashRows(rows = rows, onPick = onPick)
    }
}

@Composable
internal fun IosCommandSheet(
    commands: List<CommandDescriptor>,
    skills: List<SkillEntry>,
    onPick: (IosSlashRow) -> Unit,
    onDismiss: () -> Unit,
    onAttachImage: (() -> Unit)? = null,
    onAttachFile: (() -> Unit)? = null,
) {
    val rows = remember(commands, skills) { iosSlashRows("", commands, skills) }
    DsBottomSheet(
        title = stringResource(Res.string.chat_composer_commands),
        onDismiss = onDismiss,
    ) {
        IosAttachRows(onAttachImage = onAttachImage, onAttachFile = onAttachFile)
        if (rows.isEmpty()) {
            Text(
                stringResource(Res.string.chat_composer_commands),
                style = DsType.small13,
                color = DsTheme.colors.labelTertiary,
            )
        } else {
            IosSlashRows(rows = rows, onPick = onPick)
        }
    }
}

@Composable
private fun IosAttachRows(
    onAttachImage: (() -> Unit)?,
    onAttachFile: (() -> Unit)?,
) {
    if (onAttachImage == null && onAttachFile == null) return
    Column {
        onAttachImage?.let { action ->
            IosAttachRow(label = stringResource(Res.string.chat_composer_attach), onClick = action)
        }
        onAttachFile?.let { action ->
            IosAttachRow(label = stringResource(Res.string.chat_composer_attach_file), onClick = action)
        }
        HorizontalDivider(color = DsTheme.colors.borderL1)
    }
}

@Composable
private fun IosAttachRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = DsSpacing.medium, vertical = DsSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = DsType.rowTitle,
            color = DsTheme.colors.labelPrimary,
        )
    }
}

@Composable
private fun IosSlashRows(
    rows: List<IosSlashRow>,
    onPick: (IosSlashRow) -> Unit,
) {
    val colors = DsTheme.colors
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        itemsIndexed(rows) { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(row) }
                    .padding(horizontal = DsSpacing.medium, vertical = DsSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "/",
                    style = DsType.mono13,
                    color = colors.labelTertiary,
                )
                Spacer(Modifier.width(DsSpacing.small))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        row.name,
                        style = DsType.rowTitle,
                        color = colors.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (row.description.isNotBlank()) {
                        Text(
                            row.description,
                            style = DsType.small13,
                            color = colors.labelTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (row is IosSlashRow.Command) {
                    row.descriptor.input?.hint?.takeIf { it.isNotBlank() }?.let { hint ->
                        Spacer(Modifier.width(DsSpacing.small))
                        Text(
                            hint,
                            style = DsType.mono13,
                            color = colors.labelTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (index < rows.lastIndex) {
                HorizontalDivider(color = colors.borderL1)
            }
        }
    }
}
