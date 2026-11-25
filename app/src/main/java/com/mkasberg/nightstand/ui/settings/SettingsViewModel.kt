package com.mkasberg.nightstand.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.weather.GeocodingClient
import com.mkasberg.nightstand.weather.Place
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val geocodingClient: GeocodingClient,
    debounceMillis: Long = 400,
) : ViewModel() {
    constructor(c: AppContainer) : this(c.settingsRepository, c.geocodingClient)

    private val search = MutableStateFlow(WeatherSearchUi())
    private val previewing = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(settingsRepository.settings, search, previewing) { s, q, p ->
        SettingsUiState(settings = s, search = q, previewingSoundId = p)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState(Settings()))

    private val queries = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queries.debounce(debounceMillis).collectLatest { q ->
                if (q.isBlank()) {
                    search.value = WeatherSearchUi(q)
                } else {
                    search.value = search.value.copy(query = q, status = SearchStatus.SEARCHING)
                    val result = geocodingClient.search(q)
                    // collectLatest cancels a stale search, so reaching here means this is the newest query.
                    search.value = result.fold(
                        { WeatherSearchUi(q, it, SearchStatus.DONE) },
                        { WeatherSearchUi(q, emptyList(), SearchStatus.FAILED) },
                    )
                }
            }
        }
    }

    fun onQuery(text: String) {
        search.value = search.value.copy(query = text)
        queries.value = text
    }

    fun onSettings(settings: Settings) {
        viewModelScope.launch { settingsRepository.update { settings } }
    }

    fun onSelectPlace(place: Place) {
        viewModelScope.launch { settingsRepository.update { it.copy(weatherLocation = place.toLocation()) } }
    }

    fun onClearLocation() {
        viewModelScope.launch { settingsRepository.update { it.copy(weatherLocation = null) } }
    }

    /** Phase 4: call with the tree URI the system folder picker returned. */
    fun onFolderPicked(treeUri: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(background = BackgroundSource.DeviceFolder(treeUri)) } }
    }

    /** Phase 4: toggles the preview flag; the sound player lives in the service layer. */
    fun onPreviewSound(id: String) {
        previewing.value = if (previewing.value == id) null else id
    }
}
