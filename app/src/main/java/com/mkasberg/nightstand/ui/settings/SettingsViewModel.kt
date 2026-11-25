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
    /** Id of the sound being previewed; the player is the source of truth since a preview ends by itself. */
    private val previewing: StateFlow<String?> = MutableStateFlow(null),
    private val togglePreview: (String) -> Unit = {},
    debounceMillis: Long = 400,
) : ViewModel() {
    constructor(c: AppContainer) : this(
        c.settingsRepository, c.geocodingClient, c.soundPreview.playing, c.soundPreview::toggle,
    )

    private val search = MutableStateFlow(WeatherSearchUi())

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

    /**
     * Applies [transform] to the stored settings. Takes a transform, not a whole [Settings], so a stale UI
     * snapshot (e.g. the default shown before the store loads) can never overwrite other fields such as
     * the weather location.
     */
    fun onSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun onSelectPlace(place: Place) {
        viewModelScope.launch { settingsRepository.update { it.copy(weatherLocation = place.toLocation()) } }
    }

    fun onClearLocation() {
        viewModelScope.launch { settingsRepository.update { it.copy(weatherLocation = null) } }
    }

    /** Call with the tree URI the system folder picker returned. */
    fun onFolderPicked(treeUri: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(background = BackgroundSource.DeviceFolder(treeUri)) } }
    }

    /** Starts the preview of sound [id], or stops it when it is already playing. */
    fun onPreviewSound(id: String) = togglePreview(id)
}
