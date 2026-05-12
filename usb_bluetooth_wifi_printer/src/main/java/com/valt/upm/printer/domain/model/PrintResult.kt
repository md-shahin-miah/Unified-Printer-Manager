package com.valt.upm.printer.domain.model

/**
 * Discriminated union returned by all public suspending operations.
 *
 * Use [getOrNull] and [errorOrNull] as ergonomic accessors, or simply `when` over
 * the two variants for exhaustive handling.
 */
sealed class PrintResult<out T> {
    data class Success<T>(val value: T) : PrintResult<T>()
    data class Failure(val error: PrinterError) : PrintResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    fun getOrNull(): T? = (this as? Success)?.value
    fun errorOrNull(): PrinterError? = (this as? Failure)?.error

    inline fun <R> map(transform: (T) -> R): PrintResult<R> = when (this) {
        is Success -> Success(transform(value))
        is Failure -> this
    }

    inline fun onSuccess(block: (T) -> Unit): PrintResult<T> {
        if (this is Success) block(value)
        return this
    }

    inline fun onFailure(block: (PrinterError) -> Unit): PrintResult<T> {
        if (this is Failure) block(error)
        return this
    }

    companion object {
        fun <T> success(value: T): PrintResult<T> = Success(value)
        fun failure(error: PrinterError): PrintResult<Nothing> = Failure(error)
    }
}
