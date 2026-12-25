package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ChecklistScreen
import com.example.ui.screens.LiveStepsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.ChimeraTheme
import com.example.ui.theme.LocalChimeraColors
import kotlinx.serialization.Serializable

@Serializable
data object ChatRoute

@Serializable
data object StepsRoute

@Serializable
data object ChecklistRoute

@Serializable
data object VaultRoute

@Serializable
data object SettingsRoute

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String
)

@Composable
fun ChimeraApp(viewModel: ChimeraViewModel) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val steps by viewModel.steps.collectAsStateWithLifecycle()
    val checklist by viewModel.checklist.collectAsStateWithLifecycle()
    val evidence by viewModel.evidence.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val memoryFacts by viewModel.memoryFacts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val isGeneratingPlan by viewModel.isGeneratingPlan.collectAsStateWithLifecycle()
    val planError by viewModel.planError.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val transientNotice by viewModel.transientNotice.collectAsStateWithLifecycle()

    ChimeraTheme(themeMode = settings.themeMode) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination
        val extended = LocalChimeraColors.current

        val destinations = listOf(
            NavDestinationItem(
                route = ChatRoute,
                labelRes = R.string.nav_chat,
                selectedIcon = Icons.Filled.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                testTag = "nav_chat"
            ),
            NavDestinationItem(
                route = StepsRoute,
                labelRes = R.string.nav_steps,
                selectedIcon = Icons.Filled.Terminal,
                unselectedIcon = Icons.Outlined.Terminal,
                badgeCount = steps.size,
                testTag = "nav_steps"
            ),
            NavDestinationItem(
                route = ChecklistRoute,
                labelRes = R.string.nav_checklist,
                selectedIcon = Icons.Filled.Checklist,
                unselectedIcon = Icons.Outlined.Checklist,
                badgeCount = checklist.count { it.status != "done" },
                testTag = "nav_checklist"
            ),
            NavDestinationItem(
                route = VaultRoute,
                labelRes = R.string.nav_vault,
                selectedIcon = Icons.Filled.FolderCopy,
                unselectedIcon = Icons.Outlined.FolderCopy,
                badgeCount = evidence.size + artifacts.size + memoryFacts.size,
                testTag = "nav_vault"
            ),
            NavDestinationItem(
                route = SettingsRoute,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )

        fun navigateTo(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        NavBadgeIcon(
                                            icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                            label = stringResource(item.labelRes),
                                            count = item.badgeCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = extended.accentSubtle,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            destinations.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        NavBadgeIcon(
                                            icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                            label = stringResource(item.labelRes),
                                            count = item.badgeCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = extended.accentSubtle,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = ChatRoute
                        ) {
                            composable<ChatRoute> {
                                ChatScreen(
                                    messages = messages,
                                    chatState = chatState,
                                    settings = settings,
                                    syncState = syncState,
                                    pendingAttachment = pendingAttachment,
                                    transientNotice = transientNotice,
                                    onAttachImage = viewModel::attachImageUri,
                                    onRemoveAttachment = viewModel::clearPendingAttachment,
                                    onSaveArtifact = viewModel::saveMessageAsArtifact,
                                    onDismissNotice = viewModel::clearTransientNotice,
                                    onSendPrompt = viewModel::sendMessage,
                                    onStopGeneration = viewModel::stopActiveTurn,
                                    onResetChat = viewModel::resetConversation,
                                    onDismissError = viewModel::dismissChatError,
                                    onPullSync = viewModel::pullFromChimeraServer,
                                    onOpenSettings = { navigateTo(SettingsRoute) }
                                )
                            }
                            composable<StepsRoute> {
                                LiveStepsScreen(
                                    steps = steps,
                                    syncState = syncState,
                                    onPullRemote = viewModel::pullFromChimeraServer,
                                    onClearSteps = viewModel::clearSteps
                                )
                            }
                            composable<ChecklistRoute> {
                                ChecklistScreen(
                                    items = checklist,
                                    isGeneratingPlan = isGeneratingPlan,
                                    planError = planError,
                                    onAddItem = viewModel::addChecklistItem,
                                    onCycleItem = viewModel::cycleChecklistItem,
                                    onRunInChat = { item ->
                                        viewModel.runChecklistItemInChat(item)
                                        navigateTo(ChatRoute)
                                    },
                                    onDeleteItem = viewModel::deleteChecklistItem,
                                    onClearCompleted = viewModel::clearCompletedChecklist,
                                    onGeneratePlan = viewModel::generateChecklistPlan,
                                    onDismissPlanError = viewModel::dismissPlanError
                                )
                            }
                            composable<VaultRoute> {
                                VaultScreen(
                                    evidence = evidence,
                                    artifacts = artifacts,
                                    memoryFacts = memoryFacts,
                                    onPullRemote = viewModel::pullFromChimeraServer,
                                    onSaveArtifact = viewModel::saveCustomArtifact,
                                    onDeleteArtifact = viewModel::deleteArtifact,
                                    onSaveMemory = viewModel::saveMemoryFact,
                                    onDeleteMemory = viewModel::deleteMemoryFact,
                                    onClearEvidence = viewModel::clearEvidence
                                )
                            }
                            composable<SettingsRoute> {
                                SettingsScreen(
                                    settings = settings,
                                    syncState = syncState,
                                    onSelectBackend = viewModel::setActiveBackend,
                                    onSelectExecutionMode = viewModel::setExecutionMode,
                                    onSaveCustomEndpoint = viewModel::saveCustomEndpoint,
                                    onSaveChimeraSync = viewModel::saveChimeraSync,
                                    onToggleSse = viewModel::setChimeraSseEnabled,
                                    onTestHealth = viewModel::testChimeraServerHealth,
                                    onPullNow = viewModel::pullFromChimeraServer,
                                    onSelectTheme = viewModel::setThemeMode,
                                    onSaveInstructions = viewModel::saveCustomInstructions
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavBadgeIcon(
    icon: ImageVector,
    label: String,
    count: Int
) {
    if (count > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(text = if (count > 99) "99+" else count.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
