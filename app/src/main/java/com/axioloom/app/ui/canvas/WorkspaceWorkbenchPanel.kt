package com.axioloom.app.ui.canvas

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.domain.cas.DerivationStep
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.FastNumericResult
import com.axioloom.app.domain.dag.ReactiveGraphSnapshot
import com.axioloom.app.domain.export.MarkdownExporter
import com.axioloom.app.domain.export.PdfTheme
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.CasMode
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.SymbolKey
import com.axioloom.app.domain.model.SymbolicTransform
import com.axioloom.app.ml.hmer.ExternalModelStatus
import com.axioloom.app.ml.hmer.SymbolPrototype
import com.axioloom.app.ui.AxioLoomViewModel
import com.axioloom.app.ui.theme.AlertIcon
import com.axioloom.app.ui.theme.AxioLoomLogoIcon
import com.axioloom.app.ui.theme.ChevronDownIcon
import com.axioloom.app.ui.theme.ChevronUpIcon
import com.axioloom.app.ui.theme.CloseIcon
import com.axioloom.app.ui.theme.Curve1DIcon
import com.axioloom.app.ui.theme.DrawIcon
import com.axioloom.app.ui.theme.EraserIcon
import com.axioloom.app.ui.theme.InspectorIcon
import com.axioloom.app.ui.theme.MoreVertIcon
import com.axioloom.app.ui.theme.OdeIcon
import com.axioloom.app.ui.theme.PlotIcon
import com.axioloom.app.ui.theme.RedoIcon
import com.axioloom.app.ui.theme.SelectIcon
import com.axioloom.app.ui.theme.StepsIcon
import com.axioloom.app.ui.theme.TemplatesIcon
import com.axioloom.app.ui.theme.UmbraActionButton
import com.axioloom.app.ui.theme.UmbraAlertDialog
import com.axioloom.app.ui.theme.UmbraButtonVariant
import com.axioloom.app.ui.theme.UmbraChip
import com.axioloom.app.ui.theme.UmbraEmptyState
import com.axioloom.app.ui.theme.UmbraHorizontalRule
import com.axioloom.app.ui.theme.UmbraIconButton
import com.axioloom.app.ui.theme.UmbraMotion
import com.axioloom.app.ui.theme.UmbraPanelWell
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraRegistrationBrackets
import com.axioloom.app.ui.theme.UmbraStatusPill
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import com.axioloom.app.ui.theme.UmbraTile
import com.axioloom.app.ui.theme.UmbraToolTab
import com.axioloom.app.ui.theme.UmbraVerticalRule
import com.axioloom.app.ui.theme.UndoIcon
import com.axioloom.app.ui.theme.rememberReducedMotion
import com.axioloom.app.ui.theme.umbraPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt


