/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.notification.app;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import com.android.internal.app.AlertActivity;
import com.android.internal.util.lunaris.AppNotificationSounds;
import com.android.settings.R;

/**
 * Picks one notification sound for a whole app: its own sounds, one from the system list, or an
 * audio file. NotificationRecord applies it; a sound picked for a single category still wins.
 */
public class AppSoundPickerActivity extends AlertActivity
        implements DialogInterface.OnClickListener {
    private static final String TAG = "AppSoundPicker";
    private static final String EXTRA_PACKAGE = "package";

    private static final int REQUEST_SYSTEM_SOUND = 1;
    private static final int REQUEST_AUDIO_FILE = 2;

    private static final int CHOICE_APP_DEFAULT = 0;
    private static final int CHOICE_SYSTEM_SOUND = 1;
    private static final int CHOICE_AUDIO_FILE = 2;

    private String mPackage;

    /** Opens the choices for an app of the current user. */
    public static void start(@NonNull Context context, @NonNull String pkg) {
        context.startActivity(new Intent(context, AppSoundPickerActivity.class)
                .putExtra(EXTRA_PACKAGE, pkg));
    }

    /** The name of the app's sound. Looks up the title of the file, so not on the main thread. */
    @WorkerThread
    @NonNull
    public static String getSoundTitle(@NonNull Context context, @NonNull String pkg) {
        final Uri sound = AppNotificationSounds.get(
                context.getContentResolver(), pkg, UserHandle.myUserId());
        if (sound == null) {
            return context.getString(R.string.app_notification_sound_app_default);
        } else if (Uri.EMPTY.equals(sound)) {
            return context.getString(com.android.internal.R.string.ringtone_silent);
        } else if (RingtoneManager.isDefault(sound)) {
            return context.getString(R.string.notification_sound_default);
        }
        final String title = Ringtone.getTitle(context, sound, false /* followSettingsUri */,
                true /* allowRemote */);
        return title != null ? title
                : context.getString(com.android.internal.R.string.ringtone_unknown);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mPackage = getIntent().getStringExtra(EXTRA_PACKAGE);
        if (mPackage == null) {
            finish();
            return;
        }
        mAlertParams.mTitle = getAppLabel();
        mAlertParams.mItems = new CharSequence[] {
                getText(R.string.app_notification_sound_app_default),
                getText(R.string.app_notification_sound_system),
                getText(R.string.app_notification_sound_file),
        };
        mAlertParams.mIsSingleChoice = true;
        mAlertParams.mCheckedItem = getSound() == null ? CHOICE_APP_DEFAULT : -1;
        mAlertParams.mOnClickListener = this;
        mAlertParams.mNegativeButtonText = getText(android.R.string.cancel);
        setupAlert();
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        switch (which) {
            case CHOICE_APP_DEFAULT -> {
                save(null);
                finish();
            }
            case CHOICE_SYSTEM_SOUND -> {
                final Uri current = getSound();
                pick(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,
                                getString(R.string.app_notification_sound_title))
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                                Settings.System.DEFAULT_NOTIFICATION_URI)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current == null
                                ? Settings.System.DEFAULT_NOTIFICATION_URI
                                : Uri.EMPTY.equals(current) ? null : current),
                        REQUEST_SYSTEM_SOUND);
            }
            case CHOICE_AUDIO_FILE -> pick(new Intent().setClassName("com.android.soundpicker",
                    "com.android.soundpicker.AudioFilePickerActivity"), REQUEST_AUDIO_FILE);
            default -> { }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null) {
            final Uri sound = data.getParcelableExtra(
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri.class);
            if (sound != null) {
                save(sound);
            } else if (requestCode == REQUEST_SYSTEM_SOUND) {
                save(Uri.EMPTY);  // "Silent" in the picker
            }
        }
        finish();
    }

    private void pick(Intent intent, int requestCode) {
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION);
        try {
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "No sound picker for " + intent, e);
            finish();
        }
    }

    private Uri getSound() {
        return AppNotificationSounds.get(getContentResolver(), mPackage, UserHandle.myUserId());
    }

    private void save(Uri sound) {
        AppNotificationSounds.set(getContentResolver(), mPackage, UserHandle.myUserId(), sound);
    }

    private CharSequence getAppLabel() {
        final PackageManager pm = getPackageManager();
        try {
            return pm.getApplicationInfo(mPackage, 0).loadLabel(pm);
        } catch (PackageManager.NameNotFoundException e) {
            return getText(R.string.app_notification_sound_title);
        }
    }
}
