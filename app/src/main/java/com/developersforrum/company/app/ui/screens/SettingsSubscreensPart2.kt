package com.developersforrum.company.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.data.remote.dto.BlockedAccountDto
import com.developersforrum.company.app.media.QrCodeMatrixEncoder
import com.developersforrum.company.app.security.StoredSafetyTicket
import com.developersforrum.company.app.security.UserProfileRecord
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalDevHubColors
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val QR_COLOR_SWATCHES = listOf(
    "#D11922" to Color(0xFFD11922),
    "#111318" to Color(0xFF111318),
    "#2563EB" to Color(0xFF2563EB),
    "#059669" to Color(0xFF059669),
    "#7C3AED" to Color(0xFF7C3AED),
    "#D97706" to Color(0xFFD97706),
    "#E11D48" to Color(0xFFE11D48),
    "#0D9488" to Color(0xFF0D9488)
)

@Composable
fun ShareProfileQrSubscreen(
    profile: UserProfileRecord,
    shareUrl: String,
    qrColorHex: String,
    linkCopiedVisible: Boolean,
    qrSaving: Boolean,
    qrSavedPath: String?,
    onSelectColor: (String) -> Unit,
    onResetColor: () -> Unit,
    onCopyLink: () -> Unit,
    onDownloadQr: (Int) -> Unit
) {
    val colors = LocalDevHubColors.current
    val context = LocalContext.current
    val moduleColor = remember(qrColorHex) {
        QR_COLOR_SWATCHES.firstOrNull { it.first.equals(qrColorHex, ignoreCase = true) }?.second
            ?: Color(0xFFD11922)
    }
    val qrMatrix = remember(shareUrl) { QrCodeMatrixEncoder.encode(shareUrl) }
    val avatarBmp by produceState<Bitmap?>(initialValue = null, key1 = profile.avatarPath) {
        value = withContext(Dispatchers.IO) {
            if (profile.avatarPath.isNotBlank() && File(profile.avatarPath).exists()) {
                BitmapFactory.decodeFile(profile.avatarPath)
            } else {
                null
            }
        }
    }
    val initial = profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "D"

    SubscreenContainer {
        // White QR Card with Owner Avatar centered
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("qr_profile_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val n = qrMatrix.size
                        val cell = size.width / n.toFloat()
                        val corner = CornerRadius(cell * 0.24f, cell * 0.24f)
                        for (y in 0 until n) {
                            for (x in 0 until n) {
                                if (qrMatrix[x, y]) {
                                    drawRoundRect(
                                        color = moduleColor,
                                        topLeft = Offset(x * cell, y * cell),
                                        size = Size(cell * 0.96f, cell * 0.96f),
                                        cornerRadius = corner
                                    )
                                }
                            }
                        }
                    }

                    // Owner avatar nested in center (covered by 30% ECC H)
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(moduleColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarBmp != null) {
                            Image(
                                bitmap = avatarBmp!!.asImageBitmap(),
                                contentDescription = profile.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = initial,
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = PlusJakartaSansFamily
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color(0xFF111318)
                    )
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color(0xFF52525B)
                    )
                }
            }
        }

        // QR Color swatch icons selector
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QR_COLOR_SWATCHES.forEach { (hex, swatch) ->
                    val selected = hex.equals(qrColorHex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else colors.cardBorder,
                                shape = CircleShape
                            )
                            .clickable { onSelectColor(hex) }
                            .testTag("qr_color_${hex.drop(1)}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = hex,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Deep link pill card with Copy + Open in Browser preview
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = shareUrl,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.chipContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("DevHub link", shareUrl))
                            onCopyLink()
                        }
                        .minimumInteractiveComponentSize()
                        .testTag("qr_copy_link_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (linkCopiedVisible) LucideIcons.Check else LucideIcons.Copy,
                            contentDescription = "Copy",
                            tint = colors.accentCrimson,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (linkCopiedVisible) "Copied" else "Copy",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentCrimson
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = colors.chipContainer,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(shareUrl)))
                            }
                        }
                        .testTag("qr_open_browser_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = LucideIcons.ExternalLink,
                            contentDescription = "Open link",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (!qrSavedPath.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DevHubPalette.SuccessGreen.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Saved to $qrSavedPath",
                    color = DevHubPalette.SuccessGreen,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Download / Share / Reset action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onDownloadQr(moduleColor.toArgb()) },
                enabled = !qrSaving,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentCrimson,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("qr_download_btn")
            ) {
                if (qrSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(LucideIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                    }
                    context.startActivity(Intent.createChooser(intent, profile.displayName))
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colors.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("qr_share_btn")
            ) {
                Icon(LucideIcons.Share2, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share", color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onResetColor,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colors.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("qr_reset_btn")
            ) {
                Icon(LucideIcons.RotateCw, contentDescription = "Reset", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Reset", color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun BlockedAccountsSubscreen(
    blocked: List<BlockedAccountDto>,
    onUnblock: (String) -> Unit
) {
    val colors = LocalDevHubColors.current
    SubscreenContainer {
        if (blocked.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.cardBackground,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.accentCrimson.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(LucideIcons.Ban, contentDescription = null, tint = colors.accentCrimson, modifier = Modifier.size(26.dp))
                    }
                    Text("No blocked accounts", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        "Accounts you block will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            blocked.forEach { account ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.cardBackground,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(account.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("@${account.username}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                        OutlinedButton(
                            onClick = { onUnblock(account.blockedUserId) },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.accentCrimson)
                        ) {
                            Text("Unblock", color = colors.accentCrimson, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TermsAndConditionsSubscreen() {
    val sections = remember {
        listOf(
            "1. Acceptance of Terms" to "By accessing or using DevHub, you agree to be bound by these Terms and Conditions and applicable platform security standards.",
            "2. Eligibility & Account Registration" to "You must be at least 13 years of age to create an account. Credentials, tokens, and session bindings are tied strictly to your verified device.",
            "3. Account Security" to "You are responsible for safeguarding access to your registered phone number, Google account, and device. Automated credential abuse triggers progressive rate limits.",
            "4. User Content & Conduct" to "You retain ownership of content you submit while granting DevHub the right to store, sanitize, and deliver it. Harassment, malware uploads, and unauthorized scraping are prohibited.",
            "5. Media Processing & Integrity" to "Uploaded images are inspected by magic bytes, capped at 10 MB, stripped of EXIF metadata, re-encoded, and fingerprinted before distribution.",
            "6. Service Availability & Liability" to "Services are provided on an as-available basis. DevHub is not liable for indirect damages resulting from network outages or third-party service interruptions.",
            "7. Termination & Governing Law" to "Accounts violating platform integrity may be suspended. Disputes are governed by applicable consumer protection and digital commerce laws."
        )
    }
    LegalDocumentSubscreen(sections = sections)
}

@Composable
fun PoliciesSubscreen() {
    val sections = remember {
        listOf(
            "1. Data Minimization & Collection" to "DevHub collects only identifiers strictly required for authentication, device-bound sessions, owner profile customization, and user-configured safety preferences.",
            "2. Encryption at Rest & In Transit" to "Sensitive fields including credentials, dates of birth, biographies, and safety tickets are encrypted at rest and transmitted exclusively over TLS 1.2/1.3.",
            "3. Database Access Controls" to "Backend storage enforces strict PostgreSQL Row-Level Security (RLS) policies scoping every record exclusively to the authenticated owner and authorized gateway context.",
            "4. Media Privacy & EXIF Removal" to "All uploaded photos undergo local and isolated server-side decoding to strip GPS, device model, and EXIF metadata before storage.",
            "5. Privacy & Messaging Controls" to "Your visibility preferences—including profile access, message requests, screenshot permissions, read receipts, and status indicators—are enforced directly across endpoints.",
            "6. Offline Caching & Retention" to "Encrypted local storage enables seamless offline reading and background synchronization. Cached files can be cleared anytime from Data & Storage."
        )
    }
    LegalDocumentSubscreen(sections = sections)
}

@Composable
private fun LegalDocumentSubscreen(sections: List<Pair<String, String>>) {
    val colors = LocalDevHubColors.current
    SubscreenContainer {
        sections.forEach { (heading, body) ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.cardBackground,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = colors.accentCrimson
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun SafetyCenterSubscreen(
    tickets: List<StoredSafetyTicket>,
    isSubmitting: Boolean,
    feedback: String?,
    errorMessage: String?,
    onSubmitTicket: (category: String, subject: String, description: String, onSuccess: () -> Unit) -> Unit
) {
    val colors = LocalDevHubColors.current
    val articles = remember {
        listOf(
            "Protecting Your Account & OTP Sessions" to "Never share verification codes. DevHub binds tokens hardware-first to your device fingerprint and enforces progressive cooldowns to block brute-force attempts.",
            "Controlling Chats & Screenshots" to "Manage who can view your profile, forward media, copy text, or capture chat screenshots anytime in Privacy & Security.",
            "Reporting & Blocking Abuse" to "Use Blocked Accounts to stop unwanted interactions immediately, or submit a support ticket below with relevant context."
        )
    }
    val categories = listOf(
        "account_security" to "Account Security",
        "harassment" to "Harassment",
        "privacy" to "Privacy",
        "technical" to "Technical",
        "other" to "Other"
    )
    var expandedArticle by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf("account_security") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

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

    SubscreenContainer {
        Text(
            text = "Safety Articles",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        articles.forEachIndexed { idx, (title, body) ->
            val expanded = expandedArticle == idx
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.cardBackground,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { expandedArticle = if (expanded) -1 else idx }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(LucideIcons.LifeBuoy, contentDescription = null, tint = colors.accentCrimson, modifier = Modifier.size(18.dp))
                            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp), color = colors.textPrimary)
                        }
                        Icon(
                            imageVector = LucideIcons.ChevronDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Submit Support Ticket",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { (key, label) ->
                        val selected = selectedCategory == key
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = key },
                            label = { Text(label, fontSize = 12.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = colors.chipContainer,
                                labelColor = colors.textPrimary
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it.take(100) },
                    label = { Text("Subject") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safety_ticket_subject")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(1500) },
                    label = { Text("Describe the issue") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safety_ticket_description")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(errorMessage, color = colors.accentCrimson, style = MaterialTheme.typography.bodyMedium)
                }
                if (!feedback.isNullOrBlank()) {
                    Text(feedback, color = DevHubPalette.SuccessGreen, style = MaterialTheme.typography.bodyMedium)
                }

                Button(
                    onClick = {
                        onSubmitTicket(selectedCategory, subject, description) {
                            subject = ""
                            description = ""
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_ticket_submit_btn")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text("Submit Ticket", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (tickets.isNotEmpty()) {
            Text(
                text = "Your Tickets",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            tickets.forEach { t ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.cardBackground,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.subject, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp), color = colors.textPrimary)
                            Text(t.category.replace('_', ' '), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = colors.textSecondary)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (t.pendingUpload) colors.accentCrimson.copy(alpha = 0.14f) else DevHubPalette.SuccessGreen.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (t.pendingUpload) "Queued" else t.status,
                                color = if (t.pendingUpload) colors.accentCrimson else DevHubPalette.SuccessGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
