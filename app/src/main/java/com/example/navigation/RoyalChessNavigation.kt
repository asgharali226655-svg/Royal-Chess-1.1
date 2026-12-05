package com.example.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.chess.model.PieceColor
import com.example.data.firebase.LeaderboardUiState
import com.example.data.preferences.UserPreferences
import com.example.feature.auth.AuthScreen
import com.example.feature.home.HomeScreen
import com.example.feature.leaderboard.LeaderboardScreen
import com.example.feature.learn.LearnChessScreen
import com.example.feature.play.FriendRoomDialog
import com.example.feature.play.OnlineMatchScreen
import com.example.feature.play.PlayOfflineScreen
import com.example.feature.play.PlayOnlineScreen
import com.example.feature.profile.ProfileScreen
import com.example.feature.puzzle.DailyPuzzleScreen
import com.example.feature.settings.PrivacyPolicyScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.splash.SplashScreen
import com.example.feature.themes.ThemesStoreScreen
import com.example.ui.GlobalMatchmakingUiState
import com.example.ui.RoyalChessViewModel
import com.example.ui.components.FeedbackAndContactDialog
import com.example.ui.components.RoyalKnightEmblem
import com.example.ui.components.RoyalVipPassSheet

object RoyalChessRoutes {
    const val SPLASH = "splash"
    const val AUTH = "auth"
    const val HOME = "home"
    const val THEMES_STORE = "themes_store"
    const val PLAY_ONLINE = "play_online"
    const val ONLINE_MATCH_PATTERN = "online_match/{roomCode}/{color}/{isPrivate}"
    const val PLAY_OFFLINE = "play_offline"
    const val DAILY_PUZZLE = "daily_puzzle"
    const val LEARN_CHESS = "learn_chess"
    const val LEADERBOARD = "leaderboard"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val PRIVACY_POLICY = "privacy_policy"

    fun onlineMatchRoute(
        roomCode: String,
        color: PieceColor,
        isPrivateRoom: Boolean = false
    ): String = "online_match/${roomCode.trim().uppercase()}/${color.name}/$isPrivateRoom"
}

private data class TopLevelNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelItems = listOf(
    TopLevelNavItem(
        route = RoyalChessRoutes.HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home"
    ),
    TopLevelNavItem(
        route = RoyalChessRoutes.DAILY_PUZZLE,
        labelRes = R.string.nav_daily_puzzle,
        selectedIcon = Icons.Rounded.Extension,
        unselectedIcon = Icons.Outlined.Extension,
        testTag = "nav_tab_puzzle"
    ),
    TopLevelNavItem(
        route = RoyalChessRoutes.LEARN_CHESS,
        labelRes = R.string.nav_learn_chess,
        selectedIcon = Icons.Rounded.School,
        unselectedIcon = Icons.Outlined.School,
        testTag = "nav_tab_learn"
    ),
    TopLevelNavItem(
        route = RoyalChessRoutes.PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_tab_profile"
    )
)

