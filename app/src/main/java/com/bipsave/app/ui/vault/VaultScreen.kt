package com.bipsave.app.ui.vault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.vault.VaultAutoLockOptions
import com.bipsave.app.domain.vault.VaultItem
import com.bipsave.app.domain.vault.VaultMediaCategory
import com.bipsave.app.domain.vault.VaultPasswordPolicy
import com.bipsave.app.domain.vault.VaultPasswordStrength
import com.bipsave.app.vault.VaultAuthState
import java.util.Locale

/**
 * Encrypted Private Vault screen (Phase 8).
 * Enforces `WindowManager.LayoutParams.FLAG_SECURE` for the entire time this destination is active,
 * covering setup, unlock, item list, Trash, settings dialogs, and media preview.
 */
@Composable
fun VaultScreen(
  viewModel: VaultViewModel,
  onNavigateBack: () -> Unit,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  // Enforce FLAG_SECURE strictly while any Vault UI is mounted.
  DisposableEffect(activity) {
    val window = activity?.window
    val hadSecure =
      if (window != null) {
        (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
      } else {
        false
      }
    window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    onDispose {
      if (!hadSecure) {
        window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
      }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.feedback.collect { feedback ->
      snackbarHostState.showSnackbar(feedback.message)
    }
  }

  var pendingRestoreItem by remember { mutableStateOf<VaultItem?>(null) }
  var showAddChooser by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var itemPendingPermanentDelete by remember { mutableStateOf<VaultItem?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.importUris(context.contentResolver, uris)
      }
    }

  val documentPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.importUris(context.contentResolver, uris)
      }
    }

  val createRestoreDocLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
      val target = pendingRestoreItem
      pendingRestoreItem = null
      if (uri != null && target != null) {
        viewModel.restoreToSafDestination(context.contentResolver, target, uri)
      }
    }

  // Handle Back cleanly: close preview -> leave Vault (auto-locking).
  BackHandler {
    if (uiState.previewItem != null) {
      viewModel.closePreview()
    } else {
      viewModel.lockNow()
      onNavigateBack()
    }
  }

  val previewItem = uiState.previewItem
  if (previewItem != null && uiState.authState is VaultAuthState.Unlocked) {
    VaultPreviewScreen(
      item = previewItem,
      repository = viewModel.repository(),
      onClose = viewModel::closePreview,
      onLockNow = {
        viewModel.lockNow()
      },
      onRestoreToDevice = { item ->
        pendingRestoreItem = item
        createRestoreDocLauncher.launch(item.originalFileName)
      },
      onMoveToTrash = { item ->
        if (item.deletedAt != null) {
          viewModel.restoreFromTrash(item)
          viewModel.closePreview()
        } else {
          viewModel.moveToTrash(item)
        }
      },
      onInteraction = viewModel::onUserInteraction,
    )
    return
  }

  val onExitVault: () -> Unit = {
    viewModel.lockNow()
    onNavigateBack()
  }

  when (val auth = uiState.authState) {
    VaultAuthState.Loading -> {
      Box(
        modifier = Modifier.fillMaxSize().testTag("screen_vault_loading"),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    }
    VaultAuthState.NotSetUp -> {
      VaultSetupScreen(
        isBusy = uiState.isBusy,
        errorMessage = uiState.authErrorMessage,
        onCreateVault = { pwd, confirm -> viewModel.setupVault(pwd, confirm) },
        onExitAnyway = onExitVault,
      )
    }
    is VaultAuthState.Locked -> {
      VaultUnlockScreen(
        isBusy = uiState.isBusy,
        failedAttempts = auth.failedAttempts,
        lockoutSecondsRemaining = uiState.lockoutSecondsRemaining,
        errorCode = uiState.authErrorMessage,
        onUnlock = viewModel::unlockVault,
        onBack = onExitVault,
      )
    }
    is VaultAuthState.Unlocked -> {
      Scaffold(
        modifier = Modifier.fillMaxSize().testTag("screen_vault_home"),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
          if (uiState.activeTab == VaultTab.ALL) {
            FloatingActionButton(
              onClick = {
                viewModel.onUserInteraction()
                showAddChooser = true
              },
              modifier = Modifier.testTag("vault_add_fab"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.vault_action_add_files),
              )
            }
          }
        },
      ) { padding ->
        VaultHomeContent(
          modifier = Modifier.fillMaxSize().padding(padding),
          state = uiState,
          onBack = onExitVault,
          onLockNow = viewModel::lockNow,
          onOpenSettings = {
            viewModel.onUserInteraction()
            showSettingsDialog = true
          },
          onTabSelected = viewModel::setTab,
          onCategorySelected = viewModel::setCategory,
          onSearchChanged = viewModel::onSearchQueryChanged,
          onOpenItem = viewModel::openPreview,
          onMoveToTrash = viewModel::moveToTrash,
          onRestoreFromTrash = viewModel::restoreFromTrash,
          onRestoreToDevice = { item ->
            viewModel.onUserInteraction()
            pendingRestoreItem = item
            createRestoreDocLauncher.launch(item.originalFileName)
          },
          onRequestPermanentDelete = { item ->
            viewModel.onUserInteraction()
            itemPendingPermanentDelete = item
          },
        )
      }
    }
  }

  if (showAddChooser) {
    AlertDialog(
      onDismissRequest = { showAddChooser = false },
      modifier = Modifier.testTag("vault_add_chooser_dialog"),
      title = { Text(stringResource(R.string.vault_action_add_files)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(R.string.vault_add_chooser_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = {
              showAddChooser = false
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
              )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("vault_add_photos_videos"),
          ) {
            Text(stringResource(R.string.vault_add_photos_videos))
          }
          OutlinedButton(
            onClick = {
              showAddChooser = false
              documentPickerLauncher.launch(arrayOf("*/*"))
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("vault_add_any_file"),
          ) {
            Text(stringResource(R.string.vault_add_any_file))
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { showAddChooser = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_action_cancel))
        }
      },
    )
  }

  val deletePrompt = uiState.pendingSourceDeletion
  if (deletePrompt != null) {
    AlertDialog(
      onDismissRequest = viewModel::dismissSourceDeletionPrompt,
      modifier = Modifier.testTag("vault_delete_source_dialog"),
      title = { Text(stringResource(R.string.vault_delete_source_title)) },
      text = {
        Text(
          text = stringResource(R.string.vault_delete_source_body, deletePrompt.items.size),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(
          onClick = { viewModel.confirmDeleteOriginalSources(context.contentResolver) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("vault_delete_source_confirm"),
        ) {
          Text(stringResource(R.string.vault_delete_source_yes))
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::dismissSourceDeletionPrompt,
          modifier = Modifier.heightIn(min = 48.dp).testTag("vault_delete_source_keep"),
        ) {
          Text(stringResource(R.string.vault_delete_source_keep))
        }
      },
    )
  }

  val restorePrompt = uiState.pendingRestoreDeletePrompt
  if (restorePrompt != null) {
    AlertDialog(
      onDismissRequest = viewModel::dismissRestoreDeletePrompt,
      modifier = Modifier.testTag("vault_restore_done_dialog"),
      title = { Text(stringResource(R.string.vault_restore_done_title)) },
      text = {
        Text(
          text = stringResource(R.string.vault_restore_done_body, restorePrompt.item.originalFileName),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(
          onClick = viewModel::confirmDeleteAfterRestore,
          modifier = Modifier.heightIn(min = 48.dp).testTag("vault_restore_delete_vault_copy"),
        ) {
          Text(stringResource(R.string.vault_restore_remove_copy))
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::dismissRestoreDeletePrompt,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_restore_keep_copy))
        }
      },
    )
  }

  val permDeleteItem = itemPendingPermanentDelete
  if (permDeleteItem != null) {
    AlertDialog(
      onDismissRequest = { itemPendingPermanentDelete = null },
      modifier = Modifier.testTag("vault_permanent_delete_dialog"),
      title = { Text(stringResource(R.string.vault_perm_delete_title)) },
      text = {
        Text(
          text = stringResource(R.string.vault_perm_delete_body, permDeleteItem.title),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            itemPendingPermanentDelete = null
            viewModel.deletePermanently(permDeleteItem)
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("vault_perm_delete_confirm"),
        ) {
          Text(stringResource(R.string.vault_action_delete_forever))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { itemPendingPermanentDelete = null },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_action_cancel))
        }
      },
    )
  }

  if (showSettingsDialog && uiState.authState is VaultAuthState.Unlocked) {
    val currentTimeout = (uiState.authState as VaultAuthState.Unlocked).autoLockTimeoutSeconds
    VaultSettingsDialog(
      currentTimeoutSeconds = currentTimeout,
      onTimeoutSelected = viewModel::updateAutoLockTimeout,
      onChangePassword = { cur, next, confirm, done ->
        viewModel.changePassword(cur, next, confirm, done)
      },
      onDismiss = { showSettingsDialog = false },
    )
  }
}

