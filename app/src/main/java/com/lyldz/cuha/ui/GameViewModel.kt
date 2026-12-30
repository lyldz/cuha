package com.lyldz.cuha.ui

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lyldz.cuha.BuildConfig
import com.lyldz.cuha.audio.HapticEngine
import com.lyldz.cuha.audio.SoundEngine
import com.lyldz.cuha.data.CuhaSettings
import com.lyldz.cuha.data.PushSensitivity
import com.lyldz.cuha.data.ReleaseInfo
import com.lyldz.cuha.data.SettingsStore
import com.lyldz.cuha.data.StrokeMode
import com.lyldz.cuha.data.Updater
import com.lyldz.cuha.physics.AimGuideLevel
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.render.BilliardsGLView
import com.lyldz.cuha.render.BilliardsWorldController
import com.lyldz.cuha.render.HudSnapshot
import com.lyldz.cuha.render.TableTheme
import com.lyldz.cuha.rules.AiDifficulty
import com.lyldz.cuha.rules.GameMode
import com.lyldz.cuha.rules.PracticePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val info: ReleaseInfo) : UpdateStatus
    data object Downloading : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

@Immutable
data class GameUiState(
    val settings: CuhaSettings = CuhaSettings(),
    val hud: HudSnapshot = HudSnapshot(),
    val showModeDialog: Boolean = true,
    val showSettingsSheet: Boolean = false,
    val showTipPicker: Boolean = false,
    val showPresetsSheet: Boolean = false,
    val updateStatus: UpdateStatus = UpdateStatus.Idle
)

