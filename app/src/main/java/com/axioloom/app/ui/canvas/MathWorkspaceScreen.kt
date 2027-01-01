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

enum class WorkbenchTab(val label: String) {
    INSPECTOR("Inspector"),
    STEPS("Steps"),
    PLOT("Plot & ODE")
}

enum class PlotSubTab(val label: String) {
    CURVE_1D("2D Curve"),
    ODE("ODE Sim")
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MathWorkspaceScreen(
    viewModel: AxioLoomViewModel,
    onToggleTheme: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = UmbraTheme.colors
    val isDark = UmbraTheme.isDark
    val reducedMotion = rememberReducedMotion()

    val workspace by viewModel.inkWorkspace.collectAsState()
    val graph by viewModel.workspace.collectAsState()
    val recognitionMessages by viewModel.recognitionMessages.collectAsState()
    val fastNumericOverrides by viewModel.fastNumericOverrides.collectAsState()
    val warmupError by viewModel.warmupError.collectAsState()
    val inputError by viewModel.inputError.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val toolMode by viewModel.toolMode.collectAsState()
    val casMode by viewModel.casMode.collectAsState()
    val pages by viewModel.pages.collectAsState()
    val currentPage by viewModel.currentPage.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val isHmerNeuralReady by viewModel.isHmerNeuralReady.collectAsState()
    val isCustomModelActive by viewModel.isCustomModelActive.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val err = withContext(Dispatchers.IO) {
                    try {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: return@withContext "Could not open destination stream"
                        stream.use { out ->
                            viewModel.exportPdf(out, if (isDark) PdfTheme.DARK_ENGINEERING else PdfTheme.PRINT_LIGHT)
                        }
                        null
                    } catch (e: Exception) {
                        e.message ?: e::class.java.simpleName
                    }
                }
                if (err == null) {
                    Toast.makeText(context, "Exported PDF successfully", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "PDF export failed: $err", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val viewport = remember { ViewportState() }
    var selectedBlockId by remember { mutableStateOf<UUID?>(null) }
    var manualBlockId by remember { mutableStateOf<UUID?>(null) }

    var activeWorkbenchTab by remember { mutableStateOf(WorkbenchTab.INSPECTOR) }
    var plotSubTab by remember { mutableStateOf(PlotSubTab.CURVE_1D) }
    var isRibbonExpanded by remember { mutableStateOf(false) }

    var showTelemetryHud by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }

    var showRadialMenu by remember { mutableStateOf(false) }
    var radialScreenPos by remember { mutableStateOf(Offset.Zero) }
    var radialWorldPos by remember { mutableStateOf(Offset.Zero) }

    var showNotebookMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewPageDialog by remember { mutableStateOf(false) }
    var newPageTitle by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameTitle by remember { mutableStateOf("") }

    var derivationSteps by remember { mutableStateOf<List<DerivationStep>>(emptyList()) }
    var isDerivationLoading by remember { mutableStateOf(false) }
    var showModelStatusDialog by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            coroutineScope.launch {
                val (bmp, err) = withContext(Dispatchers.IO) {
                    try {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        val boundsStream = context.contentResolver.openInputStream(it)
                            ?: return@withContext null to "Could not open image stream"
                        boundsStream.use { stream -> BitmapFactory.decodeStream(stream, null, bounds) }
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                            return@withContext null to "Unsupported or empty image"
                        }
                        var sampleSize = 1
                        val maxDim = 2048
                        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                            sampleSize *= 2
                        }
                        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                        val decodeStream = context.contentResolver.openInputStream(it)
                            ?: return@withContext null to "Could not open image stream"
                        val decoded = decodeStream.use { stream -> BitmapFactory.decodeStream(stream, null, decodeOpts) }
                            ?: return@withContext null to "Could not decode image"
                        decoded to null
                    } catch (_: OutOfMemoryError) {
                        null to "Image is too large to decode"
                    } catch (e: Exception) {
                        null to (e.message ?: e::class.java.simpleName)
                    }
                }
                if (bmp != null) {
                    viewModel.importImageBitmap(bmp)
                    Toast.makeText(context, "Preprocessing & recognizing image math...", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Image import failed: $err", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val boundValues = remember(graph) {
        graph.symbolOwners.mapNotNull { (key, owners) ->
            if (key.kind == SymbolKey.Kind.VALUE && owners.size == 1) {
                val expr = graph.blocks[owners.single()]?.result?.expression
                expr?.toDoubleOrNull()?.let { key.name to it }
            } else null
        }.toMap()
    }

    LaunchedEffect(workspace.blocks) {
        if (selectedBlockId != null && workspace.blocks.none { it.id == selectedBlockId }) {
            selectedBlockId = null
        }
        if (manualBlockId != null && workspace.blocks.none { it.id == manualBlockId }) {
            manualBlockId = null
        }
    }

    val selectedBlock = workspace.blocks.firstOrNull { it.id == selectedBlockId }
    val manualBlock = workspace.blocks.firstOrNull { it.id == manualBlockId }
    val activeFunctionDef = (selectedBlock?.intent as? MathIntent.FunctionDef)
        ?: workspace.blocks.mapNotNull { it.intent as? MathIntent.FunctionDef }.firstOrNull()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            com.axioloom.app.StartupLogger.logStage(context, com.axioloom.app.StartupLogger.STAGE_READY)
        }
    }

