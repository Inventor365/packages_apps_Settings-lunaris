/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.notification.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.UserHandle;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;

import com.android.internal.util.lunaris.AppNotificationSounds;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.core.PreferenceControllerMixin;
import com.android.settings.notification.NotificationBackend;
import com.android.settingslib.utils.ThreadUtils;

/**
 * One notification sound for a whole app: its own sounds, one from the system list, or an audio
 * file. NotificationRecord applies it; a sound picked for a single category still wins.
 */
public class AppSoundPreferenceController extends NotificationPreferenceController
        implements PreferenceControllerMixin, PreferenceManager.OnActivityResultListener {
    private static final String TAG = "AppSoundPrefContr";
    private static final String KEY = "app_notification_sound";
    private static final int CODE_SYSTEM_SOUND = 210;
    private static final int CODE_AUDIO_FILE = 211;

    private static final int CHOICE_APP_DEFAULT = 0;
    private static final int CHOICE_SYSTEM_SOUND = 1;
    private static final int CHOICE_AUDIO_FILE = 2;

    private final SettingsPreferenceFragment mFragment;
    // A result that arrived before the page knew its app, when it was recreated behind the picker.
    private Uri mPendingSound;

    public AppSoundPreferenceController(Context context, SettingsPreferenceFragment fragment,
            NotificationBackend backend) {
        super(context, backend);
        mFragment = fragment;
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
        if (mPendingSound != null) {
            AppNotificationSounds.set(mContext.getContentResolver(), mAppRow.pkg,
                    UserHandle.getUserId(mAppRow.uid), mPendingSound);
            mPendingSound = null;
        }
        if (preference.getParent() != null) {
            preference.getParent().setVisible(true);
        }
        preference.setEnabled(mAdmin == null);
        final Uri sound = getSound();
        if (sound == null) {
            preference.setSummary(R.string.app_notification_sound_app_default);
        } else if (Uri.EMPTY.equals(sound)) {
            preference.setSummary(com.android.internal.R.string.ringtone_silent);
        } else if (RingtoneManager.isDefault(sound)) {
            preference.setSummary(R.string.notification_sound_default);
        } else {
            // Reserve the line, then look up the title off the main thread.
            preference.setSummary("\u00A0");
            final String pkg = mAppRow.pkg;
            ThreadUtils.postOnBackgroundThread(() -> {
                final String title = Ringtone.getTitle(mContext, sound,
                        false /* followSettingsUri */, true /* allowRemote */);
                ThreadUtils.postOnMainThread(() -> {
                    if (mAppRow != null && pkg.equals(mAppRow.pkg) && sound.equals(getSound())) {
                        preference.setSummary(title);
                    }
                });
            });
        }
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!KEY.equals(preference.getKey()) || mFragment == null || mAppRow == null) return false;
        final Uri sound = getSound();
        final CharSequence[] choices = {
                mContext.getText(R.string.app_notification_sound_app_default),
                mContext.getText(R.string.app_notification_sound_system),
                mContext.getText(R.string.app_notification_sound_file),
        };
        new AlertDialog.Builder(mFragment.requireContext())
                .setTitle(R.string.app_notification_sound_title)
                .setSingleChoiceItems(choices, sound == null ? CHOICE_APP_DEFAULT : -1,
                        (dialog, which) -> {
                            dialog.dismiss();
                            onChoice(which, sound);
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        return true;
    }

    private void onChoice(int which, Uri current) {
        switch (which) {
            case CHOICE_APP_DEFAULT -> save(null);
            case CHOICE_SYSTEM_SOUND -> start(new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,
                            mContext.getString(R.string.app_notification_sound_title))
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                            Settings.System.DEFAULT_NOTIFICATION_URI)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current == null
                            ? Settings.System.DEFAULT_NOTIFICATION_URI
                            : Uri.EMPTY.equals(current) ? null : current), CODE_SYSTEM_SOUND);
            case CHOICE_AUDIO_FILE -> start(new Intent().setClassName("com.android.soundpicker",
                    "com.android.soundpicker.AudioFilePickerActivity"), CODE_AUDIO_FILE);
            default -> { }
        }
    }

    private void start(Intent intent, int code) {
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION);
        try {
            mFragment.startActivityForResult(intent, code);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "No sound picker for " + intent, e);
        }
    }

    @Override
    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != CODE_SYSTEM_SOUND && requestCode != CODE_AUDIO_FILE) return false;
        if (resultCode != Activity.RESULT_OK || data == null) return true;
        final Uri sound = data.getParcelableExtra(
                RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri.class);
        if (sound != null) {
            save(sound);
        } else if (requestCode == CODE_SYSTEM_SOUND) {
            save(Uri.EMPTY);  // "Silent" in the picker
        }
        return true;
    }

    private Uri getSound() {
        return AppNotificationSounds.get(mContext.getContentResolver(), mAppRow.pkg,
                UserHandle.getUserId(mAppRow.uid));
    }

    private void save(Uri sound) {
        if (mAppRow == null) {
            mPendingSound = sound;
            return;
        }
        AppNotificationSounds.set(mContext.getContentResolver(), mAppRow.pkg,
                UserHandle.getUserId(mAppRow.uid), sound);
        final Preference preference = mFragment.findPreference(KEY);
        if (preference != null) updateState(preference);
    }
}
