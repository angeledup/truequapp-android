package com.truequapp.feature.chat.mvi

import androidx.lifecycle.viewModelScope
import com.truequapp.core.common.dispatcher.DispatcherProvider
import com.truequapp.core.common.mvi.BaseViewModel
import com.truequapp.core.database.entity.TruequeConOfertas
import com.truequapp.core.datastore.UserSessionDataStore
import com.truequapp.core.domain.model.TradeModality
import com.truequapp.core.domain.model.TradeProposal
import com.truequapp.core.domain.model.TradeStatus
import com.truequapp.core.domain.rules.BusinessRuleException
import com.truequapp.core.domain.rules.ChatAccessPermission
import com.truequapp.core.domain.rules.ValidateDirectChatAccessUseCase
import com.truequapp.core.network.websocket.SocketConnectionState
import com.truequapp.core.network.websocket.SocketManager
import com.truequapp.core.database.storage.UserPublicationStorage
import com.truequapp.feature.chat.data.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * ViewModel que gestiona la sala de chat privado transaccional en tiempo real vía WebSockets (CU018).
 * Hace cumplir con rigor la regla RN-03: Restricción de Contacto Directo y Ventana de Auditoría de 48 Horas.
 */
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val validateDirectChatAccessUseCase: ValidateDirectChatAccessUseCase = ValidateDirectChatAccessUseCase(),
    private val socketManager: SocketManager,
    private val userSessionDataStore: UserSessionDataStore,
    private val dispatchers: DispatcherProvider,
    private val chatRepository: ChatRepository? = null,
    private val userPublicationStorage: UserPublicationStorage? = null
) : BaseViewModel<ChatUiState, ChatUiEvent, ChatUiEffect>(ChatUiState()) {

    private val inMemoryProposals = mutableListOf<TradeProposal>()

    init {
        observeSocketConnection()
    }

    private fun observeSocketConnection() {
        viewModelScope.launch(dispatchers.main) {
            socketManager.connectionState.collect { connState ->
                setState {
                    copy(isConnected = connState == SocketConnectionState.CONNECTED)
                }
            }
        }
    }

    override fun onEvent(event: ChatUiEvent) {
        when (event) {
            is ChatUiEvent.InitChat -> initChat(event.proposalId, event.currentUserId)
            is ChatUiEvent.OnMessageInputChanged -> handleMessageInputChanged(event.text)
            is ChatUiEvent.SendMessage -> handleSendMessage()
            is ChatUiEvent.SendTypingStatus -> handleSendTypingStatus(event.isTyping)
            is ChatUiEvent.ReceiveMessage -> handleReceiveMessage(event.message)
            is ChatUiEvent.OtherUserTypingChanged -> setState { copy(isOtherUserTyping = event.isTyping) }
            is ChatUiEvent.SendAppointmentProposal -> handleSendAppointmentProposal(
                event.proposalId,
                event.zoneId,
                event.zoneName,
                event.zoneAddress,
                event.date,
                event.time
            )
            is ChatUiEvent.AcceptAppointment -> handleAcceptAppointment(
                event.messageId,
                event.zoneName,
                event.date,
                event.time
            )
            is ChatUiEvent.RejectAppointment -> handleRejectAppointment(
                event.messageId,
                event.zoneName,
                event.date,
                event.time
            )
            is ChatUiEvent.OnConfirmationCodeInputChanged -> handleConfirmationCodeInputChanged(event.code)
            is ChatUiEvent.ValidateConfirmationCode -> handleValidateConfirmationCode()
            is ChatUiEvent.OnReportTradeDispute -> handleReportTradeDispute()
            is ChatUiEvent.OnRescheduleAppointment -> handleRescheduleAppointment()
            is ChatUiEvent.DismissError -> setState { copy(errorMessage = null) }
        }
    }

    private fun initChat(proposalId: String, currentUserId: String) {
        viewModelScope.launch(dispatchers.io) {
            val sessionEmail = userSessionDataStore.sessionFlow.firstOrNull()?.userEmail
            val resolvedUserId = if (currentUserId.isNotBlank()) currentUserId else sessionEmail.orEmpty()

            var dbProposal = chatRepository?.getProposalById(proposalId)
            if (dbProposal == null && chatRepository != null && resolvedUserId.isNotBlank()) {
                try {
                    chatRepository.syncConversationsFromCloud(resolvedUserId)
                    dbProposal = chatRepository.getProposalById(proposalId)
                } catch (_: Exception) {}
            }

            val proposal = if (dbProposal != null) {
                mapToTradeProposal(dbProposal)
            } else {
                inMemoryProposals.find { it.id == proposalId }
            }

            val userIdForValidation = if (proposal != null) {
                if (proposal.requesterUserId.equals(resolvedUserId, ignoreCase = true) || proposal.receiverUserId.equals(resolvedUserId, ignoreCase = true)) {
                    resolvedUserId
                } else if (!sessionEmail.isNullOrBlank() && (proposal.requesterUserId.equals(sessionEmail, ignoreCase = true) || proposal.receiverUserId.equals(sessionEmail, ignoreCase = true))) {
                    sessionEmail
                } else {
                    resolvedUserId
                }
            } else {
                resolvedUserId
            }

            try {
                // Regla RN-03: Validación canónica de acceso al chat
                val permission = validateDirectChatAccessUseCase(
                    userId = userIdForValidation,
                    activeProposal = proposal
                )

                val isReadOnly = permission == ChatAccessPermission.SOLO_LECTURA_HISTORIAL
                val otherUserId = if (proposal?.requesterUserId == resolvedUserId) proposal.receiverUserId else proposal?.requesterUserId.orEmpty()
                val otherUserName = if (otherUserId == "usr_alpha") "GamerAlpha" else otherUserId.substringBefore("@").ifBlank { "ColegaTruequero" }

                val allItems = userPublicationStorage?.loadPublishedItems().orEmpty()
                val itemMap = allItems.associateBy { it.id }

                val offeredIds = proposal?.offeredItemIds.orEmpty().ifEmpty {
                    dbProposal?.ofertaA?.articulosIds?.split(",")?.filter { it.isNotBlank() }.orEmpty()
                }
                val targetId = proposal?.targetItemId ?: dbProposal?.ofertaB?.articulosIds.orEmpty()

                val photosA = offeredIds.flatMap { id -> itemMap[id]?.imagesWebP.orEmpty() }
                val photosB = itemMap[targetId]?.imagesWebP.orEmpty()

                val stableCode = (kotlin.math.abs("${proposalId}:${resolvedUserId}".hashCode()) % 900000 + 100000).toString()
                val isCompleted = dbProposal?.trueque?.estado == "COMPLETADO" || proposal?.status == TradeStatus.COMPLETADO

                setState {
                    copy(
                        proposalId = proposalId,
                        currentUserId = resolvedUserId,
                        otherUserId = otherUserId,
                        otherUserName = otherUserName,
                        permission = permission,
                        isReadOnly = isReadOnly,
                        isAccessDenied = false,
                        errorMessage = null,
                        offerAPhotoUrls = photosA,
                        offerBPhotoUrls = photosB,
                        myConfirmationCode = stableCode,
                        isTradeCompleted = isCompleted
                    )
                }

                if (chatRepository != null) {
                    launch(dispatchers.io) {
                        try {
                            chatRepository.sendConfirmationCode(proposalId, resolvedUserId, stableCode)
                        } catch (_: Exception) {}
                    }
                    launch(dispatchers.main) {
                        chatRepository.getMessagesForProposal(proposalId, resolvedUserId).collectLatest { dbMsgs ->
                            if (dbMsgs.isNotEmpty()) {
                                setState { copy(messages = dbMsgs) }
                            }
                        }
                    }
                    launch(dispatchers.io) {
                        chatRepository.markAsRead(proposalId, resolvedUserId)
                    }
                    launch(dispatchers.io) {
                        while (isActive) {
                            try {
                                chatRepository.syncMessagesFromCloud(proposalId)
                            } catch (_: Exception) {}
                            delay(3000)
                        }
                    }
                } else {
                    setState { copy(messages = emptyList()) }
                }

                // Unirse a sala de chat si no está denegado
                socketManager.joinRoom("trade_chat_$proposalId")
                listenToChatEvents(proposalId)

            } catch (e: BusinessRuleException.UnauthorizedChatAccessException) {
                setState {
                    copy(
                        proposalId = proposalId,
                        currentUserId = resolvedUserId,
                        isAccessDenied = true,
                        errorMessage = e.message ?: "Acceso restringido por la regla RN-03."
                    )
                }
                sendEffect(ChatUiEffect.ShowToast("RN-03: No tienes autorización para acceder a este chat."))
            }
        }
    }

    private fun mapToTradeProposal(t: TruequeConOfertas): TradeProposal {
        val ofA = t.ofertaA
        val ofB = t.ofertaB
        val offeredList = ofA?.articulosIds?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        val target = ofB?.articulosIds?.split(",")?.firstOrNull() ?: ""
        val coins = ofA?.truequeCoins ?: 0.0
        val statusEnum = try {
            TradeStatus.valueOf(t.trueque.estado)
        } catch (e: Exception) {
            TradeStatus.PENDIENTE
        }
        return TradeProposal(
            id = t.trueque.id,
            requesterUserId = t.trueque.usuarioACorreo,
            receiverUserId = t.trueque.usuarioBCorreo,
            offeredItemIds = offeredList,
            targetItemId = target,
            compensatoryTruequeCoins = coins,
            modality = TradeModality.DIRECTO_1_A_1,
            status = statusEnum,
            createdAtEpochMs = t.trueque.fechaCreacion
        )
    }

    private fun listenToChatEvents(proposalId: String) {
        viewModelScope.launch(dispatchers.main) {
            socketManager.listenToEvent("receive_message").collect { payload ->
                if (payload.isNotBlank()) {
                    val incoming = ChatMessageItem(
                        id = "msg_${System.currentTimeMillis()}",
                        proposalId = proposalId,
                        senderId = currentState.otherUserId,
                        senderName = currentState.otherUserName,
                        content = payload,
                        timestampEpochMs = System.currentTimeMillis(),
                        isDelivered = true,
                        isRead = true,
                        isFromMe = false
                    )
                    handleReceiveMessage(incoming)
                }
            }
        }

        viewModelScope.launch(dispatchers.main) {
            socketManager.listenToEvent("typing_indicator").collect { isTypingPayload ->
                val isTyping = isTypingPayload.toBooleanStrictOrNull() ?: false
                setState { copy(isOtherUserTyping = isTyping) }
            }
        }
    }

    private fun handleMessageInputChanged(text: String) {
        setState { copy(messageInput = text) }
        handleSendTypingStatus(text.isNotBlank())
    }

    private fun handleSendTypingStatus(isTyping: Boolean) {
        if (!currentState.isReadOnly && !currentState.isAccessDenied) {
            socketManager.emitEvent("typing_indicator", isTyping)
        }
    }

    private fun handleSendMessage() {
        val state = currentState
        if (state.isReadOnly) {
            setState { copy(errorMessage = "El trueque ha finalizado. La conversación está en modo solo lectura de auditoría (48h).") }
            return
        }
        if (state.isAccessDenied) {
            setState { copy(errorMessage = "No tienes permiso para enviar mensajes en este trueque (RN-03).") }
            return
        }

        val text = state.messageInput.trim()
        if (text.isBlank()) return

        val message = ChatMessageItem(
            id = "msg_${System.currentTimeMillis()}",
            proposalId = state.proposalId,
            senderId = state.currentUserId,
            senderName = "Yo",
            content = text,
            timestampEpochMs = System.currentTimeMillis(),
            isDelivered = true,
            isRead = false,
            isFromMe = true
        )

        setState {
            copy(
                messages = messages + message,
                messageInput = ""
            )
        }

        viewModelScope.launch(dispatchers.io) {
            chatRepository?.sendMessage(
                proposalId = state.proposalId,
                senderEmail = state.currentUserId,
                receiverEmail = state.otherUserId,
                content = text
            )
        }

        socketManager.emitEvent("send_message", text)
        sendEffect(ChatUiEffect.ScrollToBottom)
    }

    private fun handleReceiveMessage(message: ChatMessageItem) {
        setState {
            copy(messages = messages + message)
        }
        viewModelScope.launch(dispatchers.io) {
            chatRepository?.saveIncomingMessage(
                proposalId = message.proposalId,
                senderEmail = message.senderId,
                receiverEmail = currentState.currentUserId,
                content = message.content
            )
        }
        sendEffect(ChatUiEffect.ScrollToBottom)
        socketManager.emitEvent("message_read", message.id)
    }

    private fun handleSendAppointmentProposal(
        proposalId: String,
        zoneId: String,
        zoneName: String,
        zoneAddress: String,
        date: String,
        time: String
    ) {
        val state = currentState
        val propId = if (state.proposalId.isNotBlank()) state.proposalId else proposalId
        val content = AppointmentMessageHelper.format(
            zoneId = zoneId,
            zoneName = zoneName,
            zoneAddress = zoneAddress,
            date = date,
            time = time,
            status = "PENDIENTE"
        )

        val message = ChatMessageItem(
            id = "msg_${System.currentTimeMillis()}",
            proposalId = propId,
            senderId = state.currentUserId,
            senderName = "Yo",
            content = content,
            timestampEpochMs = System.currentTimeMillis(),
            isDelivered = true,
            isRead = false,
            isFromMe = true
        )

        setState {
            copy(messages = messages + message)
        }

        viewModelScope.launch(dispatchers.io) {
            chatRepository?.sendMessage(
                proposalId = propId,
                senderEmail = state.currentUserId,
                receiverEmail = state.otherUserId,
                content = content,
                customMessageId = message.id
            )
        }

        socketManager.emitEvent("send_message", content)
        sendEffect(ChatUiEffect.ScrollToBottom)
        sendEffect(ChatUiEffect.ShowToast("Propuesta de cita enviada a $zoneName"))
    }

    private fun handleAcceptAppointment(
        messageId: String,
        zoneName: String,
        date: String,
        time: String
    ) {
        val state = currentState
        val msg = state.messages.find { it.id == messageId }
        val cardData = msg?.let { AppointmentMessageHelper.parse(it.content) }
        val resolvedDate = date.ifBlank { cardData?.date.orEmpty().ifBlank { "Hoy" } }
        val updatedContent = AppointmentMessageHelper.format(
            zoneId = cardData?.zoneId.orEmpty(),
            zoneName = zoneName,
            zoneAddress = cardData?.zoneAddress.orEmpty(),
            date = resolvedDate,
            time = time,
            status = "ACEPTADA"
        )

        // 1. Desactivar interacción de la tarjeta (modo solo lectura para ambos)
        setState {
            copy(
                messages = messages.map {
                    if (it.id == messageId) it.copy(content = updatedContent) else it
                }
            )
        }

        viewModelScope.launch(dispatchers.io) {
            chatRepository?.updateMessageContent(
                proposalId = state.proposalId,
                messageId = messageId,
                newContent = updatedContent,
                senderEmail = state.currentUserId,
                receiverEmail = state.otherUserId
            )
            // 2. Cambiar el estado del trueque a EN_ENTREGA (visible fuera del chat)
            chatRepository?.updateTradeStatus(state.proposalId, "EN_ENTREGA")
        }

        // Notificación estilo Pop-up (no como mensaje de texto en el chat)
        sendEffect(
            ChatUiEffect.ShowAppointmentPopup(
                title = "¡Cita Confirmada!",
                message = "Has aceptado la cita presencial en:\n\n📍 $zoneName\n📅 $resolvedDate\n⏰ $time\n\nEl estado del trueque se ha actualizado a EN ENTREGA.",
                isSuccess = true
            )
        )
    }

    private fun handleRejectAppointment(
        messageId: String,
        zoneName: String,
        date: String,
        time: String
    ) {
        val state = currentState

        // 1. Eliminar la tarjeta del chat
        setState {
            copy(messages = messages.filter { it.id != messageId })
        }

        viewModelScope.launch(dispatchers.io) {
            chatRepository?.deleteMessage(state.proposalId, messageId)
        }

        // Notificación estilo Pop-up (no como mensaje de texto en el chat)
        sendEffect(
            ChatUiEffect.ShowAppointmentPopup(
                title = "Propuesta de Cita Rechazada",
                message = "Has rechazado la propuesta de cita en $zoneName para el $date a las $time.",
                isSuccess = false
            )
        )
    }

    private fun handleConfirmationCodeInputChanged(code: String) {
        val filtered = code.filter { it.isDigit() }.take(6)
        setState { copy(enteredConfirmationCode = filtered, confirmationStatusMessage = null) }
    }

    private fun handleValidateConfirmationCode() {
        val state = currentState
        val code = state.enteredConfirmationCode.trim()
        if (code.length != 6) {
            setState { copy(confirmationStatusMessage = "Introduce un código válido de 6 dígitos.") }
            return
        }
        setState { copy(isConfirmationLoading = true, confirmationStatusMessage = null) }

        viewModelScope.launch(dispatchers.io) {
            val result = chatRepository?.sendConfirmationCode(
                proposalId = state.proposalId,
                userId = state.currentUserId,
                myCode = state.myConfirmationCode,
                enteredCode = code
            ) ?: run {
                val otherCode = (kotlin.math.abs("${state.proposalId}:${state.otherUserId}".hashCode()) % 900000 + 100000).toString()
                val isValid = code == otherCode
                com.truequapp.feature.chat.data.ConfirmationValidationResult(
                    isValid = isValid,
                    isTradeCompleted = isValid,
                    message = if (isValid) "¡Código verificado! Trueque completado exitosamente." else "El código ingresado no coincide con el de la contraparte."
                )
            }

            withContext(dispatchers.main) {
                if (result.isValid) {
                    setState {
                        copy(
                            isConfirmationLoading = false,
                            hasValidatedOtherCode = true,
                            isTradeCompleted = result.isTradeCompleted,
                            confirmationStatusMessage = result.message
                        )
                    }
                    sendEffect(ChatUiEffect.ShowToast(result.message))
                    if (result.isTradeCompleted) {
                        sendEffect(
                            ChatUiEffect.ShowAppointmentPopup(
                                title = "¡Trueque Completado con Éxito! 🎉",
                                message = "Ambas partes han validado los códigos de entrega presencial. La transacción ha concluido satisfactoriamente.",
                                isSuccess = true
                            )
                        )
                    }
                } else {
                    setState {
                        copy(
                            isConfirmationLoading = false,
                            confirmationStatusMessage = result.message
                        )
                    }
                    sendEffect(ChatUiEffect.ShowToast(result.message))
                }
            }
        }
    }

    private fun handleReportTradeDispute() {
        sendEffect(ChatUiEffect.NavigateToDispute(currentState.proposalId))
    }

    private fun handleRescheduleAppointment() {
        sendEffect(ChatUiEffect.NavigateToReschedule)
    }

    override fun onCleared() {
        super.onCleared()
        if (currentState.proposalId.isNotBlank()) {
            socketManager.leaveRoom("trade_chat_${currentState.proposalId}")
        }
    }

    // Métodos para facilitar pruebas unitarias
    fun addTestProposal(proposal: TradeProposal) {
        inMemoryProposals.add(proposal)
    }
}
