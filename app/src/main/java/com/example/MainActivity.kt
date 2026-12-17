package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.CopperChainViewModel
import com.example.ui.screens.IdentitiesScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.NodeConsoleScreen
import com.example.ui.screens.SignRecordScreen
import com.example.ui.theme.CopperChainTheme
import kotlinx.serialization.Serializable

@Serializable
data object LedgerRoute

@Serializable
data object SignRoute

@Serializable
data object IdentitiesRoute

@Serializable
data object ConsoleRoute

private data class NavTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CopperChainTheme {
                CopperChainApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopperChainApp(
    viewModel: CopperChainViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val tabs = remember {
        listOf(
            NavTab(
                route = LedgerRoute,
                labelRes = R.string.nav_ledger,
                selectedIcon = Icons.Rounded.Link,
                unselectedIcon = Icons.Outlined.Link,
                testTag = "nav_ledger",
            ),
            NavTab(
                route = SignRoute,
                labelRes = R.string.nav_sign,
                selectedIcon = Icons.Rounded.Draw,
                unselectedIcon = Icons.Outlined.Draw,
                testTag = "nav_sign",
            ),
            NavTab(
                route = IdentitiesRoute,
                labelRes = R.string.nav_identities,
                selectedIcon = Icons.Rounded.Key,
                unselectedIcon = Icons.Outlined.Key,
                testTag = "nav_identities",
            ),
            NavTab(
                route = ConsoleRoute,
                labelRes = R.string.nav_console,
                selectedIcon = Icons.Rounded.Terminal,
                unselectedIcon = Icons.Outlined.Terminal,
                testTag = "nav_console",
            ),
        )
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    fun navigateToTab(route: Any) {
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
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = LedgerRoute,
                    modifier = Modifier.weight(1f),
                ) {
                    composable<LedgerRoute> {
                        LedgerScreen(
                            state = state,
                            onVerifyChain = viewModel::verifyChain,
                            onSealBlock = viewModel::sealPendingBlock,
                            onSimulateTamper = viewModel::simulateTamperOnLatest,
                            onRestoreChain = viewModel::restoreChain,
                            onSelectBlock = viewModel::selectBlock,
                        )
                    }
                    composable<SignRoute> {
                        SignRecordScreen(
                            state = state,
                            onSignAndQueue = viewModel::signAndQueueRecord,
                            onRemovePending = viewModel::removePendingRecord,
                        )
                    }
                    composable<IdentitiesRoute> {
                        IdentitiesScreen(
                            state = state,
                            onCreateIdentity = viewModel::createIdentity,
                            onImportIdentity = viewModel::importIdentity,
                            onDeleteIdentity = viewModel::deleteIdentity,
                        )
                    }
                    composable<ConsoleRoute> {
                        NodeConsoleScreen(
                            state = state,
                            onRunCli = viewModel::runCliCommand,
                            onAddPeer = viewModel::addPeer,
                            onCheckPeer = viewModel::checkPeer,
                            onDeletePeer = viewModel::deletePeer,
                        )
                    }
                }
            }
        }
    }
}
