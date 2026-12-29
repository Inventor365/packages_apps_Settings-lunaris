/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.spa.notification

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settings.R
import com.android.settings.notification.app.AppSoundPickerActivity
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spaprivileged.model.app.AppListModel
import com.android.settingslib.spaprivileged.model.app.AppRecord
import com.android.settingslib.spaprivileged.settingsprovider.settingsSecureStringFlow
import com.android.settingslib.spaprivileged.template.app.AppListItem
import com.android.settingslib.spaprivileged.template.app.AppListItemModel
import com.android.settingslib.spaprivileged.template.app.AppListPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** All apps with the notification sound picked for each. Opened from Sound & vibration. */
object AppNotificationSoundsPageProvider : SettingsPageProvider {
    override val name = "AppNotificationSounds"

    @Composable
    override fun Page(arguments: Bundle?) {
        val context = LocalContext.current
        AppListPage(
            title = stringResource(R.string.app_notification_sounds_title),
            listModel = remember(context) { AppNotificationSoundsListModel(context) },
        )
    }
}

data class AppNotificationSoundRecord(override val app: ApplicationInfo) : AppRecord

class AppNotificationSoundsListModel(private val context: Context) :
    AppListModel<AppNotificationSoundRecord> {

    // The picked sounds live in this user's media store, so other users' apps can't use them.
    override fun transform(
        userIdFlow: Flow<Int>,
        appListFlow: Flow<List<ApplicationInfo>>,
    ): Flow<List<AppNotificationSoundRecord>> =
        userIdFlow.combine(appListFlow) { userId, appList ->
            if (userId == UserHandle.myUserId()) appList.map(::AppNotificationSoundRecord)
            else emptyList()
        }

    override suspend fun onFirstLoaded(recordList: List<AppNotificationSoundRecord>) = true

    @Composable
    override fun getSummary(
        option: Int,
        record: AppNotificationSoundRecord,
    ): () -> CharSequence {
        val packageName = record.app.packageName
        val title =
            remember(packageName) {
                    context
                        .settingsSecureStringFlow(Settings.Secure.NOTIFICATION_APP_SOUNDS)
                        .map { AppSoundPickerActivity.getSoundTitle(context, packageName) }
                        .flowOn(Dispatchers.IO)
                }
                .collectAsStateWithLifecycle(initialValue = "")
        return { title.value }
    }

    @Composable
    override fun AppListItemModel<AppNotificationSoundRecord>.AppItem() {
        AppListItem { AppSoundPickerActivity.start(context, record.app.packageName) }
    }
}
