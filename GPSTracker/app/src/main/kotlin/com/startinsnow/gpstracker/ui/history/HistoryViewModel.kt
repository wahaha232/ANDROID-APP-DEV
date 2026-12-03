package com.startinsnow.gpstracker.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.startinsnow.gpstracker.GpsTrackerApplication
import com.startinsnow.gpstracker.core.edits.TrackEdit
import com.startinsnow.gpstracker.core.model.MovementMode
import com.startinsnow.gpstracker.data.db.TrackEntity
import com.startinsnow.gpstracker.data.prefs.TrackEditsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryFilter(
    val mode: MovementMode? = null,
    val onlyWithPhotos: Boolean = false,
    val query: String = ""
) {
    val isActive: Boolean get() = mode != null || onlyWithPhotos || query.isNotBlank()
}

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<GpsTrackerApplication>()
    private val editsRepo = TrackEditsRepository(application)

    private val _filter = MutableStateFlow(HistoryFilter())
    val filter: StateFlow<HistoryFilter> = _filter

    val edits: StateFlow<Map<String, TrackEdit>> = editsRepo.edits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val allTracks = app.trackRepository.observeTracks()

    /** 是否原本就至少有一筆紀錄（用以區分「尚無紀錄」與「篩選無結果」）。 */
    val hasAnyTracks: StateFlow<Boolean> = allTracks
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** null = 還在載入（不顯示空狀態，避免冷啟動先閃一下）。篩選納入使用者編輯覆寫的移動方式與標題／備註。 */
    val tracks: StateFlow<List<TrackEntity>?> = combine(allTracks, edits, _filter) { all, editsMap, filter ->
        val q = filter.query.trim().lowercase()
        all.filter { track ->
            val edit = editsMap[track.trackId]
            val effectiveMode = edit?.mode?.let { runCatching { MovementMode.valueOf(it) }.getOrNull() }
                ?: track.dominantMode
            val modeMatch = filter.mode == null || effectiveMode == filter.mode
            val photoMatch = !filter.onlyWithPhotos || track.photoCount > 0
            val queryMatch = q.isEmpty() ||
                edit?.title?.lowercase()?.contains(q) == true ||
                edit?.notes?.lowercase()?.contains(q) == true
            modeMatch && photoMatch && queryMatch
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setModeFilter(mode: MovementMode?) {
        _filter.value = _filter.value.copy(mode = mode)
    }

    fun setOnlyWithPhotos(value: Boolean) {
        _filter.value = _filter.value.copy(onlyWithPhotos = value)
    }

    fun setQuery(query: String) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun clearFilters() {
        _filter.value = HistoryFilter()
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch { app.trackRepository.deleteTrack(trackId) }
    }
}
