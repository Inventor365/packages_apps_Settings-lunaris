/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.notification.app;

import android.content.Context;
import android.os.UserHandle;

import androidx.preference.Preference;

import com.android.settings.core.PreferenceControllerMixin;
import com.android.settings.notification.NotificationBackend;
import com.android.settingslib.utils.ThreadUtils;

/** Shows the sound picked for the whole app and opens {@link AppSoundPickerActivity}. */
public class AppSoundPreferenceController extends NotificationPreferenceController
        implements PreferenceControllerMixin {
    private static final String KEY = "app_notification_sound";

    public AppSoundPreferenceController(Context context, NotificationBackend backend) {
        super(context, backend);
    }

    @Override
    public String getPreferenceKey() {
        return KEY;
    }

    @Override
    public boolean isAvailable() {
        // The picked sound lives in this user's media store, so other users' apps can't use it.
        return super.isAvailable() && mAppRow != null && mChannel == null && mChannelGroup == null
                && UserHandle.getUserId(mAppRow.uid) == UserHandle.myUserId();
    }

    @Override
    boolean isIncludedInFilter() {
        return false;
    }

    @Override
    public void updateState(Preference preference) {
        if (mAppRow == null) return;
        if (preference.getParent() != null) {
            preference.getParent().setVisible(true);
        }
        preference.setEnabled(mAdmin == null);
        if (preference.getSummary() == null) {
            preference.setSummary("\u00A0");  // Reserve the line until the title is known.
        }
        final String pkg = mAppRow.pkg;
        ThreadUtils.postOnBackgroundThread(() -> {
            final String title = AppSoundPickerActivity.getSoundTitle(mContext, pkg);
            ThreadUtils.postOnMainThread(() -> preference.setSummary(title));
        });
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!KEY.equals(preference.getKey()) || mAppRow == null) return false;
        AppSoundPickerActivity.start(preference.getContext(), mAppRow.pkg);
        return true;
    }
}