@Composable
internal fun EngineeringWorkbenchPanel(
    workspace: InkWorkspaceState,
    graph: ReactiveGraphSnapshot,
    recognitionMessages: Map<UUID, String>,
    selectedBlockId: UUID?,
    fastNumericOverrides: Map<UUID, FastNumericResult>,
    boundValues: Map<String, Double>,
    activeFunctionDef: MathIntent.FunctionDef?,
    derivationSteps: List<DerivationStep>,
    derivationError: String?,
    isDerivationLoading: Boolean,
    activeTab: WorkbenchTab,
    onTabSelected: (WorkbenchTab) -> Unit,
    plotSubTab: PlotSubTab,
    onPlotSubTabSelected: (PlotSubTab) -> Unit,
    onSelectBlock: (EquationBlock) -> Unit,
    onManualBlock: (EquationBlock) -> Unit,
    onToggleDisplayMode: (UUID) -> Unit,
    onSetTransform: (UUID, SymbolicTransform) -> Unit,
    onSetSolveTarget: (UUID, String) -> Unit,
    onGroupAsSystem: (List<UUID>) -> Unit,
    onParameterScrub: (String, Double) -> Unit,
    onParameterRelease: (UUID, String, Double) -> Unit,
    onSelectAlternative: (UUID, String) -> Unit,
    onSynthesizeMatrix: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary latched workbench tiles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WorkbenchTab.values().forEach { tab ->
                UmbraTile(
                    label = tab.label,
                    isActive = activeTab == tab,
                    onClick = { onTabSelected(tab) },
                    icon = { tint ->
                        when (tab) {
                            WorkbenchTab.INSPECTOR -> InspectorIcon(size = 15.dp, tint = tint)
                            WorkbenchTab.STEPS -> StepsIcon(size = 15.dp, tint = tint)
                            WorkbenchTab.PLOT -> PlotIcon(size = 15.dp, tint = tint)
                        }
                    }
                )
            }
        }

        // Contextual plot sub-mode tiles
        AnimatedVisibility(
            visible = activeTab == WorkbenchTab.PLOT,
            enter = expandVertically(UmbraMotion.enterSpec(reducedMotion)) + fadeIn(UmbraMotion.enterSpec(reducedMotion)),
            exit = shrinkVertically(UmbraMotion.exitSpec(reducedMotion)) + fadeOut(UmbraMotion.exitSpec(reducedMotion))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlotSubTab.values().forEach { subTab ->
                    UmbraTile(
                        label = subTab.label,
                        isActive = plotSubTab == subTab,
                        height = 34.dp,
                        onClick = { onPlotSubTabSelected(subTab) },
                        icon = { tint ->
                            when (subTab) {
                                PlotSubTab.CURVE_1D -> Curve1DIcon(size = 14.dp, tint = tint)
                                PlotSubTab.ODE -> OdeIcon(size = 14.dp, tint = tint)
                            }
                        }
                    )
                }
            }
        }

        // Framed recessed inspection well
        UmbraPanelWell(
            taxonomyLabel = when (activeTab) {
                WorkbenchTab.INSPECTOR -> "INSPECTOR  /  SYMBOL GRAPH"
                WorkbenchTab.STEPS -> "CALCULUS  /  DERIVATION STEPS"
                WorkbenchTab.PLOT -> "PLOT  /  ${plotSubTab.label.uppercase()}"
            },
            statusColor = when {
                isDerivationLoading -> UmbraTheme.colors.accentAmber
                workspace.blocks.isEmpty() -> UmbraTheme.colors.textMuted
                else -> UmbraTheme.colors.accentGreen
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    (fadeIn(UmbraMotion.enterSpec(reducedMotion)) +
                        slideInVertically(UmbraMotion.enterSpec(reducedMotion)) { if (reducedMotion) 0 else it / 16 })
                        .togetherWith(
                            fadeOut(UmbraMotion.exitSpec(reducedMotion)) +
                                slideOutVertically(UmbraMotion.exitSpec(reducedMotion)) { if (reducedMotion) 0 else -it / 24 }
                        )
                },
                label = "workbenchTabContent"
            ) { tab ->
                when (tab) {
                    WorkbenchTab.INSPECTOR -> {
                        InspectorTabContent(
                            workspace = workspace,
                            graph = graph,
                            recognitionMessages = recognitionMessages,
                            selectedBlockId = selectedBlockId,
                            fastNumericOverrides = fastNumericOverrides,
                            onSelect = onSelectBlock,
                            onManual = onManualBlock,
                            onToggleDisplayMode = onToggleDisplayMode,
                            onSetTransform = onSetTransform,
                            onSetSolveTarget = onSetSolveTarget,
                            onGroupAsSystem = onGroupAsSystem,
                            onParameterScrub = onParameterScrub,
                            onParameterRelease = onParameterRelease,
                            onSelectAlternative = onSelectAlternative,
                            onSynthesizeMatrix = onSynthesizeMatrix
                        )
                    }
                    WorkbenchTab.STEPS -> {
                        val resolvedTarget = workspace.blocks.firstOrNull { it.id == selectedBlockId }
                            ?: workspace.blocks.firstOrNull { it.intent != null }
                        StepsTabContent(
                            selectedBlock = resolvedTarget,
                            steps = derivationSteps,
                            errorMessage = derivationError,
                            isLoading = isDerivationLoading
                        )
                    }
                    WorkbenchTab.PLOT -> {
                        Box(Modifier.fillMaxSize()) {
                            when (plotSubTab) {
                                PlotSubTab.CURVE_1D -> {
                                    if (activeFunctionDef != null) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            FunctionPlotCard(
                                                functionDef = activeFunctionDef,
                                                boundValues = boundValues,
                                                allFunctions = workspace.blocks.mapNotNull { it.intent as? MathIntent.FunctionDef },
                                                onDismiss = { onTabSelected(WorkbenchTab.INSPECTOR) }
                                            )
                                        }
                                    } else {
                                        UmbraEmptyState(
                                            primaryMessage = "Define f(x) = ... on the canvas",
                                            secondaryMessage = "Supports Cartesian, polar r(θ), and parametric pairs",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                PlotSubTab.ODE -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        val activeOde = (workspace.blocks.firstOrNull { it.id == selectedBlockId }?.intent as? MathIntent.OdeSolve)
                                            ?: workspace.blocks.mapNotNull { it.intent as? MathIntent.OdeSolve }.firstOrNull()
                                        OdeSimulationCard(
                                            canvasOde = activeOde,
                                            onClose = { onTabSelected(WorkbenchTab.INSPECTOR) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StepsTabContent(
    selectedBlock: EquationBlock?,
    steps: List<DerivationStep>,
    errorMessage: String? = null,
    isLoading: Boolean
) {
    val colors = UmbraTheme.colors
    Column(Modifier.fillMaxSize().padding(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Derivation Steps",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleSmall
            )
            if (selectedBlock != null) {
                Text(
                    text = "#${selectedBlock.id.toString().take(6)}",
                    color = colors.accentAmber,
                    style = UmbraTextStyles.Readout.copy(fontSize = 11.sp)
                )
            }
        }

        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "COMPUTING DERIVATION...",
                    color = colors.accentAmberDim,
                    style = UmbraTextStyles.Telemetry
                )
            }
        } else if (!errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AlertIcon(size = 18.dp, tint = colors.accentDanger)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = colors.accentDanger,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else if (steps.isEmpty()) {
            UmbraEmptyState(
                primaryMessage = "No derivation steps available yet",
                secondaryMessage = "Select an integral, derivative, Laplace, or ODE block",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(steps) { index, step ->
                    val shape = RoundedCornerShape(UmbraRadii.Sm)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(colors.bgSurface, shape)
                            .border(1.dp, colors.borderSubtle, shape)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .fillMaxHeight()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = colors.accentAmber,
                                style = UmbraTextStyles.Readout.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(colors.borderHairline)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = step.title,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = step.latexExpression,
                                color = colors.textPrimary,
                                style = UmbraTextStyles.Readout
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun InspectorTabContent(
    workspace: InkWorkspaceState,
    graph: ReactiveGraphSnapshot,
    recognitionMessages: Map<UUID, String>,
    selectedBlockId: UUID?,
    fastNumericOverrides: Map<UUID, FastNumericResult>,
    onSelect: (EquationBlock) -> Unit,
    onManual: (EquationBlock) -> Unit,
    onToggleDisplayMode: (UUID) -> Unit,
    onSetTransform: (UUID, SymbolicTransform) -> Unit,
    onSetSolveTarget: (UUID, String) -> Unit,
    onGroupAsSystem: (List<UUID>) -> Unit,
    onParameterScrub: (String, Double) -> Unit,
    onParameterRelease: (UUID, String, Double) -> Unit,
    onSelectAlternative: (UUID, String) -> Unit,
    onSynthesizeMatrix: () -> Unit = {}
) {
    val colors = UmbraTheme.colors
    val selectedBlock = workspace.blocks.firstOrNull { it.id == selectedBlockId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "workspace_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (workspace.blocks.size >= 2) {
                    UmbraActionButton(
                        label = "Group as System",
                        variant = UmbraButtonVariant.PRIMARY,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        onClick = {
                            val idsToGroup = if (selectedBlockId != null) {
                                listOf(selectedBlockId) + workspace.blocks.filter { it.id != selectedBlockId }.map { it.id }
                            } else {
                                workspace.blocks.map { it.id }
                            }
                            onGroupAsSystem(idsToGroup)
                        },
                        modifier = Modifier.height(28.dp)
                    )
                }
                UmbraActionButton(
                    label = "Synthesize Matrix",
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    onClick = onSynthesizeMatrix,
                    modifier = Modifier.height(28.dp)
                )
            }
        }

        if (selectedBlock != null) {
            item(key = "selected_controls_${selectedBlock.id}") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val assignment = selectedBlock.intent as? MathIntent.Assignment
                    val scalarVal = if (assignment != null) {
                        graph.blocks[selectedBlock.id]?.result?.expression?.toDoubleOrNull()
                            ?: (assignment.rhs as? MathExpr.Number)?.value?.toDoubleOrNull()
                    } else null

                    if (assignment != null && scalarVal != null) {
                        androidx.compose.runtime.key(selectedBlock.id, assignment.variableName) {
                            ParameterSliderPill(
                                variableName = assignment.variableName,
                                initialValue = scalarVal,
                                onValueChange = { newVal -> onParameterScrub(assignment.variableName, newVal) },
                                onValueChangeFinished = { newVal -> onParameterRelease(selectedBlock.id, assignment.variableName, newVal) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "BLOCK  /  ${selectedBlock.id.toString().take(8).uppercase()}",
                            style = UmbraTextStyles.Telemetry,
                            color = colors.accentAmber
                        )
                        UmbraChip(
                            label = if (selectedBlock.displayMode == BlockDisplayMode.TYPESET) "Typeset" else "Handwritten",
                            isSelected = selectedBlock.displayMode == BlockDisplayMode.TYPESET,
                            onClick = { onToggleDisplayMode(selectedBlock.id) }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SymbolicTransform.values().forEach { xform ->
                            val label = when (xform) {
                                SymbolicTransform.AUTO -> "Auto"
                                SymbolicTransform.SIMPLIFY -> "Simplify"
                                SymbolicTransform.FACTOR -> "Factor"
                                SymbolicTransform.EXPAND -> "Expand"
                                SymbolicTransform.PARTIAL_FRACTIONS -> "Apart"
                                SymbolicTransform.TOGETHER -> "Together"
                                SymbolicTransform.TRIG_EXPAND -> "TrigExpand"
                                SymbolicTransform.TRIG_REDUCE -> "TrigReduce"
                                SymbolicTransform.TAYLOR_SERIES -> "Taylor (deg 5)"
                            }
                            UmbraChip(
                                label = label,
                                isSelected = selectedBlock.transform == xform,
                                onClick = { onSetTransform(selectedBlock.id, xform) }
                            )
                        }
                    }
                    UmbraHorizontalRule(Modifier.padding(top = 4.dp))
                }
            }
        }

        if (workspace.blocks.isEmpty()) {
            item(key = "empty_state") {
                UmbraEmptyState(
                    primaryMessage = "No blocks recognized yet",
                    secondaryMessage = "Double-tap a block to toggle Typeset rendering",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                )
            }
        } else {
            items(workspace.blocks, key = { it.id.toString() }) { block ->
                    val graphBlock = graph.blocks[block.id]
                    val status = graphBlock?.status ?: block.status
                    val result = graphBlock?.result ?: block.result
                    val message = recognitionMessages[block.id]
                    val isSelected = block.id == selectedBlockId
                    val shape = RoundedCornerShape(UmbraRadii.Sm)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(if (isSelected) colors.bgActiveAmber else colors.bgSurface, shape)
                            .border(
                                1.dp,
                                when {
                                    isSelected -> colors.borderAmber
                                    status is BlockStatus.Error -> colors.borderDanger
                                    else -> colors.borderSubtle
                                },
                                shape
                            )
                            .combinedClickable(
                                onClick = { onSelect(block) },
                                onDoubleClick = { onToggleDisplayMode(block.id) },
                                onLongClick = { onManual(block) }
                            )
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(colors.accentAmber)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(
                                    start = if (isSelected) 9.dp else 12.dp,
                                    end = 10.dp,
                                    top = 8.dp,
                                    bottom = 8.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val dotColor = when (status) {
                                        is BlockStatus.Ready -> colors.accentGreen
                                        is BlockStatus.Error -> colors.accentDanger
                                        is BlockStatus.Dirty -> colors.accentAmber
                                    }
                                    Box(Modifier.size(5.dp).background(dotColor, CircleShape))
                                    Text(
                                        text = "${block.id.toString().take(6)}  ·  ${statusLabel(status).uppercase()}",
                                        color = when {
                                            isSelected -> colors.accentAmber
                                            status is BlockStatus.Error -> colors.accentDanger
                                            else -> colors.textMuted
                                        },
                                        style = UmbraTextStyles.Telemetry.copy(fontSize = 9.sp)
                                    )
                                }
                                if (block.intent != null) {
                                    Text(
                                        text = "PARSED",
                                        color = colors.accentGreen,
                                        style = UmbraTextStyles.Telemetry.copy(fontSize = 9.sp)
                                    )
                                }
                            }

                            Text(
                                text = block.recognizedLatex ?: "Recognizing...",
                                color = colors.textPrimary,
                                style = UmbraTextStyles.Readout,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            val fastOverride = fastNumericOverrides[block.id]
                            if (fastOverride != null) {
                                Text(
                                    text = "= ${fastOverride.formattedPreview}  (live)",
                                    color = colors.accentAmber,
                                    style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (result != null) {
                                Text(
                                    text = "= ${result.expression}",
                                    color = colors.accentAmberDim,
                                    style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (status is BlockStatus.Error) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AlertIcon(size = 11.dp, tint = colors.accentDanger)
                                    Text(
                                        text = status.message,
                                        color = colors.accentDanger,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            message?.let {
                                Text(
                                    text = it,
                                    color = colors.textMuted,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (block.alternatives.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ALT",
                                        style = UmbraTextStyles.Telemetry.copy(fontSize = 9.sp),
                                        color = colors.textMuted,
                                        modifier = Modifier.padding(end = 2.dp)
                                    )
                                    block.alternatives.forEach { alt ->
                                        UmbraChip(
                                            label = alt,
                                            isSelected = false,
                                            mono = true,
                                            onClick = { onSelectAlternative(block.id, alt) }
                                        )
                                    }
                                }
                            }

                            if (block.candidateSolveVars.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    block.candidateSolveVars.forEach { varName ->
                                        UmbraChip(
                                            label = "Solve $varName",
                                            isSelected = block.solveTarget == varName,
                                            onClick = { onSetSolveTarget(block.id, varName) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

