package com.truequapp.feature.chat

import com.truequapp.core.common.dispatcher.DispatcherProvider
import com.truequapp.core.datastore.UserSessionDataStore
import com.truequapp.core.datastore.model.UserSession
import com.truequapp.core.domain.model.TradeModality
import com.truequapp.core.domain.model.TradeProposal
import com.truequapp.core.domain.model.TradeStatus
import com.truequapp.core.domain.rules.ChatAccessPermission
import com.truequapp.core.domain.rules.ValidateDirectChatAccessUseCase
import com.truequapp.core.network.websocket.SocketManager
import com.truequapp.feature.chat.mvi.ChatMessageItem
import com.truequapp.feature.chat.mvi.ChatUiEvent
import com.truequapp.feature.chat.mvi.ChatViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class FakeChatDataStore : UserSessionDataStore {
    private val _session = MutableStateFlow(
        UserSession(userId = "usr_current", userEmail = "current@truequapp.com", isKycVerified = true)
    )
    override val sessionFlow: Flow<UserSession> = _session
    override suspend fun saveTokens(accessToken: String, refreshToken: String) {}
    override suspend fun saveUser(
        userId: String,
        email: String,
        isKycVerified: Boolean,
        name: String,
        photoUrl: String?,
        authProvider: String
    ) {}
    override suspend fun getAccessToken(): String? = null
    override suspend fun getRefreshToken(): String? = null
    override suspend fun clearSession() {}
}

class TestChatDispatcherProvider(private val dispatcher: TestDispatcher) : DispatcherProvider {
    override val main: CoroutineDispatcher get() = dispatcher
    override val io: CoroutineDispatcher get() = dispatcher
    override val default: CoroutineDispatcher get() = dispatcher
    override val unconfined: CoroutineDispatcher get() = dispatcher
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers = TestChatDispatcherProvider(testDispatcher)
    private val dataStore = FakeChatDataStore()
    private val socketManager = SocketManager()

    private lateinit var viewModel: ChatViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = ChatViewModel(
            validateDirectChatAccessUseCase = ValidateDirectChatAccessUseCase(),
            socketManager = socketManager,
            userSessionDataStore = dataStore,
            dispatchers = dispatchers
        )
        viewModel.addTestProposal(
            TradeProposal(
                id = "prop_active_01",
                requesterUserId = "usr_current",
                receiverUserId = "usr_beta",
                offeredItemIds = listOf("item_user_01"),
                targetItemId = "item_002",
                compensatoryTruequeCoins = 100.0,
                modality = TradeModality.HIBRIDO_CON_CREDITOS,
                status = TradeStatus.PENDIENTE
            )
        )
        viewModel.addTestProposal(
            TradeProposal(
                id = "prop_closed_recent",
                requesterUserId = "usr_current",
                receiverUserId = "usr_beta",
                offeredItemIds = listOf("item_user_01"),
                targetItemId = "item_002",
                modality = TradeModality.DIRECTO_1_A_1,
                status = TradeStatus.COMPLETADO,
                createdAtEpochMs = System.currentTimeMillis() - (10 * 60 * 60 * 1000L)
            )
        )
        viewModel.addTestProposal(
            TradeProposal(
                id = "prop_closed_old",
                requesterUserId = "usr_current",
                receiverUserId = "usr_beta",
                offeredItemIds = listOf("item_user_01"),
                targetItemId = "item_002",
                modality = TradeModality.DIRECTO_1_A_1,
                status = TradeStatus.COMPLETADO,
                createdAtEpochMs = System.currentTimeMillis() - (60 * 60 * 60 * 1000L)
            )
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @DisplayName("RN-03: Deniega acceso al chat si no existe propuesta vinculada o el usuario no participa")
    fun chatAccess_deniedForNonParticipants() = runTest(testDispatcher) {
        advanceUntilIdle()

        // Intentar abrir un chat para una propuesta inexistente
        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_non_existent", currentUserId = "usr_intruder"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isAccessDenied, "El acceso debe denegarse según RN-03")
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("RN-03"))
    }

