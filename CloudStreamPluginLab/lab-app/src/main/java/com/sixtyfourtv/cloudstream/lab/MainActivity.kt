package com.sixtyfourtv.cloudstream.lab

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Standalone installable **Oscar TV Lab** app (`com.sixtyfourtv.cloudstream.lab`).
 * Completely isolated from 64 TV: ZERO secrets, ZERO Room DB, ZERO Supabase credentials.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OscarLabTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = LabColors.Obsidian
                    ) {
                        OscarLabScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun OscarLabScreen(
    vm: OscarLabViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var retryNonce by remember { mutableIntStateOf(0) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            vm.onFilePicked(uri)
        }
    }

    if (state.showUnsignedConfirmDialog) {
        state.pluginInfo?.let { info ->
            UnsignedConfirmDialog(
                info = info,
                onConfirm = vm::onConfirmUnsignedLoad,
                onDismiss = vm::onDismissUnsignedDialog
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LabHeader()

            SecurityWarningCard()

            PluginControlCard(
                state = state,
                onPickFile = { picker.launch(arrayOf("*/*")) },
                onLoadPlugin = vm::onRequestLoadPlugin,
                onUnloadPlugin = vm::onUnloadPlugin
            )

            PlayerSectionCard(
                playerState = state.playerState,
                retryNonce = retryNonce,
                onStateChanged = vm::onPlayerStateChanged,
                onRetry = { retryNonce += 1 },
                onStop = vm::onStopPlayer
            )

            CategoriesAndChannelsCard(
                state = state,
                onExtractCategories = vm::onExtractCategories,
                onSelectCategory = vm::onSelectCategory,
                onSelectChannel = vm::onSelectChannel,
                onPlaySelectedChannel = vm::onPlaySelectedChannel,
                onSelectEpisode = vm::onSelectEpisode,
                onSelectLink = vm::onSelectStreamLink,
                onShowMoreItems = vm::onShowMoreItems,
                onShowAllItems = vm::onShowAllItems
            )

            DiagnosticLogCard(
                logs = state.logs,
                onCopy = {
                    val text = vm.exportLogsText()
                    if (text.isNotBlank()) {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, "تم نسخ سجل التشخيص", Toast.LENGTH_SHORT).show()
                    }
                },
                onClear = vm::onClearLogs
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}
