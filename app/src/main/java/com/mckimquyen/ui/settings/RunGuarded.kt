package com.mckimquyen.ui.settings

import kotlinx.coroutines.CancellationException

/** Runs [block]; any failure other than cancellation goes to [onFailure] so a lifecycleScope launch cannot end the process. */
suspend fun runGuarded(onFailure: (Exception) -> Unit, block: suspend () -> Unit) {
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        onFailure(error)
    }
}
