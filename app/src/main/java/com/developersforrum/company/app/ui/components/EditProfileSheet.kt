package com.developersforrum.company.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.core.CountryCatalog
import com.developersforrum.company.app.core.CountryItem
import com.developersforrum.company.app.core.NativeCoreBridge
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.viewmodel.InlinePhoneVerifyState
import com.example.R
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val GENDER_OPTIONS = listOf(
    "prefer_not_to_say" to "Prefer not to say",
    "male" to "Male",
    "female" to "Female",
    "non_binary" to "Non-binary",
    "other" to "Other"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(
    profile: UserProfileRecord,
    isSaving: Boolean,
    errorMessage: String?,
    phoneVerifyState: InlinePhoneVerifyState,
    onSendPhoneOtp: (countryIso: String, nationalPhone: String) -> Unit,
    onOtpDigitsChanged: (String) -> Unit,
    onConfirmPhoneOtp: (onVerified: (String) -> Unit) -> Unit,
    onSave: (
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        phoneE164: String,
        phoneVerified: Boolean,
        bio: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDevHubColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember(profile) { mutableStateOf(profile.displayName) }
    var username by remember(profile) { mutableStateOf(profile.username) }
    var selectedCountry by remember(profile) {
        mutableStateOf(
            CountryCatalog.findByIso(profile.countryIso)
                ?: CountryCatalog.findByIso("US")
                ?: CountryCatalog.all().first()
        )
    }
    var phoneCountry by remember(profile) {
        mutableStateOf(
            inferCountryFromE164(profile.phoneE164) ?: selectedCountry
        )
    }
    var phoneInput by remember(profile) {
        mutableStateOf(stripDialPrefix(profile.phoneE164, phoneCountry.dialCode))
    }
    var verifiedPhoneE164 by remember(profile) {
        mutableStateOf(if (profile.phoneVerified) profile.phoneE164 else "")
    }
    var gender by remember(profile) { mutableStateOf(profile.gender) }
    var dateOfBirth by remember(profile) { mutableStateOf(profile.dateOfBirth) }
    var bio by remember(profile) { mutableStateOf(profile.bio) }

    var showProfileCountryPicker by remember { mutableStateOf(false) }
    var showPhoneCountryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val candidateE164 = remember(phoneCountry, phoneInput) {
        NativeCoreBridge.normalizePhone(phoneCountry.isoCode, phoneInput).orEmpty()
    }
    val isCurrentPhoneVerified = verifiedPhoneE164.isNotEmpty() &&
        (candidateE164 == verifiedPhoneE164 || profile.phoneE164 == verifiedPhoneE164 && phoneInput == stripDialPrefix(profile.phoneE164, phoneCountry.dialCode))

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accentCrimson,
        unfocusedBorderColor = colors.cardBorder,
        focusedContainerColor = colors.chipContainer,
        unfocusedContainerColor = colors.chipContainer,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.accentCrimson,
        unfocusedLabelColor = colors.textSecondary
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.cardBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.profile_edit),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("edit_profile_close")
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                        tint = colors.textSecondary
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentCrimson.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.accentCrimson.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = colors.accentCrimson,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(50) },
                label = { Text(stringResource(R.string.profile_field_name)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_display_name_input")
            )

            OutlinedTextField(
                value = username,
                onValueChange = { raw ->
                    username = raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(24)
                },
                label = { Text(stringResource(R.string.profile_field_username)) },
                prefix = {
                    Text(
                        text = "@",
                        color = colors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_username_input")
            )

            // Country picker trigger
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.chipContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showProfileCountryPicker = true }
                    .minimumInteractiveComponentSize()
                    .testTag("edit_country_selector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = selectedCountry.flagEmoji, fontSize = 20.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.profile_field_country),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            Text(
                                text = selectedCountry.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                        }
                    }
                    Icon(
                        imageVector = LucideIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Gender chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.profile_field_gender),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GENDER_OPTIONS.forEach { (key, label) ->
                        val selected = gender == key
                        FilterChip(
                            selected = selected,
                            onClick = { gender = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.cardBorder,
                                selectedBorderColor = colors.accentCrimson
                            )
                        )
                    }
                }
            }

            // Date of birth picker trigger
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.chipContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showDatePicker = true }
                    .minimumInteractiveComponentSize()
                    .testTag("edit_dob_selector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.profile_field_dob),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = dateOfBirth.ifEmpty { "YYYY-MM-DD" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (dateOfBirth.isEmpty()) colors.textSecondary else colors.textPrimary
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.Calendar,
                        contentDescription = stringResource(R.string.profile_field_dob),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Phone number + inline OTP verification if unverified
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.profile_field_phone),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isCurrentPhoneVerified) {
                            DevHubPalette.SuccessGreen.copy(alpha = 0.14f)
                        } else {
                            colors.accentCrimson.copy(alpha = 0.12f)
                        }
                    ) {
                        Text(
                            text = stringResource(
                                if (isCurrentPhoneVerified) R.string.profile_verified_badge
                                else R.string.profile_unverified_badge
                            ),
                            color = if (isCurrentPhoneVerified) DevHubPalette.SuccessGreen else colors.accentCrimson,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.chipContainer,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showPhoneCountryPicker = true }
                            .minimumInteractiveComponentSize()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = phoneCountry.flagEmoji, fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "+${phoneCountry.dialCode}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { raw ->
                            phoneInput = raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(18)
                        },
                        placeholder = {
                            Text(
                                if (profile.phoneVerified && profile.phoneE164.isNotEmpty()) {
                                    profile.phoneE164
                                } else {
                                    stringResource(R.string.auth_phone_hint)
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_phone_input")
                    )

                    if (!isCurrentPhoneVerified && phoneInput.isNotBlank()) {
                        Button(
                            onClick = { onSendPhoneOtp(phoneCountry.isoCode, phoneInput) },
                            enabled = !phoneVerifyState.isSending && phoneVerifyState.resendSeconds == 0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentCrimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("edit_phone_verify_btn")
                        ) {
                            if (phoneVerifyState.isSending) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = if (phoneVerifyState.resendSeconds > 0) {
                                        "${phoneVerifyState.resendSeconds}s"
                                    } else {
                                        stringResource(R.string.profile_verify_phone)
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                if (!phoneVerifyState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = phoneVerifyState.errorMessage,
                        color = colors.accentCrimson,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (phoneVerifyState.awaitOtpEntry && !isCurrentPhoneVerified) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = phoneVerifyState.otpDigits,
                            onValueChange = onOtpDigitsChanged,
                            placeholder = { Text("6-digit OTP") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_phone_otp_input")
                        )
                        Button(
                            onClick = {
                                onConfirmPhoneOtp { verified ->
                                    verifiedPhoneE164 = verified
                                }
                            },
                            enabled = phoneVerifyState.otpDigits.length == 6 && !phoneVerifyState.isVerifying,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentCrimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("edit_phone_confirm_otp_btn")
                        ) {
                            if (phoneVerifyState.isVerifying) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = stringResource(R.string.otp_verify_button),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text(stringResource(R.string.profile_field_bio)) },
                supportingText = {
                    Text(
                        text = "${bio.length}/160",
                        color = colors.textSecondary
                    )
                },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_bio_input")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val savedPhone = if (candidateE164.isNotEmpty()) {
                        candidateE164
                    } else {
                        profile.phoneE164
                    }
                    onSave(
                        displayName,
                        username,
                        selectedCountry.isoCode,
                        gender,
                        dateOfBirth,
                        savedPhone,
                        isCurrentPhoneVerified,
                        bio
                    )
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("edit_profile_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.profile_save),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showProfileCountryPicker) {
        CountryPickerSheet(
            selectedCountry = selectedCountry,
            onSelect = { selectedCountry = it },
            onDismiss = { showProfileCountryPicker = false }
        )
    }

    if (showPhoneCountryPicker) {
        CountryPickerSheet(
            selectedCountry = phoneCountry,
            onSelect = { phoneCountry = it },
            onDismiss = { showPhoneCountryPicker = false }
        )
    }

    if (showDatePicker) {
        val currentYear = Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.YEAR)
        val maxDobMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(currentYear - 13, Calendar.DECEMBER, 31, 23, 59, 59)
        }.timeInMillis
        val datePickerState = rememberDatePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= maxDobMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = millis
                            }
                            dateOfBirth = String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH) + 1,
                                cal.get(Calendar.DAY_OF_MONTH)
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.profile_crop_apply), color = colors.accentCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.profile_crop_cancel), color = colors.textSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun inferCountryFromE164(e164: String): CountryItem? {
    if (!e164.startsWith("+")) return null
    val digits = e164.drop(1).takeWhile { it.isDigit() }
    return CountryCatalog.all()
        .sortedByDescending { it.dialCode.length }
        .firstOrNull { digits.startsWith(it.dialCode) }
}

private fun stripDialPrefix(e164OrMasked: String, dialCode: String): String {
    if (!e164OrMasked.startsWith("+") || e164OrMasked.contains('•')) return ""
    return e164OrMasked.removePrefix("+$dialCode").trim()
}