@Composable
private fun VaultSetupScreen(
  isBusy: Boolean,
  errorMessage: String?,
  onCreateVault: (String, String) -> Unit,
  onExitAnyway: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  val strength = VaultPasswordPolicy.evaluate(password)
  val canSubmit = VaultPasswordPolicy.isAcceptableForSetup(password, confirm) && !isBusy

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 20.dp)
        .testTag("screen_vault_setup"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onExitAnyway,
        modifier = Modifier.testTag("vault_setup_back"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.vault_setup_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
      )
    }

    Icon(
      imageVector = Icons.Outlined.Lock,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(56.dp),
    )

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
    ) {
      Text(
        text = stringResource(R.string.vault_no_recovery_warning),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.padding(14.dp),
      )
    }

    OutlinedTextField(
      value = password,
      onValueChange = { password = it },
      label = { Text(stringResource(R.string.vault_password_label)) },
      singleLine = true,
      visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(onClick = { showPassword = !showPassword }) {
          Icon(
            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = stringResource(R.string.vault_cd_toggle_password),
          )
        }
      },
      modifier = Modifier.fillMaxWidth().testTag("vault_setup_password"),
    )

    val strengthLabel =
      when (strength) {
        VaultPasswordStrength.TOO_SHORT -> stringResource(R.string.vault_strength_too_short)
        VaultPasswordStrength.WEAK -> stringResource(R.string.vault_strength_weak)
        VaultPasswordStrength.FAIR -> stringResource(R.string.vault_strength_fair)
        VaultPasswordStrength.STRONG -> stringResource(R.string.vault_strength_strong)
      }
    val strengthProgress =
      when (strength) {
        VaultPasswordStrength.TOO_SHORT -> 0.15f
        VaultPasswordStrength.WEAK -> 0.4f
        VaultPasswordStrength.FAIR -> 0.7f
        VaultPasswordStrength.STRONG -> 1f
      }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      LinearProgressIndicator(
        progress = { strengthProgress },
        modifier = Modifier.fillMaxWidth().height(6.dp),
      )
      Text(
        text = strengthLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    OutlinedTextField(
      value = confirm,
      onValueChange = { confirm = it },
      label = { Text(stringResource(R.string.vault_confirm_password_label)) },
      singleLine = true,
      visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
      modifier = Modifier.fillMaxWidth().testTag("vault_setup_confirm"),
    )

    if (errorMessage != null) {
      Text(
        text = errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    Button(
      onClick = { onCreateVault(password, confirm) },
      enabled = canSubmit,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("vault_setup_create_button"),
    ) {
      if (isBusy) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
      } else {
        Text(stringResource(R.string.vault_setup_create_button))
      }
    }

    TextButton(
      onClick = onExitAnyway,
      modifier = Modifier.heightIn(min = 48.dp).testTag("vault_setup_exit_anyway"),
    ) {
      Text(stringResource(R.string.vault_exit_anyway))
    }
  }
}

