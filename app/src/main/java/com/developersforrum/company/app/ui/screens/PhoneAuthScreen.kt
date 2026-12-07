package com.developersforrum.company.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.core.CountryItem
import com.developersforrum.company.app.ui.components.CountryPickerSheet
import com.developersforrum.company.app.ui.components.DevHubBrandHeader
import com.developersforrum.company.app.ui.components.DevHubWaveBackdrop
import com.developersforrum.company.app.ui.components.GoogleColorLogo
import com.developersforrum.company.app.ui.components.PhoneCircleBadge
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.viewmodel.AuthUiState
import com.example.R

@Composable
fun PhoneAuthScreen(
    state: AuthUiState,
    onSelectCountry: (CountryItem) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onSendOtp: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCountryPicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        DevHubWaveBackdrop(showLaptopOnBottomWave = true)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(34.dp))

            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DevHubBrandHeader()

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = DevHubPalette.InkPrimary
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DevHubPalette.CrimsonBright)
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Main elevated white authentication card
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = DevHubPalette.CardSurface,
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, Color(0xFFF1E9EB)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_auth_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PhoneCircleBadge()
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.auth_card_title),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 17.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DevHubPalette.InkPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.auth_card_subtitle),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                    color = DevHubPalette.InkSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Country code selector + Phone number input pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(25.dp))
                                    .background(DevHubPalette.InputFill)
                                    .border(
                                        width = 1.dp,
                                        color = DevHubPalette.InputBorder,
                                        shape = RoundedCornerShape(25.dp)
                                    )
                                    .clickable { showCountryPicker = true }
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 12.dp)
                                    .testTag("country_selector_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.selectedCountry.flagEmoji,
                                    fontSize = 20.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+${state.selectedCountry.dialCode}",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    ),
                                    color = DevHubPalette.InkPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = LucideIcons.ChevronDown,
                                    contentDescription = stringResource(R.string.cd_country_selector),
                                    tint = DevHubPalette.InkPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(25.dp))
                                    .background(DevHubPalette.InputFill)
                                    .border(
                                        width = 1.dp,
                                        color = DevHubPalette.InputBorder,
                                        shape = RoundedCornerShape(25.dp)
                                    )
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (state.phoneInput.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.auth_phone_hint),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                                        color = DevHubPalette.InkMuted
                                    )
                                }
                                BasicTextField(
                                    value = state.phoneInput,
                                    onValueChange = onPhoneChanged,
                                    singleLine = true,
                                    cursorBrush = SolidColor(DevHubPalette.CrimsonPrimary),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.sp,
                                        color = DevHubPalette.InkPrimary
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Phone,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { onSendOtp() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phone_number_input")
                                )
                            }
                        }

                        AnimatedVisibility(visible = state.errorMessage != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (state.isNoInternetError) {
                                    Icon(
                                        imageVector = LucideIcons.WifiOff,
                                        contentDescription = null,
                                        tint = DevHubPalette.CrimsonPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp
                                    ),
                                    color = DevHubPalette.CrimsonPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Send OTP gradient pill button
                        val sendGradient = Brush.horizontalGradient(
                            colors = listOf(
                                DevHubPalette.CrimsonBright,
                                DevHubPalette.CrimsonPrimary,
                                DevHubPalette.CrimsonDeep
                            )
                        )
                        Button(
                            onClick = onSendOtp,
                            enabled = !state.isSendingOtp && !state.isGoogleSigningIn,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(28.dp),
                                    spotColor = DevHubPalette.CrimsonPrimary
                                )
                                .clip(RoundedCornerShape(28.dp))
                                .background(sendGradient)
                                .testTag("send_otp_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (state.isSendingOtp) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.auth_send_otp),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = LucideIcons.Send,
                                        contentDescription = stringResource(R.string.cd_send_otp_icon),
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = DevHubPalette.DividerHairline
                            )
                            Text(
                                text = stringResource(R.string.auth_or_upper),
                                style = MaterialTheme.typography.labelMedium,
                                color = DevHubPalette.InkSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = DevHubPalette.DividerHairline
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedButton(
                            onClick = onContinueWithGoogle,
                            enabled = !state.isGoogleSigningIn && !state.isSendingOtp,
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(1.2.dp, DevHubPalette.CrimsonBright),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = DevHubPalette.InkPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("continue_google_button")
                        ) {
                            if (state.isGoogleSigningIn) {
                                CircularProgressIndicator(
                                    color = DevHubPalette.CrimsonPrimary,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                GoogleColorLogo()
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.auth_google_button),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp
                                    ),
                                    color = DevHubPalette.InkPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Leave clean room for the 3D laptop sitting on the bottom crimson wave
            Spacer(modifier = Modifier.height(128.dp))
        }
    }

    if (showCountryPicker) {
        CountryPickerSheet(
            selectedCountry = state.selectedCountry,
            onSelect = onSelectCountry,
            onDismiss = { showCountryPicker = false }
        )
    }
}
