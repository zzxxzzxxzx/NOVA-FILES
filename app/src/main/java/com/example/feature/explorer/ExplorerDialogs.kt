package com.example.feature.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.archive.ArchiveCompressionLevel
import com.example.core.storage.BrowseEntry
import com.example.core.storage.BrowseLocation
import com.example.core.storage.ByteFormatter
import com.example.core.storage.FileOperationProgress
import com.example.core.storage.FilePropertiesInfo
import com.example.core.storage.PersistedSafTree
import com.example.core.ui.components.NovaCard
import com.example.core.ui.components.NovaFilterChip
import java.text.DateFormat
import java.util.Date

@Composable
fun CreateFolderDialog(
  errorMessage: String?,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var folderName by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(stringResource(R.string.browse_new_folder)) },
    text = {
      OutlinedTextField(
        value = folderName,
        onValueChange = { folderName = it },
        singleLine = true,
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg) } },
        label = { Text("Folder name") },
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(folderName) },
        enabled = folderName.isNotBlank(),
      ) {
        Text(stringResource(R.string.browse_create))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.browse_cancel))
      }
    },
  )
}

@Composable
fun RenameEntryDialog(
  entry: BrowseEntry,
  errorMessage: String?,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var newName by remember(entry.uri) { mutableStateOf(entry.name) }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(stringResource(R.string.action_rename)) },
    text = {
      OutlinedTextField(
        value = newName,
        onValueChange = { newName = it },
        singleLine = true,
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg) } },
        label = { Text("New name") },
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(newName) },
        enabled = newName.isNotBlank(),
      ) {
        Text(stringResource(R.string.browse_rename_confirm))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.browse_cancel))
      }
    },
  )
}

@Composable
fun ConfirmDeleteDialog(
  entries: List<BrowseEntry>,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val description = if (entries.size == 1) {
    "Move \"${entries.first().name}\" to Trash? You can restore it or delete it permanently later."
  } else {
    "Move ${entries.size} selected items to Trash? Nested folder contents will be moved together."
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(stringResource(R.string.trash_move_dialog_title)) },
    text = { Text(description) },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        modifier = Modifier.testTag("confirm_move_to_trash_button"),
      ) {
        Text(
          text = stringResource(R.string.trash_move_action),
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.browse_cancel))
      }
    },
  )
}

@Composable
fun ConfirmUnsupportedPermanentDeleteDialog(
  candidates: List<com.example.core.trash.UnsupportedTrashCandidate>,
  onConfirmPermanentDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  val reasons = candidates.map { "• ${it.entry.name}: ${it.reason}" }.distinct().take(4).joinToString("\n")
  val extra = if (candidates.size > 4) "\n• …and ${candidates.size - 4} more item(s)" else ""

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(stringResource(R.string.trash_unsupported_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "These item(s) cannot be moved safely to Trash and recovered reliably:",
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text = reasons + extra,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Do you want to permanently delete them instead? This cannot be undone.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onConfirmPermanentDelete,
        modifier = Modifier.testTag("confirm_fallback_permanent_delete_button"),
      ) {
        Text(
          text = stringResource(R.string.trash_delete_permanently),
          color = MaterialTheme.colorScheme.error,
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.browse_cancel))
      }
    },
  )
}