sealed interface GameUiEffect {
    data class LaunchIntent(val intent: Intent) : GameUiEffect
}

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsStore(application)
    private val soundEngine = SoundEngine(application)
    val hapticEngine = HapticEngine(application)

    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val _effects = Channel<GameUiEffect>(Channel.BUFFERED)
    val effects: Flow<GameUiEffect> = _effects.receiveAsFlow()

    private var glViewRef: BilliardsGLView? = null
    private var updateCheckJob: Job? = null
    private var updateGeneration = 0L
    private var updateCheckStarted: CompletableDeferred<Unit>? = null
    private var downloadJob: Job? = null

    val controller: BilliardsWorldController = BilliardsWorldController(
        soundEngine = soundEngine,
        hapticEngine = hapticEngine,
        postToGlThread = { block -> glViewRef?.queueEvent(block) },
        onHudUpdated = { snapshot ->
            _state.update { it.copy(hud = snapshot) }
        }
    )

    init {
        viewModelScope.launch {
            settingsStore.settings
                .catch { error ->
                    if (error is CancellationException) throw error
                    _state.update { it.copy(settings = CuhaSettings()) }
                }
                .collect { loaded ->
                    try {
                        _state.update { it.copy(settings = loaded) }
                        val gl = glViewRef
                        if (gl != null) {
                            gl.queueEvent { controller.applySettings(loaded) }
                        } else {
                            controller.applySettings(loaded)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Tek bir hatalı yayın collector akışını öldürmemeli
                    }
                }
        }
    }

    fun attachGlView(view: BilliardsGLView) {
        glViewRef = view
    }

    fun startNewGame(mode: GameMode, difficulty: AiDifficulty = _state.value.hud.aiDifficulty) {
        _state.update { it.copy(showModeDialog = false, showPresetsSheet = false) }
        glViewRef?.queueEvent { controller.startNewGame(mode, difficulty) }
            ?: controller.startNewGame(mode, difficulty)
    }

    fun loadPracticePreset(preset: PracticePreset) {
        _state.update { it.copy(showPresetsSheet = false, showModeDialog = false) }
        glViewRef?.queueEvent { controller.loadPracticePreset(preset) }
            ?: controller.loadPracticePreset(preset)
    }

    fun undoPracticeShot() {
        glViewRef?.queueEvent { controller.undoPracticeShot() }
    }

    fun replayPracticeShot() {
        glViewRef?.queueEvent { controller.replayPracticeShot() }
    }

    fun adjustAzimuthDelta(deltaRad: Double) {
        glViewRef?.queueEvent { controller.adjustAzimuthDelta(deltaRad) }
    }

    fun setElevationDeg(deg: Float) {
        glViewRef?.queueEvent { controller.setElevationDeg(deg) }
    }

    fun setTipOffset(x: Double, y: Double) {
        glViewRef?.queueEvent { controller.setTipOffset(x, y) }
    }

    fun resetTipOffset() {
        glViewRef?.queueEvent { controller.resetTipOffset() }
    }

    fun setCuePullbackNormalized(norm: Float) {
        glViewRef?.queueEvent { controller.setCuePullbackNormalized(norm) }
    }

    fun fireShot(speedMps: Double) {
        _state.update { it.copy(showTipPicker = false) }
        glViewRef?.queueEvent { controller.firePlayerShot(speedMps) }
    }

    fun setShowModeDialog(show: Boolean) {
        _state.update { it.copy(showModeDialog = show) }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _state.update { it.copy(showSettingsSheet = show) }
    }

    fun toggleTipPicker() {
        _state.update { it.copy(showTipPicker = !it.showTipPicker) }
    }

    fun setShowTipPicker(show: Boolean) {
        _state.update { it.copy(showTipPicker = show) }
    }

    fun setShowPresetsSheet(show: Boolean) {
        _state.update { it.copy(showPresetsSheet = show) }
    }

    fun toggleStrokeModeQuick() {
        updateSettings { current ->
            current.copy(
                strokeMode = if (current.strokeMode == StrokeMode.DYNAMIC_PUSH) {
                    StrokeMode.CLASSIC_PULLBACK
                } else {
                    StrokeMode.DYNAMIC_PUSH
                }
            )
        }
        // Haptics bayrağı toggle tarafından değiştirilmediği için mevcut state değeri güvenli.
        hapticEngine.tick(_state.value.settings.hapticsEnabled)
    }

    fun setTheme(theme: TableTheme) = updateSettings { it.copy(tableTheme = theme) }
    fun setTableSize(size: TableSize) = updateSettings { it.copy(tableSize = size) }
    fun setPhysicsProfile(profile: PhysicsProfile) = updateSettings { it.copy(physicsProfile = profile) }
    fun setStrokeMode(mode: StrokeMode) = updateSettings { it.copy(strokeMode = mode) }
    fun setPushSensitivity(sens: PushSensitivity) = updateSettings { it.copy(pushSensitivity = sens) }
    fun setAimGuideLevel(level: AimGuideLevel) = updateSettings { it.copy(aimGuideLevel = level) }
    fun setCallPocketEnabled(enabled: Boolean) = updateSettings { it.copy(callPocketEnabled = enabled) }
    fun setLeftHandedLayout(enabled: Boolean) = updateSettings { it.copy(leftHandedLayout = enabled) }
    fun setShowTelemetry(enabled: Boolean) = updateSettings { it.copy(showTelemetry = enabled) }
    fun setSoundEnabled(enabled: Boolean) = updateSettings { it.copy(soundEnabled = enabled) }
    fun setHapticsEnabled(enabled: Boolean) = updateSettings { it.copy(hapticsEnabled = enabled) }

    private fun updateSettings(transform: (CuhaSettings) -> CuhaSettings) {
        viewModelScope.launch {
            try {
                settingsStore.update(transform)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // DataStore yazımı başarısız olsa bile uygulama akışı çökmesin
            }
        }
    }

    fun checkForUpdates() {
        if (_state.value.updateStatus == UpdateStatus.Downloading) return
        val previousJob = updateCheckJob
        val previousStarted = updateCheckStarted
        val previousWasActive = previousJob != null && !previousJob.isCompleted
        // Yeni kontrol önce eski kontrol işini iptal eder.
        previousJob?.cancel()
        val generation = ++updateGeneration
        _state.update { it.copy(updateStatus = UpdateStatus.Checking) }
        val started = CompletableDeferred<Unit>()
        updateCheckStarted = started
        updateCheckJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (previousWasActive) {
                // İptal edilen eski isteğin ağ çağrısına girmesini bekle; istek sırası
                // deterministik kalsın.
                withTimeoutOrNull(UPDATE_RESTART_WAIT_TIMEOUT_MS) {
                    previousStarted?.await()
                }
                delay(UPDATE_RESTART_ORDER_DELAY_MS)
            }
            // Ağ çağrısı bloklayıcıdır; iptal edilen eski işin yanıtı generation guard ile yok sayılır.
            val result = withContext(NonCancellable) {
                Updater.checkLatestInternal(BuildConfig.VERSION_NAME) {
                    started.complete(Unit)
                }
            }
            if (generation != updateGeneration || !isActive) return@launch
            result
                .onSuccess { rel ->
                    _state.update {
                        it.copy(
                            updateStatus = if (rel == null) UpdateStatus.UpToDate else UpdateStatus.Available(rel)
                        )
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) return@onFailure
                    _state.update {
                        it.copy(updateStatus = UpdateStatus.Error(e.message ?: "Hata"))
                    }
                }
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        if (downloadJob?.isActive == true) return
        _state.update { it.copy(updateStatus = UpdateStatus.Downloading) }
        downloadJob = viewModelScope.launch {
            Updater.downloadAndInstallIntent(getApplication(), release)
                .onSuccess { intent ->
                    _state.update { it.copy(updateStatus = UpdateStatus.Idle) }
                    _effects.send(GameUiEffect.LaunchIntent(intent))
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(updateStatus = UpdateStatus.Error(e.message ?: "İndirilemedi"))
                    }
                }
        }
    }

    override fun onCleared() {
        updateCheckJob?.cancel()
        downloadJob?.cancel()
        super.onCleared()
        controller.dispose()
        soundEngine.release()
    }

    private companion object {
        const val UPDATE_RESTART_WAIT_TIMEOUT_MS = 250L
        const val UPDATE_RESTART_ORDER_DELAY_MS = 5L
    }
}
