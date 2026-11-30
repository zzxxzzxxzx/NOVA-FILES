package com.example.core.result

import com.example.core.error.NovaError

sealed interface NovaResult<out T> {
  data object Loading : NovaResult<Nothing>
  data class Success<T>(val data: T) : NovaResult<T>
  data class Error(val error: NovaError) : NovaResult<Nothing>
}

inline fun <T, R> NovaResult<T>.map(transform: (T) -> R): NovaResult<R> =
  when (this) {
    is NovaResult.Loading -> NovaResult.Loading
    is NovaResult.Success -> NovaResult.Success(transform(data))
    is NovaResult.Error -> this
  }
