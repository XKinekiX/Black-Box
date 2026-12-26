package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.license.LicenseManager
import com.example.data.remote.CloudLicenseRepository
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainScreen
import com.example.ui.theme.ControlDeVentasTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsForLanguage
import com.example.ui.viewmodel.CloudLicenseViewModel
import com.example.ui.viewmodel.SalesViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        setContent {
            val salesViewModel: SalesViewModel = viewModel()
            val uiState by salesViewModel.uiState.collectAsStateWithLifecycle()
            val isDarkTheme = uiState.isDarkTheme
            val appStrings = stringsForLanguage(uiState.language)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose {
                    Firebase.auth.removeAuthStateListener(listener)
                }
            }

            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                        navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            Color.parseColor("#F4F6F9"),
                            Color.parseColor("#E2E8F0")
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            Color.parseColor("#F4F6F9"),
                            Color.parseColor("#E2E8F0")
                        )
                    )
                }
            }

            ControlDeVentasTheme(darkTheme = isDarkTheme) {
                val baseDensity = LocalDensity.current
                val scaledDensity = Density(
                    density = baseDensity.density * uiState.uiScale,
                    fontScale = baseDensity.fontScale * uiState.uiScale
                )
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalAppStrings provides appStrings
                ) {
                    val user = currentUser
                    if (user == null) {
                        AuthScreen(
                            isDarkTheme = isDarkTheme,
                            language = uiState.language,
                            onToggleTheme = salesViewModel::toggleTheme,
                            onSelectLanguage = salesViewModel::setLanguage,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                            }
                        )
                    } else {
                        key(user.uid) {
                            val cloudViewModel: CloudLicenseViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(
                                            app.getString(R.string.firestore_database_id)
                                        )
                                        CloudLicenseViewModel(
                                            repository = CloudLicenseRepository(db),
                                            licenseManager = LicenseManager(app),
                                            currentUserId = user.uid,
                                            userEmail = user.email.orEmpty(),
                                            userDisplayName = user.displayName.orEmpty(),
                                            isEmailVerified = user.isEmailVerified
                                        )
                                    }
                                }
                            )
                            MainScreen(
                                viewModel = salesViewModel,
                                cloudLicenseViewModel = cloudViewModel,
                                onSignOut = {
                                    signOutWithCleanup(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
