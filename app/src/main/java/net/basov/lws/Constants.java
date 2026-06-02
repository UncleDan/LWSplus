/*
 * Copyright (C) 2017-2018 Mikhail Basov
 *
 * Licensed under the GNU General Public License v3
 */
package net.basov.lws;

final class Constants {
    public static final String LOG_TAG = "lWS";
    public static final String ACTION_STOP = "net.basov.lws.stop_service";
    public static final int NOTIFICATION_ID = 690927;
    public static final int DIRECTORY_REQUEST = 170;
    public static final int MAIN_SCREEN_REQUEST = 171;
    public static final int STOP_SERVICE_REQUEST = 172;
    public static final int GRANT_WRITE_EXTERNAL_STORAGE = 173;
    public static final int DIRECTORY_TREE_REQUEST = 174;
    // HTTPS keystore filename stored in app's filesDir
    public static final String KEYSTORE_FILENAME = "lws_keystore.bks";
    public static final String KEYSTORE_PASSWORD = "lws_self_signed";
}
