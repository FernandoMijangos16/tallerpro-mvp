package com.tallerpro.app.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.tallerpro.app.domain.model.Role
import com.tallerpro.app.presentation.auth.LoginScreen
import com.tallerpro.app.presentation.auth.RegisterScreen
import com.tallerpro.app.presentation.common.LoadingView
import com.tallerpro.app.presentation.contact.ContactScreen
import com.tallerpro.app.presentation.home.WorkerHomeScreen
import com.tallerpro.app.presentation.loans.LoanDetailScreen
import com.tallerpro.app.presentation.loans.OwnerLoansScreen
import com.tallerpro.app.presentation.loans.ReturnToolScreen
import com.tallerpro.app.presentation.loans.TakeToolScreen
import com.tallerpro.app.presentation.materials.MaterialsScreen
import com.tallerpro.app.presentation.materials.MovementScreen
import com.tallerpro.app.presentation.profile.ProfileScreen
import com.tallerpro.app.presentation.projects.ProjectCostScreen
import com.tallerpro.app.presentation.projects.ProjectsScreen
import com.tallerpro.app.presentation.requests.MyRequestsScreen
import com.tallerpro.app.presentation.requests.NewRequestScreen
import com.tallerpro.app.presentation.requests.OwnerRequestsScreen
import com.tallerpro.app.presentation.requests.RequestDetailScreen
import com.tallerpro.app.presentation.tools.ToolsScreen

/**
 * Raíz: cada estado de sesión tiene su propio NavHost. Al cambiar de estado se descarta el
 * back stack anterior, así que después de cerrar sesión no se puede volver con Atrás.
 */
@Composable
fun RootScreen(vm: RootViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val pending by vm.pendingRoute.collectAsStateWithLifecycle()
    when (val s = state) {
        RootState.Loading -> LoadingView()
        RootState.LoggedOut -> AuthNavHost()
        is RootState.LoggedIn -> key(s.user.id) {
            if (s.user.role == Role.OWNER) OwnerNavHost(pending, vm::consumeRoute)
            else WorkerNavHost(pending, vm::consumeRoute)
        }
    }
}

@Composable
private fun AuthNavHost() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = LoginRoute) {
        composable<LoginRoute> {
            LoginScreen(onRegister = { nav.navigate(RegisterRoute) })
        }
        composable<RegisterRoute> { RegisterScreen(onBack = { nav.popBackStack() }) }
    }
}

private data class Tab(val route: Any, val label: String, val icon: ImageVector)

