package com.truequapp.feature.chat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truequapp.core.designsystem.component.TruequappPrimaryButton
import com.truequapp.core.designsystem.theme.TruequappTheme
import com.truequapp.feature.chat.mvi.ChatMessageItem
import com.truequapp.feature.chat.mvi.ChatUiEffect
import com.truequapp.feature.chat.mvi.ChatUiEvent
import com.truequapp.feature.chat.mvi.ChatUiState
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.truequapp.feature.chat.mvi.AppointmentCardData
import com.truequapp.feature.chat.mvi.AppointmentMessageHelper
import com.truequapp.feature.chat.mvi.ConfirmationStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    proposalId: String,
    state: ChatUiState,
    effectFlow: Flow<ChatUiEffect>,
    onEvent: (ChatUiEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToSafeZone: () -> Unit = {},
    onNavigateToDispute: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showRn03InfoDialog by remember { mutableStateOf(false) }
    var appointmentPopupData by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    LaunchedEffect(proposalId) {
        onEvent(ChatUiEvent.InitChat(proposalId, state.currentUserId))
    }

    LaunchedEffect(effectFlow) {
        effectFlow.collect { effect ->
            when (effect) {
                is ChatUiEffect.NavigateBack -> onNavigateBack()
                is ChatUiEffect.ShowToast -> snackbarHostState.showSnackbar(effect.message)
                is ChatUiEffect.ShowAppointmentPopup -> {
                    appointmentPopupData = Triple(effect.title, effect.message, effect.isSuccess)
                }
                is ChatUiEffect.ScrollToBottom -> {
                    if (state.messages.isNotEmpty()) {
                        listState.animateScrollToItem(state.messages.size - 1)
                    }
                }
                is ChatUiEffect.NavigateToDispute -> onNavigateToDispute(effect.proposalId)
                is ChatUiEffect.NavigateToReschedule -> onNavigateToSafeZone()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.otherUserName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val statusSubtitle = when {
                            state.isOtherUserTyping -> "Escribiendo..."
                            state.isReadOnly -> "Modo solo lectura (48h)"
                            state.isConnected -> "En línea"
                            else -> "Conectando..."
                        }
                        Text(
                            text = statusSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.isOtherUserTyping) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToSafeZone) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = "Punto Seguro / Mapa",
                            tint = TruequappTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showRn03InfoDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Especificación RN-03",
                            tint = TruequappTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { padding ->
        if (state.isAccessDenied) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = "Acceso Denegado (RN-03)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = state.errorMessage ?: "El chat privado requiere una oferta de trueque formal activa entre las partes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TruequappPrimaryButton(text = "Volver", onClick = onNavigateBack)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Cabecera compacta: Oferta de ambos (en pequeño y solamente las fotos)
                TradeOfferCompactHeader(
                    photosA = state.offerAPhotoUrls,
                    photosB = state.offerBPhotoUrls
                )

                // Banner informativo permanente de cumplimiento RN-03
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.isReadOnly) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            TruequappTheme.colorScheme.primary.copy(alpha = 0.08f)
                        }
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = TruequappTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isReadOnly) {
                                "RN-03: Auditoría activa de 48h (modo solo lectura). Canal cerrado para nuevos mensajes."
                            } else {
                                "RN-03: Chat seguro condicionado a la propuesta activa. Sin libre contacto directo previo."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Botón integrado para coordinar Punto Seguro en Mapa (CU019 dentro del chat)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = TruequappTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clickable { onNavigateToSafeZone() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = TruequappTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "📍 Puntos Seguros Coatzacoalcos",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TruequappTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Toca para abrir el mapa y elegir lugar de encuentro",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TruequappTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                // Submenú "Confirmación" (se activa 2 horas antes de la cita y permanece hasta 24 horas después)
                if (state.confirmationStatus != ConfirmationStatus.HIDDEN) {
                    TradeConfirmationSubmenu(
                        state = state,
                        onEvent = onEvent,
                        onNavigateToDispute = { onNavigateToDispute(state.proposalId) },
                        onNavigateToReschedule = onNavigateToSafeZone
                    )
                }

                // Lista de Mensajes
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                    items(state.messages, key = { it.id }) { message ->
                        val appointmentData = AppointmentMessageHelper.parse(message.content)
                        if (appointmentData != null) {
                            if (!appointmentData.isRejected) {
                                AppointmentCardView(
                                    message = message,
                                    appointmentData = appointmentData,
                                    otherUserName = state.otherUserName,
                                    onEvent = onEvent
                                )
                            }
                        } else {
                            ChatMessageBubble(message = message)
                        }
                    }
                    if (state.isOtherUserTyping) {
                        item {
                            TypingIndicatorBubble(userName = state.otherUserName)
                        }
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                // Barra inferior de envío de mensajes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.messageInput,
                        onValueChange = { onEvent(ChatUiEvent.OnMessageInputChanged(it)) },
                        placeholder = {
                            Text(if (state.isReadOnly) "Modo solo lectura" else "Escribe un mensaje seguro...")
                        },
                        enabled = !state.isReadOnly,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { onEvent(ChatUiEvent.SendMessage) },
                        enabled = !state.isReadOnly && state.messageInput.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (!state.isReadOnly && state.messageInput.isNotBlank()) {
                                    TruequappTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Enviar mensaje",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showRn03InfoDialog) {
        AlertDialog(
            onDismissRequest = { showRn03InfoDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = TruequappTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Regla RN-03: Restricción de Contacto Directo y Ventana de Auditoría",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. Apertura Condicionada:\nEl canal de mensajería solo se habilita una vez que exista una oferta formalmente en negociación o aceptada (estados PENDIENTE, CONTRAOFERTADA, RESERVADO o EN_ENTREGA). No existe mensajería directa libre entre usuarios previa a una propuesta.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. Prevención de Acoso y Tratos Fuera de Plataforma:\nAl suprimir la mensajería abierta general, se evitan fraudes, tratos sin garantías de Safe Zone y conductas inapropiadas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. Ventana de Auditoría de 48 Horas:\nConcluido o cancelado el intercambio, el canal permanecerá en modo solo lectura durante exactamente 48 horas para resolución de controversias y aclaraciones, tras lo cual se cerrará definitivamente.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showRn03InfoDialog = false }) {
                    Text("Entendido", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    appointmentPopupData?.let { (title, message, isSuccess) ->
        AlertDialog(
            onDismissRequest = { appointmentPopupData = null },
            icon = {
                Icon(
                    imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Close,
                    contentDescription = null,
                    tint = if (isSuccess) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { appointmentPopupData = null }) {
                    Text("Entendido", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ChatMessageBubble(message: ChatMessageItem) {
    val isFromMe = message.isFromMe
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(message.timestampEpochMs))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isFromMe) 16.dp else 4.dp,
                bottomEnd = if (isFromMe) 4.dp else 16.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isFromMe) {
                    TruequappTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isFromMe) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formattedTime,
                        fontSize = 10.sp,
                        color = if (isFromMe) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    if (isFromMe) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (message.isRead) Icons.Default.DoneAll else Icons.Default.Done,
                            contentDescription = null,
                            tint = if (message.isRead) Color(0xFF64B5F6) else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppointmentCardView(
    message: ChatMessageItem,
    appointmentData: AppointmentCardData,
    otherUserName: String,
    onEvent: (ChatUiEvent) -> Unit
) {
    val isFromMe = message.isFromMe
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(message.timestampEpochMs))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp)
            ) {
                // Cabecera con ícono de Punto Seguro
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = TruequappTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = TruequappTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Propuesta de Cita",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TruequappTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isFromMe) "Enviada por ti" else "Propuesta de $otherUserName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(10.dp))

                // Lugar de la cita
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = TruequappTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Lugar de encuentro:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = appointmentData.zoneName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (appointmentData.zoneAddress.isNotBlank()) {
                            Text(
                                text = appointmentData.zoneAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Día / Fecha de la cita
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = null,
                        tint = TruequappTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Día: ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = appointmentData.date,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = TruequappTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Hora de la cita
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = TruequappTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Hora: ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = appointmentData.time,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = TruequappTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Acciones y estados de la tarjeta interactiva
                when {
                    appointmentData.isAccepted -> {
                        // Tarjeta interactiva confirmada: Modo Solo Lectura
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFD4EDDA),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF155724),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Cita Confirmada (Solo Lectura)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF155724),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    isFromMe -> {
                        // Mensaje enviado por mí: En espera de respuesta
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Esperando que $otherUserName acepte la cita",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    else -> {
                        // Recibido de la contraparte: Botones Aceptar y Rechazar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onEvent(
                                        ChatUiEvent.RejectAppointment(
                                            messageId = message.id,
                                            zoneName = appointmentData.zoneName,
                                            date = appointmentData.date,
                                            time = appointmentData.time
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Rechazar")
                            }

                            Button(
                                onClick = {
                                    onEvent(
                                        ChatUiEvent.AcceptAppointment(
                                            messageId = message.id,
                                            zoneName = appointmentData.zoneName,
                                            date = appointmentData.date,
                                            time = appointmentData.time
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF2E7D32)
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Aceptar")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedTime,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble(userName: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
        ) {
            Text(
                text = "$userName está escribiendo...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

/**
 * Cabecera superior compacta para el chat transaccional.
 * Muestra la oferta de ambos participantes en tamaño pequeño y SOLAMENTE las fotos de los artículos involucrados.
 */
@Composable
private fun TradeOfferCompactHeader(
    photosA: List<String>,
    photosB: List<String>
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Fotos de la Oferta A (Proponente)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (photosA.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    photosA.take(3).forEach { photoUrl ->
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "Foto Oferta A",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            }

            // Ícono de intercambio central
            Icon(
                imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                contentDescription = "Intercambio",
                tint = TruequappTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )

            // Fotos de la Oferta B (Receptor)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (photosB.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    photosB.take(3).forEach { photoUrl ->
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "Foto Oferta B",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TradeConfirmationSubmenu(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
    onNavigateToDispute: () -> Unit,
    onNavigateToReschedule: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (state.confirmationStatus) {
                ConfirmationStatus.ACTIVE -> MaterialTheme.colorScheme.surfaceVariant
                ConfirmationStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                ConfirmationStatus.COMPLETED -> TruequappTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Cabecera del submenú
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = when (state.confirmationStatus) {
                        ConfirmationStatus.ACTIVE -> Icons.Default.CheckCircle
                        ConfirmationStatus.EXPIRED -> Icons.Default.Warning
                        ConfirmationStatus.COMPLETED -> Icons.Default.DoneAll
                        else -> Icons.Default.Info
                    },
                    contentDescription = null,
                    tint = when (state.confirmationStatus) {
                        ConfirmationStatus.EXPIRED -> MaterialTheme.colorScheme.error
                        ConfirmationStatus.COMPLETED -> TruequappTheme.colorScheme.primary
                        else -> TruequappTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Confirmación",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = when (state.confirmationStatus) {
                        ConfirmationStatus.ACTIVE -> TruequappTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ConfirmationStatus.EXPIRED -> MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                        ConfirmationStatus.COMPLETED -> TruequappTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                ) {
                    Text(
                        text = when (state.confirmationStatus) {
                            ConfirmationStatus.ACTIVE -> "Ventana activa (24h)"
                            ConfirmationStatus.EXPIRED -> "Plazo expirado"
                            ConfirmationStatus.COMPLETED -> "Completado"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (state.confirmationStatus) {
                            ConfirmationStatus.EXPIRED -> MaterialTheme.colorScheme.error
                            ConfirmationStatus.COMPLETED -> TruequappTheme.colorScheme.primary
                            else -> TruequappTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(10.dp))

            when (state.confirmationStatus) {
                ConfirmationStatus.ACTIVE -> {
                    // PARTE SUPERIOR: Código propio de 6 dígitos
                    Text(
                        text = "Tu código de confirmación (muéstralo a la contraparte):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val code = state.myConfirmationCode.ifBlank { "123456" }
                        code.forEach { digit ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(width = 38.dp, height = 46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = digit.toString(),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TruequappTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // EN EL CENTRO: Bloque para ingresar el código de la contraparte
                    Text(
                        text = "Código de la contraparte:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.enteredConfirmationCode,
                        onValueChange = { onEvent(ChatUiEvent.OnConfirmationCodeInputChanged(it)) },
                        placeholder = { Text("Ingresa los 6 dígitos") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 4.sp
                        ),
                        enabled = !state.hasValidatedOtherCode && !state.isConfirmationLoading
                    )

                    if (state.confirmationStatusMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.confirmationStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.hasValidatedOtherCode) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // PARTE INFERIOR: Botón "Validar"
                    if (state.hasValidatedOtherCode) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = TruequappTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = TruequappTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Has validado el código de la contraparte. Esperando que confirmen tu código.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = TruequappTheme.colorScheme.primary
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { onEvent(ChatUiEvent.ValidateConfirmationCode) },
                            enabled = state.enteredConfirmationCode.length == 6 && !state.isConfirmationLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = TruequappTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.isConfirmationLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Validando...")
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Validar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                ConfirmationStatus.EXPIRED -> {
                    Text(
                        text = "El lapso de 24 horas después de la cita acordada ha transcurrido sin una confirmación válida.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToDispute,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reportar", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onNavigateToReschedule,
                            colors = ButtonDefaults.buttonColors(containerColor = TruequappTheme.colorScheme.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Re-Citar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                ConfirmationStatus.COMPLETED -> {
                    Text(
                        text = "🎉 ¡El intercambio presencial ha sido validado exitosamente por ambas partes!",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = TruequappTheme.colorScheme.primary
                    )
                }
                ConfirmationStatus.HIDDEN -> {}
            }
        }
    }
}

