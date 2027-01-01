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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.axioloom.app.ui.renderer.LatexCanvasRenderer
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
internal fun ManualLatexDialog(
    block: EquationBlock,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Boolean
) {
    val colors = UmbraTheme.colors
    var field by remember(block.id, block.revision) {
        val initial = block.recognizedLatex.orEmpty()
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    var error by remember(block.id, block.revision) { mutableStateOf<String?>(null) }

    val quickSnippets = remember {
        listOf(
            "\\frac{}{}" to "frac",
            "\\sqrt{}" to "sqrt",
            "\\int_{}^{} \\, dx" to "int",
            "\\frac{dy}{dx}" to "dy/dx",
            "y'" to "y'",
            "y''" to "y''",
            "\\mathcal{L}\\{ \\}" to "L{}",
            "\\mathcal{L}^{-1}\\{ \\}" to "L⁻¹{}",
            "e^{}" to "e^",
            "\\sin()" to "sin",
            "\\cos()" to "cos",
            "\\pi" to "π",
            "\\infty" to "∞",
            ", y(0) = 1" to "y(0)=1",
            ", y'(0) = 0" to "y'(0)=0",
            "\\begin{pmatrix}  &  \\\\  &  \\end{pmatrix}" to "2×2"
        )
    }

    fun insertSnippet(snippet: String) {
        val text = field.text
        val selStart = field.selection.min.coerceIn(0, text.length)
        val selEnd = field.selection.max.coerceIn(0, text.length)
        val updated = text.substring(0, selStart) + snippet + text.substring(selEnd)
        val braceIdx = snippet.indexOf("{}")
        val parenIdx = snippet.indexOf("()")
        val cursorOffset = when {
            braceIdx >= 0 -> braceIdx + 1
            parenIdx >= 0 -> parenIdx + 1
            else -> snippet.length
        }
        field = TextFieldValue(updated, TextRange(selStart + cursorOffset))
        error = null
    }

    UmbraAlertDialog(
        onDismissRequest = onDismiss,
        taxonomy = "BLOCK  /  ${block.id.toString().take(8).uppercase()}  ·  REV ${block.revision}",
        title = "Edit LaTeX Expression",
        confirmButton = {
            UmbraActionButton(
                label = "Apply",
                variant = UmbraButtonVariant.PRIMARY,
                onClick = {
                    val latex = field.text
                    if (latex.isBlank()) {
                        error = "LaTeX cannot be empty"
                    } else if (latex.length > 4096) {
                        error = "LaTeX exceeds 4096 character limit"
                    } else if ('\u0000' in latex) {
                        error = "LaTeX contains invalid null character"
                    } else {
                        try {
                            val accepted = onSubmit(latex)
                            if (!accepted) error = "Rejected: block revision changed"
                        } catch (e: IllegalArgumentException) {
                            error = e.message ?: "Invalid LaTeX input"
                        }
                    }
                }
            )
        },
        dismissButton = {
            UmbraActionButton(label = "Cancel", onClick = onDismiss)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (field.text.isNotBlank()) {
                val previewRenderer = remember { LatexCanvasRenderer(cacheEntries = 16) }
                DisposableEffect(previewRenderer) {
                    onDispose { previewRenderer.clear() }
                }
                val previewArgb = colors.textPrimary.toArgb()
                val previewShape = RoundedCornerShape(UmbraRadii.Xs)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 92.dp)
                        .clip(previewShape)
                        .background(colors.bgRecessed, previewShape)
                        .border(1.dp, colors.borderHairline, previewShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                        drawIntoCanvas { canvas ->
                            previewRenderer.drawAt(
                                canvas = canvas.nativeCanvas,
                                latex = field.text,
                                left = 0f,
                                centerY = size.height / 2f,
                                targetHeight = 20.dp.toPx(),
                                color = previewArgb
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = field,
                onValueChange = { field = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("LaTeX") },
                placeholder = { Text("\\frac{x^2}{2} = 4") },
                supportingText = {
                    Text(
                        "Direct LaTeX override (bypasses HMER model).",
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                textStyle = UmbraTextStyles.Readout,
                minLines = 2,
                maxLines = 4,
                colors = umbraFieldColors()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickSnippets.forEach { (snippet, label) ->
                    UmbraChip(
                        label = label,
                        isSelected = false,
                        mono = true,
                        onClick = { insertSnippet(snippet) }
                    )
                }
            }
            error?.let {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    AlertIcon(size = 12.dp, tint = colors.accentDanger)
                    Text(it, color = colors.accentDanger, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun umbraFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = UmbraTheme.colors.borderAmber,
    unfocusedBorderColor = UmbraTheme.colors.borderSubtle,
    focusedTextColor = UmbraTheme.colors.textPrimary,
    unfocusedTextColor = UmbraTheme.colors.textPrimary,
    focusedLabelColor = UmbraTheme.colors.accentAmber,
    unfocusedLabelColor = UmbraTheme.colors.textMuted,
    cursorColor = UmbraTheme.colors.accentAmber,
    focusedContainerColor = UmbraTheme.colors.bgRecessed,
    unfocusedContainerColor = UmbraTheme.colors.bgRecessed
)

internal fun statusLabel(status: BlockStatus): String = when (status) {
    is BlockStatus.Dirty -> "processing"
    is BlockStatus.Ready -> "ready"
    is BlockStatus.Error -> "error"
}

@Composable
internal fun ModelStatusDialog(
    status: ExternalModelStatus,
    onDismiss: () -> Unit,
    onClearCustom: () -> Unit,
    onImportCustom: (modelUri: android.net.Uri, vocabUri: android.net.Uri) -> Unit = { _, _ -> }
) {
    val colors = UmbraTheme.colors
    var selectedModelUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var selectedVocabUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedModelUri = uri
            selectedVocabUri?.let { vUri -> onImportCustom(uri, vUri) }
        }
    }

    val vocabPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedVocabUri = uri
            selectedModelUri?.let { mUri -> onImportCustom(mUri, uri) }
        }
    }

    UmbraAlertDialog(
        onDismissRequest = onDismiss,
        taxonomy = "HMER  /  ENGINE CONFIG",
        title = "Model Configuration",
        confirmButton = {
            UmbraActionButton(label = "Close", onClick = onDismiss)
        },
        dismissButton = if (status.hasCustomModel) {
            {
                UmbraActionButton(
                    label = "Revert to Bundled",
                    variant = UmbraButtonVariant.DANGER,
                    onClick = { onClearCustom(); onDismiss() }
                )
            }
        } else null
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(if (status.hasCustomModel) colors.accentGreen else colors.accentAmber, CircleShape)
                )
                Text(
                    text = status.activeSource.name,
                    color = colors.textPrimary,
                    style = UmbraTextStyles.Readout.copy(fontWeight = FontWeight.Medium)
                )
            }

            if (status.hasCustomModel) {
                Text(
                    text = "Custom Model: ${status.customModelPath ?: "Loaded"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Text(
                    text = "Vocabulary Tokens: ${status.customVocabCount}",
                    style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                    color = colors.textMuted
                )
            } else {
                Text(
                    text = "Using bundled APK assets (hmer/hmer_vocab.txt) with Elastic DTW fallback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            UmbraHorizontalRule()

            Text(
                text = "IMPORT CUSTOM OFFLINE MODEL",
                style = UmbraTextStyles.Telemetry,
                color = colors.textMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UmbraActionButton(
                    label = if (selectedModelUri != null) "Model Ready" else "Pick .onnx",
                    variant = if (selectedModelUri != null) UmbraButtonVariant.PRIMARY else UmbraButtonVariant.NEUTRAL,
                    onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                )
                UmbraActionButton(
                    label = if (selectedVocabUri != null) "Vocab Ready" else "Pick vocab.txt",
                    variant = if (selectedVocabUri != null) UmbraButtonVariant.PRIMARY else UmbraButtonVariant.NEUTRAL,
                    onClick = { vocabPickerLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun HandwritingCalibrationDialog(
    onDismiss: () -> Unit,
    onSavePrototype: (label: String, latex: String, strokes: List<List<Offset>>) -> Unit,
    customPrototypes: List<SymbolPrototype> = emptyList(),
    onDeletePrototype: (SymbolPrototype) -> Unit = {}
) {
    val colors = UmbraTheme.colors
    var symbolLabel by remember { mutableStateOf("x") }
    var symbolLatex by remember { mutableStateOf("x") }
    val currentStrokes = remember { mutableStateListOf<List<Offset>>() }
    val activeStroke = remember { mutableStateListOf<Offset>() }

    val fieldColors = umbraFieldColors()

    UmbraAlertDialog(
        onDismissRequest = onDismiss,
        taxonomy = "HMER  /  DTW CALIBRATION",
        title = "Calibrate Symbol",
        confirmButton = {
            UmbraActionButton(
                label = "Save Prototype",
                variant = UmbraButtonVariant.PRIMARY,
                enabled = currentStrokes.isNotEmpty() && symbolLabel.isNotBlank() && symbolLatex.isNotBlank(),
                onClick = {
                    if (currentStrokes.isNotEmpty() && symbolLabel.isNotBlank() && symbolLatex.isNotBlank()) {
                        onSavePrototype(symbolLabel.trim(), symbolLatex.trim(), currentStrokes.toList())
                        onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            UmbraActionButton(label = "Cancel", onClick = onDismiss)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Draw a canonical exemplar. Stored offline in user_symbol_prototypes.json.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (customPrototypes.isNotEmpty()) {
                Text(
                    text = "SAVED  /  ${customPrototypes.size}",
                    style = UmbraTextStyles.Telemetry,
                    color = colors.textMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    customPrototypes.forEach { proto ->
                        val chipShape = RoundedCornerShape(UmbraRadii.Sm)
                        Row(
                            modifier = Modifier
                                .background(colors.bgSurface, chipShape)
                                .border(1.dp, colors.borderSubtle, chipShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(proto.label, style = UmbraTextStyles.Readout.copy(fontSize = 11.sp), color = colors.textPrimary)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .semantics { contentDescription = "Delete prototype ${proto.label}" }
                                    .clickable(role = Role.Button) { onDeletePrototype(proto) },
                                contentAlignment = Alignment.Center
                            ) {
                                CloseIcon(size = 10.dp, tint = colors.accentDanger)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = symbolLabel,
                    onValueChange = {
                        val prevLabel = symbolLabel
                        symbolLabel = it
                        if (symbolLatex == prevLabel) symbolLatex = it
                    },
                    label = { Text("Label") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = symbolLatex,
                    onValueChange = { symbolLatex = it },
                    label = { Text("LaTeX") },
                    singleLine = true,
                    textStyle = UmbraTextStyles.Readout,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            val canvasShape = RoundedCornerShape(UmbraRadii.Xs)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(colors.bgRecessed, canvasShape)
                    .border(1.dp, colors.borderSubtle, canvasShape)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                activeStroke.clear()
                                activeStroke.add(down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    if (change.position != activeStroke.lastOrNull()) {
                                        activeStroke.add(change.position)
                                    }
                                    change.consume()
                                }
                                if (activeStroke.isNotEmpty()) {
                                    currentStrokes.add(activeStroke.toList())
                                    activeStroke.clear()
                                }
                            }
                        }
                ) {
                    for (stroke in currentStrokes) {
                        if (stroke.size == 1) {
                            drawCircle(colors.accentAmber, radius = 2.5f, center = stroke[0])
                        } else if (stroke.size >= 2) {
                            for (i in 1 until stroke.size) {
                                drawLine(
                                    color = colors.accentAmber,
                                    start = stroke[i - 1],
                                    end = stroke[i],
                                    strokeWidth = 5f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                    if (activeStroke.size == 1) {
                        drawCircle(colors.accentAmberDim, radius = 2.5f, center = activeStroke[0])
                    } else if (activeStroke.size >= 2) {
                        for (i in 1 until activeStroke.size) {
                            drawLine(
                                color = colors.accentAmberDim,
                                start = activeStroke[i - 1],
                                end = activeStroke[i],
                                strokeWidth = 5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
                UmbraRegistrationBrackets(color = colors.gridCrosshair, modifier = Modifier.fillMaxSize())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${currentStrokes.size} stroke(s)",
                    style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                    color = colors.textMuted
                )
                UmbraActionButton(
                    label = "Clear",
                    variant = UmbraButtonVariant.DANGER,
                    enabled = currentStrokes.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    onClick = { currentStrokes.clear(); activeStroke.clear() },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
    }
}