    @Test
    @DisplayName("RN-03: Concede permiso completo de lectura y escritura para propuestas activas")
    fun chatAccess_allowedForActiveProposal() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAccessDenied)
        assertFalse(state.isReadOnly)
        assertEquals(ChatAccessPermission.PERMITIDO_ESCRITURA_Y_LECTURA, state.permission)
        assertTrue(state.messages.isEmpty())
    }

    @Test
    @DisplayName("RN-03: Activa modo solo lectura para propuestas finalizadas dentro de las 48 horas de auditoría")
    fun chatAccess_readOnlyForClosedProposalWithin48Hours() = runTest(testDispatcher) {
        advanceUntilIdle()

        // prop_closed_recent fue finalizada hace 10 horas (< 48h)
        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_closed_recent", currentUserId = "usr_current"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isAccessDenied)
        assertTrue(state.isReadOnly, "Debe estar en modo solo lectura de auditoría")
        assertEquals(ChatAccessPermission.SOLO_LECTURA_HISTORIAL, state.permission)

        // Intentar enviar mensaje en modo solo lectura
        val initialMessageCount = state.messages.size
        viewModel.onEvent(ChatUiEvent.OnMessageInputChanged("Intentando escribir"))
        viewModel.onEvent(ChatUiEvent.SendMessage)
        advanceUntilIdle()

        val newState = viewModel.uiState.value
        assertEquals(initialMessageCount, newState.messages.size, "No debe permitir enviar mensajes en modo solo lectura")
        assertNotNull(newState.errorMessage)
    }

    @Test
    @DisplayName("RN-03: Bloquea acceso para propuestas finalizadas con más de 48 horas")
    fun chatAccess_deniedAfter48Hours() = runTest(testDispatcher) {
        advanceUntilIdle()

        // prop_closed_old fue finalizada hace 60 horas (> 48h)
        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_closed_old", currentUserId = "usr_current"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ChatAccessPermission.DENEGADO, state.permission)
    }

    @Test
    @DisplayName("CU018: Enviar mensaje añade el mensaje localmente con estado de entrega y limpia el input")
    fun sendMessage_appendsMessageAndClearsInput() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        val initialCount = viewModel.uiState.value.messages.size
        viewModel.onEvent(ChatUiEvent.OnMessageInputChanged("¿Podemos vernos a las 5 PM en el Punto Seguro?"))
        viewModel.onEvent(ChatUiEvent.SendMessage)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(initialCount + 1, state.messages.size)
        assertEquals("", state.messageInput)

        val lastMessage = state.messages.last()
        assertEquals("¿Podemos vernos a las 5 PM en el Punto Seguro?", lastMessage.content)
        assertTrue(lastMessage.isFromMe)
        assertTrue(lastMessage.isDelivered)
    }

    @Test
    @DisplayName("CU018: Indicador de escritura actualiza el estado isOtherUserTyping")
    fun typingStatus_updatesState() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isOtherUserTyping)

        viewModel.onEvent(ChatUiEvent.OtherUserTypingChanged(true))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isOtherUserTyping)

        viewModel.onEvent(ChatUiEvent.OtherUserTypingChanged(false))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isOtherUserTyping)
    }

    @Test
    @DisplayName("CU019/CU018: Enviar propuesta de cita genera tarjeta interactiva en el chat")
    fun sendAppointmentProposal_addsAppointmentCardMessage() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        viewModel.onEvent(
            ChatUiEvent.SendAppointmentProposal(
                proposalId = "prop_active_01",
                zoneId = "sz_coatza_cetis79",
                zoneName = "Punto Seguro CETIS 79",
                zoneAddress = "Av. Universidad Veracruzana Km 8",
                date = "Viernes, 27 de Noviembre",
                time = "04:00 PM"
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val lastMessage = state.messages.last()
        assertTrue(lastMessage.content.startsWith("[CITA_PROPUESTA]"))
        assertTrue(lastMessage.content.contains("sz_coatza_cetis79"))
        assertTrue(lastMessage.content.contains("Viernes, 27 de Noviembre"))
        assertTrue(lastMessage.content.contains("04:00 PM"))
        assertTrue(lastMessage.isFromMe)
    }

    @Test
    @DisplayName("CU019/CU018: Aceptar cita desactiva tarjeta (solo lectura), agrega aviso y actualiza estado")
    fun acceptAppointment_marksCardAcceptedAndAddsNotice() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        // Simular propuesta recibida de la contraparte
        val appointmentContent = com.truequapp.feature.chat.mvi.AppointmentMessageHelper.format(
            zoneId = "sz_coatza_cetis79",
            zoneName = "Punto Seguro CETIS 79",
            zoneAddress = "Av. Universidad Veracruzana Km 8",
            date = "Viernes, 27 de Noviembre",
            time = "04:00 PM",
            status = "PENDIENTE"
        )
        viewModel.onEvent(
            ChatUiEvent.ReceiveMessage(
                ChatMessageItem(
                    id = "msg_appointment_01",
                    proposalId = "prop_active_01",
                    senderId = "usr_beta",
                    senderName = "GamerBeta",
                    content = appointmentContent,
                    isFromMe = false
                )
            )
        )
        advanceUntilIdle()

        // Aceptar cita
        viewModel.onEvent(
            ChatUiEvent.AcceptAppointment(
                messageId = "msg_appointment_01",
                zoneName = "Punto Seguro CETIS 79",
                date = "Viernes, 27 de Noviembre",
                time = "04:00 PM"
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        // Verifica que la tarjeta se actualizó a aceptada y NO se agregó mensaje de texto al chat (la notificación es pop-up)
        val appointmentMsg = state.messages.find { it.id == "msg_appointment_01" }
        assertNotNull(appointmentMsg)
        val parsed = com.truequapp.feature.chat.mvi.AppointmentMessageHelper.parse(appointmentMsg!!.content)
        assertNotNull(parsed)
        assertTrue(parsed!!.isAccepted)
        assertEquals("Viernes, 27 de Noviembre", parsed.date)

        val noticeMsg = state.messages.find { it.content.contains("✅ Cita aceptada") }
        assertEquals(null, noticeMsg)
    }

    @Test
    @DisplayName("CU019/CU018: Rechazar cita elimina tarjeta y emite notificación pop-up sin mensaje de texto en chat")
    fun rejectAppointment_removesCardAndAddsNotice() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        // Simular propuesta recibida de la contraparte
        val appointmentContent = com.truequapp.feature.chat.mvi.AppointmentMessageHelper.format(
            zoneId = "sz_coatza_cetis79",
            zoneName = "Punto Seguro CETIS 79",
            zoneAddress = "Av. Universidad Veracruzana Km 8",
            date = "Viernes, 27 de Noviembre",
            time = "04:00 PM",
            status = "PENDIENTE"
        )
        viewModel.onEvent(
            ChatUiEvent.ReceiveMessage(
                ChatMessageItem(
                    id = "msg_appointment_02",
                    proposalId = "prop_active_01",
                    senderId = "usr_beta",
                    senderName = "GamerBeta",
                    content = appointmentContent,
                    isFromMe = false
                )
            )
        )
        advanceUntilIdle()

        // Rechazar cita
        viewModel.onEvent(
            ChatUiEvent.RejectAppointment(
                messageId = "msg_appointment_02",
                zoneName = "Punto Seguro CETIS 79",
                date = "Viernes, 27 de Noviembre",
                time = "04:00 PM"
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val appointmentMsg = state.messages.find { it.id == "msg_appointment_02" }
        // La tarjeta debe ser eliminada
        assertEquals(null, appointmentMsg)

        // Verifica que NO se agregó mensaje de texto al chat (la notificación es pop-up)
        val noticeMsg = state.messages.find { it.content.contains("❌ La propuesta de cita") }
        assertEquals(null, noticeMsg)
    }

    @Test
    @DisplayName("Doble Validación: Ingreso de código filtra dígitos y restringe a 6 caracteres")
    fun onConfirmationCodeInputChanged_filtersDigitsAndLimitsToSix() = runTest(testDispatcher) {
        viewModel.onEvent(ChatUiEvent.OnConfirmationCodeInputChanged("123abc45678"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("123456", state.enteredConfirmationCode)
    }

    @Test
    @DisplayName("Doble Validación: Validar código coincidente de contraparte completa el trueque")
    fun validateConfirmationCode_withMatchingCounterpartCode_completesTrade() = runTest(testDispatcher) {
        viewModel.onEvent(ChatUiEvent.InitChat(proposalId = "prop_active_01", currentUserId = "usr_current"))
        advanceUntilIdle()

        val otherUserId = viewModel.uiState.value.otherUserId
        // El código esperado de la contraparte en test fallback
        val counterpartCode = (kotlin.math.abs("prop_active_01:$otherUserId".hashCode()) % 900000 + 100000).toString()

        viewModel.onEvent(ChatUiEvent.OnConfirmationCodeInputChanged(counterpartCode))
        advanceUntilIdle()

        viewModel.onEvent(ChatUiEvent.ValidateConfirmationCode)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasValidatedOtherCode)
        assertTrue(state.isTradeCompleted)
    }

    @Test
    @DisplayName("Doble Validación: Timing de ventana activa (2h antes) y expiración (>24h después)")
    fun confirmationStatus_timingLogicCalculations() {
        val now = System.currentTimeMillis()
        val futureAppointment = com.truequapp.feature.chat.mvi.AppointmentCardData(
            zoneId = "sz_1",
            zoneName = "CETIS 79",
            zoneAddress = "Av. Universidad",
            date = "Hoy",
            time = "04:00 PM",
            status = "ACEPTADA",
            appointmentTimestampMs = now + (5 * 60 * 60 * 1000L) // en 5 horas
        )
        // A más de 2 horas antes: HIDDEN
        assertEquals(com.truequapp.feature.chat.mvi.ConfirmationStatus.HIDDEN, futureAppointment.getConfirmationStatus(currentTimeMs = now))

        // A 1 hora antes: ACTIVE
        val nearAppointment = futureAppointment.copy(appointmentTimestampMs = now + (1 * 60 * 60 * 1000L))
        assertEquals(com.truequapp.feature.chat.mvi.ConfirmationStatus.ACTIVE, nearAppointment.getConfirmationStatus(currentTimeMs = now))

        // A 25 horas después: EXPIRED
        val expiredAppointment = futureAppointment.copy(appointmentTimestampMs = now - (25 * 60 * 60 * 1000L))
        assertEquals(com.truequapp.feature.chat.mvi.ConfirmationStatus.EXPIRED, expiredAppointment.getConfirmationStatus(currentTimeMs = now))
    }
}

