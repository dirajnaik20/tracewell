package io.github.dirajnaik20.tracewell.engine

import androidx.lifecycle.ViewModel
import io.github.dirajnaik20.tracewell.net.NetworkQuery
import io.github.dirajnaik20.tracewell.net.NetworkStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The Network tab's filters, kept here so they survive switching tabs. */
class NetworkViewModel(private val store: NetworkStore) : ViewModel() {
    private val mutableQuery = MutableStateFlow(NetworkQuery())
    val query: StateFlow<NetworkQuery> = mutableQuery.asStateFlow()

    fun updateQuery(change: (NetworkQuery) -> NetworkQuery) {
        mutableQuery.update(change)
    }

    fun clear() = store.clear()
}
