package com.labteto.dshmobile.ios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.core.wire.dto.ModelCatalogModel
import com.labteto.dshmobile.core.wire.dto.SessionModelsValue
import com.labteto.dshmobile.data.ActionOutcome
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_model_change
import com.labteto.dshmobile.shared.resources.common_loading
import com.labteto.dshmobile.shared.resources.models_reasoning_effort
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.DsSegment
import com.labteto.dshmobile.ui.components.DsSegmented
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.theme.DsShapes
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * iOS port of the Android model picker: pick the session's model and, once a model is live, its
 * reasoning effort. The harness owns the list; this sheet only sends `session/selectModel`.
 */
@Composable
internal fun IosModelsSheet(
    models: SessionModelsValue?,
    store: SessionStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = DsTheme.colors
    val haptics = rememberDsHaptics()
    var pendingKey by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    fun choose(provider: String, model: String, effort: String?) {
        if (pendingKey != null) return
        pendingKey = "$provider/$model"
        failure = null
        scope.launch {
            try {
                val outcome = store.selectModel(provider, model, effort, report = false)
                if (outcome is ActionOutcome.Failed) failure = outcome.message
            } finally {
                pendingKey = null
            }
        }
    }

    DsBottomSheet(
        title = stringResource(Res.string.chat_model_change),
        onDismiss = {
            haptics.tap()
            onDismiss()
        },
    ) {
        if (models == null) {
            Text(
                stringResource(Res.string.common_loading),
                style = DsType.std14,
                color = colors.labelTertiary,
            )
            return@DsBottomSheet
        }
        val current = models.current
        failure?.let {
            Text(it, style = DsType.small13, color = colors.error)
        }
        Column(
            modifier = Modifier
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.xsmall),
        ) {
            models.groups.forEach { group ->
                if (group.models.isEmpty()) return@forEach
                Text(
                    group.name,
                    style = DsType.label12,
                    color = colors.labelTertiary,
                    modifier = Modifier.padding(
                        start = DsSpacing.tiny,
                        top = DsSpacing.small,
                        bottom = DsSpacing.tiny,
                    ),
                )
                group.models.forEach { model ->
                    val isCurrent = current?.provider == group.id && current?.model == model.id
                    val effectiveEffort = current?.reasoningEffort ?: model.reasoning?.defaultEffort
                    ModelCard(
                        model = model,
                        selected = isCurrent,
                        selectedEffort = effectiveEffort.takeIf { isCurrent },
                        providerName = group.name,
                        busy = pendingKey != null,
                        switching = pendingKey == "${group.id}/${model.id}",
                        onSelect = {
                            if (!isCurrent && pendingKey == null) {
                                haptics.selection()
                                choose(group.id, model.id, model.reasoning?.defaultEffort)
                            }
                        },
                        onSelectEffort = { effort ->
                            if (effort != effectiveEffort && pendingKey == null) {
                                haptics.selection()
                                choose(group.id, model.id, effort)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: ModelCatalogModel,
    selected: Boolean,
    selectedEffort: String?,
    providerName: String,
    busy: Boolean,
    switching: Boolean,
    onSelect: () -> Unit,
    onSelectEffort: (String) -> Unit,
) {
    val colors = DsTheme.colors
    val efforts = model.reasoning?.efforts.orEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = DsShapes.block,
        color = if (selected) colors.accentTertiary else colors.bgModulePlatform,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderL1),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, enabled = !busy, role = Role.RadioButton, onClick = onSelect)
                    .heightIn(min = 60.dp)
                    .padding(horizontal = DsSpacing.medium, vertical = DsSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        model.name,
                        style = DsType.rowTitle,
                        color = colors.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        model.description?.takeIf { it.isNotBlank() } ?: providerName,
                        style = DsType.small13,
                        color = colors.labelTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(DsSpacing.small))
                if (switching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    SelectedBadge(selected = selected)
                }
            }
            if (selected && efforts.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(
                        start = DsSpacing.medium,
                        end = DsSpacing.medium,
                        bottom = DsSpacing.medium,
                    ),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.small),
                ) {
                    Text(
                        stringResource(Res.string.models_reasoning_effort).uppercase(),
                        style = DsType.label12,
                        color = colors.labelTertiary,
                    )
                    DsSegmented(
                        segments = efforts.map { DsSegment(it.id, it.name) },
                        selectedKey = selectedEffort,
                        onSelect = onSelectEffort,
                        enabled = !busy,
                        stretch = true,
                        minSegmentHeight = 36.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedBadge(selected: Boolean) {
    val colors = DsTheme.colors
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else colors.bgModulePlatform)
            .border(1.dp, if (selected) colors.accent else colors.borderL3, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