    val resolvedTargetBlock = workspace.blocks.firstOrNull { it.id == selectedBlockId }
        ?: workspace.blocks.firstOrNull { it.intent != null }

    var derivationError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(resolvedTargetBlock?.id) {
        derivationSteps = emptyList()
        derivationError = null
    }
    LaunchedEffect(
        activeWorkbenchTab,
        resolvedTargetBlock?.id,
        resolvedTargetBlock?.recognizedLatex,
        resolvedTargetBlock?.intent,
        resolvedTargetBlock?.transform,
        resolvedTargetBlock?.solveTarget,
        graph.generation
    ) {
        if (activeWorkbenchTab == WorkbenchTab.STEPS) {
            val targetId = resolvedTargetBlock?.id
            if (targetId != null) {
                isDerivationLoading = true
                derivationError = null
                try {
                    derivationSteps = viewModel.getDerivationSteps(targetId)
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (e: Exception) {
                    derivationSteps = emptyList()
                    derivationError = e.message ?: "Failed to derive steps"
                } finally {
                    isDerivationLoading = false
                }
            } else {
                derivationSteps = emptyList()
                derivationError = null
                isDerivationLoading = false
            }
        } else {
            isDerivationLoading = false
        }
    }

    fun openManualAt(world: Offset) {
        val tolerance = 32f / viewport.scale
        val hit = workspace.blocks.firstOrNull { block ->
            world.x >= block.bounds.left - tolerance && world.x <= block.bounds.right + tolerance &&
                world.y >= block.bounds.top - tolerance && world.y <= block.bounds.bottom + tolerance
        }
        if (hit != null) {
            selectedBlockId = hit.id
            manualBlockId = hit.id
        }
    }

    val fieldColors = umbraFieldColors()

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    ) {
        // -----------------------------------------------------------------
        // 1. Top Application Header Band
        // -----------------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSurface)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
            // Left identity: Logo + hairline + Notebook Switcher
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AxioLoomLogoIcon(size = 22.dp, tint = colors.accentAmber)
                UmbraVerticalRule(height = 24.dp)

                Box {
                    val nbInteraction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .umbraPressScale(nbInteraction)
                            .semantics { contentDescription = "Switch notebook page" }
                            .clickable(
                                interactionSource = nbInteraction,
                                indication = null,
                                role = Role.DropdownList,
                                onClick = { showNotebookMenu = true }
                            )
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = currentPage?.title ?: "Main Notebook",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            ChevronDownIcon(size = 10.dp, tint = colors.textMuted)
                        }
                        Text(
                            text = "PROJECT  /  NOTEBOOK",
                            color = colors.textMuted,
                            style = UmbraTextStyles.Taxonomy,
                            maxLines = 1
                        )
                    }

