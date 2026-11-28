package com.truequapp.feature.chat.data

import com.truequapp.core.database.dao.ChatMessageDao
import com.truequapp.core.database.dao.TruequeDao
import com.truequapp.core.database.dao.UserDao
import com.truequapp.core.database.entity.ChatMessageEntity
import com.truequapp.core.database.entity.TruequeConOfertas
import com.truequapp.core.network.websocket.SocketManager
import com.truequapp.feature.chat.mvi.ChatMessageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repositorio del Módulo 4: Chat Privado Transaccional.
 * Coordina la persistencia local en SQLite Room (ChatMessageDao) y la comunicación
 * en tiempo real con WebSockets (SocketManager) bajo la regla RN-03.
 */
@Singleton
class ChatRepository @Inject constructor(
    private val chatMessageDao: ChatMessageDao,
    private val truequeDao: TruequeDao,
    private val userDao: UserDao,
    private val socketManager: SocketManager
) {

    /**
     * Observa en tiempo real los mensajes de un trueque persistidos en SQLite Room.
     */
    fun getMessagesForProposal(proposalId: String, currentUserId: String): Flow<List<ChatMessageItem>> {
        return chatMessageDao.getMessagesForTrueque(proposalId).map { entities ->
            entities.map { entity ->
                val isMe = entity.emisorCorreo == currentUserId
                ChatMessageItem(
                    id = entity.id,
                    proposalId = entity.truequeId,
                    senderId = entity.emisorCorreo,
                    senderName = if (isMe) "Yo" else entity.emisorCorreo.substringBefore("@"),
                    content = entity.contenido,
                    timestampEpochMs = entity.fechaEnvioMs,
                    isDelivered = entity.estaEntregado,
                    isRead = entity.estaLeido,
                    isFromMe = isMe
                )
            }
        }
    }

    /**
     * Guarda el mensaje de forma local en SQLite Room y lo emite a través de SocketManager.
     */
    suspend fun sendMessage(
        proposalId: String,
        senderEmail: String,
        receiverEmail: String,
        content: String,
        customMessageId: String? = null
    ): ChatMessageItem {
        val messageId = customMessageId ?: "msg_${UUID.randomUUID()}"
        val timestamp = System.currentTimeMillis()

        val entity = ChatMessageEntity(
            id = messageId,
            truequeId = proposalId,
            emisorCorreo = senderEmail,
            receptorCorreo = receiverEmail,
            contenido = content,
            fechaEnvioMs = timestamp,
            estaEntregado = true,
            estaLeido = false
        )

        chatMessageDao.insertMessage(entity)

        // Sincronizar en la nube (Vercel Cloud / Turso)
        val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/chat"
        java.util.concurrent.Executors.newSingleThreadExecutor().execute {
            try {
                val conn = java.net.URL(cloudUrl).openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 3000
                conn.readTimeout = 4000
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.doOutput = true
                val json = org.json.JSONObject().apply {
                    put("id", messageId)
                    put("proposalId", proposalId)
                    put("emisorCorreo", senderEmail)
                    put("senderId", senderEmail)
                    put("senderName", senderEmail.substringBefore("@"))
                    put("receptorCorreo", receiverEmail)
                    put("contenido", content)
                    put("content", content)
                    put("fechaEnvioMs", timestamp)
                    put("timestampEpochMs", timestamp)
                }
                conn.outputStream.use { os ->
                    os.write(json.toString().toByteArray(Charsets.UTF_8))
                }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {
            }
        }

        // Emisión por WebSockets en caso de estar conectado
        try {
            socketManager.emitEvent("send_message", content)
        } catch (e: Exception) {
            // Modo resiliente offline
        }

        return ChatMessageItem(
            id = messageId,
            proposalId = proposalId,
            senderId = senderEmail,
            senderName = "Yo",
            content = content,
            timestampEpochMs = timestamp,
            isDelivered = true,
            isRead = false,
            isFromMe = true
        )
    }

    /**
     * Inserta un mensaje entrante recibido vía socket o simulación en la base de datos local.
     */
    suspend fun saveIncomingMessage(
        proposalId: String,
        senderEmail: String,
        receiverEmail: String,
        content: String
    ): ChatMessageItem {
        val messageId = "msg_${UUID.randomUUID()}"
        val timestamp = System.currentTimeMillis()

        val entity = ChatMessageEntity(
            id = messageId,
            truequeId = proposalId,
            emisorCorreo = senderEmail,
            receptorCorreo = receiverEmail,
            contenido = content,
            fechaEnvioMs = timestamp,
            estaEntregado = true,
            estaLeido = true
        )

        chatMessageDao.insertMessage(entity)

        return ChatMessageItem(
            id = messageId,
            proposalId = proposalId,
            senderId = senderEmail,
            senderName = senderEmail.substringBefore("@"),
            content = content,
            timestampEpochMs = timestamp,
            isDelivered = true,
            isRead = true,
            isFromMe = false
        )
    }

    suspend fun markAsRead(proposalId: String, currentUserEmail: String) {
        chatMessageDao.markMessagesAsRead(proposalId, currentUserEmail)
    }

    suspend fun syncMessagesFromCloud(proposalId: String) = withContext(Dispatchers.IO) {
        val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/chat"
        try {
            val url = java.net.URL(cloudUrl)
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 3000
            conn.readTimeout = 4000
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val jsonArray = org.json.JSONArray(text)
                val entities = mutableListOf<ChatMessageEntity>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.optJSONObject(i) ?: continue
                    val msgId = obj.optString("id", "msg_$i")
                    val emisor = obj.optString("emisorCorreo", obj.optString("senderId", ""))
                    val receptor = obj.optString("receptorCorreo", "")
                    val contenido = obj.optString("contenido", obj.optString("content", ""))
                    val fecha = obj.optLong("fechaEnvioMs", obj.optLong("timestampEpochMs", System.currentTimeMillis()))

                    // Si la cita fue rechazada, eliminarla de SQLite y no agregarla
                    if (contenido.contains("\"status\":\"RECHAZADA\"")) {
                        chatMessageDao.deleteMessage(msgId)
                        continue
                    }

                    // Protección contra sobrescritura: Si localmente ya fue aceptada, no degradar a PENDIENTE
                    val localMsg = chatMessageDao.getMessageById(msgId)
                    if (localMsg != null && localMsg.contenido.contains("\"status\":\"ACEPTADA\"") && contenido.contains("\"status\":\"PENDIENTE\"")) {
                        continue
                    }

                    entities.add(
                        ChatMessageEntity(
                            id = msgId,
                            truequeId = proposalId,
                            emisorCorreo = emisor,
                            receptorCorreo = receptor,
                            contenido = if (localMsg != null && localMsg.contenido.contains("\"status\":\"ACEPTADA\"")) localMsg.contenido else contenido,
                            fechaEnvioMs = fecha,
                            estaEntregado = true,
                            estaLeido = false
                        )
                    )
                }
                if (entities.isNotEmpty()) {
                    chatMessageDao.insertMessages(entities)
                }
            } else {
                conn.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Sincroniza desde la nube todas las propuestas del usuario y los mensajes más recientes
     * para que aparezcan en el listado de conversaciones.
     */
    suspend fun syncConversationsFromCloud(currentUserEmail: String) = withContext(Dispatchers.IO) {
        if (currentUserEmail.isBlank()) return@withContext
        val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques?user=${java.net.URLEncoder.encode(currentUserEmail, "UTF-8")}"
        try {
            val url = java.net.URL(cloudUrl)
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 3000
            conn.readTimeout = 4000
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val jsonArray = org.json.JSONArray(text)
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.optJSONObject(i) ?: continue
                    val propId = obj.optString("id")
                    if (propId.isBlank()) continue
                    val uA = obj.optString("initiatorEmail").ifBlank { obj.optString("initiatorUserId", "") }
                        val uB = obj.optString("receiverEmail").ifBlank { obj.optString("receiverUserId", "") }
                        val statusStr = obj.optString("status", "PENDIENTE")
                        val activa = obj.optBoolean("esta_activa", true)
                        val targetId = obj.optString("targetItemId", "")
                        val offeredArray = obj.optJSONArray("offeredItemIds")
                        val offeredList = mutableListOf<String>()
                        if (offeredArray != null) {
                            for (j in 0 until offeredArray.length()) {
                                offeredList.add(offeredArray.optString(j))
                            }
                        }
                        val coins = obj.optDouble("monetaryCompensationCoins", 0.0)

                        val ofA = com.truequapp.core.database.entity.OfertaItemEntity(
                            id = "of_a_$propId",
                            usuarioCorreo = uA,
                            articulosIds = offeredList.joinToString(","),
                            truequeCoins = coins,
                            fechaCreacion = System.currentTimeMillis()
                        )
                        val ofB = com.truequapp.core.database.entity.OfertaItemEntity(
                            id = "of_b_$propId",
                            usuarioCorreo = uB,
                            articulosIds = targetId,
                            truequeCoins = 0.0,
                            fechaCreacion = System.currentTimeMillis()
                        )
                        val tr = com.truequapp.core.database.entity.TruequeEntity(
                            id = propId,
                            usuarioACorreo = uA,
                            ofertaAId = ofA.id,
                            usuarioBCorreo = uB,
                            ofertaBId = ofB.id,
                            estado = statusStr,
                            estaActiva = activa,
                            fechaCreacion = System.currentTimeMillis(),
                            fechaActualizacion = System.currentTimeMillis()
                        )
                        truequeDao.insertOfertaItem(ofA)
                        truequeDao.insertOfertaItem(ofB)
                        truequeDao.insertTrueque(tr)

                        // Sincronizar mensajes en tiempo real de esta propuesta
                        syncMessagesFromCloud(propId)
                    }
                } else {
                    conn.disconnect()
                }
            } catch (_: Exception) {
            }
        }

    suspend fun getProposalById(proposalId: String): TruequeConOfertas? {
        return truequeDao.getTruequeById(proposalId)
    }

    suspend fun updateTradeStatus(proposalId: String, newStatus: String) = withContext(Dispatchers.IO) {
        truequeDao.updateEstado(proposalId, newStatus, true)
        try {
            val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/status"
            val url = java.net.URL(cloudUrl)
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "PUT"
            conn.connectTimeout = 3000
            conn.readTimeout = 4000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.doOutput = true
            val json = org.json.JSONObject().apply {
                put("estado", newStatus)
                put("status", newStatus)
            }
            conn.outputStream.use { os ->
                os.write(json.toString().toByteArray(Charsets.UTF_8))
            }
            conn.responseCode
            conn.disconnect()
        } catch (_: Exception) {}
    }

    suspend fun deleteMessage(proposalId: String, messageId: String) = withContext(Dispatchers.IO) {
        chatMessageDao.deleteMessage(messageId)

        if (proposalId.isNotBlank()) {
            val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/chat"
            java.util.concurrent.Executors.newSingleThreadExecutor().execute {
                try {
                    val conn = java.net.URL(cloudUrl).openConnection() as java.net.HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 3000
                    conn.readTimeout = 4000
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.doOutput = true
                    val json = org.json.JSONObject().apply {
                        put("id", messageId)
                        put("proposalId", proposalId)
                        put("contenido", "[CITA_PROPUESTA]{\"status\":\"RECHAZADA\"}")
                        put("content", "[CITA_PROPUESTA]{\"status\":\"RECHAZADA\"}")
                        put("fechaEnvioMs", System.currentTimeMillis())
                        put("timestampEpochMs", System.currentTimeMillis())
                    }
                    conn.outputStream.use { os ->
                        os.write(json.toString().toByteArray(Charsets.UTF_8))
                    }
                    conn.responseCode
                    conn.disconnect()
                } catch (_: Exception) {}
            }
        }
    }

    suspend fun deleteMessage(messageId: String) = deleteMessage("", messageId)

    suspend fun updateMessageContent(
        proposalId: String,
        messageId: String,
        newContent: String,
        senderEmail: String = "",
        receiverEmail: String = ""
    ) = withContext(Dispatchers.IO) {
        chatMessageDao.updateMessageContent(messageId, newContent)

        if (proposalId.isNotBlank()) {
            val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/chat"
            java.util.concurrent.Executors.newSingleThreadExecutor().execute {
                try {
                    val conn = java.net.URL(cloudUrl).openConnection() as java.net.HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 3000
                    conn.readTimeout = 4000
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.doOutput = true
                    val json = org.json.JSONObject().apply {
                        put("id", messageId)
                        put("proposalId", proposalId)
                        if (senderEmail.isNotBlank()) {
                            put("emisorCorreo", senderEmail)
                            put("senderId", senderEmail)
                            put("senderName", senderEmail.substringBefore("@"))
                        }
                        if (receiverEmail.isNotBlank()) {
                            put("receptorCorreo", receiverEmail)
                        }
                        put("contenido", newContent)
                        put("content", newContent)
                        put("fechaEnvioMs", System.currentTimeMillis())
                        put("timestampEpochMs", System.currentTimeMillis())
                    }
                    conn.outputStream.use { os ->
                        os.write(json.toString().toByteArray(Charsets.UTF_8))
                    }
                    conn.responseCode
                    conn.disconnect()
                } catch (_: Exception) {}
            }
        }
    }

    suspend fun updateMessageContent(messageId: String, newContent: String) = updateMessageContent("", messageId, newContent)

    /**
     * Valida y sincroniza los códigos de confirmación presencial de trueque en la nube.
     */
    suspend fun sendConfirmationCode(
        proposalId: String,
        userId: String,
        myCode: String,
        enteredCode: String = ""
    ): ConfirmationValidationResult = withContext(Dispatchers.IO) {
        if (proposalId.isBlank()) {
            return@withContext ConfirmationValidationResult(
                isValid = false,
                isTradeCompleted = false,
                message = "ID de propuesta no válido"
            )
        }

        val cloudUrl = "https://truequapp-pi.vercel.app/api/trueques/$proposalId/confirmation"
        try {
            val conn = java.net.URL(cloudUrl).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 4000
            conn.readTimeout = 4000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.doOutput = true

            val json = org.json.JSONObject().apply {
                put("userId", userId)
                put("myCode", myCode)
                if (enteredCode.isNotBlank()) {
                    put("enteredCode", enteredCode)
                }
            }

            conn.outputStream.use { os ->
                os.write(json.toString().toByteArray(Charsets.UTF_8))
            }

            val respCode = conn.responseCode
            if (respCode in 200..299) {
                val responseStr = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val respJson = org.json.JSONObject(responseStr)
                val isValid = respJson.optBoolean("isValid", false)
                val isTradeCompleted = respJson.optBoolean("isTradeCompleted", false)

                if (isTradeCompleted) {
                    try {
                        truequeDao.updateEstado(proposalId, "COMPLETADO", false)
                    } catch (_: Exception) {}
                }

                ConfirmationValidationResult(
                    isValid = isValid,
                    isTradeCompleted = isTradeCompleted,
                    message = if (isValid) {
                        if (isTradeCompleted) "¡Ambas partes han confirmado! Trueque completado exitosamente."
                        else "¡Código verificado! Esperando que la contraparte valide tu código."
                    } else {
                        "El código ingresado no coincide con el de la contraparte."
                    }
                )
            } else {
                conn.disconnect()
                ConfirmationValidationResult(
                    isValid = false,
                    isTradeCompleted = false,
                    message = "Error en el servidor al validar código ($respCode)"
                )
            }
        } catch (e: Exception) {
            ConfirmationValidationResult(
                isValid = false,
                isTradeCompleted = false,
                message = "Sin conexión con el servidor para validar código: ${e.message}"
            )
        }
    }

    /**
     * Consulta todas las conversaciones de trueques en las que participa el usuario para el menú principal de Chats.
     */
    fun getConversations(currentUserEmail: String): Flow<List<ChatConversationSummary>> {
        return truequeDao.getHistorialTruequesPorUsuario(currentUserEmail).map { trueques ->
            trueques
                .filter {
                    it.trueque.estado in listOf(
                        "EN_ENTREGA",
                        "RESERVADO",
                        "PENDIENTE",
                        "CONTRAOFERTADA",
                        "COMPLETADO",
                        "CANCELADO",
                        "RECHAZADO",
                        "EXPIRADO",
                        "EN_DISPUTA",
                        "CONFLICTO_NO_DISPONIBLE",
                        "ENVIANDO"
                    )
                }
                .map { truequeConOfertas ->
                val trueque = truequeConOfertas.trueque
                val otherEmail = if (trueque.usuarioACorreo == currentUserEmail) {
                    trueque.usuarioBCorreo
                } else {
                    trueque.usuarioACorreo
                }

                val lastEntity = chatMessageDao.getLatestMessageForTrueque(trueque.id)
                val targetItem = truequeConOfertas.ofertaB?.articulosIds.orEmpty().ifBlank { "Artículo de trueque" }

                ChatConversationSummary(
                    proposalId = trueque.id,
                    otherUserEmail = otherEmail,
                    otherUserName = otherEmail.substringBefore("@"),
                    tradeStatus = trueque.estado,
                    isTradeActive = trueque.estaActiva,
                    targetItemSummary = targetItem,
                    lastMessage = lastEntity?.contenido ?: "Conversación iniciada para este trueque",
                    lastMessageTimeMs = lastEntity?.fechaEnvioMs ?: trueque.fechaActualizacion,
                    unreadCount = 0
                )
            }
        }
    }
}

data class ConfirmationValidationResult(
    val isValid: Boolean,
    val isTradeCompleted: Boolean,
    val message: String
)

