package com.truequapp.feature.chat.mvi

import com.truequapp.core.common.mvi.UiEffect
import com.truequapp.core.common.mvi.UiEvent
import com.truequapp.core.common.mvi.UiState
import com.truequapp.core.domain.rules.ChatAccessPermission
import org.json.JSONObject

/**
 * Datos estructurados de una propuesta de cita en Punto Seguro enviada al chat.
 */
data class AppointmentCardData(
    val zoneId: String,
    val zoneName: String,
    val zoneAddress: String,
    val date: String,
    val time: String,
    val status: String = "PENDIENTE" // "PENDIENTE", "ACEPTADA", "RECHAZADA"
) {
    val isPending: Boolean get() = status == "PENDIENTE"
    val isAccepted: Boolean get() = status == "ACEPTADA"
    val isRejected: Boolean get() = status == "RECHAZADA"
}

object AppointmentMessageHelper {
    private const val PREFIX = "[CITA_PROPUESTA]"

    fun format(zoneId: String, zoneName: String, zoneAddress: String, date: String, time: String, status: String = "PENDIENTE"): String {
        val json = JSONObject().apply {
            put("zoneId", zoneId)
            put("zoneName", zoneName)
            put("zoneAddress", zoneAddress)
            put("date", date)
            put("time", time)
            put("status", status)
        }
        return "$PREFIX$json"
    }

    fun parse(content: String): AppointmentCardData? {
        if (!content.startsWith(PREFIX)) return null
        return try {
            val jsonStr = content.removePrefix(PREFIX)
            val json = JSONObject(jsonStr)
            AppointmentCardData(
                zoneId = json.optString("zoneId"),
                zoneName = json.optString("zoneName"),
                zoneAddress = json.optString("zoneAddress"),
                date = json.optString("date", "Hoy"),
                time = json.optString("time"),
                status = json.optString("status", "PENDIENTE")
            )
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Representa un mensaje individual dentro de la sala de negociación del trueque.
 */
data class ChatMessageItem(
    val id: String,
    val proposalId: String,
    val senderId: String,
    val senderName: String,
    val content: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val isDelivered: Boolean = true,
    val isRead: Boolean = false,
    val isFromMe: Boolean = false
)

/**
 * Estado inmutable de la pantalla de chat privado transaccional (CU018).
 */
data class ChatUiState(
    val proposalId: String = "",
    val currentUserId: String = "",
    val otherUserId: String = "",
    val otherUserName: String = "Contraparte del Trueque",
    val messages: List<ChatMessageItem> = emptyList(),
    val messageInput: String = "",
    val permission: ChatAccessPermission? = null,
    val isReadOnly: Boolean = false, // Modo solo lectura después de finalizar (48h)
    val isAccessDenied: Boolean = false, // Infracción RN-03
    val isOtherUserTyping: Boolean = false,
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val offerAPhotoUrls: List<String> = emptyList(),
    val offerBPhotoUrls: List<String> = emptyList()
) : UiState

/**
 * Eventos disparados por el usuario o por la recepción de eventos de WebSockets.
 */
sealed interface ChatUiEvent : UiEvent {
    data class InitChat(val proposalId: String, val currentUserId: String) : ChatUiEvent
    data class OnMessageInputChanged(val text: String) : ChatUiEvent
    data object SendMessage : ChatUiEvent
    data class SendTypingStatus(val isTyping: Boolean) : ChatUiEvent
    data class ReceiveMessage(val message: ChatMessageItem) : ChatUiEvent
    data class OtherUserTypingChanged(val isTyping: Boolean) : ChatUiEvent
    data class SendAppointmentProposal(
        val proposalId: String,
        val zoneId: String,
        val zoneName: String,
        val zoneAddress: String,
        val date: String,
        val time: String
    ) : ChatUiEvent
    data class AcceptAppointment(
        val messageId: String,
        val zoneName: String,
        val date: String,
        val time: String
    ) : ChatUiEvent
    data class RejectAppointment(
        val messageId: String,
        val zoneName: String,
        val date: String,
        val time: String
    ) : ChatUiEvent
    data object DismissError : ChatUiEvent
}

/**
 * Efectos secundarios de la interfaz de chat.
 */
sealed interface ChatUiEffect : UiEffect {
    data object NavigateBack : ChatUiEffect
    data class ShowToast(val message: String) : ChatUiEffect
    data class ShowAppointmentPopup(
        val title: String,
        val message: String,
        val isSuccess: Boolean
    ) : ChatUiEffect
    data object ScrollToBottom : ChatUiEffect
}

