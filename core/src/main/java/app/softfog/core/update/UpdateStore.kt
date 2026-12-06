package app.softfog.core.update

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The updater's saved state: one JSON value in SharedPreferences, read once and kept in memory.
 * Every change is written synchronously (commit), so a crash right after a check loses nothing.
 */
class UpdateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _data = MutableStateFlow(UpdateData.fromJson(prefs.getString(KEY, null)))
    val data: StateFlow<UpdateData> = _data.asStateFlow()

    fun current(): UpdateData = _data.value

    /** Applies [change] and saves the result. */
    suspend fun update(change: (UpdateData) -> UpdateData) = lock.withLock {
        val next = change(_data.value)
        if (next == _data.value) return@withLock
        withContext(Dispatchers.IO) { prefs.edit(commit = true) { putString(KEY, next.toJson()) } }
        _data.value = next
    }

    private companion object {
        const val PREFS = "softfog_updates"
        const val KEY = "state"
    }
}
