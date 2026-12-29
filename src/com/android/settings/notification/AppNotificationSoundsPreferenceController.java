/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.notification;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import com.android.settings.core.BasePreferenceController;
import com.android.settings.spa.SpaActivity;
import com.android.settings.spa.notification.AppNotificationSoundsPageProvider;

/** Opens the list of apps to pick a notification sound for. */
public class AppNotificationSoundsPreferenceController extends BasePreferenceController {

    public AppNotificationSoundsPreferenceController(@NonNull Context context,
            @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean handlePreferenceTreeClick(@NonNull Preference preference) {
        if (!TextUtils.equals(preference.getKey(), getPreferenceKey())) return false;
        SpaActivity.startSpaActivity(preference.getContext(),
                AppNotificationSoundsPageProvider.INSTANCE.getName());
        return true;
    }
}
