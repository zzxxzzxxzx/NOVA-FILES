package com.example.core.error

sealed interface NovaError {
  val title: String
  val message: String
  val isRecoverable: Boolean

  data class StorageAccessDenied(
    override val message: String = "Permission is required before accessing this storage scope."
  ) : NovaError {
    override val title: String = "Storage Access Required"
    override val isRecoverable: Boolean = true
  }

  data class SafTreeNotGranted(
    override val message: String = "Select a folder using the system Storage Access Framework picker."
  ) : NovaError {
    override val title: String = "Folder Not Authorized"
    override val isRecoverable: Boolean = true
  }

  data class VolumeUnavailable(
    val volumeLabel: String,
    override val message: String = "$volumeLabel is not currently mounted or accessible."
  ) : NovaError {
    override val title: String = "Volume Unavailable"
    override val isRecoverable: Boolean = true
  }

  data class InvalidUri(
    override val message: String = "The selected document URI could not be resolved."
  ) : NovaError {
    override val title: String = "Invalid Document URI"
    override val isRecoverable: Boolean = false
  }

  data class InvalidFileName(
    override val message: String = "File or folder name contains invalid characters."
  ) : NovaError {
    override val title: String = "Invalid Name"
    override val isRecoverable: Boolean = true
  }

  data class DuplicateName(
    val name: String,
    override val message: String = "An item named \"$name\" already exists in this folder."
  ) : NovaError {
    override val title: String = "Name Already Exists"
    override val isRecoverable: Boolean = true
  }

  data class InsufficientStorage(
    override val message: String = "Not enough free space is available on the destination storage."
  ) : NovaError {
    override val title: String = "Insufficient Storage"
    override val isRecoverable: Boolean = true
  }

  data class OperationFailed(
    override val title: String = "File Operation Failed",
    override val message: String,
  ) : NovaError {
    override val isRecoverable: Boolean = true
  }

  data class NoAppToOpenFile(
    override val message: String = "No installed app can open this file type."
  ) : NovaError {
    override val title: String = "No Viewer Available"
    override val isRecoverable: Boolean = true
  }

  data class ThemePersistenceFailed(
    override val message: String = "Unable to save appearance preferences."
  ) : NovaError {
    override val title: String = "Preference Save Error"
    override val isRecoverable: Boolean = true
  }

  data class Unexpected(
    override val message: String = "An unexpected error occurred.",
    val cause: Throwable? = null,
  ) : NovaError {
    override val title: String = "Unexpected Error"
    override val isRecoverable: Boolean = true
  }
}