@Composable
private fun VaultUnlockScreen(
  isBusy: Boolean,
  failedAttempts: Int,
  lockoutSecondsRemaining: Int,
  errorCode: String?,
  onUnlock: (String) -> Unit,
  onBack: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  val isLockedOut = lockoutSecondsRemaining > 0

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp, vertical = 20.dp)
        .testTag("screen_vault_unlock"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("vault_unlock_back"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.vault_locked_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
      )
    }

    Spacer(modifier = Modifier.height(16.dp))
    Icon(
      imageVector = Icons.Outlined.Lock,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(64.dp),
    )

    OutlinedTextField(
      value = password,
      onValueChange = { password = it },
      label = { Text(stringResource(R.string.vault_password_label)) },
      singleLine = true,
      enabled = !isBusy && !isLockedOut,
      visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(onClick = { showPassword = !showPassword }) {
          Icon(
            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = stringResource(R.string.vault_cd_toggle_password),
          )
        }
      },
      modifier = Modifier.fillMaxWidth().testTag("vault_unlock_password"),
    )

    if (isLockedOut) {
      Text(
        text = stringResource(R.string.vault_lockout_message, lockoutSecondsRemaining),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("vault_lockout_text"),
      )
    } else if (errorCode == "WRONG_PASSWORD") {
      Text(
        text = stringResource(R.string.vault_wrong_password_message, failedAttempts),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("vault_wrong_password_text"),
      )
    } else if (errorCode != null) {
      Text(
        text = errorCode,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
      )
    }

    Button(
      onClick = {
        val candidate = password
        password = ""
        onUnlock(candidate)
      },
      enabled = !isBusy && !isLockedOut && password.isNotEmpty(),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("vault_unlock_button"),
    ) {
      if (isBusy) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
      } else {
        Text(stringResource(R.string.vault_unlock_button))
      }
    }

    Text(
      text = stringResource(R.string.vault_forgot_no_recovery_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun VaultHomeContent(
  modifier: Modifier,
  state: VaultScreenState,
  onBack: () -> Unit,
  onLockNow: () -> Unit,
  onOpenSettings: () -> Unit,
  onTabSelected: (VaultTab) -> Unit,
  onCategorySelected: (VaultMediaCategory?) -> Unit,
  onSearchChanged: (String) -> Unit,
  onOpenItem: (VaultItem) -> Unit,
  onMoveToTrash: (VaultItem) -> Unit,
  onRestoreFromTrash: (VaultItem) -> Unit,
  onRestoreToDevice: (VaultItem) -> Unit,
  onRequestPermanentDelete: (VaultItem) -> Unit,
) {
  Column(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("vault_home_back")) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.vault_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
      IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("vault_settings_button")) {
        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.vault_settings_title))
      }
      IconButton(onClick = onLockNow, modifier = Modifier.testTag("vault_lock_button")) {
        Icon(Icons.Outlined.Lock, contentDescription = stringResource(R.string.vault_action_lock))
      }
    }

    PrimaryTabRow(selectedTabIndex = if (state.activeTab == VaultTab.ALL) 0 else 1) {
      Tab(
        selected = state.activeTab == VaultTab.ALL,
        onClick = { onTabSelected(VaultTab.ALL) },
        modifier = Modifier.testTag("vault_tab_all"),
        text = { Text(stringResource(R.string.vault_tab_all)) },
      )
      Tab(
        selected = state.activeTab == VaultTab.TRASH,
        onClick = { onTabSelected(VaultTab.TRASH) },
        modifier = Modifier.testTag("vault_tab_trash"),
        text = { Text(stringResource(R.string.vault_tab_trash, state.trashCount)) },
      )
    }

    if (state.isBusy) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("vault_items_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (state.activeTab == VaultTab.ALL) {
          item(key = "search_bar") {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = onSearchChanged,
              placeholder = { Text(stringResource(R.string.vault_search_hint)) },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
              trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                  IconButton(onClick = { onSearchChanged("") }) {
                    Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.vault_cd_clear_search))
                  }
                }
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("vault_search_input"),
            )
          }

          item(key = "category_chips") {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = state.selectedCategory == null,
                onClick = { onCategorySelected(null) },
                label = { Text(stringResource(R.string.vault_filter_all)) },
              )
              FilterChip(
                selected = state.selectedCategory == VaultMediaCategory.IMAGE,
                onClick = { onCategorySelected(VaultMediaCategory.IMAGE) },
                label = { Text(stringResource(R.string.vault_filter_images)) },
              )
              FilterChip(
                selected = state.selectedCategory == VaultMediaCategory.VIDEO,
                onClick = { onCategorySelected(VaultMediaCategory.VIDEO) },
                label = { Text(stringResource(R.string.vault_filter_videos)) },
              )
              FilterChip(
                selected = state.selectedCategory == VaultMediaCategory.AUDIO,
                onClick = { onCategorySelected(VaultMediaCategory.AUDIO) },
                label = { Text(stringResource(R.string.vault_filter_audio)) },
              )
              FilterChip(
                selected = state.selectedCategory == VaultMediaCategory.FILE,
                onClick = { onCategorySelected(VaultMediaCategory.FILE) },
                label = { Text(stringResource(R.string.vault_filter_files)) },
              )
            }
          }
        } else {
          item(key = "trash_notice") {
            Text(
              text = stringResource(R.string.vault_trash_retention_note),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (state.visibleItems.isEmpty()) {
          item(key = "empty_state") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("vault_empty_state"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
              )
              Text(
                text =
                  if (state.activeTab == VaultTab.TRASH) {
                    stringResource(R.string.vault_trash_empty)
                  } else {
                    stringResource(R.string.vault_empty_title)
                  },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
              )
              if (state.activeTab == VaultTab.ALL) {
                Text(
                  text = stringResource(R.string.vault_empty_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        } else {
          items(items = state.visibleItems, key = { it.id }) { item ->
            VaultItemCard(
              item = item,
              isTrash = state.activeTab == VaultTab.TRASH,
              onOpen = { onOpenItem(item) },
              onMoveToTrash = { onMoveToTrash(item) },
              onRestoreFromTrash = { onRestoreFromTrash(item) },
              onRestoreToDevice = { onRestoreToDevice(item) },
              onDeleteForever = { onRequestPermanentDelete(item) },
            )
          }
        }
        item(key = "bottom_pad") { Spacer(modifier = Modifier.height(72.dp)) }
      }
    }
  }
}

@Composable
private fun VaultItemCard(
  item: VaultItem,
  isTrash: Boolean,
  onOpen: () -> Unit,
  onMoveToTrash: () -> Unit,
  onRestoreFromTrash: () -> Unit,
  onRestoreToDevice: () -> Unit,
  onDeleteForever: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val icon =
    when (item.category) {
      VaultMediaCategory.IMAGE -> Icons.Outlined.Image
      VaultMediaCategory.VIDEO -> Icons.Outlined.VideoFile
      VaultMediaCategory.AUDIO -> Icons.Outlined.AudioFile
      VaultMediaCategory.FILE -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("vault_item_${item.id}").clickable(onClick = onOpen),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(28.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = formatBytes(item.sizeBytes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box {
        IconButton(onClick = { menuExpanded = true }) {
          Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.vault_cd_more_options))
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          if (!isTrash) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.vault_action_restore_device)) },
              leadingIcon = { Icon(Icons.Outlined.SaveAlt, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRestoreToDevice()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.vault_action_move_trash)) },
              leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onMoveToTrash()
              },
            )
          } else {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.vault_action_restore_vault)) },
              leadingIcon = { Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRestoreFromTrash()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.vault_action_delete_forever)) },
              leadingIcon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDeleteForever()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VaultSettingsDialog(
  currentTimeoutSeconds: Int,
  onTimeoutSelected: (Int) -> Unit,
  onChangePassword: (String, String, String, (Boolean, String?) -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  var currentPwd by remember { mutableStateOf("") }
  var newPwd by remember { mutableStateOf("") }
  var confirmPwd by remember { mutableStateOf("") }
  var pwdStatus by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("vault_settings_dialog"),
    title = { Text(stringResource(R.string.vault_settings_title)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = stringResource(R.string.vault_autolock_title),
          style = MaterialTheme.typography.titleSmall,
        )
        VaultAutoLockOptions.supportedSeconds.forEach { seconds ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onTimeoutSelected(seconds) },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = currentTimeoutSeconds == seconds,
              onClick = { onTimeoutSelected(seconds) },
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.vault_autolock_seconds, seconds))
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.vault_change_password_title),
          style = MaterialTheme.typography.titleSmall,
        )
        OutlinedTextField(
          value = currentPwd,
          onValueChange = { currentPwd = it },
          label = { Text(stringResource(R.string.vault_current_password_label)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = newPwd,
          onValueChange = { newPwd = it },
          label = { Text(stringResource(R.string.vault_new_password_label)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = confirmPwd,
          onValueChange = { confirmPwd = it },
          label = { Text(stringResource(R.string.vault_confirm_password_label)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )
        if (pwdStatus != null) {
          Text(
            text = pwdStatus!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Button(
          onClick = {
            onChangePassword(currentPwd, newPwd, confirmPwd) { ok, err ->
              if (ok) {
                currentPwd = ""
                newPwd = ""
                confirmPwd = ""
                pwdStatus = "Password updated."
              } else {
                pwdStatus = err ?: "Could not update password."
              }
            }
          },
          enabled = currentPwd.isNotEmpty() && newPwd.length >= VaultPasswordPolicy.MIN_LENGTH && confirmPwd == newPwd,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_change_password_button))
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.settings_ok))
      }
    },
  )
}

private fun formatBytes(bytes: Long): String =
  when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
  }

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
