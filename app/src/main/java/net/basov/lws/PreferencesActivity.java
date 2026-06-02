/*
 * Copyright (C) 2017-2018 Mikhail Basov
 *
 * Licensed under the GNU General Public License v3
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package net.basov.lws;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceActivity;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

import static net.basov.lws.Constants.*;

public class PreferencesActivity extends PreferenceActivity implements
        SharedPreferences.OnSharedPreferenceChangeListener {

    // Request code used when coming back from ACTION_OPEN_DOCUMENT_TREE
    private static final int DIRECTORY_TREE_REQUEST = 174;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        addPreferencesFromResource(R.xml.preferences);

        SharedPreferences defSharedPref =
                PreferenceManager.getDefaultSharedPreferences(this);

        Preference prefDocumentRoot = findPreference(getString(R.string.pk_document_root));
        prefDocumentRoot.setSummary(defSharedPref.getString(getString(R.string.pk_document_root), ""));
        enableDirPicker(
                prefDocumentRoot,
                defSharedPref.getBoolean(getString(R.string.pk_use_directory_pick), false)
        );

        Preference prefPort = findPreference(getString(R.string.pk_port));
        prefPort.setSummary(defSharedPref.getString(getString(R.string.pk_port), "8080"));

        Intent incomingIntent = getIntent();
        Bundle incomingExtras = incomingIntent.getExtras();
        if (incomingExtras != null) {
            int incomingIndex = incomingExtras.getInt("item");
            if (incomingIndex >= 0 && incomingIndex <= 2) {
                PreferenceScreen screen = getPreferenceScreen();
                screen.onItemClick(null, null, incomingIndex, 0);
            }
        }
    }

    private void enableDirPicker(Preference p, Boolean enable) {
        if (enable) {
            p.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ((EditTextPreference) preference).getDialog().dismiss();
                    launchDirPicker();
                    return true;
                }
            });
        } else {
            p.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    return false;
                }
            });
        }
    }

    /**
     * Launch a folder-picker dialog.
     *
     * Strategy (in priority order):
     *  1. Android 5.0+ (API 21): use the built-in ACTION_OPEN_DOCUMENT_TREE — no external
     *     app required, works on all modern devices.
     *  2. Fallback for API < 21: try CX File Explorer's PICK_DIRECTORY intent
     *     (package com.cxinventor.file.explorer).  CX File Explorer reuses the same
     *     OI File Manager action string because it was designed as a drop-in replacement.
     *  3. If CX File Explorer is not installed either, open its Play Store page.
     */
    private void launchDirPicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            // Modern path — no third-party app needed
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivityForResult(intent, DIRECTORY_TREE_REQUEST);
            } catch (ActivityNotFoundException e) {
                // Extremely unlikely on API 21+ but handle gracefully
                Toast.makeText(this,
                        "No folder picker available on this device.",
                        Toast.LENGTH_LONG).show();
                Log.w(LOG_TAG, "ACTION_OPEN_DOCUMENT_TREE not found", e);
            }
        } else {
            // Legacy path — CX File Explorer (reuses OI action string)
            Intent intent = new Intent("org.openintents.action.PICK_DIRECTORY");
            intent.putExtra("org.openintents.extra.BUTTON_TEXT", "Select document root");
            try {
                startActivityForResult(intent, DIRECTORY_REQUEST);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this,
                        "CX File Explorer not installed. Install it or disable directory picker.",
                        Toast.LENGTH_LONG).show();
                // Open CX File Explorer on Play Store
                try {
                    Intent market = new Intent(Intent.ACTION_VIEW);
                    market.setData(Uri.parse("market://details?id=com.cxinventor.file.explorer"));
                    startActivity(market);
                } catch (ActivityNotFoundException noMarket) {
                    Intent browser = new Intent(Intent.ACTION_VIEW);
                    browser.setData(Uri.parse(
                            "https://play.google.com/store/apps/details?id=com.cxinventor.file.explorer"));
                    startActivity(browser);
                }
                Log.w(LOG_TAG, "CX File Explorer not found", e);
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null) return;

        String newValue = null;

        if (requestCode == DIRECTORY_TREE_REQUEST
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            // ACTION_OPEN_DOCUMENT_TREE returns a content:// tree URI.
            // We need the real filesystem path: convert via DocumentFile if possible,
            // otherwise fall back to parsing the URI path segment.
            Uri treeUri = data.getData();
            if (treeUri != null) {
                newValue = uriToPath(treeUri);
            }

        } else if (requestCode == DIRECTORY_REQUEST) {
            // Legacy OI / CX File Explorer result (file:// URI)
            Uri uri = data.getData();
            if (uri != null) {
                String path = uri.toString();
                if (path.toLowerCase().startsWith("file://")) {
                    newValue = path.replace("file://", "") + "/";
                }
                try {
                    if (newValue != null)
                        newValue = URLDecoder.decode(newValue, "UTF-8");
                } catch (UnsupportedEncodingException e) {
                    Log.e(LOG_TAG, "Invalid document root picked up (URLDecoder)", e);
                }
            }
        }

        if (newValue != null) {
            saveDocumentRoot(newValue);
        }
    }

    /**
     * Convert a content:// tree URI (from ACTION_OPEN_DOCUMENT_TREE) to an
     * absolute filesystem path.  This works for primary internal storage and
     * most SD-card paths on stock Android ROMs.  On devices where the mapping
     * is unavailable we show a warning and leave the preference unchanged.
     */
    private String uriToPath(Uri treeUri) {
        // The URI looks like:
        //   content://com.android.externalstorage.documents/tree/primary%3AMyFolder
        // The path segment after "tree/" is  <volumeId>:<relativePath>
        String docId = treeUri.getLastPathSegment(); // e.g. "primary:MyFolder"
        if (docId == null) return null;

        String[] parts = docId.split(":", 2);
        String volumeId   = parts[0];                          // "primary" or UUID
        String relativePath = parts.length > 1 ? parts[1] : ""; // "MyFolder" or ""

        String base;
        if ("primary".equalsIgnoreCase(volumeId)) {
            base = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
        } else {
            // External SD card — common convention on AOSP-derived ROMs
            base = "/storage/" + volumeId;
        }

        String path = relativePath.isEmpty() ? base : base + "/" + relativePath;
        // Ensure trailing slash
        if (!path.endsWith("/")) path += "/";

        if (!new File(path).canRead()) {
            Toast.makeText(this,
                    "Cannot read selected folder.\nTry typing the path manually.",
                    Toast.LENGTH_LONG).show();
            Log.w(LOG_TAG, "Resolved path not readable: " + path);
            return null;
        }
        return path;
    }

    private void saveDocumentRoot(String newValue) {
        SharedPreferences sharedPreferences =
                PreferenceManager.getDefaultSharedPreferences(this);
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString(getString(R.string.pk_document_root), newValue);
        editor.putBoolean(getString(R.string.pk_pref_changed), true);
        editor.apply();
        findPreference(getString(R.string.pk_document_root)).setSummary(newValue);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getPreferenceScreen().getSharedPreferences()
                .registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        getPreferenceScreen().getSharedPreferences()
                .unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        Preference pref = findPreference(key);
        SharedPreferences.Editor prefEdit = sharedPreferences.edit();

        String pref_document_root = getString(R.string.pk_document_root);
        if (pref_document_root.equals(key)) {
            String defaultDocumentRoot = StartActivity.getFilesDir(this).getPath() + "/html/";
            String documentRoot = sharedPreferences.getString(pref_document_root, defaultDocumentRoot);
            int docRootLength = documentRoot.length();
            if (!new File(documentRoot).canRead() || docRootLength == 0) {
                documentRoot = defaultDocumentRoot;
                docRootLength = documentRoot.length();
                Toast.makeText(this,
                        "Document root doesn't exist. Set to default.",
                        Toast.LENGTH_LONG).show();
                Log.w(LOG_TAG, "Document root doesn't exist. Set to default.");
                prefEdit.putString(getString(R.string.pk_document_root), defaultDocumentRoot).apply();
            } else if (documentRoot.charAt(docRootLength - 1) != '/') {
                documentRoot = documentRoot + "/";
                prefEdit.putString(getString(R.string.pk_document_root), documentRoot).apply();
            }
            prefEdit.putBoolean(getString(R.string.pk_pref_changed), true).apply();
            pref.setSummary(documentRoot);
        }

        String pref_port = getString(R.string.pk_port);
        if (pref_port.equals(key)) {
            Integer port;
            String portAsString = sharedPreferences.getString(pref_port, "8080");
            try {
                port = Integer.valueOf(portAsString);
            } catch (NumberFormatException e) {
                port = 8080;
                Log.w(LOG_TAG, "Port preference is not a number");
            }
            if (port < 1024 || port > 65535 || portAsString.length() == 0) {
                port = 8080;
                portAsString = Integer.toString(port);
                Toast.makeText(this,
                        "Port must be between 1024 and 65535. Reset to default.",
                        Toast.LENGTH_LONG).show();
                Log.w(LOG_TAG, "Port out of range. Set to default.");
                prefEdit.putString(getString(R.string.pk_port), portAsString).apply();
            }
            prefEdit.putBoolean(getString(R.string.pk_pref_changed), true).apply();
            pref.setSummary(portAsString);
        }

        String pref_use_directory_pick = getString(R.string.pk_use_directory_pick);
        if (pref_use_directory_pick.equals(key)) {
            Preference prefDocumentRoot = findPreference(getString(R.string.pk_document_root));
            enableDirPicker(
                    prefDocumentRoot,
                    sharedPreferences.getBoolean(pref_use_directory_pick, false)
            );
        }
    }
}
