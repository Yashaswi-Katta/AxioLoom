package com.axioloom.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner as ComposeLifecycleOwner
import com.axioloom.app.ui.AxioLoomViewModel
import com.axioloom.app.ui.canvas.MathWorkspaceScreen
import com.axioloom.app.ui.theme.AlertIcon
import com.axioloom.app.ui.theme.AxioLoomTheme
import com.axioloom.app.ui.theme.UmbraActionButton
import com.axioloom.app.ui.theme.UmbraButtonVariant
import com.axioloom.app.ui.theme.UmbraHorizontalRule
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraRegistrationBrackets
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import java.io.File

/** Offline-first launcher for the AxioLoom workspace with fault-tolerant startup & diagnostics. */
class MainActivity : ComponentActivity() {
    private var axioLoomViewModel: AxioLoomViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching {
            @Suppress("DEPRECATION")
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        val uiPrefs = getSharedPreferences("axioloom_ui", Context.MODE_PRIVATE)
        var startupError: String? = null
        val savedCrash = AxioLoomApp.getSavedCrash(this)

        fun createViewModel(): AxioLoomViewModel? = runCatching {
            ViewModelProvider(this)[AxioLoomViewModel::class.java].also { axioLoomViewModel = it }
        }.getOrElse { error ->
            val trace = buildString {
                appendLine("ViewModel initialization error: ${error::class.java.name}: ${error.message}")
                for (el in error.stackTrace.take(25)) appendLine("  at $el")
            }
            startupError = trace
            Log.e("MainActivity", "Failed to initialize AxioLoomViewModel", error)
            null
        }

        if (savedCrash == null) {
            createViewModel()
        }

        setContent {
            var isDarkTheme by remember { mutableStateOf(uiPrefs.getBoolean("dark_theme", true)) }
            val toggleTheme = {
                val next = !isDarkTheme
                isDarkTheme = next
                uiPrefs.edit().putBoolean("dark_theme", next).apply()
            }

            CompositionLocalProvider(
                ComposeLifecycleOwner provides this
            ) {
                AxioLoomTheme(darkTheme = isDarkTheme) {
                    val colors = UmbraTheme.colors
                    SideEffect {
                        val topArgb = colors.bgSurface.toArgb()
                        val botArgb = colors.bgCanvas.toArgb()
                        enableEdgeToEdge(
                            statusBarStyle = if (isDarkTheme) {
                                SystemBarStyle.dark(topArgb)
                            } else {
                                SystemBarStyle.light(topArgb, topArgb)
                            },
                            navigationBarStyle = if (isDarkTheme) {
                                SystemBarStyle.dark(botArgb)
                            } else {
                                SystemBarStyle.light(botArgb, botArgb)
                            }
                        )
                    }

                    val context = LocalContext.current
                    var diagnosticError by remember {
                        mutableStateOf(savedCrash ?: startupError)
                    }
                    var activeVm by remember { mutableStateOf(axioLoomViewModel) }

                    val resetAllData = {
                        Thread {
                            runCatching {
                                context.getSharedPreferences("axioloom_crash_log", Context.MODE_PRIVATE)
                                    .edit().clear().commit()
                                File(context.filesDir, "notebooks").deleteRecursively()
                                File(context.filesDir, "workspace_v1.json").delete()
                                AxioLoomApp.clearSavedCrash(context)
                            }
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) recreate()
                            }
                        }.start()
                        Unit
                    }

                    if (diagnosticError != null) {
                        DiagnosticsScreen(
                            errorText = diagnosticError!!,
                            abortedStage = AxioLoomApp.previousLaunchAbortedStage,
                            onDismiss = {
                                Thread { AxioLoomApp.clearSavedCrash(context.applicationContext) }.start()
                                diagnosticError = null
                                if (activeVm == null) {
                                    activeVm = createViewModel()
                                    if (activeVm == null && startupError != null) {
                                        diagnosticError = startupError
                                    }
                                }
                            },
                            onResetData = resetAllData
                        )
                    } else if (activeVm != null) {
                        MathWorkspaceScreen(
                            viewModel = activeVm!!,
                            onToggleTheme = toggleTheme
                        )
                    } else {
                        DiagnosticsScreen(
                            errorText = startupError ?: "Could not initialize AxioLoom workspace.",
                            abortedStage = AxioLoomApp.previousLaunchAbortedStage,
                            onDismiss = { if (!isFinishing && !isDestroyed) recreate() },
                            onResetData = resetAllData
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsScreen(
    errorText: String,
    abortedStage: String? = null,
    onDismiss: () -> Unit,
    onResetData: () -> Unit
) {
    val context = LocalContext.current
    val colors = UmbraTheme.colors
    var copied by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.bgCanvas
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Architectural header band
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSurface)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertIcon(size = 14.dp, tint = colors.accentDanger)
                    Text(
                        text = "SYSTEM  /  RECOVERY DIAGNOSTICS",
                        color = colors.accentDanger,
                        style = UmbraTextStyles.Taxonomy
                    )
                }
                Text(
                    text = "Startup Fault Detected",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            UmbraHorizontalRule()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "A startup error or previous crash was caught. Review the trace below, copy it for inspection, or reset local notebook data.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                if (!abortedStage.isNullOrBlank()) {
                    Text(
                        text = "LAST STAGE BEFORE ABORT: $abortedStage",
                        color = colors.accentAmber,
                        style = UmbraTextStyles.Telemetry
                    )
                }

                val wellShape = RoundedCornerShape(UmbraRadii.Md)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 360.dp)
                        .background(colors.bgRecessed, wellShape)
                        .border(1.dp, colors.borderSubtle, wellShape)
                ) {
                    UmbraRegistrationBrackets(
                        color = colors.gridCrosshair,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = errorText,
                            color = colors.textSecondary,
                            style = UmbraTextStyles.Readout
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UmbraActionButton(
                        label = if (copied) "Copied" else "Copy Trace",
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = ClipData.newPlainText("AxioLoom Crash Log", errorText)
                            clipboard?.setPrimaryClip(clip)
                            copied = true
                        },
                        modifier = Modifier.weight(1f).height(44.dp)
                    )
                    UmbraActionButton(
                        label = "Reset Local Data",
                        onClick = onResetData,
                        variant = UmbraButtonVariant.DANGER,
                        modifier = Modifier.weight(1f).height(44.dp)
                    )
                }

                Spacer(Modifier.height(4.dp))

                UmbraActionButton(
                    label = "Continue to Workspace",
                    onClick = onDismiss,
                    variant = UmbraButtonVariant.PRIMARY,
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                )
            }
        }
    }
}
