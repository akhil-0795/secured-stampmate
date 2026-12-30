package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BusinessInfo
import com.example.data.LoyaltyProgramRow
import com.example.data.SupabaseClient
import com.example.data.UserSession
import com.example.domain.AuthErrors
import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.domain.validateAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val loading: Boolean = false,
    val errors: AuthErrors = AuthErrors(),
    val authError: String? = null,
    val statusMessage: String? = null,
)

data class OwnerUiState(
    val loading: Boolean = false,
    val saving: Boolean = false,
    val business: BusinessInfo? = null,
    val programs: List<LoyaltyProgramRow> = emptyList(),
    val error: String? = null,
    val message: String? = null,
)

data class AppUiState(
    val activeRole: Role? = null,
    val session: UserSession? = null,
    val auth: AuthUiState = AuthUiState(),
    val owner: OwnerUiState = OwnerUiState(),
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val supabase = SupabaseClient(application.applicationContext)

    private val _uiState = MutableStateFlow(
        AppUiState(session = supabase.getCurrentSession())
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    fun enterPreview(role: Role) {
        _uiState.update {
            it.copy(
                activeRole = role,
                auth = AuthUiState(),
            )
        }
        if (role == Role.OWNER) {
            refreshOwnerData()
        }
    }

    fun leaveRole() {
        _uiState.update {
            it.copy(
                activeRole = null,
                auth = AuthUiState(),
                owner = OwnerUiState(),
            )
        }
    }

    fun clearAuthFeedback() {
        _uiState.update {
            it.copy(auth = it.auth.copy(authError = null, statusMessage = null))
        }
    }

    fun resetAuthState() {
        _uiState.update { it.copy(auth = AuthUiState()) }
    }

    fun submitAuth(role: Role, mode: AuthMode, fields: AuthFields) {
        val found = validateAuth(mode, fields)
        if (!found.isEmpty) {
            _uiState.update {
                it.copy(auth = AuthUiState(errors = found))
            }
            return
        }

        _uiState.update {
            it.copy(auth = AuthUiState(loading = true))
        }

        viewModelScope.launch {
            try {
                if (mode == AuthMode.REGISTER) {
                    val result = supabase.signUpWithEmail(
                        email = fields.email,
                        password = fields.password,
                        fullName = fields.name,
                    )
                    if (result.session != null) {
                        _uiState.update {
                            it.copy(
                                activeRole = role,
                                session = result.session,
                                auth = AuthUiState(),
                            )
                        }
                        if (role == Role.OWNER) refreshOwnerData()
                    } else {
                        _uiState.update {
                            it.copy(
                                auth = AuthUiState(
                                    statusMessage = "Account created! Please check your email to confirm your account, then log in."
                                )
                            )
                        }
                    }
                } else {
                    val session = supabase.signInWithEmail(
                        email = fields.email,
                        password = fields.password,
                    )
                    _uiState.update {
                        it.copy(
                            activeRole = role,
                            session = session,
                            auth = AuthUiState(),
                        )
                    }
                    if (role == Role.OWNER) refreshOwnerData()
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        auth = AuthUiState(
                            authError = err.message ?: "Something went wrong. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                supabase.signOut()
            } catch (_: Exception) {
                supabase.clearSession()
            }
            _uiState.update {
                AppUiState(session = null, activeRole = null)
            }
        }
    }

    fun refreshOwnerData() {
        val currentSession = supabase.getCurrentSession()
        if (currentSession == null) {
            _uiState.update {
                it.copy(
                    session = null,
                    owner = OwnerUiState(loading = false, business = null, programs = emptyList()),
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                session = currentSession,
                owner = it.owner.copy(loading = true, error = null),
            )
        }

        viewModelScope.launch {
            try {
                val businesses = supabase.getMyBusinesses()
                val first = businesses.firstOrNull()
                val programs = if (first != null) {
                    supabase.getBusinessPrograms(first.id)
                } else {
                    emptyList()
                }
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            loading = false,
                            business = first,
                            programs = programs,
                        )
                    )
                }
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            loading = false,
                            error = err.message ?: "Could not load business profile.",
                        )
                    )
                }
            }
        }
    }

    fun registerBusiness(name: String, description: String, address: String) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update {
                it.copy(owner = it.owner.copy(error = "Business name is required."))
            }
            return
        }

        _uiState.update {
            it.copy(owner = it.owner.copy(saving = true, error = null, message = null))
        }

        viewModelScope.launch {
            try {
                supabase.registerBusiness(
                    name = trimmedName,
                    description = description.trim().ifEmpty { null },
                    address = address.trim().ifEmpty { null },
                )
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            message = "Business registered!",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            error = err.message ?: "Could not register business.",
                        )
                    )
                }
            }
        }
    }

    fun saveLoyaltyProgram(threshold: Int, rewardTitle: String) {
        val business = _uiState.value.owner.business ?: return
        val trimmedReward = rewardTitle.trim()
        if (trimmedReward.isEmpty()) return

        _uiState.update {
            it.copy(owner = it.owner.copy(saving = true, error = null, message = null))
        }

        viewModelScope.launch {
            try {
                val existingPrograms = _uiState.value.owner.programs
                val nextVersion = if (existingPrograms.isNotEmpty()) {
                    existingPrograms.first().version + 1
                } else {
                    1
                }
                supabase.createLoyaltyProgram(
                    businessId = business.id,
                    version = nextVersion,
                    title = "Buy $threshold, get $trimmedReward",
                    ruleType = "stamps",
                    threshold = threshold,
                    rewardTitle = trimmedReward,
                )
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            message = "Saved offer version $nextVersion!",
                        )
                    )
                }
                refreshOwnerData()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        owner = it.owner.copy(
                            saving = false,
                            error = err.message ?: "Could not save loyalty offer.",
                        )
                    )
                }
            }
        }
    }

    fun clearOwnerMessages() {
        _uiState.update {
            it.copy(owner = it.owner.copy(error = null, message = null))
        }
    }
}