                    DropdownMenu(
                        expanded = showNotebookMenu,
                        onDismissRequest = { showNotebookMenu = false },
                        containerColor = colors.bgElevated,
                        modifier = Modifier.border(1.dp, colors.borderSubtle, RoundedCornerShape(UmbraRadii.Sm))
                    ) {
                        pages.forEach { page ->
                            val isActivePage = page.id == currentPage?.id
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .size(5.dp)
                                                .background(
                                                    if (isActivePage) colors.accentAmber else colors.borderSubtle,
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = page.title,
                                            fontWeight = if (isActivePage) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isActivePage) colors.accentAmber else colors.textPrimary,
                                            fontSize = 13.sp
                                        )
                                    }
                                },
                                onClick = {
                                    viewModel.switchPage(page.id)
                                    selectedBlockId = null
                                    showNotebookMenu = false
                                }
                            )
                        }
                        UmbraHorizontalRule()
                        DropdownMenuItem(
                            text = { Text("New Page", color = colors.accentAmber, fontSize = 13.sp) },
                            onClick = {
                                showNotebookMenu = false
                                newPageTitle = "Page ${pages.size + 1}"
                                showNewPageDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Starter Templates", color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                showNotebookMenu = false
                                showTemplateDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename Current", color = colors.textSecondary, fontSize = 13.sp) },
                            onClick = {
                                showNotebookMenu = false
                                renameTitle = currentPage?.title ?: ""
                                showRenameDialog = true
                            }
                        )
                        if (pages.size > 1) {
                            DropdownMenuItem(
                                text = { Text("Delete Page", color = colors.accentDanger, fontSize = 13.sp) },
                                onClick = {
                                    showNotebookMenu = false
                                    viewModel.deleteCurrentPage()
                                    selectedBlockId = null
                                }
                            )
                        }
                    }
                }
            }

            // Right Controls: Mode Pill, CAS Toggle, Undo/Redo icons, Overflow
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val pillText = when {
                    isCustomModelActive && isHmerNeuralReady -> "Custom ONNX"
                    isHmerNeuralReady -> "Bundled ONNX"
                    else -> "Prototype"
                }
                UmbraStatusPill(
                    label = pillText,
                    dotColor = if (isHmerNeuralReady) colors.accentGreen else colors.accentAmber,
                    textColor = if (isHmerNeuralReady) colors.accentGreen else colors.accentAmber,
                    bgColor = if (isHmerNeuralReady) colors.bgActiveGreen else colors.bgActiveAmber,
                    borderColor = if (isHmerNeuralReady) colors.borderGreen else colors.borderAmber,
                    onClick = { showModelStatusDialog = true }
                )

                UmbraChip(
                    label = if (casMode == CasMode.NUMERIC) "Num" else "Sym",
                    isSelected = casMode == CasMode.NUMERIC,
                    mono = true,
                    onClick = { viewModel.toggleCasMode() }
                )

                UmbraVerticalRule(height = 18.dp)

                UmbraIconButton(
                    contentDescription = "Undo",
                    onClick = viewModel::undo,
                    enabled = canUndo
                ) { tint -> UndoIcon(size = 14.dp, tint = tint) }

                UmbraIconButton(
                    contentDescription = "Redo",
                    onClick = viewModel::redo,
                    enabled = canRedo
                ) { tint -> RedoIcon(size = 14.dp, tint = tint) }

                Box {
                    UmbraIconButton(
                        contentDescription = "More actions",
                        onClick = { showOverflowMenu = true }
                    ) { tint -> MoreVertIcon(size = 14.dp, tint = tint) }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = colors.bgElevated,
                        modifier = Modifier.border(1.dp, colors.borderSubtle, RoundedCornerShape(UmbraRadii.Sm))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Import Image (OCR)", color = colors.accentAmber, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                imagePickerLauncher.launch("image/*")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Calibrate Handwriting", color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                showCalibrationDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("HMER Model Status", color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                showModelStatusDialog = true
                            }
                        )
                        UmbraHorizontalRule()
                        DropdownMenuItem(
                            text = { Text("Export Markdown (.md)", color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                val md = viewModel.exportMarkdown()
                                MarkdownExporter.copyToClipboard(context, "AxioLoom Notes", md)
                                Toast.makeText(context, "Copied Obsidian Markdown", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Vector PDF (.pdf)", color = colors.textPrimary, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                val defaultName = "${currentPage?.title ?: "notebook"}.pdf"
                                pdfLauncher.launch(defaultName)
                            }
                        )
                        UmbraHorizontalRule()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isDark) "Switch to Warm Grey (Light)" else "Switch to Flat Graphite (Dark)",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onToggleTheme()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (showTelemetryHud) "Hide Telemetry HUD" else "Show Telemetry HUD",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                showTelemetryHud = !showTelemetryHud
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset Viewport Zoom", color = colors.textSecondary, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                viewport.reset()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Canvas", color = colors.accentDanger, fontSize = 13.sp) },
                            onClick = {
                                showOverflowMenu = false
                                viewModel.clearWorkspace()
                                selectedBlockId = null
                            }
                        )
                    }
                }
            }
        }
        }
        UmbraHorizontalRule()

        // -----------------------------------------------------------------
        // 2. Architectural Tool Tab Strip
        // -----------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(colors.bgCanvas)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                UmbraToolTab(
                    label = "Draw",
                    isActive = toolMode == CanvasToolMode.DRAW,
                    onClick = { viewModel.setToolMode(CanvasToolMode.DRAW) },
                    icon = { tint -> DrawIcon(size = 15.dp, tint = tint) }
                )
                UmbraToolTab(
                    label = "Select",
                    isActive = toolMode == CanvasToolMode.PAN_SELECT,
                    onClick = { viewModel.setToolMode(CanvasToolMode.PAN_SELECT) },
                    icon = { tint -> SelectIcon(size = 15.dp, tint = tint) }
                )
                UmbraToolTab(
                    label = "Eraser",
                    isActive = toolMode == CanvasToolMode.ERASER,
                    onClick = { viewModel.setToolMode(CanvasToolMode.ERASER) },
                    icon = { tint -> EraserIcon(size = 15.dp, tint = tint) }
                )
                UmbraToolTab(
                    label = "Templates",
                    isActive = showTemplateDialog,
                    onClick = { showTemplateDialog = true },
                    icon = { tint -> TemplatesIcon(size = 15.dp, tint = tint) }
                )
            }

            // Tabular zoom indicator (tap to reset to 100%)
            val zoomPct = (viewport.scale * 100f).roundToInt()
            val zoomInteraction = remember { MutableInteractionSource() }
            Text(
                text = "$zoomPct%",
                color = if (zoomPct != 100) colors.accentAmber else colors.textMuted,
                style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                modifier = Modifier
                    .padding(start = 12.dp)
                    .umbraPressScale(zoomInteraction)
                    .semantics { contentDescription = "Zoom $zoomPct percent. Tap to reset." }
                    .clickable(
                        interactionSource = zoomInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = { viewport.reset() }
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        UmbraHorizontalRule()

        // -----------------------------------------------------------------
        // 3. Adaptive Workspace: Tablet Split / Mobile Canvas + Pull-Up Drawer
        // -----------------------------------------------------------------
        val movableCanvasState = androidx.compose.runtime.rememberUpdatedState(
            Triple(workspace, graph, selectedBlockId)
        )
        val movableOverlaysState = androidx.compose.runtime.rememberUpdatedState(
            Triple(fastNumericOverrides, toolMode, telemetry)
        )
        val movableMenusState = androidx.compose.runtime.rememberUpdatedState(
            listOf(showRadialMenu, showTelemetryHud)
        )
        val movableRadialPosState = androidx.compose.runtime.rememberUpdatedState(
            radialScreenPos to radialWorldPos
        )
        val sharedCanvas = remember {
            movableContentOf {
                val (ws, gr, selId) = movableCanvasState.value
                val (fastOv, tMode, tel) = movableOverlaysState.value
                val menus = movableMenusState.value
                val (radScreen, radWorld) = movableRadialPosState.value
                WorkspaceCanvasPane(
                    modifier = Modifier.fillMaxSize(),
                    workspace = ws,
                    graph = gr,
                    viewport = viewport,
                    toolMode = tMode,
                    selectedBlockId = selId,
                    fastNumericOverrides = fastOv,
                    showRadialMenu = menus[0],
                    radialScreenPos = radScreen,
                    radialWorldPos = radWorld,
                    showTelemetryHud = menus[1],
                    telemetry = tel,
                    onSelectBlock = { selectedBlockId = it },
                    onMoveBlock = viewModel::moveBlock,
                    onStartMoveBlock = viewModel::recordMoveBlockUndo,
                    onDeleteBlock = { id ->
                        viewModel.removeBlock(id)
                        if (selectedBlockId == id) selectedBlockId = null
                    },
                    onEraseAt = viewModel::eraseAt,
                    onStrokeFinished = viewModel::commitFinishedStroke,
                    onTimedStrokeFinished = viewModel::commitFinishedTimedStroke,
                    onLongPressWorld = ::openManualAt,
                    onDoubleTapWorld = { screenPos, worldPos ->
                        radialScreenPos = screenPos
                        radialWorldPos = worldPos
                        showRadialMenu = true
                    },
                    onSelectRadialTemplate = { template, worldPos ->
                        viewModel.insertEquationTemplate(template, worldPos)
                        showRadialMenu = false
                    },
                    onDismissRadial = { showRadialMenu = false }
                )
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val isTablet = maxWidth >= 720.dp
            val drawerMax = (maxHeight * 0.58f).coerceIn(140.dp, 440.dp)
            val drawerMin = drawerMax.coerceAtMost(240.dp)

            if (isTablet) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(0.65f).fillMaxHeight()) { sharedCanvas() }
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.borderHairline)
                    )
                    Box(
                        Modifier
                            .weight(0.35f)
                            .fillMaxHeight()
                            .background(colors.bgSurface)
                    ) {
                        EngineeringWorkbenchPanel(
                            workspace = workspace,
                            graph = graph,
                            recognitionMessages = recognitionMessages,
                            selectedBlockId = selectedBlockId,
                            fastNumericOverrides = fastNumericOverrides,
                            boundValues = boundValues,
                            activeFunctionDef = activeFunctionDef,
                            derivationSteps = derivationSteps,
                            derivationError = derivationError,
                            isDerivationLoading = isDerivationLoading,
                            activeTab = activeWorkbenchTab,
                            onTabSelected = { activeWorkbenchTab = it },
                            plotSubTab = plotSubTab,
                            onPlotSubTabSelected = { plotSubTab = it },
                            onSelectBlock = {
                                selectedBlockId = it.id
                                if (it.intent is MathIntent.FunctionDef) {
                                    plotSubTab = PlotSubTab.CURVE_1D
                                    activeWorkbenchTab = WorkbenchTab.PLOT
                                }
                            },
                            onManualBlock = {
                                selectedBlockId = it.id
                                manualBlockId = it.id
                            },
                            onToggleDisplayMode = viewModel::toggleBlockDisplayMode,
                            onSetTransform = viewModel::setBlockTransform,
                            onSetSolveTarget = viewModel::setBlockSolveTarget,
                            onGroupAsSystem = viewModel::groupBlocksAsSystem,
                            onParameterScrub = viewModel::onParameterSliderScrub,
                            onParameterRelease = viewModel::onParameterSliderRelease,
                            onSelectAlternative = viewModel::selectBlockAlternative,
                            onSynthesizeMatrix = viewModel::synthesizeMatrixFromWorkspace
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { sharedCanvas() }
                    UmbraHorizontalRule()

                    // Mobile Bottom Workbench Drawer
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bgSurface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .semantics {
                                    contentDescription = if (isRibbonExpanded) "Collapse workbench" else "Expand workbench"
                                }
                                .clickable(role = Role.Button) { isRibbonExpanded = !isRibbonExpanded }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (workspace.blocks.isNotEmpty()) colors.accentGreen else colors.textMuted,
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = "WORKBENCH  /  ${activeWorkbenchTab.label.uppercase()}",
                                    color = colors.textMuted,
                                    style = UmbraTextStyles.Telemetry
                                )
                            }

                            val pillShape = RoundedCornerShape(UmbraRadii.Sm)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .height(26.dp)
                                    .background(if (isRibbonExpanded) colors.bgSurface else colors.bgActiveAmber, pillShape)
                                    .border(1.dp, if (isRibbonExpanded) colors.borderSubtle else colors.borderAmber, pillShape)
                                    .padding(horizontal = 10.dp)
                            ) {
                                val badgeTint = if (isRibbonExpanded) colors.textPrimary else colors.accentAmber
                                if (isRibbonExpanded) ChevronDownIcon(size = 10.dp, tint = badgeTint)
                                else ChevronUpIcon(size = 10.dp, tint = badgeTint)
                                Text(
                                    text = if (isRibbonExpanded) "Collapse" else "Expand",
                                    color = badgeTint,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Collapsed quick tab strip
                        AnimatedVisibility(
                            visible = !isRibbonExpanded,
                            enter = fadeIn(UmbraMotion.enterSpec(reducedMotion)) + expandVertically(UmbraMotion.enterSpec(reducedMotion)),
                            exit = fadeOut(UmbraMotion.exitSpec(reducedMotion)) + shrinkVertically(UmbraMotion.exitSpec(reducedMotion))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WorkbenchTab.values().forEach { tab ->
                                    UmbraTile(
                                        label = tab.label,
                                        isActive = activeWorkbenchTab == tab,
                                        height = 38.dp,
                                        onClick = {
                                            activeWorkbenchTab = tab
                                            isRibbonExpanded = true
                                        },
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
                        }

                        // Expanded workbench panel (height scales with viewport)
                        AnimatedVisibility(
                            visible = isRibbonExpanded,
                            enter = expandVertically(UmbraMotion.enterSpec(reducedMotion)) + fadeIn(UmbraMotion.enterSpec(reducedMotion)),
                            exit = shrinkVertically(UmbraMotion.exitSpec(reducedMotion)) + fadeOut(UmbraMotion.exitSpec(reducedMotion))
                        ) {
                            Column {
                                UmbraHorizontalRule()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = drawerMin, max = drawerMax)
                                ) {
                                    EngineeringWorkbenchPanel(
                                        workspace = workspace,
                                        graph = graph,
                                        recognitionMessages = recognitionMessages,
                                        selectedBlockId = selectedBlockId,
                                        fastNumericOverrides = fastNumericOverrides,
                                        boundValues = boundValues,
                                        activeFunctionDef = activeFunctionDef,
                                        derivationSteps = derivationSteps,
                                        derivationError = derivationError,
                                        isDerivationLoading = isDerivationLoading,
                                        activeTab = activeWorkbenchTab,
                                        onTabSelected = { activeWorkbenchTab = it },
                                        plotSubTab = plotSubTab,
                                        onPlotSubTabSelected = { plotSubTab = it },
                                        onSelectBlock = {
                                            selectedBlockId = it.id
                                            if (it.intent is MathIntent.FunctionDef) {
                                                plotSubTab = PlotSubTab.CURVE_1D
                                                activeWorkbenchTab = WorkbenchTab.PLOT
                                            }
                                        },
                                        onManualBlock = {
                                            selectedBlockId = it.id
                                            manualBlockId = it.id
                                        },
                                        onToggleDisplayMode = viewModel::toggleBlockDisplayMode,
                                        onSetTransform = viewModel::setBlockTransform,
                                        onSetSolveTarget = viewModel::setBlockSolveTarget,
                                        onGroupAsSystem = viewModel::groupBlocksAsSystem,
                                        onParameterScrub = viewModel::onParameterSliderScrub,
                                        onParameterRelease = viewModel::onParameterSliderRelease,
                                        onSelectAlternative = viewModel::selectBlockAlternative,
                                        onSynthesizeMatrix = viewModel::synthesizeMatrixFromWorkspace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // -----------------------------------------------------------------
        // 4. Conditional Diagnostic Fault Bar (only visible on active errors)
        // -----------------------------------------------------------------
        val errorSummary = listOfNotNull(warmupError, inputError)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        AnimatedVisibility(
            visible = errorSummary.isNotEmpty(),
            enter = expandVertically(UmbraMotion.enterSpec(reducedMotion)) + fadeIn(UmbraMotion.enterSpec(reducedMotion)),
            exit = shrinkVertically(UmbraMotion.exitSpec(reducedMotion)) + fadeOut(UmbraMotion.exitSpec(reducedMotion))
        ) {
            Column {
                UmbraHorizontalRule()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(colors.bgActiveDanger)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertIcon(size = 13.dp, tint = colors.accentDanger)
                    Text(
                        text = errorSummary,
                        color = colors.accentDanger,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // -----------------------------------------------------------------
    // Dialogs (all unified via UmbraAlertDialog)
    // -----------------------------------------------------------------
    if (showModelStatusDialog) {
        val modelStatus by viewModel.externalModelStatus.collectAsState()
        ModelStatusDialog(
            status = modelStatus,
            onDismiss = { showModelStatusDialog = false },
            onClearCustom = { viewModel.clearCustomHmerModel() },
            onImportCustom = { mUri, vUri -> viewModel.importCustomHmerModel(mUri, vUri) }
        )
    }

    if (showNewPageDialog) {
        UmbraAlertDialog(
            onDismissRequest = { showNewPageDialog = false },
            taxonomy = "NOTEBOOK  /  CREATE",
            title = "Create New Page",
            confirmButton = {
                UmbraActionButton(
                    label = "Create",
                    variant = UmbraButtonVariant.PRIMARY,
                    onClick = {
                        viewModel.createNewPage(newPageTitle)
                        selectedBlockId = null
                        showNewPageDialog = false
                    }
                )
            },
            dismissButton = {
                UmbraActionButton(label = "Cancel", onClick = { showNewPageDialog = false })
            }
        ) {
            OutlinedTextField(
                value = newPageTitle,
                onValueChange = { newPageTitle = it },
                label = { Text("Page Title") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showRenameDialog) {
        UmbraAlertDialog(
            onDismissRequest = { showRenameDialog = false },
            taxonomy = "NOTEBOOK  /  RENAME",
            title = "Rename Current Page",
            confirmButton = {
                UmbraActionButton(
                    label = "Rename",
                    variant = UmbraButtonVariant.PRIMARY,
                    onClick = {
                        viewModel.renameCurrentPage(renameTitle)
                        showRenameDialog = false
                    }
                )
            },
            dismissButton = {
                UmbraActionButton(label = "Cancel", onClick = { showRenameDialog = false })
            }
        ) {
            OutlinedTextField(
                value = renameTitle,
                onValueChange = { renameTitle = it },
                label = { Text("Page Title") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    manualBlock?.let { block ->
        ManualLatexDialog(
            block = block,
            onDismiss = { manualBlockId = null },
            onSubmit = { manualLatex ->
                val accepted = viewModel.injectManualLatex(block.ticket, manualLatex)
                if (accepted) manualBlockId = null
                accepted
            }
        )
    }

    if (showCalibrationDialog) {
        val customPrototypes by viewModel.customPrototypes.collectAsState()
        HandwritingCalibrationDialog(
            onDismiss = { showCalibrationDialog = false },
            onSavePrototype = { label, latex, strokes ->
                viewModel.addCustomPrototype(label, latex, strokes)
                Toast.makeText(context, "Calibrated prototype '$label' saved offline", Toast.LENGTH_SHORT).show()
            },
            customPrototypes = customPrototypes,
            onDeletePrototype = { proto ->
                viewModel.removeCustomPrototype(proto)
            }
        )
    }

    if (showTemplateDialog) {
        UmbraAlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            taxonomy = "WORKSPACE  /  STARTERS",
            title = "Offline Starter Templates",
            confirmButton = {
                UmbraActionButton(label = "Close", onClick = { showTemplateDialog = false })
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.axioloom.app.domain.templates.WorkspaceTemplates.ALL_TEMPLATES.forEach { tmpl ->
                    val shape = RoundedCornerShape(UmbraRadii.Sm)
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .umbraPressScale(interaction)
                            .background(colors.bgSurface, shape)
                            .border(1.dp, colors.borderSubtle, shape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button
                            ) {
                                viewModel.loadTemplate(tmpl)
                                selectedBlockId = null
                                showTemplateDialog = false
                                Toast.makeText(context, "Loaded template: ${tmpl.title}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = tmpl.title,
                            color = colors.accentAmber,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = tmpl.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceCanvasPane(
    modifier: Modifier,
    workspace: InkWorkspaceState,
    graph: ReactiveGraphSnapshot,
    viewport: ViewportState,
    toolMode: CanvasToolMode,
    selectedBlockId: UUID?,
    fastNumericOverrides: Map<UUID, FastNumericResult>,
    showRadialMenu: Boolean,
    radialScreenPos: Offset,
    radialWorldPos: Offset,
    showTelemetryHud: Boolean,
    telemetry: SubsystemTelemetry,
    onSelectBlock: (UUID?) -> Unit,
    onMoveBlock: (UUID, Offset) -> Unit,
    onStartMoveBlock: () -> Unit,
    onDeleteBlock: (UUID) -> Unit,
    onEraseAt: (Offset, Float) -> Unit,
    onStrokeFinished: (androidx.ink.strokes.Stroke) -> Unit,
    onTimedStrokeFinished: (com.axioloom.app.domain.model.TimedStroke) -> Unit,
    onLongPressWorld: (Offset) -> Unit,
    onDoubleTapWorld: (Offset, Offset) -> Unit,
    onSelectRadialTemplate: (String, Offset) -> Unit,
    onDismissRadial: () -> Unit
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()

    Box(modifier = modifier) {
        DryInkCanvas(
            workspace = workspace,
            graph = graph,
            viewport = viewport,
            selectedBlockId = selectedBlockId,
            fastNumericOverrides = fastNumericOverrides
        )
        WetInkOverlay(
            viewport = viewport,
            toolMode = toolMode,
            blocks = workspace.blocks,
            selectedBlockId = selectedBlockId,
            onSelectBlock = onSelectBlock,
            onMoveBlock = onMoveBlock,
            onStartMoveBlock = onStartMoveBlock,
            onDeleteBlock = onDeleteBlock,
            onEraseAt = onEraseAt,
            onStrokeFinished = onStrokeFinished,
            onTimedStrokeFinished = onTimedStrokeFinished,
            onLongPressWorld = onLongPressWorld,
            onDoubleTapWorld = onDoubleTapWorld,
            inkColorInt = colors.inkPrimary.toArgb(),
            hoverColorInt = colors.accentAmber.toArgb(),
            eraserColorInt = colors.accentDanger.toArgb()
        )

        // Subtle viewport registration brackets
        UmbraRegistrationBrackets(
            armLength = 10.dp,
            color = colors.gridCrosshair.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxSize().padding(6.dp)
        )

        // Architectural empty-state guidance when canvas has no strokes
        AnimatedVisibility(
            visible = workspace.blocks.isEmpty(),
            enter = fadeIn(UmbraMotion.enterSpec(reducedMotion)),
            exit = fadeOut(UmbraMotion.exitSpec(reducedMotion)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            UmbraEmptyState(
                primaryMessage = "Write an equation, integral, or ODE on the canvas",
                secondaryMessage = "Double-tap for symbol templates  ·  Long-press a block to edit LaTeX"
            )
        }

        if (showRadialMenu) {
            RadialSymbolMenu(
                screenCenter = radialScreenPos,
                worldCenter = radialWorldPos,
                onSelectTemplate = onSelectRadialTemplate,
                onDismiss = onDismissRadial
            )
        }

        if (showTelemetryHud) {
            PerformanceOverlayBadge(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                telemetry = telemetry
            )
        }
    }
}

