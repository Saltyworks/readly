package com.okezuka.reader

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.okezuka.reader.data.BookImporter
import com.okezuka.reader.data.Repo
import com.okezuka.reader.ui.CardsScreen
import com.okezuka.reader.ui.LibraryScreen
import com.okezuka.reader.ui.Ok
import com.okezuka.reader.ui.OkezukaTheme
import com.okezuka.reader.ui.OnboardingScreen
import com.okezuka.reader.ui.ReaderScreen
import com.okezuka.reader.ui.ReviewScreen
import com.okezuka.reader.ui.SettingsScreen
import com.okezuka.reader.ui.StoreScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val openBook = MutableStateFlow<String?>(null)
    private val importError = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            OkezukaTheme {
                val nav = rememberNavController()
                val pending by openBook.collectAsState()
                LaunchedEffect(pending) { pending?.let { nav.navigate("reader/$it"); openBook.value = null } }
                AppNav(nav, importError)
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIntent(intent) }

    override fun onResume() { super.onResume(); Repo.refreshDay() }

    private fun handleIntent(intent: Intent?) {
        val uri: Uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        lifecycleScope.launch {
            runCatching { BookImporter.importUri(this@MainActivity, uri) }
                .onSuccess { openBook.value = it.id }
                .onFailure { importError.value = it.message ?: "Could not open this file" }
        }
    }
}

@Composable
private fun AppNav(nav: NavHostController, importError: MutableStateFlow<String?>) {
    val settings by Repo.settings.collectAsState()
    NavHost(nav, startDestination = if (settings.onboarded) "main" else "onboarding",
        modifier = Modifier.fillMaxSize().background(Ok.Bg)) {
        composable("onboarding") {
            OnboardingScreen(onDone = { nav.navigate("main") { popUpTo("onboarding") { inclusive = true } } })
        }
        composable("main") { MainTabs(nav, importError) }
        composable("reader/{id}") { e -> ReaderScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
        composable("review/{deck}") { e -> ReviewScreen(e.arguments?.getString("deck")?.toIntOrNull() ?: -1, onBack = { nav.popBackStack() }) }
    }
}

@Composable
internal fun MainTabs(nav: NavHostController, importError: MutableStateFlow<String?>) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val snack = remember { SnackbarHostState() }
    val err by importError.collectAsState()
    LaunchedEffect(err) { err?.let { snack.showSnackbar(it); importError.value = null } }
    val scope = rememberCoroutineScope()
    val showMsg: (String) -> Unit = { m -> scope.launch { snack.showSnackbar(m) } }
    // automatic update check from GitHub Releases
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var update by remember { mutableStateOf<com.okezuka.reader.data.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        if (com.okezuka.reader.data.Updater.dueForCheck(ctx)) runCatching { com.okezuka.reader.data.Updater.check() }.getOrNull()
            ?.takeIf { it.versionCode != com.okezuka.reader.data.Updater.skipped(ctx) }?.let { update = it }
    }
    update?.let { com.okezuka.reader.ui.UpdateDialog(it) { update = null } }
    val items = listOf(
        Triple("Library", Icons.AutoMirrored.Outlined.LibraryBooks, 0),
        Triple("Cards", Icons.Outlined.Style, 1),
        Triple("Store", Icons.Outlined.Storefront, 2),
        Triple("Settings", Icons.Outlined.Settings, 3),
    )
    val content: @Composable () -> Unit = {
        when (tab) {
            0 -> LibraryScreen(openBook = { nav.navigate("reader/$it") }, openStore = { tab = 2 }, showMessage = showMsg)
            1 -> CardsScreen(startReview = { deck -> nav.navigate("review/$deck") })
            2 -> StoreScreen(openBook = { nav.navigate("reader/$it") }, showMessage = showMsg)
            else -> SettingsScreen(showMessage = showMsg)
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            containerColor = Ok.Bg,
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (!wide) NavigationBar(containerColor = Ok.BgDeep, tonalElevation = 0.dp) {
                    items.forEach { (label, icon, i) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(icon, label) }, label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ok.Accent, selectedTextColor = Ok.Accent, indicatorColor = Ok.AccentDim,
                                unselectedIconColor = Ok.TextFaint, unselectedTextColor = Ok.TextFaint,
                            ),
                        )
                    }
                }
            },
        ) { pad ->
            if (wide) Row(Modifier.padding(pad).fillMaxSize()) {
                // tablets: side rail like a book app on a large screen
                NavigationRail(containerColor = Ok.BgDeep, modifier = Modifier.fillMaxHeight(), header = {
                    Text("Readly", color = Ok.Accent, fontFamily = com.okezuka.reader.ui.Serif, fontSize = 18.sp, modifier = Modifier.padding(vertical = 18.dp))
                }) {
                    Spacer(Modifier.height(12.dp))
                    items.forEach { (label, icon, i) ->
                        NavigationRailItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(icon, label) }, label = { Text(label) },
                            modifier = Modifier.padding(vertical = 6.dp),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Ok.Accent, selectedTextColor = Ok.Accent, indicatorColor = Ok.AccentDim,
                                unselectedIconColor = Ok.TextFaint, unselectedTextColor = Ok.TextFaint,
                            ),
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            } else Box(Modifier.padding(pad)) { content() }
        }
    }
}
