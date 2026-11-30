package com.uc.caffeine.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import com.uc.caffeine.ui.components.segmentedListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uc.caffeine.LocalAppScaffoldPadding
import com.uc.caffeine.R
import com.uc.caffeine.data.ImportMode
import com.uc.caffeine.data.BackupFormat
import com.uc.caffeine.data.BACKUP_FOLDER_PERMISSION_FLAGS
import com.uc.caffeine.data.DailyBackupProblem
import com.uc.caffeine.data.DailyBackupStatus
import androidx.compose.runtime.saveable.rememberSaveable
import com.uc.caffeine.ui.components.SettingsActionRow
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.SettingsSwitchRow
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults
import com.uc.caffeine.ui.viewmodel.CaffeineViewModel
import com.uc.caffeine.ui.viewmodel.MyDataUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MyDataSettingsScreen(
    onBack: () -> Unit,
    viewModel: CaffeineViewModel = viewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val myDataState by viewModel.myDataState.collectAsStateWithLifecycle()
    val dailyBackupStatus by viewModel.dailyBackupStatus.collectAsStateWithLifecycle()
    val pendingImportJson by viewModel.pendingImportJson.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val unknownErrorText = stringResource(R.string.my_data_export_error_unknown)
    val exportFailedTemplate = stringResource(R.string.my_data_export_failed, "%1\$s")
    val tooLargeText = stringResource(R.string.my_data_import_too_large)
    val couldNotReadFileText = stringResource(R.string.my_data_import_could_not_read)

    LaunchedEffect(myDataState) {
        when (val state = myDataState) {
            is MyDataUiState.Success -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.clearMyDataState()
            }
            is MyDataUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.clearMyDataState()
            }
            else -> Unit
        }
    }

    var exporting by remember { mutableStateOf(false) }
    var exportVersion by rememberSaveable { mutableStateOf(1) }
    var importVersion by rememberSaveable { mutableStateOf(1) }
    val wrongFormatText = stringResource(R.string.model_backup_wrong_format)
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let(viewModel::changeDailyBackupFolder)
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val format = if (exportVersion == 2) BackupFormat.TRAINED_MODEL else BackupFormat.LEGACY
            exporting = true
            coroutineScope.launch {
                try {
                    val json = viewModel.createBackupJson(format)
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                    viewModel.onExportSuccess()
                } catch (e: Exception) {
                    viewModel.onExportError(exportFailedTemplate.format(e.message ?: unknownErrorText))
                } finally { exporting = false }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                        com.uc.caffeine.util.readBackupJson(stream)
                    }
                    if (json != null) {
                        withContext(Dispatchers.Main) {
                            if (org.json.JSONObject(json).optInt("version") == importVersion) {
                                viewModel.prepareBackupImport(json)
                            } else viewModel.onExportError(wrongFormatText)
                        }
                    } else {
                        withContext(Dispatchers.Main) { viewModel.onExportError(couldNotReadFileText) }
                    }
                } catch (e: com.uc.caffeine.util.BackupTooLargeException) {
                    withContext(Dispatchers.Main) { viewModel.onExportError(tooLargeText) }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        viewModel.onExportError(couldNotReadFileText)
                    }
                }
            }
        }
    }

    if (pendingImportJson != null) {
        ImportModeDialog(
            onMerge = {
                viewModel.importPendingBackup(ImportMode.MERGE)
            },
            onReplace = {
                viewModel.importPendingBackup(ImportMode.REPLACE)
            },
            onDismiss = viewModel::dismissBackupImport,
        )
    }

    val appPadding = LocalAppScaffoldPadding.current
    Box(modifier = Modifier.fillMaxSize()) {
        MyDataSettingsContent(
            isWorking = exporting || myDataState is MyDataUiState.Working,
            dailyBackupStatus = dailyBackupStatus,
            onDailyBackupChanged = viewModel::updateDailyBackupEnabled,
            onChooseFolder = {
                folderLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(
                        BACKUP_FOLDER_PERMISSION_FLAGS or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                    )
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    dailyBackupStatus.folder?.let {
                        putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(it.uri))
                    }
                })
            },
            onUseDefaultFolder = { viewModel.changeDailyBackupFolder(null) },
            onExportClick = { format ->
                haptics.toggle()
                exportVersion = format.version
                val date = LocalDate.now()
                val suffix = if (format == BackupFormat.TRAINED_MODEL) "model_v2" else "legacy_v1"
                exportLauncher.launch("caffeine_backup_${suffix}_$date.json")
            },
            onImportClick = { format ->
                haptics.toggle()
                importVersion = format.version
                importLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onBack = onBack,
            cloudBackup = {
                viewModel.distributionServices.distributionUi.CloudBackupSettings(onRestore = viewModel::prepareBackupImport)
            },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = appPadding.calculateBottomPadding() + 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MyDataSettingsContent(
    isWorking: Boolean,
    dailyBackupStatus: DailyBackupStatus,
    onDailyBackupChanged: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onUseDefaultFolder: () -> Unit,
    onExportClick: (BackupFormat) -> Unit,
    onImportClick: (BackupFormat) -> Unit,
    onBack: () -> Unit,
    cloudBackup: @Composable () -> Unit = {},
) {
    SettingsPageScaffold(
        title = stringResource(R.string.settings_my_data_title),
        showBackButton = true,
        onBack = onBack,
    ) { bottomPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            BackupSection(R.string.model_backup_legacy_section) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsActionRow(
                        icon = Icons.Rounded.FileUpload,
                        title = stringResource(R.string.model_backup_legacy_export),
                        summary = stringResource(R.string.my_data_export_description),
                        onClick = { onExportClick(BackupFormat.LEGACY) },
                        enabled = !isWorking,
                        index = 0,
                        count = 2,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FileDownload,
                        title = stringResource(R.string.model_backup_legacy_import),
                        summary = stringResource(R.string.my_data_import_description),
                        onClick = { onImportClick(BackupFormat.LEGACY) },
                        enabled = !isWorking,
                        index = 1,
                        count = 2,
                    )
                }
                cloudBackup()
            }

            BackupSection(R.string.model_backup_section) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsActionRow(
                        icon = Icons.Rounded.FileUpload,
                        title = stringResource(R.string.model_backup_export),
                        summary = stringResource(R.string.model_backup_export_description),
                        onClick = { onExportClick(BackupFormat.TRAINED_MODEL) },
                        enabled = !isWorking,
                        index = 0,
                        count = 2,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FileDownload,
                        title = stringResource(R.string.model_backup_import),
                        summary = stringResource(R.string.model_backup_import_description),
                        onClick = { onImportClick(BackupFormat.TRAINED_MODEL) },
                        enabled = !isWorking,
                        index = 1,
                        count = 2,
                    )
                }
                val folder = dailyBackupStatus.folder
                val rowCount = if (folder == null) 2 else 3
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.daily_local_backup_title),
                        summary = stringResource(R.string.daily_local_backup_summary),
                        checked = dailyBackupStatus.enabled,
                        onCheckedChange = onDailyBackupChanged,
                        index = 0,
                        count = rowCount,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.daily_local_backup_folder),
                        summary = folder?.name ?: stringResource(R.string.daily_local_backup_default_folder),
                        onClick = onChooseFolder,
                        index = 1,
                        count = rowCount,
                    )
                    if (folder != null) {
                        SettingsActionRow(
                            icon = Icons.Rounded.Restore,
                            title = stringResource(R.string.daily_local_backup_use_default),
                            onClick = onUseDefaultFolder,
                            index = 2,
                            count = rowCount,
                        )
                    }
                }
                dailyBackupStatus.problem?.let { problem ->
                    Text(
                        text = stringResource(
                            when (problem) {
                                DailyBackupProblem.TOO_LARGE -> R.string.daily_local_backup_too_large
                                DailyBackupProblem.STORAGE -> R.string.daily_local_backup_storage_error
                                DailyBackupProblem.FOLDER -> R.string.daily_local_backup_selected_folder_error
                            },
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (isWorking) {
                LoadingIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BackupSection(title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(title),
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        content()
    }
}

@Composable
private fun ImportModeDialog(
    onMerge: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.my_data_import_title)) },
        text = {
            Text(stringResource(R.string.my_data_import_dialog_text))
        },
        confirmButton = {
            TextButton(onClick = onMerge) { Text(stringResource(R.string.my_data_import_merge)) }
        },
        dismissButton = {
            TextButton(onClick = onReplace) { Text(stringResource(R.string.my_data_import_replace)) }
        },
    )
}
