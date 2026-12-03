package com.uc.caffeine.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uc.caffeine.BuildConfig
import com.uc.caffeine.R
import com.uc.caffeine.monetization.DistributionUi
import com.uc.caffeine.ui.components.SettingsActionRow
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.WhatsNewSheet
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.components.segmentedListItemShapes
import com.uc.caffeine.ui.components.settingsRowColors
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults

private const val SourceCodeUrl = "https://github.com/ohuc/CaffeineHealth"

/** About: the app's identity card, then What's New, the privacy policy and image credits. */
@Composable
internal fun AboutSettingsScreen(
    distributionUi: DistributionUi,
    onWhatsNewSeen: () -> Unit,
    onDeveloperClick: () -> Unit,
    onBack: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val context = LocalContext.current
    var showWhatsNewSheet by rememberSaveable { mutableStateOf(false) }
    var showImageCredits by rememberSaveable { mutableStateOf(false) }
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)

    SettingsPageScaffold(
        title = stringResource(R.string.settings_about_title),
        showBackButton = true,
        onBack = onBack,
    ) { bottomPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AboutIdentityCard(
                distributionUi = distributionUi,
                onSourceCodeClick = {
                    haptics.toggle()
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SourceCodeUrl)))
                },
                onDeveloperClick = { haptics.toggle(); onDeveloperClick() },
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AboutLinkRow(
                    icon = { Icon(Icons.Rounded.NewReleases, contentDescription = null) },
                    title = stringResource(R.string.settings_whats_new_title),
                    summary = stringResource(R.string.settings_whats_new_summary, BuildConfig.VERSION_NAME),
                    external = false,
                    index = 0,
                    count = 3,
                    onClick = { haptics.toggle(); showWhatsNewSheet = true },
                )
                AboutLinkRow(
                    icon = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null) },
                    title = stringResource(R.string.privacy_policy_title),
                    summary = stringResource(R.string.privacy_policy_summary),
                    external = true,
                    index = 1,
                    count = 3,
                    onClick = {
                        haptics.toggle()
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl)))
                    },
                )
                SettingsActionRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.settings_image_credits_title),
                    summary = stringResource(R.string.settings_image_credits_summary),
                    onClick = { showImageCredits = true },
                    index = 2,
                    count = 3,
                )
            }
        }
    }

    if (showWhatsNewSheet) {
        WhatsNewSheet(
            onDismiss = {
                showWhatsNewSheet = false
                onWhatsNewSeen()
            },
        )
    }
    if (showImageCredits) {
        ImageCreditsDialog(onDismiss = { showImageCredits = false })
    }
}

/** Large app icon, name, version and edition, and the source code link. */
@Composable
private fun AboutIdentityCard(
    distributionUi: DistributionUi,
    onSourceCodeClick: () -> Unit,
    onDeveloperClick: () -> Unit,
) {
    val brand = distributionUi.aboutBrand()
    val appIconPainter = rememberDrawablePainter(brand.icon)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = CaffeineSurfaceDefaults.groupedListContainerColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = appIconPainter,
                contentDescription = null,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .pointerInput(distributionUi.hasDeveloperSettings) {
                        // Hidden developer page: double-tap the app icon.
                        if (distributionUi.hasDeveloperSettings) {
                            detectTapGestures(onDoubleTap = { onDeveloperClick() })
                        }
                    },
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = brand.name,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME) +
                    " · " + stringResource(R.string.distribution_edition_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(
                onClick = onSourceCodeClick,
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.settings_about_source_code))
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    icon: @Composable () -> Unit,
    title: String,
    summary: String,
    external: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        leadingContent = icon,
        supportingContent = { Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Icon(
                if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
            )
        },
        verticalAlignment = Alignment.CenterVertically,
        shapes = segmentedListItemShapes(index, count),
        colors = settingsRowColors(),
    ) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
    }
}

/** CC BY-SA attribution for the Open Food Facts drink photos, read from assets/image_credits.md. */
@Composable
private fun ImageCreditsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val credits = remember(context) {
        runCatching {
            context.assets.open("image_credits.md").bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_image_credits_title)) },
        text = {
            Text(
                text = credits,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}
