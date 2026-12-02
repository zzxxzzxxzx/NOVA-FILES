package com.example.feature.storage

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.analyzer.AnalyzerCatalogHelper
import com.example.core.analyzer.DuplicateGroup
import com.example.core.storage.BrowseEntry
import com.example.core.storage.ByteFormatter
import com.example.core.ui.components.NovaSelectableCard
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DuplicateCompareDialog(
  group: DuplicateGroup,
  selectedMap: Map<Uri, BrowseEntry>,
  onToggleSelect: (BrowseEntry) -> Unit,
  onSelectExtras: () -> Unit,
  onDismiss: () -> Unit,
) {
  val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = {
      Column {
        Text("Compare ${group.items.size} Identical Copies")
        Text(
          text = "${ByteFormatter.format(group.sizeBytes)} each • Byte-verified",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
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
          text = "SHA-256: ${group.sha256}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        group.items.forEachIndexed { idx, item ->
          val entry = item.entry
          val selected = entry.uri in selectedMap
          val subtitleColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          }
          val modifiedLabel = if (entry.lastModifiedMillis > 0L) {
            dateFormat.format(Date(entry.lastModifiedMillis))
          } else {
            "Unknown modified date"
          }
          NovaSelectableCard(
            selected = selected,
            onClick = { onToggleSelect(entry) },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = selected,
                onCheckedChange = null,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Copy #${idx + 1}: ${entry.name}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Location: ${item.displayLocation}",
              style = MaterialTheme.typography.bodySmall,
              color = subtitleColor,
            )
            Text(
              text = "Modified: $modifiedLabel",
              style = MaterialTheme.typography.bodySmall,
              color = subtitleColor,
            )
            entry.mimeType?.let { mime ->
              Text(
                text = "MIME: $mime",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.secondary,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onSelectExtras) {
        Text("Select Extras")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@Composable
fun CustomLargeThresholdDialog(
  currentMinMb: Long,
  onConfirm: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  var mbText by remember(currentMinMb) { mutableStateOf(currentMinMb.toString()) }
  val parsed = mbText.trim().toLongOrNull()
  val isValid = parsed != null && parsed in 1L..50_000L

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text("Custom Large File Size") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Show accessible files equal to or larger than this size in MB.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = mbText,
          onValueChange = { mbText = it.filter(Char::isDigit).take(6) },
          label = { Text("Minimum size (MB)") },
          singleLine = true,
          isError = !isValid,
          supportingText = if (!isValid) {
            { Text("Enter a value between 1 and 50,000 MB") }
          } else {
            null
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { if (parsed != null) onConfirm(parsed) },
        enabled = isValid,
      ) {
        Text("Apply")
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
fun CustomOldDateRangeDialog(
  currentDays: Int,
  currentFromMillis: Long?,
  currentToMillis: Long?,
  onConfirm: (Int, Long?, Long?) -> Unit,
  onDismiss: () -> Unit,
) {
  val dateParser = remember {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
  }
  var daysText by remember(currentDays) { mutableStateOf(currentDays.toString()) }
  var fromDateText by remember(currentFromMillis) {
    mutableStateOf(currentFromMillis?.let { dateParser.format(Date(it)) }.orEmpty())
  }
  var toDateText by remember(currentToMillis) {
    mutableStateOf(currentToMillis?.let { dateParser.format(Date(it)) }.orEmpty())
  }

  val parsedDays = daysText.trim().toIntOrNull()
  val parsedFrom = fromDateText.trim().takeIf { it.isNotEmpty() }?.let {
    runCatching { dateParser.parse(it)?.time }.getOrNull()
  }
  val parsedTo = toDateText.trim().takeIf { it.isNotEmpty() }?.let {
    runCatching { dateParser.parse(it)?.time?.plus(AnalyzerCatalogHelper.DAY_MILLIS - 1L) }.getOrNull()
  }
  val fromValid = fromDateText.isBlank() || parsedFrom != null
  val toValid = toDateText.isBlank() || parsedTo != null
  val rangeOrderValid = parsedFrom == null || parsedTo == null || parsedFrom <= parsedTo
  val daysValid = parsedDays != null && parsedDays in 1..3650

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text("Custom Modified-Date Filter") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Filter by minimum age in days, or narrow by optional YYYY-MM-DD modified date bounds.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = daysText,
          onValueChange = { daysText = it.filter(Char::isDigit).take(4) },
          label = { Text("Older than (days)") },
          singleLine = true,
          isError = !daysValid,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = fromDateText,
          onValueChange = { fromDateText = it },
          label = { Text("From date (optional YYYY-MM-DD)") },
          singleLine = true,
          isError = !fromValid,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = toDateText,
          onValueChange = { toDateText = it },
          label = { Text("To date (optional YYYY-MM-DD)") },
          singleLine = true,
          isError = !toValid || !rangeOrderValid,
          supportingText = if (!rangeOrderValid) {
            { Text("To date must be on or after From date") }
          } else {
            null
          },
          modifier = Modifier.fillMaxWidth(),
        )
        if (fromDateText.isNotEmpty() || toDateText.isNotEmpty()) {
          OutlinedButton(
            onClick = {
              fromDateText = ""
              toDateText = ""
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Clear Date Range")
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (parsedDays != null && fromValid && toValid && rangeOrderValid) {
            onConfirm(parsedDays, parsedFrom, parsedTo)
          }
        },
        enabled = daysValid && fromValid && toValid && rangeOrderValid,
      ) {
        Text("Apply")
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
fun CleanupReviewDialog(
  entries: List<BrowseEntry>,
  totalBytes: Long,
  onConfirmDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.extraLarge,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    title = { Text("Review & Clean ${entries.size} Item(s)") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 360.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Estimated space to reclaim: ${ByteFormatter.format(totalBytes)}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Only the selected accessible files or empty folders below will be permanently removed.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        entries.take(25).forEach { entry ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = entry.name,
              style = MaterialTheme.typography.bodySmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (entry.isDirectory) "Folder" else ByteFormatter.format(entry.sizeBytes),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (entries.size > 25) {
          Text(
            text = "+ ${entries.size - 25} additional selected item(s)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onConfirmDelete,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text("Clean Permanently", color = MaterialTheme.colorScheme.error)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
