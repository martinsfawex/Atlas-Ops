package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DropClaim
import com.example.data.GameRepository
import com.example.data.MapLibrary
import com.example.data.MatchRoom
import com.example.data.PlayerPresence
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AtlasEvent {
    data class ShowMessage(val message: String) : AtlasEvent
    data class EnterMatch(val mapId: String, val roomCode: String?) : AtlasEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class AtlasViewModel(
    private val repository: GameRepository,
    val currentUserId: String,
    defaultCallsign: String,
) : ViewModel() {

    private val _selectedMapId = MutableStateFlow(MapLibrary.miamiBay.id)
    val selectedMapId: StateFlow<String> = _selectedMapId.asStateFlow()

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<AtlasEvent>()
    val events: SharedFlow<AtlasEvent> = _events.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Profile stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myRoomsState: StateFlow<UiState<List<MatchRoom>>> = repository.observeMyRooms(currentUserId)
        .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Rooms stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load rooms"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val currentRoom: StateFlow<MatchRoom?> = _activeRoomCode
        .flatMapLatest { code ->
            if (code == null) flowOf(null)
            else repository.observeRoom(code).catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Active room error", fsError ?: error)
                emit(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val remotePlayers: StateFlow<List<PlayerPresence>> = _activeRoomCode
        .flatMapLatest { code ->
            if (code == null) flowOf(emptyList())
            else repository.observePlayersInRoom(code, currentUserId).catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Players stream error", fsError ?: error)
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dropClaims: StateFlow<List<DropClaim>> = _activeRoomCode
        .flatMapLatest { code ->
            if (code == null) flowOf(emptyList())
            else repository.observeDropClaims(code, currentUserId).catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Drop claims error", fsError ?: error)
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureProfile(defaultCallsign)
        }
    }

    fun selectMap(mapId: String) {
        _selectedMapId.value = mapId
        val room = currentRoom.value
        if (room != null && room.hostUid == currentUserId && room.status == "LOBBY") {
            viewModelScope.launch {
                repository.updateRoomMap(room.roomCode, mapId)
            }
        }
    }

    fun createSquadRoom() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createRoom(_selectedMapId.value)
            _isBusy.value = false
            result.onSuccess { room ->
                _activeRoomCode.value = room.roomCode
                _events.emit(AtlasEvent.ShowMessage("Squad room ${room.roomCode} created!"))
            }.onFailure { err ->
                _events.emit(AtlasEvent.ShowMessage(err.message ?: "Could not create room"))
            }
        }
    }

    fun joinSquadRoom(rawCode: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.joinRoomByCode(rawCode)
            _isBusy.value = false
            result.onSuccess { room ->
                _activeRoomCode.value = room.roomCode
                _selectedMapId.value = room.mapId
                _events.emit(AtlasEvent.ShowMessage("Joined room ${room.roomCode}"))
            }.onFailure { err ->
                _events.emit(AtlasEvent.ShowMessage(err.message ?: "Could not join room"))
            }
        }
    }

    fun selectExistingRoom(room: MatchRoom) {
        _activeRoomCode.value = room.roomCode
        _selectedMapId.value = room.mapId
    }

    fun launchMatchFromRoom() {
        val room = currentRoom.value
        if (room == null) {
            viewModelScope.launch {
                _events.emit(AtlasEvent.EnterMatch(_selectedMapId.value, null))
            }
            return
        }
        viewModelScope.launch {
            if (room.hostUid == currentUserId && room.status == "LOBBY") {
                repository.updateRoomStatus(room.roomCode, "ACTIVE")
            }
            _events.emit(AtlasEvent.EnterMatch(room.mapId, room.roomCode))
        }
    }

    fun launchSoloDrop(mapId: String) {
        _selectedMapId.value = mapId
        viewModelScope.launch {
            _events.emit(AtlasEvent.EnterMatch(mapId, null))
        }
    }

    fun leaveActiveRoom() {
        val room = currentRoom.value ?: run {
            _activeRoomCode.value = null
            return
        }
        viewModelScope.launch {
            repository.leaveRoom(room)
            _activeRoomCode.value = null
            _events.emit(AtlasEvent.ShowMessage("Left room ${room.roomCode}"))
        }
    }

    fun publishPresence(roomCode: String, presence: PlayerPresence) {
        val members = currentRoom.value?.memberUids ?: listOf(currentUserId)
        viewModelScope.launch {
            repository.publishPresence(roomCode, members, presence)
        }
    }

    fun handleMerchPickedUp(roomCode: String?, dropId: String, merchId: String) {
        val profile = (profileState.value as? UiState.Success)?.data
        val callsign = profile?.callsign ?: "Agent"
        val currentUnlocked = profile?.unlockedMerchIds ?: listOf("neon_jacket")
        viewModelScope.launch {
            repository.recordMatchProgress(
                addedScore = 250L,
                addedTags = 0L,
                newMerchIds = listOf(merchId),
                currentUnlocked = currentUnlocked,
            )
            if (roomCode != null) {
                val members = currentRoom.value?.memberUids ?: listOf(currentUserId)
                repository.claimDrop(roomCode, dropId, merchId, callsign, members)
            }
        }
    }

    fun handleScoreMilestone(deltaScore: Long, deltaTags: Long) {
        val profile = (profileState.value as? UiState.Success)?.data
        val currentUnlocked = profile?.unlockedMerchIds ?: listOf("neon_jacket")
        viewModelScope.launch {
            repository.recordMatchProgress(
                addedScore = deltaScore,
                addedTags = deltaTags,
                newMerchIds = emptyList(),
                currentUnlocked = currentUnlocked,
            )
        }
    }

    fun equipMerch(merchId: String) {
        viewModelScope.launch {
            repository.equipMerch(merchId).onSuccess {
                _events.emit(AtlasEvent.ShowMessage("Merch equipped!"))
            }.onFailure {
                _events.emit(AtlasEvent.ShowMessage("Could not equip item"))
            }
        }
    }

    fun updateCallsign(callsign: String) {
        viewModelScope.launch {
            repository.updateCallsign(callsign).onSuccess {
                _events.emit(AtlasEvent.ShowMessage("Callsign updated"))
            }.onFailure {
                _events.emit(AtlasEvent.ShowMessage(it.message ?: "Invalid callsign"))
            }
        }
    }

    private companion object {
        const val TAG = "AtlasViewModel"
    }
}