@Composable
fun FilePropertiesDialog(
  info: FilePropertiesInfo,
  onDismiss: () -> Unit,
) {
  val modifiedLabel = remember(info.lastModifiedMillis) {
    if (info.lastModifiedMillis > 0L) {
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(info.lastModifiedMillis))
    } else {
      "Unavailable"
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(info.name) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PropertyLine("Type", info.typeLabel)
        if (!info.isDirectory) {
          PropertyLine("Size", "${ByteFormatter.format(info.sizeBytes)} (${info.sizeBytes} bytes)")
        } else if (info.directChildrenCount != null) {
          PropertyLine("Items", "${info.directChildrenCount} direct item(s)")
        }
        PropertyLine("Last Modified", modifiedLabel)
        info.mimeType?.let { PropertyLine("MIME Type", it) }
        PropertyLine("Location", info.location)
        PropertyLine(
          "Access",
          buildString {
            append(if (info.canRead) "Readable" else "Not readable")
            append(" • ")
            append(if (info.canWrite) "Writable" else "Read-only")
          },
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@Composable
private fun PropertyLine(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun OperationProgressBanner(
  progress: FileOperationProgress,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  NovaCard(
    modifier = modifier.fillMaxWidth(),
    elevated = true,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = progress.operationLabel,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = progress.currentItemName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(onClick = onCancel) {
        Text(stringResource(R.string.browse_cancel))
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    LinearProgressIndicator(
      progress = { progress.fraction },
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(CircleShape),
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      strokeCap = StrokeCap.Round,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "${progress.completedItems} / ${progress.totalItems} item(s)",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.secondary,
      modifier = Modifier.padding(top = 2.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateZipArchiveDialog(
  sources: List<BrowseEntry>,
  currentLocation: BrowseLocation,
  localWorkspaceLocation: BrowseLocation.LocalFolder?,
  persistedTrees: List<PersistedSafTree>,
  errorMessage: String?,
  onAuthorizeSafFolder: () -> Unit,
  onConfirm: (BrowseLocation, String, ArchiveCompressionLevel, CharArray?) -> Unit,
  onDismiss: () -> Unit,
) {
  val suggestedName = remember(sources) {
    if (sources.size == 1) {
      val base = sources.first().name.let { name ->
        if (!sources.first().isDirectory && name.contains('.')) name.substringBeforeLast('.') else name
      }
      "${base.ifBlank { "Archive" }}.zip"
    } else {
      "Archive_${sources.size}_items.zip"
    }
  }
  val destinations = remember(currentLocation, localWorkspaceLocation, persistedTrees) {
    buildList<BrowseLocation> {
      if (currentLocation !is BrowseLocation.Root) {
        add(currentLocation)
      }
      if (localWorkspaceLocation != null && localWorkspaceLocation != currentLocation) {
        add(localWorkspaceLocation)
      }
      persistedTrees.filter { it.canWrite }.forEach { tree ->
        val loc = BrowseLocation.SafFolder(tree.uri, tree.uri, tree.displayName)
        if (loc != currentLocation) add(loc)
      }
    }
  }
  var archiveName by remember(sources) { mutableStateOf(suggestedName) }
  var selectedDestination by remember(destinations) { mutableStateOf(destinations.firstOrNull()) }
  var compressionLevel by remember { mutableStateOf(ArchiveCompressionLevel.NORMAL) }
  var protectWithPassword by remember { mutableStateOf(false) }
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = {
      password = ""
      onDismiss()
    },
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text("Compress ${sources.size} Item(s) to ZIP") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = archiveName,
          onValueChange = { archiveName = it },
          singleLine = true,
          isError = errorMessage != null,
          supportingText = errorMessage?.let { msg -> { Text(msg) } },
          label = { Text("Archive file name") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("compress_archive_name_input"),
        )

        Text(
          text = "Compression Level",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          ArchiveCompressionLevel.entries.forEach { level ->
            NovaFilterChip(
              selected = compressionLevel == level,
              label = level.label,
              onClick = { compressionLevel = level },
            )
          }
        }
        Text(
          text = compressionLevel.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
          text = "Destination Folder",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        destinations.forEach { dest ->
          val selected = selectedDestination == dest
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clickable { selectedDestination = dest }
              .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = selected,
              onClick = null,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
              imageVector = Icons.Filled.FolderSpecial,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (dest == currentLocation) "${dest.title} (Current folder)" else dest.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
              )
            }
          }
        }
        OutlinedButton(
          onClick = onAuthorizeSafFolder,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Authorize SAF Destination")
        }

        HorizontalDivider()

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { protectWithPassword = !protectWithPassword },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("AES-256 Password Protection", style = MaterialTheme.typography.bodyMedium)
            Text(
              "Encrypt archived files with a password",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(checked = protectWithPassword, onCheckedChange = { protectWithPassword = it })
        }

        if (protectWithPassword) {
          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            singleLine = true,
            label = { Text("ZIP password") },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { passwordVisible = !passwordVisible },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (passwordVisible) "Hide password" else "Show password",
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("compress_password_input"),
          )
        }
      }
    },
    confirmButton = {
      val dest = selectedDestination
      val passwordOk = !protectWithPassword || password.isNotEmpty()
      TextButton(
        onClick = {
          if (dest != null) {
            val pwdChars = if (protectWithPassword && password.isNotEmpty()) password.toCharArray() else null
            password = ""
            onConfirm(dest, archiveName, compressionLevel, pwdChars)
          }
        },
        enabled = dest != null && archiveName.isNotBlank() && passwordOk,
        modifier = Modifier.testTag("compress_confirm_button"),
      ) {
        Text("Create ZIP")
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          password = ""
          onDismiss()
        },
      ) {
        Text(stringResource(R.string.browse_cancel))
      }
    },
  )
}
