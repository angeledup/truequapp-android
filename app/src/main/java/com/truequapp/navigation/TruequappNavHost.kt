package com.truequapp.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.truequapp.auth.ui.LoginRoute
import com.truequapp.auth.ui.LoginViewModel
import com.truequapp.auth.ui.RegisterRoute
import com.truequapp.auth.ui.RegisterViewModel
import com.truequapp.core.designsystem.theme.TruequappTheme
import com.truequapp.feature.catalog.mvi.CatalogViewModel
import com.truequapp.feature.catalog.ui.CatalogFeedScreen
import com.truequapp.feature.catalog.ui.ItemPublishScreen
import com.truequapp.feature.chat.mvi.ChatListViewModel
import com.truequapp.feature.chat.mvi.ChatViewModel
import com.truequapp.feature.chat.ui.ChatListScreen
import com.truequapp.feature.chat.ui.ChatScreen
import com.truequapp.feature.safezones.mvi.SafeZoneViewModel
import com.truequapp.feature.safezones.ui.AccountDeletionScreen
import com.truequapp.feature.safezones.ui.DisputeReportScreen
import com.truequapp.feature.safezones.ui.QrExchangeScreen
import com.truequapp.feature.safezones.ui.SafeZoneSelectionScreen
import com.truequapp.feature.safezones.ui.TradeReviewScreen
import com.truequapp.feature.trade.mvi.TradeUiEvent
import com.truequapp.feature.trade.mvi.TradeViewModel
import com.truequapp.feature.trade.ui.CreateTradeProposalScreen
import com.truequapp.feature.trade.ui.TradeListScreen
import com.truequapp.feature.trade.ui.TradeNegotiationScreen
import com.truequapp.profile.ui.ProfileRoute
import com.truequapp.profile.ui.ProfileViewModel
import com.truequapp.profile.ui.SettingsRoute
import com.truequapp.profile.ui.SettingsViewModel
import com.truequapp.sync.SyncViewModel
import com.truequapp.sync.ui.SyncStatusBanner

