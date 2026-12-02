package com.example.feature.archive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.archive.ArchiveConflictPolicy
import com.example.core.archive.ArchiveMetadata
import com.example.core.storage.BrowseLocation
import com.example.core.storage.ByteFormatter
import com.example.core.storage.PersistedSafTree
import java.text.DateFormat
import java.util.Date

@Composable
fun ArchivePasswordDialog(
  title: String,
  message: String,
  isRetryError: Boolean,
  onConfirm: (CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = {
      password = ""
      onDismiss()
    },
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = if (isRetryError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          singleLine = true,
          isError = isRetryError,
          label = { Text("Archive password") },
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
            .testTag("archive_password_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val chars = password.toCharArray()
          password = ""
          onConfirm(chars)
        },
        enabled = password.isNotEmpty(),
        modifier = Modifier.testTag("archive_password_confirm"),
      ) {
        Text("Unlock")
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          password = ""
          onDismiss()
        },
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ExtractArchiveDialog(
  selectedOnly: Boolean,
  selectedCount: Int,
  localWorkspaceLocation: BrowseLocation.LocalFolder?,
  persistedTrees: List<PersistedSafTree>,
  onRequestAuthorizeSaf: () -> Unit,
  onConfirm: (BrowseLocation, Boolean, ArchiveConflictPolicy) -> Unit,
  onDismiss: () -> Unit,
) {
  val writableTrees = remember(persistedTrees) { persistedTrees.filter { it.canWrite } }
  val destinations = remember(localWorkspaceLocation, writableTrees) {
    buildList<BrowseLocation> {
      if (localWorkspaceLocation != null) add(localWorkspaceLocation)
      writableTrees.forEach { tree ->
        add(BrowseLocation.SafFolder(treeUri = tree.uri, folderUri = tree.uri, title = tree.displayName))
      }
    }
  }
  var selectedDestination by remember(destinations) {
    mutableStateOf(destinations.firstOrNull())
  }
  var createSubfolder by remember(selectedOnly) { mutableStateOf(!selectedOnly) }
  var conflictPolicy by remember { mutableStateOf(ArchiveConflictPolicy.RENAME) }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = {
      Text(if (selectedOnly) "Extract $selectedCount Selected Item(s)" else "Extract Archive")
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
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
              .padding(vertical = 4.dp),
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
                text = dest.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = if (dest is BrowseLocation.LocalFolder) "App Workspace" else "Authorized SAF Folder",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        OutlinedButton(
          onClick = onRequestAuthorizeSaf,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Authorize New SAF Folder")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { createSubfolder = !createSubfolder },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Extract into subfolder",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Creates a folder named after the archive",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(checked = createSubfolder, onCheckedChange = { createSubfolder = it })
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
          text = "Duplicate File Handling",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
        ArchiveConflictPolicy.entries.forEach { policy ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clickable { conflictPolicy = policy },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = conflictPolicy == policy,
              onClick = { conflictPolicy = policy },
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(policy.label, style = MaterialTheme.typography.bodyMedium)
              Text(
                policy.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      val dest = selectedDestination
      TextButton(
        onClick = {
          if (dest != null) {
            onConfirm(dest, createSubfolder, conflictPolicy)
          }
        },
        enabled = dest != null,
        modifier = Modifier.testTag("extract_confirm_button"),
      ) {
        Text("Extract")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ArchiveDetailsDialog(
  metadata: ArchiveMetadata,
  onDismiss: () -> Unit,
) {
  val modifiedLabel = remember(metadata.lastModifiedMillis) {
    if (metadata.lastModifiedMillis > 0L) {
      DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(metadata.lastModifiedMillis))
    } else {
      "Unavailable"
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text(metadata.archiveName) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailItem("Format", metadata.format.label)
        DetailItem("Capabilities", metadata.capabilitySummary)
        DetailItem("Contents", "${metadata.fileCount} file(s) • ${metadata.folderCount} folder(s)")
        DetailItem("Compressed Size", ByteFormatter.format(metadata.totalCompressedSize))
        DetailItem(
          "Uncompressed Size",
          if (metadata.totalUncompressedSize > 0L) {
            ByteFormatter.format(metadata.totalUncompressedSize)
          } else {
            "Unavailable until extracted"
          },
        )
        DetailItem("Encryption", if (metadata.isEncrypted) "Password-protected entries detected" else "None")
        DetailItem("Modified", modifiedLabel)
        DetailItem("Location", metadata.locationLabel.ifBlank { "Accessible Storage" })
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
private fun DetailItem(label: String, value: String) {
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
