package com.uc.caffeine.ui.screens.settings

import android.content.Intent
import androidx.compose.ui.text.style.TextOverflow
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.uc.caffeine.ui.components.SettingsActionRow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.uc.caffeine.BuildConfig
import com.uc.caffeine.R
import com.uc.caffeine.monetization.DistributionUi
import com.uc.caffeine.ui.components.SettingsNavGroup
import com.uc.caffeine.ui.components.SettingsNavItem
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.SettingsSectionLabel
import com.uc.caffeine.ui.components.WhatsNewSheet
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.components.segmentedListItemShapes
import com.uc.caffeine.ui.components.settingsRowColors

/** Renders an adaptive launcher icon (or any drawable) into a painter for in-app previews. */
@Composable
internal fun rememberDrawablePainter(@DrawableRes resId: Int): Painter {
    val context = LocalContext.current
    return remember(context, resId) {
        val drawable = ContextCompat.getDrawable(context, resId)!!
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 192, 192)
        drawable.draw(AndroidCanvas(bitmap))
        BitmapPainter(bitmap.asImageBitmap())
    }
}

@Composable
internal fun SettingsListScreen(
    onCaffeineProfileClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onLookAndFeelClick: () -> Unit,
    onConnectionsClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onAboutClick: () -> Unit,
    distributionUi: DistributionUi,
    onDistributionClick: () -> Unit,
    selectedCategory: String? = null,
) {
    val personal = listOf(
        SettingsNavItem(
            title = stringResource(R.string.settings_caffeine_profile_title),
            summary = stringResource(R.string.settings_caffeine_profile_summary),
            icon = Icons.Rounded.Tune,
            onClick = onCaffeineProfileClick,
            selected = selectedCategory == "profile",
        ),
        SettingsNavItem(
            title = stringResource(R.string.settings_notifications_title),
            summary = stringResource(R.string.settings_notifications_summary),
            icon = Icons.Rounded.NotificationsActive,
            onClick = onNotificationsClick,
            selected = selectedCategory == "notifications",
        ),
    )
    val app = listOf(
        SettingsNavItem(
            title = stringResource(R.string.settings_look_feel_title),
            summary = stringResource(R.string.settings_look_feel_summary),
            icon = Icons.Rounded.Palette,
            onClick = onLookAndFeelClick,
            selected = selectedCategory == "appearance",
        ),
        SettingsNavItem(
            title = stringResource(R.string.settings_connections_title),
            summary = stringResource(R.string.settings_connections_summary),
            icon = Icons.Rounded.Cable,
            onClick = onConnectionsClick,
            selected = selectedCategory == "connections",
        ),
    )
    val general = listOf(
        SettingsNavItem(
            title = stringResource(R.string.settings_language_title),
            summary = stringResource(R.string.settings_language_summary),
            icon = Icons.Rounded.Language,
            onClick = onLanguageClick,
            selected = selectedCategory == "language",
        ),
        SettingsNavItem(
            title = stringResource(R.string.settings_about_title),
            summary = stringResource(R.string.settings_about_summary, BuildConfig.VERSION_NAME),
            icon = Icons.Rounded.Info,
            onClick = onAboutClick,
            selected = selectedCategory == "about",
        ),
    )
    SettingsPageScaffold(title = stringResource(R.string.settings_title)) { bottomPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            item { distributionUi.SettingsEntry(onDistributionClick) }
            item { SettingsNavGroup(personal) }
            item { SettingsNavGroup(app) }
            item { SettingsNavGroup(general) }
        }
    }
}
