package com.truequapp.feature.safezones.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.truequapp.core.designsystem.component.TruequappPrimaryButton
import com.truequapp.core.designsystem.theme.TruequappTheme
import com.truequapp.core.domain.model.SafeZonePoint
import com.truequapp.feature.safezones.mvi.SafeZoneUiEffect
import com.truequapp.feature.safezones.mvi.SafeZoneUiEvent
import com.truequapp.feature.safezones.mvi.SafeZoneUiState
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeZoneSelectionScreen(
    tradeId: String,
    currentUserId: String,
    counterpartUserId: String,
    state: SafeZoneUiState,
    effectFlow: Flow<SafeZoneUiEffect>,
    onEvent: (SafeZoneUiEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToQr: (String) -> Unit = {},
    onSendAppointment: ((SafeZonePoint, String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentStep by remember { mutableIntStateOf(1) }
    var selectedCampusFilter by remember { mutableIntStateOf(0) }

    val handleBackAction = {
        if (currentStep > 1) {
            currentStep -= 1
        } else {
            onNavigateBack()
        }
    }

    BackHandler(enabled = true) {
        handleBackAction()
    }

    val dayChipFormat = remember { SimpleDateFormat("EEE d MMM", Locale("es", "MX")) }
    val fullDateFormat = remember { SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "MX")) }
    val dateOptions = remember {
        val list = mutableListOf<Pair<String, String>>()
        val cal = Calendar.getInstance()
        list.add("Hoy (${dayChipFormat.format(cal.time)})" to "Hoy, ${fullDateFormat.format(cal.time)}")
        cal.add(Calendar.DAY_OF_YEAR, 1)
        list.add("Mañana (${dayChipFormat.format(cal.time)})" to "Mañana, ${fullDateFormat.format(cal.time)}")
        cal.add(Calendar.DAY_OF_YEAR, 1)
        list.add(dayChipFormat.format(cal.time) to fullDateFormat.format(cal.time))
        cal.add(Calendar.DAY_OF_YEAR, 1)
        list.add(dayChipFormat.format(cal.time) to fullDateFormat.format(cal.time))
        list
    }

    var selectedDate by remember { androidx.compose.runtime.mutableStateOf(dateOptions.first().second) }
    var showCustomDateDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var customDateText by remember { androidx.compose.runtime.mutableStateOf("") }

    var selectedHour by remember { androidx.compose.runtime.mutableStateOf("04:00 PM") }
    var showCustomHourDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var customHourText by remember { androidx.compose.runtime.mutableStateOf("") }

    val openGoogleMaps = { zone: SafeZonePoint ->
        val uri = Uri.parse("geo:${zone.coordinates.latitude},${zone.coordinates.longitude}?q=${Uri.encode(zone.name)}")
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            context.startActivity(mapIntent)
        } catch (e: Exception) {
            val fallbackIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps/search/?api=1&query=${zone.coordinates.latitude},${zone.coordinates.longitude}")
            )
            context.startActivity(fallbackIntent)
        }
    }

    LaunchedEffect(tradeId) {
        onEvent(SafeZoneUiEvent.InitSafeZoneFlow(tradeId, currentUserId, counterpartUserId))
    }

    LaunchedEffect(effectFlow) {
        effectFlow.collect { effect ->
            when (effect) {
                is SafeZoneUiEffect.NavigateBack -> onNavigateBack()
                is SafeZoneUiEffect.ShowToast -> snackbarHostState.showSnackbar(effect.message)
                else -> Unit
            }
        }
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(state.midpointCoordinates.latitude, state.midpointCoordinates.longitude),
            13.5f
        )
    }

    LaunchedEffect(state.selectedSafeZone) {
        state.selectedSafeZone?.let { zone ->
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(zone.coordinates.latitude, zone.coordinates.longitude),
                    14.5f
                )
            )
        }
    }

    val filteredSafeZones = remember(state.safeZones, selectedCampusFilter) {
        when (selectedCampusFilter) {
            1 -> state.safeZones.filter { it.id.contains("forum") || it.id.contains("crystal") || it.id.contains("acaya") }
            2 -> state.safeZones.filter { it.id.contains("independencia") || it.id.contains("malecon") || it.id.contains("lanchas") }
            3 -> state.safeZones.filter { it.isCampusUniversityPartner || it.id.contains("uv") }
            else -> state.safeZones
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        val titleText = when (currentStep) {
                            1 -> "Paso 1: Lugar de Cita"
                            2 -> "Paso 2: Día de Cita"
                            else -> "Paso 3: Hora de Cita"
                        }
                        val subtitleText = when (currentStep) {
                            1 -> "Puntos Seguros (Safe Zones) • Coatzacoalcos"
                            2 -> "Fecha para la cita presencial"
                            else -> "Horario acordado para el encuentro"
                        }
                        Text(titleText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(subtitleText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = handleBackAction) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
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
        when (currentStep) {
            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    StepIndicator(currentStep = 1)

                    // Mapa interactivo Google Maps Compose con marcadores de SafeZones (CU019)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        GoogleMap(
                            modifier = Modifier.fillMaxSize(),
                            cameraPositionState = cameraPositionState,
                            uiSettings = MapUiSettings(
                                zoomControlsEnabled = true,
                                myLocationButtonEnabled = true
                            )
                        ) {
                            // Marcador de punto medio / centroide
                            Marker(
                                state = MarkerState(
                                    position = LatLng(
                                        state.midpointCoordinates.latitude,
                                        state.midpointCoordinates.longitude
                                    )
                                ),
                                title = "Punto Medio Equidistante",
                                snippet = "Centroide calculado entre ambos usuarios"
                            )

                            // Marcadores de Safe Zones
                            filteredSafeZones.forEach { zone ->
                                Marker(
                                    state = MarkerState(
                                        position = LatLng(
                                            zone.coordinates.latitude,
                                            zone.coordinates.longitude
                                        )
                                    ),
                                    title = zone.name,
                                    snippet = "Horario: ${zone.openingHour}:00 - ${zone.closingHour}:00",
                                    onClick = {
                                        onEvent(SafeZoneUiEvent.SelectSafeZone(zone.id))
                                        true
                                    }
                                )
                            }
                        }

                        // Badge flotante indicativo
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                            modifier = Modifier
                                .padding(12.dp)
                                .align(Alignment.TopStart)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = TruequappTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Monitoreo 24/7 y CCTV Activo", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Filtros de Región / Coatzacoalcos
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCampusFilter == 0,
                            onClick = { selectedCampusFilter = 0 },
                            label = { Text("Coatzacoalcos (${state.safeZones.size})") }
                        )
                        FilterChip(
                            selected = selectedCampusFilter == 1,
                            onClick = { selectedCampusFilter = 1 },
                            label = { Text("Plazas Comerciales") }
                        )
                        FilterChip(
                            selected = selectedCampusFilter == 2,
                            onClick = { selectedCampusFilter = 2 },
                            label = { Text("Malecón y Centro") }
                        )
                        FilterChip(
                            selected = selectedCampusFilter == 3,
                            onClick = { selectedCampusFilter = 3 },
                            label = { Text("UV Campus Coatza") }
                        )
                    }

                    // Lista de Puntos Seguros Verificados
                    Text(
                        text = "Puntos de Encuentro Disponibles (${filteredSafeZones.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredSafeZones, key = { it.id }) { zone ->
                            val isSelected = zone.id == state.selectedSafeZone?.id
                            SafeZoneCard(
                                zone = zone,
                                isSelected = isSelected,
                                onSelect = { onEvent(SafeZoneUiEvent.SelectSafeZone(zone.id)) },
                                onNavigateWithGps = { openGoogleMaps(zone) }
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        TruequappPrimaryButton(
                            text = "Continuar",
                            onClick = { currentStep = 2 },
                            enabled = state.selectedSafeZone != null
                        )
                    }
                }
            }

            2 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    StepIndicator(currentStep = 2)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Resumen de Lugar seleccionado
                        state.selectedSafeZone?.let { zone ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = TruequappTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Lugar Seleccionado:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = zone.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = zone.addressDescription,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    androidx.compose.material3.TextButton(onClick = { currentStep = 1 }) {
                                        Text("Cambiar", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        // Selector del Día
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = TruequappTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Elige la fecha del encuentro",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = "Fecha actual seleccionada:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TruequappTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = selectedDate,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TruequappTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Opciones rápidas:",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                dateOptions.forEach { (chipLabel, fullDate) ->
                                    val isChosen = selectedDate == fullDate
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isChosen) TruequappTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
                                        border = androidx.compose.foundation.BorderStroke(
                                            width = 1.dp,
                                            color = if (isChosen) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clickable { selectedDate = fullDate }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (isChosen) Icons.Default.CheckCircle else Icons.Default.DateRange,
                                                contentDescription = null,
                                                tint = if (isChosen) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isChosen) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedButton(
                                    onClick = {
                                        customDateText = selectedDate
                                        showCustomDateDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Especificar otra fecha personalizada")
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        TruequappPrimaryButton(
                            text = "Continuar",
                            onClick = { currentStep = 3 },
                            enabled = selectedDate.isNotBlank()
                        )
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    StepIndicator(currentStep = 3)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Resumen de Lugar y Día
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = TruequappTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Lugar acordado:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = state.selectedSafeZone?.name ?: "Punto Seguro",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    androidx.compose.material3.TextButton(onClick = { currentStep = 1 }) {
                                        Text("Cambiar", fontSize = 11.sp)
                                    }
                                }

                                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = TruequappTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Día acordado:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = selectedDate,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    androidx.compose.material3.TextButton(onClick = { currentStep = 2 }) {
                                        Text("Cambiar", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        // Selector de Hora
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = TruequappTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Elige la hora del encuentro",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = "Hora seleccionada:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TruequappTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = selectedHour,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TruequappTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Horarios sugeridos:",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                val timeSlots = listOf("10:00 AM", "12:00 PM", "02:00 PM", "04:00 PM", "06:00 PM", "07:00 PM")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    timeSlots.forEach { slot ->
                                        FilterChip(
                                            selected = selectedHour == slot,
                                            onClick = { selectedHour = slot },
                                            label = { Text(slot, fontSize = 12.sp) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                OutlinedButton(
                                    onClick = {
                                        customHourText = selectedHour
                                        showCustomHourDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Especificar otra hora personalizada")
                                }
                            }
                        }

                        // Consejo de seguridad
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = TruequappTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Recomendación: Acuerda el encuentro en horarios con afluencia y luz del día para mayor seguridad de ambos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        TruequappPrimaryButton(
                            text = "Enviar",
                            onClick = {
                                val selected = state.selectedSafeZone
                                if (selected != null) {
                                    onSendAppointment?.invoke(selected, selectedDate, selectedHour)
                                    onEvent(SafeZoneUiEvent.ConfirmAppointment)
                                    onNavigateBack()
                                }
                            },
                            enabled = state.selectedSafeZone != null && selectedDate.isNotBlank() && selectedHour.isNotBlank()
                        )
                    }
                }
            }
        }
    }

    if (showCustomDateDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCustomDateDialog = false },
            title = { Text("Especificar Día de Cita") },
            text = {
                Column {
                    Text(
                        text = "Ingresa la fecha deseada (ej. Sábado, 28 de Noviembre o 30/11/2026):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = customDateText,
                        onValueChange = { customDateText = it },
                        singleLine = true,
                        placeholder = { Text("Ej. Sábado, 28 de Noviembre") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (customDateText.isNotBlank()) {
                            selectedDate = customDateText.trim()
                        }
                        showCustomDateDialog = false
                    }
                ) {
                    Text("Aceptar", color = TruequappTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showCustomDateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showCustomHourDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCustomHourDialog = false },
            title = { Text("Especificar Hora de Cita") },
            text = {
                Column {
                    Text(
                        text = "Ingresa la hora deseada para la reunión presencial:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = customHourText,
                        onValueChange = { customHourText = it },
                        singleLine = true,
                        placeholder = { Text("Ej. 03:30 PM") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (customHourText.isNotBlank()) {
                            selectedHour = customHourText.trim()
                        }
                        showCustomHourDialog = false
                    }
                ) {
                    Text("Aceptar", color = TruequappTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showCustomHourDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SafeZoneCard(
    zone: SafeZonePoint,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onNavigateWithGps: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                TruequappTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = if (isSelected) TruequappTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = zone.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = zone.addressDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.outline)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${zone.openingHour}:00 - ${zone.closingHour}:00",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                        if (zone.hasVideoSurveillance) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(12.dp), tint = TruequappTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CCTV 24/7", fontSize = 11.sp, color = TruequappTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onNavigateWithGps,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cómo llegar con GPS", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun StepIndicator(currentStep: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val steps = listOf("1. Lugar", "2. Día", "3. Hora")
        steps.forEachIndexed { index, title ->
            val stepNum = index + 1
            val isActive = currentStep == stepNum
            val isDone = currentStep > stepNum

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    isActive -> TruequappTheme.colorScheme.primary
                    isDone -> TruequappTheme.colorScheme.primary.copy(alpha = 0.2f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = TruequappTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            isActive -> MaterialTheme.colorScheme.onPrimary
                            isDone -> TruequappTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}