@Composable
private fun RoleScaffold(nav: NavHostController, tabs: List<Tab>, content: @Composable () -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination
    val showBar = tabs.any { t -> current?.hasRoute(t.route::class) == true }
    Scaffold(bottomBar = {
        if (showBar) NavigationBar {
            tabs.forEach { t ->
                NavigationBarItem(
                    selected = current?.hasRoute(t.route::class) == true,
                    onClick = {
                        nav.navigate(t.route) {
                            popUpTo(tabs.first().route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(t.icon, null) },
                    label = { Text(t.label) },
                )
            }
        }
    }) { padding ->
        Box(Modifier.padding(padding)) { content() }
    }
}

/** Abre la pantalla de la notificación cuando el grafo ya existe. */
@Composable
private fun HandleNotification(nav: NavHostController, pending: String?, consume: () -> Unit) {
    LaunchedEffect(pending) {
        pending?.let { routeFromNotification(it) }?.let { nav.navigate(it) }
        if (pending != null) consume()
    }
}

@Composable
private fun WorkerNavHost(pending: String?, consume: () -> Unit) {
    val nav = rememberNavController()
    HandleNotification(nav, pending, consume)
    val tabs = listOf(
        Tab(WorkerHomeRoute, "Inicio", Icons.Default.Home),
        Tab(ToolsRoute, "Herramientas", Icons.Default.Handyman),
        Tab(MaterialsRoute, "Material", Icons.Default.Inventory2),
        Tab(MyRequestsRoute, "Pedidos", Icons.Default.ShoppingCart),
        Tab(ProfileRoute, "Perfil", Icons.Default.Person),
    )
    RoleScaffold(nav, tabs) {
        NavHost(nav, startDestination = WorkerHomeRoute) {
            composable<WorkerHomeRoute> {
                WorkerHomeScreen(
                    onTake = { nav.navigate(TakeToolRoute) },
                    onReturn = { l -> nav.navigate(ReturnToolRoute(l.id, l.toolName, l.toolCode)) },
                    onMovement = { nav.navigate(MovementRoute) },
                    onNewRequest = { nav.navigate(NewRequestRoute) },
                )
            }
            composable<TakeToolRoute> { TakeToolScreen(onBack = { nav.popBackStack() }) }
            composable<ReturnToolRoute> { ReturnToolScreen(it.toRoute(), onBack = { nav.popBackStack() }) }
            composable<ToolsRoute> { ToolsScreen(isOwner = false) }
            composable<MaterialsRoute> { MaterialsScreen(isOwner = false, onRegisterOut = { nav.navigate(MovementRoute) }) }
            composable<MovementRoute> { MovementScreen(onBack = { nav.popBackStack() }) }
            composable<MyRequestsRoute> {
                MyRequestsScreen(onNew = { nav.navigate(NewRequestRoute) }, onOpen = { nav.navigate(RequestDetailRoute(it)) })
            }
            composable<NewRequestRoute> { NewRequestScreen(onBack = { nav.popBackStack() }) }
            composable<RequestDetailRoute> { RequestDetailScreen(it.toRoute<RequestDetailRoute>().id, isOwner = false, onBack = { nav.popBackStack() }) }
            composable<LoanDetailRoute> { LoanDetailScreen(it.toRoute<LoanDetailRoute>().id, onBack = { nav.popBackStack() }) }
            composable<ProfileRoute> { ProfileScreen(onContact = { nav.navigate(ContactRoute) }, onProjects = null) }
            composable<ContactRoute> { ContactScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

@Composable
private fun OwnerNavHost(pending: String?, consume: () -> Unit) {
    val nav = rememberNavController()
    HandleNotification(nav, pending, consume)
    val tabs = listOf(
        Tab(OwnerLoansRoute, "Préstamos", Icons.Default.AssignmentReturn),
        Tab(ToolsRoute, "Herramientas", Icons.Default.Handyman),
        Tab(MaterialsRoute, "Stock", Icons.Default.Inventory2),
        Tab(OwnerRequestsRoute, "Pedidos", Icons.Default.ShoppingCart),
        Tab(ProfileRoute, "Más", Icons.Default.Menu),
    )
    RoleScaffold(nav, tabs) {
        NavHost(nav, startDestination = OwnerLoansRoute) {
            composable<OwnerLoansRoute> { OwnerLoansScreen(onOpen = { nav.navigate(LoanDetailRoute(it)) }) }
            composable<LoanDetailRoute> { LoanDetailScreen(it.toRoute<LoanDetailRoute>().id, onBack = { nav.popBackStack() }) }
            composable<ToolsRoute> { ToolsScreen(isOwner = true) }
            composable<MaterialsRoute> { MaterialsScreen(isOwner = true, onRegisterOut = { nav.navigate(MovementRoute) }) }
            composable<MovementRoute> { MovementScreen(onBack = { nav.popBackStack() }) }
            composable<OwnerRequestsRoute> { OwnerRequestsScreen(onOpen = { nav.navigate(RequestDetailRoute(it)) }) }
            composable<RequestDetailRoute> { RequestDetailScreen(it.toRoute<RequestDetailRoute>().id, isOwner = true, onBack = { nav.popBackStack() }) }
            composable<ProjectsRoute> { ProjectsScreen(onBack = { nav.popBackStack() }, onCost = { nav.navigate(ProjectCostRoute(it)) }) }
            composable<ProjectCostRoute> { ProjectCostScreen(it.toRoute<ProjectCostRoute>().id, onBack = { nav.popBackStack() }) }
            composable<ProfileRoute> { ProfileScreen(onContact = { nav.navigate(ContactRoute) }, onProjects = { nav.navigate(ProjectsRoute) }) }
            composable<ContactRoute> { ContactScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