@Composable
fun RoyalChessApp(
    viewModel: RoyalChessViewModel = viewModel(),
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isPrefsLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val isAuthBusy by viewModel.isAuthBusy.collectAsStateWithLifecycle()
    val isSendingPasswordReset by viewModel.isSendingPasswordReset.collectAsStateWithLifecycle()
    val passwordResetFeedback by viewModel.passwordResetFeedback.collectAsStateWithLifecycle()
    val passwordResetIsError by viewModel.passwordResetIsError.collectAsStateWithLifecycle()
    val isAvatarUploading by viewModel.isAvatarUploading.collectAsStateWithLifecycle()
    val avatarFeedback by viewModel.avatarFeedback.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val accountActionError by viewModel.accountActionError.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val selectedLeaderboardDivision by viewModel.selectedLeaderboardDivision.collectAsStateWithLifecycle()
    val friendRoomBusy by viewModel.friendRoomBusy.collectAsStateWithLifecycle()
    val friendRoomError by viewModel.friendRoomError.collectAsStateWithLifecycle()
    val generatedFriendRoomCode by viewModel.generatedFriendRoomCode.collectAsStateWithLifecycle()
    val globalMatchmakingState by viewModel.globalMatchmakingState.collectAsStateWithLifecycle()
    val billingState by viewModel.billingState.collectAsStateWithLifecycle()
    val isRefreshingVipStatus by viewModel.isRefreshingVipStatus.collectAsStateWithLifecycle()
    val vipRefreshMessage by viewModel.vipRefreshMessage.collectAsStateWithLifecycle()
    val currentCloudUid by viewModel.currentCloudUid.collectAsStateWithLifecycle()
    val isSubmittingFeedback by viewModel.isSubmittingFeedback.collectAsStateWithLifecycle()
    val isCloudAuthSignedIn by viewModel.isCloudAuthSignedIn.collectAsStateWithLifecycle()
    val isCloudSyncConfigured = viewModel.isCloudSyncConfigured

    var showFriendRoomDialog by rememberSaveable { mutableStateOf(false) }
    var showVipPassSheet by rememberSaveable { mutableStateOf(false) }
    var showFeedbackDialog by rememberSaveable { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevelRoutes = TopLevelItems.map { it.route }.toSet()
    val showTopLevelChrome = currentRoute in topLevelRoutes

    fun navigateToTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(RoyalChessRoutes.HOME) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToAuthClearingBackstack() {
        navController.navigate(RoyalChessRoutes.AUTH) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun navigateToHomeClearingBackstack() {
        navController.navigate(RoyalChessRoutes.HOME) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun returnToHomeCleanly() {
        showFriendRoomDialog = false
        viewModel.clearFriendRoomDialogState()
        viewModel.cancelGlobalMatchmaking()
        val popped = navController.popBackStack(RoyalChessRoutes.HOME, inclusive = false)
        if (!popped) {
            navController.navigate(RoyalChessRoutes.HOME) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    fun navigateToOnlineMatch(
        roomCode: String,
        assignedColor: PieceColor,
        isPrivateRoom: Boolean = false
    ) {
        showFriendRoomDialog = false
        viewModel.clearFriendRoomDialogState()
        navController.navigate(RoyalChessRoutes.onlineMatchRoute(roomCode, assignedColor, isPrivateRoom)) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (showTopLevelChrome && useNavigationRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Box(modifier = Modifier.padding(vertical = 12.dp)) {
                            RoyalKnightEmblem(size = 42.dp)
                        }
                    }
                ) {
                    TopLevelItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTopLevel(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = { Text(stringResource(item.labelRes)) },
                            modifier = Modifier.testTag(item.testTag),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    RoyalChessNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        preferences = preferences,
                        isPrefsLoaded = isPrefsLoaded,
                        authError = authError,
                        isAuthBusy = isAuthBusy,
                        isSendingPasswordReset = isSendingPasswordReset,
                        passwordResetFeedback = passwordResetFeedback,
                        passwordResetIsError = passwordResetIsError,
                        isAvatarUploading = isAvatarUploading,
                        avatarFeedback = avatarFeedback,
                        isDeletingAccount = isDeletingAccount,
                        accountActionError = accountActionError,
                        isCloudSyncConfigured = isCloudSyncConfigured,
                        isCloudAuthSignedIn = isCloudAuthSignedIn,
                        leaderboardState = leaderboardState,
                        selectedLeaderboardDivision = selectedLeaderboardDivision,
                        globalMatchmakingState = globalMatchmakingState,
                        onOpenFriendRoom = {
                            viewModel.clearFriendRoomDialogState()
                            showFriendRoomDialog = true
                        },
                        onOpenVipPass = {
                            viewModel.clearBillingStatus()
                            viewModel.refreshCloudProfile()
                            showVipPassSheet = true
                        },
                        onOpenFeedbackDialog = {
                            showFeedbackDialog = true
                        },
                        onNavigateToOnlineMatch = ::navigateToOnlineMatch,
                        onNavigateToTopLevel = ::navigateToTopLevel,
                        onNavigateToAuth = ::navigateToAuthClearingBackstack,
                        onNavigateToHome = ::navigateToHomeClearingBackstack,
                        onReturnToHomeCleanly = ::returnToHomeCleanly
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showTopLevelChrome) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            TopLevelItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag(item.testTag),
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    RoyalChessNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        preferences = preferences,
                        isPrefsLoaded = isPrefsLoaded,
                        authError = authError,
                        isAuthBusy = isAuthBusy,
                        isSendingPasswordReset = isSendingPasswordReset,
                        passwordResetFeedback = passwordResetFeedback,
                        passwordResetIsError = passwordResetIsError,
                        isAvatarUploading = isAvatarUploading,
                        avatarFeedback = avatarFeedback,
                        isDeletingAccount = isDeletingAccount,
                        accountActionError = accountActionError,
                        isCloudSyncConfigured = isCloudSyncConfigured,
                        isCloudAuthSignedIn = isCloudAuthSignedIn,
                        leaderboardState = leaderboardState,
                        selectedLeaderboardDivision = selectedLeaderboardDivision,
                        globalMatchmakingState = globalMatchmakingState,
                        onOpenFriendRoom = {
                            viewModel.clearFriendRoomDialogState()
                            showFriendRoomDialog = true
                        },
                        onOpenVipPass = {
                            viewModel.clearBillingStatus()
                            viewModel.refreshCloudProfile()
                            showVipPassSheet = true
                        },
                        onOpenFeedbackDialog = {
                            showFeedbackDialog = true
                        },
                        onNavigateToOnlineMatch = ::navigateToOnlineMatch,
                        onNavigateToTopLevel = ::navigateToTopLevel,
                        onNavigateToAuth = ::navigateToAuthClearingBackstack,
                        onNavigateToHome = ::navigateToHomeClearingBackstack,
                        onReturnToHomeCleanly = ::returnToHomeCleanly
                    )
                }
            }
        }
    }

    if (showFriendRoomDialog) {
        FriendRoomDialog(
            defaultTimeControl = preferences.defaultTimeControl,
            isBusy = friendRoomBusy,
            errorMessage = friendRoomError,
            generatedRoomCode = generatedFriendRoomCode,
            isCloudOnlineEnabled = isCloudSyncConfigured,
            onClearState = viewModel::clearFriendRoomDialogState,
            onCreateRoom = {
                viewModel.createFriendRoom(onFriendJoined = ::navigateToOnlineMatch)
            },
            onJoinRoom = { code ->
                viewModel.joinFriendRoom(code) { roomCode, color, isPrivate ->
                    navigateToOnlineMatch(roomCode, color, isPrivate)
                }
            },
            onEnterCreatedRoom = { roomCode, color ->
                navigateToOnlineMatch(roomCode, color, true)
            },
            onDismiss = {
                viewModel.clearFriendRoomDialogState()
                showFriendRoomDialog = false
            }
        )
    }

    if (showVipPassSheet) {
        RoyalVipPassSheet(
            isVipActive = preferences.isVipActive,
            activeVipProductId = preferences.vipProductId,
            displayName = preferences.displayName,
            email = preferences.authEmail,
            userUid = currentCloudUid.ifBlank { viewModel.resolveVipAccountUid() },
            isRefreshingVip = isRefreshingVipStatus,
            vipRefreshMessage = vipRefreshMessage,
            billingState = billingState,
            onRefreshVipStatus = viewModel::refreshVipStatusFromCloud,
            onToggleDebugVipPreview = viewModel::setDebugVipPreview,
            onDismiss = { showVipPassSheet = false }
        )
    }

    if (showFeedbackDialog) {
        FeedbackAndContactDialog(
            supportUserId = viewModel.resolveSupportUserId(),
            isSubmitting = isSubmittingFeedback,
            onSubmitFeedback = viewModel::submitFeedback,
            onDismiss = { showFeedbackDialog = false }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun RoyalChessNavHost(
    navController: NavHostController,
    viewModel: RoyalChessViewModel,
    preferences: UserPreferences,
    isPrefsLoaded: Boolean,
    authError: String?,
    isAuthBusy: Boolean,
    isSendingPasswordReset: Boolean,
    passwordResetFeedback: String?,
    passwordResetIsError: Boolean,
    isAvatarUploading: Boolean,
    avatarFeedback: String?,
    isDeletingAccount: Boolean,
    accountActionError: String?,
    isCloudSyncConfigured: Boolean,
    isCloudAuthSignedIn: Boolean,
    leaderboardState: LeaderboardUiState,
    selectedLeaderboardDivision: String,
    globalMatchmakingState: GlobalMatchmakingUiState,
    onOpenFriendRoom: () -> Unit,
    onOpenVipPass: () -> Unit,
    onOpenFeedbackDialog: () -> Unit,
    onNavigateToOnlineMatch: (String, PieceColor, Boolean) -> Unit,
    onNavigateToTopLevel: (String) -> Unit,
    onNavigateToAuth: () -> Unit,
    onNavigateToHome: () -> Unit,
    onReturnToHomeCleanly: () -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = RoyalChessRoutes.SPLASH,
        enterTransition = { fadeIn(animationSpec = tween(220)) },
        exitTransition = { fadeOut(animationSpec = tween(180)) }
    ) {
        composable(RoyalChessRoutes.SPLASH) {
            var splashFinished by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(splashFinished, isPrefsLoaded, preferences.hasCompletedAuthGate) {
                if (splashFinished && isPrefsLoaded) {
                    val target = if (preferences.hasCompletedAuthGate) {
                        RoyalChessRoutes.HOME
                    } else {
                        RoyalChessRoutes.AUTH
                    }
                    navController.navigate(target) {
                        popUpTo(RoyalChessRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            SplashScreen(
                onSplashFinished = {
                    splashFinished = true
                }
            )
        }

        composable(RoyalChessRoutes.AUTH) {
            AuthScreen(
                registeredEmailHint = preferences.registeredEmail,
                externalError = authError,
                isBusy = isAuthBusy,
                isCloudSyncConfigured = isCloudSyncConfigured,
                isSendingPasswordReset = isSendingPasswordReset,
                passwordResetFeedback = passwordResetFeedback,
                passwordResetIsError = passwordResetIsError,
                onClearError = viewModel::clearAuthError,
                onSignIn = { email, password ->
                    viewModel.signIn(email, password, onSuccess = onNavigateToHome)
                },
                onCreateAccount = { name, email, password ->
                    viewModel.createAccount(name, email, password, onSuccess = onNavigateToHome)
                },
                onSendPasswordReset = viewModel::sendPasswordResetEmail,
                onClearPasswordResetFeedback = viewModel::clearPasswordResetFeedback,
                onContinueAsGuest = {
                    viewModel.continueAsGuest(onSuccess = onNavigateToHome)
                }
            )
        }

        composable(RoyalChessRoutes.HOME) {
            HomeScreen(
                preferences = preferences,
                onPlayOnlineClick = { navController.navigate(RoyalChessRoutes.PLAY_ONLINE) },
                onPlayWithFriendClick = onOpenFriendRoom,
                onPlayOfflineClick = { navController.navigate(RoyalChessRoutes.PLAY_OFFLINE) },
                onThemesClick = { navController.navigate(RoyalChessRoutes.THEMES_STORE) },
                onLeaderboardClick = { navController.navigate(RoyalChessRoutes.LEADERBOARD) },
                onProfileClick = { onNavigateToTopLevel(RoyalChessRoutes.PROFILE) },
                onSettingsClick = { navController.navigate(RoyalChessRoutes.SETTINGS) }
            )
        }

        composable(RoyalChessRoutes.THEMES_STORE) {
            ThemesStoreScreen(
                preferences = preferences,
                onSelectOrUnlockBoardTheme = viewModel::setBoardTheme,
                onSelectOrUnlockPieceStyle = viewModel::setPieceStyle,
                onWatchRewardedAdCoins = viewModel::creditRewardedAdCoins,
                onOpenVipPass = onOpenVipPass,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(RoyalChessRoutes.PLAY_ONLINE) {
            PlayOnlineScreen(
                preferences = preferences,
                matchmakingState = globalMatchmakingState,
                isCloudSyncConfigured = isCloudSyncConfigured,
                onSelectTimeControl = viewModel::setDefaultTimeControl,
                onStartGlobalMatchmaking = {
                    viewModel.startGlobalMatchmaking(onMatchReady = onNavigateToOnlineMatch)
                },
                onCancelGlobalMatchmaking = viewModel::cancelGlobalMatchmaking,
                onDismissNoInternetDialog = viewModel::dismissNoInternetDialog,
                onPlayWithFriend = onOpenFriendRoom,
                onLaunchOfflinePractice = { mode ->
                    viewModel.setOfflineMode(mode)
                    navController.navigate(RoyalChessRoutes.PLAY_OFFLINE)
                },
                onOpenAuth = onNavigateToAuth,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = RoyalChessRoutes.ONLINE_MATCH_PATTERN,
            arguments = listOf(
                navArgument("roomCode") { type = NavType.StringType },
                navArgument("color") { type = NavType.StringType },
                navArgument("isPrivate") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { entry ->
            val roomCode = entry.arguments?.getString("roomCode").orEmpty()
            val colorName = entry.arguments?.getString("color").orEmpty()
            val isPrivateRoom = entry.arguments?.getBoolean("isPrivate") ?: false
            val assignedColor = runCatching { PieceColor.valueOf(colorName) }.getOrDefault(PieceColor.WHITE)

            OnlineMatchScreen(
                roomCode = roomCode,
                assignedColor = assignedColor,
                isPrivateRoom = isPrivateRoom,
                preferences = preferences,
                onSelectBoardTheme = viewModel::setBoardTheme,
                onSelectPieceStyle = viewModel::setPieceStyle,
                onOpenVipPass = onOpenVipPass,
                onToggleSound = viewModel::setSoundEnabled,
                onRecordMatchResult = { outcome, opponentElo, mode, opponentLabel, onDelta ->
                    viewModel.recordMatchResult(
                        outcome = outcome,
                        opponentElo = opponentElo,
                        modeOverride = mode,
                        opponentLabelOverride = opponentLabel,
                        onEloDeltaCalculated = onDelta
                    )
                },
                onReportUser = { targetId, targetName, reason, details, matchRoom, alsoBlock, onComplete ->
                    viewModel.reportUser(
                        reportedUserId = targetId,
                        reportedDisplayName = targetName,
                        reason = reason,
                        details = details,
                        roomCode = matchRoom,
                        alsoBlock = alsoBlock,
                        onComplete = onComplete
                    )
                },
                onBlockUser = viewModel::blockUser,
                onUnblockUser = viewModel::unblockUser,
                onExitMatch = onReturnToHomeCleanly
            )
        }

        composable(RoyalChessRoutes.PLAY_OFFLINE) {
            PlayOfflineScreen(
                preferences = preferences,
                onSelectOfflineMode = viewModel::setOfflineMode,
                onSelectPreferredSide = viewModel::setPreferredSide,
                onSelectAiDifficulty = viewModel::setAiDifficulty,
                onSelectTimeControl = viewModel::setDefaultTimeControl,
                onSelectBoardTheme = viewModel::setBoardTheme,
                onSelectPieceStyle = viewModel::setPieceStyle,
                onOpenVipPass = onOpenVipPass,
                onToggleSound = viewModel::setSoundEnabled,
                onRecordMatchResult = { outcome, opponentElo, onDelta ->
                    viewModel.recordMatchResult(
                        outcome = outcome,
                        opponentElo = opponentElo,
                        onEloDeltaCalculated = onDelta
                    )
                },
                onNavigateBack = { navController.popBackStack() },
                onReturnHome = onReturnToHomeCleanly
            )
        }

        composable(RoyalChessRoutes.DAILY_PUZZLE) {
            DailyPuzzleScreen(
                preferences = preferences,
                onPuzzleSolved = viewModel::recordPuzzleSolved,
                onNavigateBack = null
            )
        }

        composable(RoyalChessRoutes.LEARN_CHESS) {
            LearnChessScreen(
                preferences = preferences,
                onToggleLessonComplete = viewModel::toggleLessonCompleted,
                onNavigateBack = null
            )
        }

        composable(RoyalChessRoutes.LEADERBOARD) {
            LeaderboardScreen(
                preferences = preferences,
                leaderboardState = leaderboardState,
                selectedDivision = selectedLeaderboardDivision,
                onSelectDivision = viewModel::selectLeaderboardDivision,
                onPlayRatedOffline = { navController.navigate(RoyalChessRoutes.PLAY_OFFLINE) },
                onReportUser = { targetId, targetName, reason, details, alsoBlock, onComplete ->
                    viewModel.reportUser(
                        reportedUserId = targetId,
                        reportedDisplayName = targetName,
                        reason = reason,
                        details = details,
                        roomCode = null,
                        alsoBlock = alsoBlock,
                        onComplete = onComplete
                    )
                },
                onBlockUser = viewModel::blockUser,
                onUnblockUser = viewModel::unblockUser,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(RoyalChessRoutes.PROFILE) {
            ProfileScreen(
                preferences = preferences,
                isCloudSyncConfigured = isCloudSyncConfigured,
                isCloudAuthSignedIn = isCloudAuthSignedIn,
                isAvatarUploading = isAvatarUploading,
                avatarFeedback = avatarFeedback,
                isDeletingAccount = isDeletingAccount,
                accountActionError = accountActionError,
                onRefreshProfile = viewModel::refreshCloudProfile,
                onUploadAvatar = viewModel::uploadProfileAvatar,
                onUploadAvatarFile = viewModel::uploadProfileAvatarFile,
                onAvatarReadError = viewModel::reportAvatarSelectionError,
                onUpdateProfile = viewModel::updateProfile,
                onOpenSettings = { navController.navigate(RoyalChessRoutes.SETTINGS) },
                onOpenVipPass = onOpenVipPass,
                onWatchRewardedAdCoins = viewModel::creditRewardedAdCoins,
                onOpenFeedbackDialog = onOpenFeedbackDialog,
                onOpenPrivacyPolicy = { navController.navigate(RoyalChessRoutes.PRIVACY_POLICY) },
                onOpenAuth = onNavigateToAuth,
                onSignOut = {
                    viewModel.signOut(onSignedOut = onNavigateToAuth)
                },
                onDeleteAccount = { confirmPassword ->
                    viewModel.deleteAccount(confirmPassword = confirmPassword, onDeleted = onNavigateToAuth)
                },
                onClearAccountError = viewModel::clearAccountActionError,
                onNavigateBack = null
            )
        }

        composable(RoyalChessRoutes.SETTINGS) {
            SettingsScreen(
                preferences = preferences,
                isCloudSyncConfigured = isCloudSyncConfigured,
                isDeletingAccount = isDeletingAccount,
                accountActionError = accountActionError,
                onSelectBoardTheme = viewModel::setBoardTheme,
                onSelectPieceStyle = viewModel::setPieceStyle,
                onToggleCoordinates = viewModel::setShowCoordinates,
                onToggleLegalMoves = viewModel::setHighlightLegalMoves,
                onToggleSound = viewModel::setSoundEnabled,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onResetLocalStats = viewModel::resetLocalStats,
                onOpenThemesStore = { navController.navigate(RoyalChessRoutes.THEMES_STORE) },
                onOpenVipPass = onOpenVipPass,
                onOpenFeedbackDialog = onOpenFeedbackDialog,
                onOpenPrivacyPolicy = { navController.navigate(RoyalChessRoutes.PRIVACY_POLICY) },
                onUnblockUser = viewModel::unblockUser,
                onOpenAuth = onNavigateToAuth,
                onSignOut = {
                    viewModel.signOut(onSignedOut = onNavigateToAuth)
                },
                onDeleteAccount = { confirmPassword ->
                    viewModel.deleteAccount(confirmPassword = confirmPassword, onDeleted = onNavigateToAuth)
                },
                onClearAccountError = viewModel::clearAccountActionError,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(RoyalChessRoutes.PRIVACY_POLICY) {
            PrivacyPolicyScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
