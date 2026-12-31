package com.labteto.dshmobile.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.core.team.AGENT_TEAM_PROJECTION
import com.labteto.dshmobile.core.team.AgentTeam
import com.labteto.dshmobile.core.team.TeamMember
import com.labteto.dshmobile.core.team.TeamMemberPhase
import com.labteto.dshmobile.core.team.TeamRole
import com.labteto.dshmobile.core.team.TeamTask
import com.labteto.dshmobile.core.team.TeamTaskStatus
import com.labteto.dshmobile.core.team.parseAgentTeam
import com.labteto.dshmobile.core.team.withCatalogRoster
import com.labteto.dshmobile.core.wire.dto.SubagentListEntry
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.team_beta_badge
import com.labteto.dshmobile.shared.resources.team_failure
import com.labteto.dshmobile.shared.resources.team_group_done
import com.labteto.dshmobile.shared.resources.team_group_in_progress
import com.labteto.dshmobile.shared.resources.team_group_other
import com.labteto.dshmobile.shared.resources.team_group_ready
import com.labteto.dshmobile.shared.resources.team_group_waiting
import com.labteto.dshmobile.shared.resources.team_lead
import com.labteto.dshmobile.shared.resources.team_member_failed
import com.labteto.dshmobile.shared.resources.team_member_idle
import com.labteto.dshmobile.shared.resources.team_member_running
import com.labteto.dshmobile.shared.resources.team_member_starting
import com.labteto.dshmobile.shared.resources.team_members_empty_body
import com.labteto.dshmobile.shared.resources.team_members_empty_title
import com.labteto.dshmobile.shared.resources.team_open_chat
import com.labteto.dshmobile.shared.resources.team_read_only_note
import com.labteto.dshmobile.shared.resources.team_tab_members
import com.labteto.dshmobile.shared.resources.team_tab_tasks
import com.labteto.dshmobile.shared.resources.team_tasks_empty_body
import com.labteto.dshmobile.shared.resources.team_tasks_empty_title
import com.labteto.dshmobile.shared.resources.team_title
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.DsPill
import com.labteto.dshmobile.ui.components.clickable
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import org.jetbrains.compose.resources.stringResource

/** The Lead session's `agentTeam` projection, read the way the Android chat reads it. */
@Composable
internal fun rememberIosAgentTeam(
    conversation: ConversationSnapshot?,
    isChild: Boolean,
    leadId: String?,
    subagents: List<SubagentListEntry>,
): AgentTeam? {
    val raw = conversation?.projections?.get(AGENT_TEAM_PROJECTION)
    return remember(raw, isChild, leadId, subagents) {
        if (isChild) null else parseAgentTeam(raw)?.withCatalogRoster(leadId, subagents)
    }
}

/**
 * The read-only Agent Teams panel: the roster and the shared task board. The DSH web panel is
 * read-only too; the mode itself is a host setting.
 */
@Composable
internal fun IosAgentTeamSheet(
    team: AgentTeam,
    onOpenTeammate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = DsTheme.colors
    val haptics = rememberDsHaptics()
    DsBottomSheet(
        title = stringResource(Res.string.team_title),
        onDismiss = {
            haptics.tap()
            onDismiss()
        },
        trailing = { DsPill(text = stringResource(Res.string.team_beta_badge), selected = true) },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.small),
        ) {
            team.failure?.let {
                Text(stringResource(Res.string.team_failure), style = DsType.small13, color = colors.labelPrimary)
                Text(it, style = DsType.caption11, color = colors.labelSecondary)
            }
            if (team.members.isEmpty()) {
                Text(stringResource(Res.string.team_members_empty_title), style = DsType.rowTitle, color = colors.labelPrimary)
                Text(stringResource(Res.string.team_members_empty_body), style = DsType.small13, color = colors.labelTertiary)
            } else {
                Text(
                    stringResource(Res.string.team_tab_members, team.members.size),
                    style = DsType.label12,
                    color = colors.labelTertiary,
                )
                team.members.forEach { member -> IosTeamMemberRow(member, onOpenTeammate) }
            }
            if (team.tasks.isEmpty()) {
                Text(stringResource(Res.string.team_tasks_empty_title), style = DsType.rowTitle, color = colors.labelPrimary)
                Text(stringResource(Res.string.team_tasks_empty_body), style = DsType.small13, color = colors.labelTertiary)
            } else {
                Text(
                    stringResource(Res.string.team_tab_tasks, team.tasks.size),
                    style = DsType.label12,
                    color = colors.labelTertiary,
                )
                team.tasks.forEach { task -> IosTeamTaskRow(task, team) }
            }
            Text(
                stringResource(Res.string.team_read_only_note),
                style = DsType.caption11,
                color = colors.labelTertiary,
            )
        }
    }
}

@Composable
private fun IosTeamMemberRow(member: TeamMember, onOpenTeammate: (String) -> Unit) {
    val colors = DsTheme.colors
    val canOpen = member.role == TeamRole.TEAMMATE
    val rowModifier = if (canOpen) {
        Modifier
            .fillMaxWidth()
            .clickable { onOpenTeammate(member.id) }
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = rowModifier.padding(vertical = DsSpacing.xsmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (member.role == TeamRole.LEAD) stringResource(Res.string.team_lead) else member.name.ifBlank { member.id },
                style = DsType.rowTitle,
                color = colors.labelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                memberPhaseLabel(member.phase),
                style = DsType.small13,
                color = colors.labelTertiary,
            )
            member.error?.let {
                Text(it, style = DsType.caption11, color = colors.error, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        if (canOpen) {
            Text(
                stringResource(Res.string.team_open_chat),
                style = DsType.caption11,
                color = colors.accent,
            )
        }
    }
}

@Composable
private fun IosTeamTaskRow(task: TeamTask, team: AgentTeam) {
    val colors = DsTheme.colors
    val owner = task.ownerName ?: task.ownerId?.let { id ->
        team.members.firstOrNull { it.id == id }?.name ?: id
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = DsSpacing.xsmall),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            task.subject.ifBlank { task.id },
            style = DsType.rowTitle,
            color = colors.labelPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            taskStatusLabel(task),
            style = DsType.small13,
            color = colors.labelTertiary,
        )
        owner?.let {
            Text(it, style = DsType.caption11, color = colors.labelTertiary)
        }
        if (task.description.isNotBlank()) {
            Text(
                task.description,
                style = DsType.small13,
                color = colors.labelSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun memberPhaseLabel(phase: TeamMemberPhase): String = when (phase) {
    TeamMemberPhase.PROVISIONING -> stringResource(Res.string.team_member_starting)
    TeamMemberPhase.ACTIVE -> stringResource(Res.string.team_member_running)
    TeamMemberPhase.FAILED -> stringResource(Res.string.team_member_failed)
    TeamMemberPhase.UNKNOWN -> stringResource(Res.string.team_member_idle)
}

@Composable
private fun taskStatusLabel(task: TeamTask): String = when {
    task.status == TeamTaskStatus.COMPLETED -> stringResource(Res.string.team_group_done)
    task.status == TeamTaskStatus.IN_PROGRESS -> stringResource(Res.string.team_group_in_progress)
    task.status == TeamTaskStatus.PENDING && task.ready -> stringResource(Res.string.team_group_ready)
    task.status == TeamTaskStatus.PENDING && task.blockedBy.isNotEmpty() -> stringResource(Res.string.team_group_waiting)
    else -> stringResource(Res.string.team_group_other)
}
