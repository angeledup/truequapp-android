package com.truequapp.feature.chat.mvi

import com.truequapp.core.common.mvi.UiEffect
import com.truequapp.core.common.mvi.UiEvent
import com.truequapp.core.common.mvi.UiState
import com.truequapp.core.domain.rules.ChatAccessPermission
import org.json.JSONObject

/**
 * Estados de la ventana temporal del submenú de confirmación de trueque.
 */
enum class ConfirmationStatus {
    HIDDEN,    // Faltan más de 2 horas para la cita o no hay cita aceptada
    ACTIVE,    // Desde 2 horas antes hasta 24 horas después de la cita
    EXPIRED,   // Más de 24 horas después de la cita sin confirmación
    COMPLETED  // Trueque confirmado por ambas partes con éxito
}

/**
 * Datos estructurados de una propuesta de cita en Punto Seguro enviada al chat.
 */
data class AppointmentCardData(
    val zoneId: String,
    val zoneName: String,
    val zoneAddress: String,
    val date: String,
    val time: String,
    val status: String = "PENDIENTE", // "PENDIENTE", "ACEPTADA", "RECHAZADA"
    val appointmentTimestampMs: Long = 0L
) {
    val isPending: Boolean get() = status == "PENDIENTE"
    val isAccepted: Boolean get() = status == "ACEPTADA"
    val isRejected: Boolean get() = status == "RECHAZADA"

    fun getEffectiveTimestamp(): Long {
        return if (appointmentTimestampMs > 0L) {
            appointmentTimestampMs
        } else {
            AppointmentMessageHelper.calculateAppointmentTimestamp(date, time)
        }
    }

    fun getConfirmationStatus(currentTimeMs: Long = System.currentTimeMillis(), isTradeCompleted: Boolean = false): ConfirmationStatus {
        if (isTradeCompleted) return ConfirmationStatus.COMPLETED
        if (!isAccepted) return ConfirmationStatus.HIDDEN
        val targetTime = getEffectiveTimestamp()
        val windowStart = targetTime - (2 * 60 * 60 * 1000L) // 2 horas antes
        val windowEnd = targetTime + (24 * 60 * 60 * 1000L)   // 24 horas después
        return when {
            currentTimeMs < windowStart -> ConfirmationStatus.HIDDEN
            currentTimeMs in windowStart..windowEnd -> ConfirmationStatus.ACTIVE
            else -> ConfirmationStatus.EXPIRED
        }
    }
}

object AppointmentMessageHelper {
    private const val PREFIX = "[CITA_PROPUESTA]"

    fun format(
        zoneId: String,
        zoneName: String,
        zoneAddress: String,
        date: String,
        time: String,
        status: String = "PENDIENTE",
        appointmentTimestampMs: Long = 0L
    ): String {
        val ts = if (appointmentTimestampMs > 0L) appointmentTimestampMs else calculateAppointmentTimestamp(date, time)
        val json = JSONObject().apply {
            put("zoneId", zoneId)
            put("zoneName", zoneName)
            put("zoneAddress", zoneAddress)
            put("date", date)
            put("time", time)
            put("status", status)
            put("appointmentTimestampMs", ts)
        }
        return "$PREFIX$json"
    }

    fun parse(content: String): AppointmentCardData? {
        if (!content.startsWith(PREFIX)) return null
        return try {
            val jsonStr = content.removePrefix(PREFIX)
            val json = JSONObject(jsonStr)
            val date = json.optString("date", "Hoy")
            val time = json.optString("time")
            val ts = json.optLong("appointmentTimestampMs", 0L)
            AppointmentCardData(
                zoneId = json.optString("zoneId"),
                zoneName = json.optString("zoneName"),
                zoneAddress = json.optString("zoneAddress"),
                date = date,
                time = time,
                status = json.optString("status", "PENDIENTE"),
                appointmentTimestampMs = if (ts > 0L) ts else calculateAppointmentTimestamp(date, time)
            )
        } catch (e: Exception) {
            null
        }
    }

    fun calculateAppointmentTimestamp(dateStr: String, timeStr: String): Long {
        val cal = java.util.Calendar.getInstance()
        val lowerDate = dateStr.lowercase()
        if (lowerDate.contains("mañana")) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        try {
            val isPm = timeStr.contains("PM", ignoreCase = true)
            val isAm = timeStr.contains("AM", ignoreCase = true)
            val cleanTime = timeStr.replace("AM", "", ignoreCase = true).replace("PM", "", ignoreCase = true).trim()
            val parts = cleanTime.split(":")
            if (parts.isNotEmpty()) {
                var hour = parts[0].trim().toIntOrNull() ?: 12
                val minute = if (parts.size > 1) parts[1].trim().toIntOrNull() ?: 0 else 0
                if (isPm && hour < 12) hour += 12
                if (isAm && hour == 12) hour = 0
                cal.set(java.util.Calendar.HOUR_OF_DAY, hour)
                cal.set(java.util.Calendar.MINUTE, minute)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {}
        return cal.timeInMillis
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
    val offerBPhotoUrls: List<String> = emptyList(),
    // Confirmación de Trueque (Doble Validación OTP)
    val myConfirmationCode: String = "",
    val enteredConfirmationCode: String = "",
    val isConfirmationLoading: Boolean = false,
    val isTradeCompleted: Boolean = false,
    val hasValidatedOtherCode: Boolean = false,
    val confirmationStatusMessage: String? = null
) : UiState {
    val activeAppointment: AppointmentCardData?
        get() = messages.mapNotNull { AppointmentMessageHelper.parse(it.content) }
            .lastOrNull { !it.isRejected }

    val confirmationStatus: ConfirmationStatus
        get() = activeAppointment?.getConfirmationStatus(isTradeCompleted = isTradeCompleted) ?: ConfirmationStatus.HIDDEN
}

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
    data class OnConfirmationCodeInputChanged(val code: String) : ChatUiEvent
    data object ValidateConfirmationCode : ChatUiEvent
    data object OnReportTradeDispute : ChatUiEvent
    data object OnRescheduleAppointment : ChatUiEvent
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
    data class NavigateToDispute(val proposalId: String) : ChatUiEffect
    data object NavigateToReschedule : ChatUiEffect
}

