package com.developersforrum.company.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.ui.screens.DevHubHomeScreen
import com.developersforrum.company.app.ui.screens.OtpVerificationScreen
import com.developersforrum.company.app.ui.screens.PhoneAuthScreen
import com.developersforrum.company.app.ui.theme.DevHubTheme
import com.developersforrum.company.app.ui.viewmodel.AuthStep
import com.developersforrum.company.app.ui.viewmodel.AuthenticationViewModel
import com.developersforrum.company.app.ui.viewmodel.CommunityViewModel
import com.developersforrum.company.app.ui.viewmodel.CreatePostViewModel
import com.developersforrum.company.app.ui.viewmodel.ProfileViewModel
import com.developersforrum.company.app.ui.viewmodel.SettingsViewModel
import com.developersforrum.company.app.ui.viewmodel.UserProfileViewModel

class DevHubActivity : ComponentActivity() {

    private var deepLinkProfileSignal = mutableIntStateOf(0)
    private var deepLinkTargetUsername = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)

        setContent {
            val authViewModel: AuthenticationViewModel = viewModel()
            val profileViewModel: ProfileViewModel = viewModel()
            val settingsViewModel: SettingsViewModel = viewModel()
            val communityViewModel: CommunityViewModel = viewModel()
            val userProfileViewModel: UserProfileViewModel = viewModel()
            val createPostViewModel: CreatePostViewModel = viewModel()

            val uiState by authViewModel.uiState.collectAsStateWithLifecycle()
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settingsState.settings.appearanceMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }

            LaunchedEffect(uiState.activeSession) {
                profileViewModel.ensureInitialized(uiState.activeSession)
                if (uiState.activeSession != null) {
                    settingsViewModel.syncWhenAuthenticated()
                    communityViewModel.syncWhenAuthenticated()
                } else {
                    settingsViewModel.resetToRoot()
                    communityViewModel.resetOnLogout()
                    userProfileViewModel.resetOnLogout()
                    createPostViewModel.resetDraft()
                }
            }

            DevHubTheme(darkTheme = useDarkTheme) {
                Crossfade(
                    targetState = uiState.step,
                    animationSpec = tween(durationMillis = 220),
                    modifier = Modifier.fillMaxSize(),
                    label = "devhub_auth_step"
                ) { step ->
                    when (step) {
                        AuthStep.PhoneEntry -> {
                            PhoneAuthScreen(
                                state = uiState,
                                onSelectCountry = authViewModel::selectCountry,
                                onPhoneChanged = authViewModel::onPhoneChanged,
                                onSendOtp = authViewModel::sendOtp,
                                onContinueWithGoogle = { authViewModel.continueWithGoogle(this@DevHubActivity) }
                            )
                        }
                        AuthStep.OtpVerification -> {
                            OtpVerificationScreen(
                                state = uiState,
                                onOtpChanged = authViewModel::onOtpChanged,
                                onVerifyOtp = authViewModel::verifyOtp,
                                onResendOtp = authViewModel::resendOtp,
                                onChangePhoneNumber = authViewModel::changePhoneNumber
                            )
                        }
                        AuthStep.Authenticated -> {
                            DevHubHomeScreen(
                                profileViewModel = profileViewModel,
                                settingsViewModel = settingsViewModel,
                                communityViewModel = communityViewModel,
                                userProfileViewModel = userProfileViewModel,
                                createPostViewModel = createPostViewModel,
                                openProfileSignal = deepLinkProfileSignal.intValue,
                                deepLinkTargetUsername = deepLinkTargetUsername.value,
                                onLogOut = authViewModel::signOut
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(incoming: Intent?) {
        val data: Uri = incoming?.data ?: return
        val isProfileCustomScheme = data.scheme.equals("devhub", ignoreCase = true) &&
            data.host.equals("profile", ignoreCase = true)
        val isHttpsProfilePath = (data.scheme.equals("https", ignoreCase = true) ||
            data.scheme.equals("http", ignoreCase = true)) &&
            data.path?.startsWith("/u/") == true
        if (isProfileCustomScheme || isHttpsProfilePath) {
            val rawHandle = if (isProfileCustomScheme) {
                data.pathSegments.firstOrNull()
            } else {
                data.pathSegments.getOrNull(1)
            }
            val clean = rawHandle?.let { NativeCoreBridge.sanitizeUsername(it) }?.takeIf { it.isNotBlank() }
            deepLinkTargetUsername.value = clean
            deepLinkProfileSignal.intValue += 1
        }
    }
}
