package com.example.core.error

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

interface ErrorHandler {
  val errors: SharedFlow<NovaError>
  suspend fun report(error: NovaError)
  fun tryReport(error: NovaError)
}

class DefaultErrorHandler : ErrorHandler {
  private val _errors = MutableSharedFlow<NovaError>(extraBufferCapacity = 8)
  override val errors: SharedFlow<NovaError> = _errors.asSharedFlow()

  override suspend fun report(error: NovaError) {
    _errors.emit(error)
  }

  override fun tryReport(error: NovaError) {
    _errors.tryEmit(error)
  }
}
