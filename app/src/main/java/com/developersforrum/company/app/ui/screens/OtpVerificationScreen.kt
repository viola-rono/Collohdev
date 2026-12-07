package com.developersforrum.company.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.ui.components.DevHubBrandHeader
import com.developersforrum.company.app.ui.components.DevHubSecurityFooter
import com.developersforrum.company.app.ui.components.DevHubWaveBackdrop
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.viewmodel.AuthUiState
import com.developersforrum.company.app.ui.viewmodel.AuthenticationViewModel
import com.example.R

@Composable
fun OtpVerificationScreen(
    state: AuthUiState,
    onOtpChanged: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onChangePhoneNumber: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onChangePhoneNumber()
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(modifier = modifier.fillMaxSize()) {
        DevHubWaveBackdrop(showLaptopOnBottomWave = false)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(34.dp))

            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DevHubBrandHeader()

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(1.dp)
                        .background(Color(0xFFE7D0D4))
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.otp_subtitle),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = DevHubPalette.InkPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = state.formattedTargetPhone,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = DevHubPalette.CrimsonPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("otp_target_phone")
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 6-digit masked dot OTP input grid backed by hidden BasicTextField
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { focusRequester.requestFocus() },
                    contentAlignment = Alignment.Center
                ) {
                    BasicTextField(
                        value = state.otpDigits,
                        onValueChange = onOtpChanged,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onVerifyOtp() }),
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0f)
                            .focusRequester(focusRequester)
                            .testTag("otp_hidden_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_boxes_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (index in 0 until 6) {
                            val hasDigit = index < state.otpDigits.length
                            val isActiveSlot = index == state.otpDigits.length.coerceAtMost(5)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFF9FAFB))
                                    .border(
                                        width = if (isActiveSlot) 1.5.dp else 1.1.dp,
                                        color = if (isActiveSlot) DevHubPalette.CrimsonPrimary else DevHubPalette.InputBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasDigit) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(DevHubPalette.InkPrimary)
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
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

                Spacer(modifier = Modifier.height(24.dp))

                // Verify OTP gradient pill button
                val verifyGradient = Brush.horizontalGradient(
                    colors = listOf(
                        DevHubPalette.CrimsonBright,
                        DevHubPalette.CrimsonPrimary,
                        DevHubPalette.CrimsonDeep
                    )
                )
                Button(
                    onClick = onVerifyOtp,
                    enabled = !state.isVerifyingOtp,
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
                        .background(verifyGradient)
                        .testTag("verify_otp_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.isVerifyingOtp) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.otp_verify_button),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = stringResource(R.string.cd_verify_otp_icon),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 60-second resend timer or 1-hour cooldown state
                when {
                    state.hourCooldownRemainingSec > 0L -> {
                        Text(
                            text = stringResource(
                                R.string.cooldown_hour_label,
                                AuthenticationViewModel.formatHourWait(state.hourCooldownRemainingSec)
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp
                            ),
                            color = DevHubPalette.CrimsonPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("otp_hour_cooldown_text")
                        )
                    }
                    state.resendSecondsRemaining > 0 -> {
                        val timerText = AuthenticationViewModel.formatMinuteSecond(state.resendSecondsRemaining)
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = DevHubPalette.InkPrimary)) {
                                    append(stringResource(R.string.otp_resend_prefix))
                                }
                                withStyle(
                                    SpanStyle(
                                        color = DevHubPalette.CrimsonPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append(timerText)
                                }
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.testTag("otp_resend_countdown")
                        )
                    }
                    else -> {
                        Text(
                            text = stringResource(R.string.otp_resend_action),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = DevHubPalette.CrimsonPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onResendOtp)
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("otp_resend_button")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = DevHubPalette.DividerHairline
                    )
                    Text(
                        text = stringResource(R.string.auth_or_lower),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DevHubPalette.InkSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = DevHubPalette.DividerHairline
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onChangePhoneNumber)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("change_phone_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.RotateCw,
                        contentDescription = stringResource(R.string.cd_change_phone_icon),
                        tint = DevHubPalette.CrimsonBright,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.otp_change_phone),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = DevHubPalette.CrimsonBright
                    )
                }

                Spacer(modifier = Modifier.height(42.dp))

                DevHubSecurityFooter()
            }

            Spacer(modifier = Modifier.height(92.dp))
        }
    }
}