@Composable
fun TruequappNavHost(
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Login.route

    val syncViewModel: SyncViewModel = hiltViewModel()
    val syncState by syncViewModel.syncState.collectAsStateWithLifecycle()
    val inAppNotifications by syncViewModel.inAppNotifications.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> syncViewModel.startPeriodicSync()
                Lifecycle.Event.ON_STOP -> syncViewModel.stopPeriodicSync()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            syncViewModel.stopPeriodicSync()
        }
    }

    val topLevelRoutes = listOf(
        Screen.Catalog.route,
        Screen.Trades.route,
        Screen.Messages.route,
        Screen.Profile.route
    )
    val shouldShowBottomBar = currentRoute in topLevelRoutes

    Scaffold(
        bottomBar = {
            Column {
                SyncStatusBanner(
                    syncState = syncState,
                    onRetry = { syncViewModel.retrySync() }
                )
                if (shouldShowBottomBar) {
                    NavigationBar(
                        containerColor = TruequappTheme.colorScheme.surface,
                        contentColor = TruequappTheme.colorScheme.onSurface
                    ) {
                    val items = listOf(
                        Triple(Screen.Catalog, Icons.Default.Home, "Catálogo"),
                        Triple(Screen.Trades, Icons.Default.SwapHoriz, "Trueques"),
                        Triple(Screen.Messages, Icons.AutoMirrored.Filled.Chat, "Mensajes"),
                        Triple(Screen.Profile, Icons.Default.AccountCircle, "Perfil")
                    )

                    items.forEach { (screen, icon, label) ->
                        val selected = currentRoute == screen.route
                        NavigationBarItem(
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 11.sp) },
                            selected = selected,
                            onClick = {
                                if (currentRoute != screen.route) {
                                    navController.navigate(screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TruequappTheme.colorScheme.primary,
                                selectedTextColor = TruequappTheme.colorScheme.primary,
                                indicatorColor = TruequappTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        }
    }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Login.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            // Pantalla de Inicio de Sesión SQL (Fase 2)
            composable(Screen.Login.route) {
                val loginViewModel: LoginViewModel = hiltViewModel()
                LoginRoute(
                    viewModel = loginViewModel,
                    onNavigateToRegister = {
                        navController.navigate(Screen.Register.route)
                    },
                    onLoginSuccess = {
                        navController.navigate(Screen.Catalog.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    }
                )
            }

            // Pantalla de Registro de Cuenta con 7 Columnas SQL (Fase 2)
            composable(Screen.Register.route) {
                val registerViewModel: RegisterViewModel = hiltViewModel()
                RegisterRoute(
                    viewModel = registerViewModel,
                    onNavigateBackToLogin = { _ ->
                        navController.popBackStack()
                    }
                )
            }

            // Compatibilidad para Screen.Auth
            composable(Screen.Auth.route) {
                val loginViewModel: LoginViewModel = hiltViewModel()
                LoginRoute(
                    viewModel = loginViewModel,
                    onNavigateToRegister = {
                        navController.navigate(Screen.Register.route)
                    },
                    onLoginSuccess = {
                        navController.navigate(Screen.Catalog.route) {
                            popUpTo(Screen.Auth.route) { inclusive = true }
                        }
                    }
                )
            }

            // Marketplace Feed (CU008)
            composable(Screen.Catalog.route) {
                val catalogViewModel: CatalogViewModel = hiltViewModel()
                val catalogState by catalogViewModel.uiState.collectAsStateWithLifecycle()

                CatalogFeedScreen(
                    state = catalogState,
                    effectFlow = catalogViewModel.uiEffect,
                    onEvent = catalogViewModel::onEvent,
                    onNavigateToItemDetail = { targetItemId ->
                        if (navController.currentDestination?.route == Screen.Catalog.route) {
                            navController.navigate(Screen.CreateTrade.createRoute(targetItemId)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onNavigateToPublish = {
                        navController.navigate(Screen.PublishItem.route)
                    },
                    onCoinsClick = {
                        navController.navigate(Screen.Trades.route)
                    },
                    onManualSync = {
                        syncViewModel.retrySync()
                    },
                    unreadNotifications = inAppNotifications.size,
                    notifications = inAppNotifications,
                    onNotificationClick = { notif ->
                        val propId = notif.proposalId
                        if (!propId.isNullOrBlank()) {
                            navController.navigate(Screen.TradeNegotiation.createRoute(propId))
                        } else {
                            navController.navigate(Screen.Trades.route)
                        }
                    }
                )
            }

            // Publicación WebP (CU005)
            composable(Screen.PublishItem.route) {
                val catalogViewModel: CatalogViewModel = hiltViewModel()
                val catalogState by catalogViewModel.uiState.collectAsStateWithLifecycle()

                ItemPublishScreen(
                    state = catalogState,
                    effectFlow = catalogViewModel.uiEffect,
                    onEvent = catalogViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Listado de Propuestas Activas e Historial (Trueques)
            composable(Screen.Trades.route) {
                val tradeViewModel: TradeViewModel = hiltViewModel()
                val tradeState by tradeViewModel.uiState.collectAsStateWithLifecycle()

                TradeListScreen(
                    state = tradeState,
                    onEvent = tradeViewModel::onEvent,
                    onSelectProposal = { proposalId ->
                        navController.navigate(Screen.TradeNegotiation.createRoute(proposalId))
                    },
                    onNavigateToChat = { proposalId ->
                        navController.navigate(Screen.Chat.createRoute(proposalId))
                    }
                )
            }

            // Menú Principal: Listado de Mensajes / Chats Transaccionales (Módulo 4)
            composable(Screen.Messages.route) {
                val chatListViewModel: ChatListViewModel = hiltViewModel()
                val chatListState by chatListViewModel.uiState.collectAsStateWithLifecycle()

                ChatListScreen(
                    state = chatListState,
                    effectFlow = chatListViewModel.uiEffect,
                    onEvent = chatListViewModel::onEvent,
                    onNavigateToChat = { proposalId ->
                        navController.navigate(Screen.Chat.createRoute(proposalId))
                    }
                )
            }

            // Bandeja de Chats Transaccionales (Ruta alias)
            composable(Screen.ChatList.route) {
                val chatListViewModel: ChatListViewModel = hiltViewModel()
                val chatListState by chatListViewModel.uiState.collectAsStateWithLifecycle()

                ChatListScreen(
                    state = chatListState,
                    effectFlow = chatListViewModel.uiEffect,
                    onEvent = chatListViewModel::onEvent,
                    onNavigateToChat = { proposalId ->
                        navController.navigate(Screen.Chat.createRoute(proposalId))
                    }
                )
            }

            // Proponer Trueque Directo o Híbrido (CU009, RN-02, Opción A)
            composable(
                route = Screen.CreateTrade.route,
                arguments = listOf(navArgument("targetItemId") { type = NavType.StringType })
            ) { backStackEntry ->
                val targetItemId = backStackEntry.arguments?.getString("targetItemId").orEmpty()
                val tradeViewModel: TradeViewModel = hiltViewModel()
                val tradeState by tradeViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(targetItemId) {
                    if (targetItemId.isNotBlank()) {
                        tradeViewModel.onEvent(TradeUiEvent.InitTradeCreation(targetItemId, ""))
                    }
                }

                CreateTradeProposalScreen(
                    state = tradeState,
                    effectFlow = tradeViewModel.uiEffect,
                    onEvent = tradeViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToNegotiation = { proposalId ->
                        navController.navigate(Screen.TradeNegotiation.createRoute(proposalId)) {
                            popUpTo(Screen.Trades.route)
                        }
                    }
                )
            }

            // Detalle y Negociación de Propuesta (CU010, CU011, CU012, RN-01, RN-07)
            composable(
                route = Screen.TradeNegotiation.route,
                arguments = listOf(navArgument("proposalId") { type = NavType.StringType })
            ) { backStackEntry ->
                val proposalId = backStackEntry.arguments?.getString("proposalId").orEmpty()
                val tradeViewModel: TradeViewModel = hiltViewModel()
                val tradeState by tradeViewModel.uiState.collectAsStateWithLifecycle()

                TradeNegotiationScreen(
                    proposalId = proposalId,
                    state = tradeState,
                    effectFlow = tradeViewModel.uiEffect,
                    onEvent = tradeViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToChat = { pId ->
                        navController.navigate(Screen.Chat.createRoute(pId))
                    },
                    onNavigateToSafeZone = { _ ->
                        navController.navigate(Screen.SafeZones.route)
                    },
                    onNavigateToQr = { tradeId ->
                        navController.navigate(Screen.QrExchange.createRoute(tradeId))
                    }
                )
            }

            // Chat Privado Transaccional (CU018, RN-03)
            composable(
                route = Screen.Chat.route,
                arguments = listOf(navArgument("proposalId") { type = NavType.StringType })
            ) { backStackEntry ->
                val proposalId = backStackEntry.arguments?.getString("proposalId").orEmpty()
                val chatViewModel: ChatViewModel = hiltViewModel()
                val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()

                ChatScreen(
                    proposalId = proposalId,
                    state = chatState,
                    effectFlow = chatViewModel.uiEffect,
                    onEvent = chatViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToSafeZone = {
                        navController.navigate(Screen.SafeZones.createRoute(proposalId))
                    },
                    onNavigateToDispute = { pid ->
                        navController.navigate(Screen.Dispute.createRoute(pid))
                    }
                )
            }

            // Puntos Seguros Geoespaciales (CU019 / Punto Seguro CETIS 79)
            composable(
                route = Screen.SafeZones.route,
                arguments = listOf(
                    navArgument("proposalId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val proposalId = backStackEntry.arguments?.getString("proposalId").orEmpty()
                val safeZoneViewModel: SafeZoneViewModel = hiltViewModel()
                val safeZoneState by safeZoneViewModel.uiState.collectAsStateWithLifecycle()

                val chatBackStackEntry = androidx.compose.runtime.remember(backStackEntry) {
                    try {
                        if (proposalId.isNotBlank()) navController.getBackStackEntry(Screen.Chat.createRoute(proposalId)) else null
                    } catch (_: Exception) {
                        null
                    }
                }
                val chatViewModel: ChatViewModel = if (chatBackStackEntry != null) {
                    hiltViewModel(chatBackStackEntry)
                } else {
                    hiltViewModel()
                }

                SafeZoneSelectionScreen(
                    tradeId = proposalId.ifBlank { "prop_seed_v2c_01" },
                    currentUserId = chatViewModel.uiState.value.currentUserId,
                    counterpartUserId = chatViewModel.uiState.value.otherUserId,
                    state = safeZoneState,
                    effectFlow = safeZoneViewModel.uiEffect,
                    onEvent = safeZoneViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToQr = { tradeId ->
                        navController.navigate(Screen.QrExchange.createRoute(tradeId))
                    },
                    onSendAppointment = { zone, date, time ->
                        chatViewModel.onEvent(
                            com.truequapp.feature.chat.mvi.ChatUiEvent.SendAppointmentProposal(
                                proposalId = proposalId,
                                zoneId = zone.id,
                                zoneName = zone.name,
                                zoneAddress = zone.addressDescription,
                                date = date,
                                time = time
                            )
                        )
                    }
                )
            }

            // Confirmación Presencial QR y OTP Fallback (CU020 / Fase 3)
            composable(
                route = Screen.QrExchange.route,
                arguments = listOf(navArgument("tradeId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tradeId = backStackEntry.arguments?.getString("tradeId").orEmpty()
                val safeZoneViewModel: SafeZoneViewModel = hiltViewModel()
                val safeZoneState by safeZoneViewModel.uiState.collectAsStateWithLifecycle()

                QrExchangeScreen(
                    tradeId = tradeId,
                    state = safeZoneState,
                    effectFlow = safeZoneViewModel.uiEffect,
                    onEvent = safeZoneViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToReview = { tId ->
                        navController.navigate(Screen.TradeReview.createRoute(tId))
                    },
                    onNavigateToDispute = { tId ->
                        navController.navigate(Screen.Dispute.createRoute(tId))
                    }
                )
            }

            // Calificación Doble Ciega Pública (CU020, RN-12 / Fase 3)
            composable(
                route = Screen.TradeReview.route,
                arguments = listOf(navArgument("tradeId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tradeId = backStackEntry.arguments?.getString("tradeId").orEmpty()
                val safeZoneViewModel: SafeZoneViewModel = hiltViewModel()
                val safeZoneState by safeZoneViewModel.uiState.collectAsStateWithLifecycle()

                TradeReviewScreen(
                    tradeId = tradeId,
                    state = safeZoneState,
                    effectFlow = safeZoneViewModel.uiEffect,
                    onEvent = safeZoneViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Gestión de Disputas y Anti-Spoofing (CU022, RN-08 / Fase 3)
            composable(
                route = Screen.Dispute.route,
                arguments = listOf(navArgument("tradeId") { type = NavType.StringType })
            ) { backStackEntry ->
                val tradeId = backStackEntry.arguments?.getString("tradeId").orEmpty()
                val safeZoneViewModel: SafeZoneViewModel = hiltViewModel()
                val safeZoneState by safeZoneViewModel.uiState.collectAsStateWithLifecycle()

                DisputeReportScreen(
                    tradeId = tradeId,
                    state = safeZoneState,
                    effectFlow = safeZoneViewModel.uiEffect,
                    onEvent = safeZoneViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Baja de Cuenta y Supresión de Datos GDPR (CU002 / Fase 3)
            composable(Screen.AccountDeletion.route) {
                val safeZoneViewModel: SafeZoneViewModel = hiltViewModel()
                val safeZoneState by safeZoneViewModel.uiState.collectAsStateWithLifecycle()

                AccountDeletionScreen(
                    state = safeZoneState,
                    onEvent = safeZoneViewModel::onEvent,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            // Perfil de Usuario con información real de la base de datos SQL (Fase 2)
            composable(Screen.Profile.route) {
                val profileViewModel: ProfileViewModel = hiltViewModel()
                ProfileRoute(
                    viewModel = profileViewModel,
                    onLogoutSuccess = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    }
                )
            }

            // Apartado de Ajustes (Modificar nombre de usuario, contraseña y correo registrado)
            composable(Screen.Settings.route) {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                SettingsRoute(
                    viewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
