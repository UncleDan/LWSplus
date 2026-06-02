/*
 * Copyright (C) 2017-2018 Mikhail Basov
 * Copyright (C) 2009-2014 Markus Bode
 *
 * Licensed under the GNU General Public License v3
 */
package net.basov.lws;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.SocketException;
import java.util.Enumeration;

import static net.basov.lws.Constants.*;

public class ServerService extends Service {

    private NotificationManager mNM;
    private Server server;
    private boolean isRunning = false;
    private String ipAddress = "";
    private static Handler gHandler;

    // Legacy broadcast receiver (API < 24)
    private static BroadcastReceiver mLegacyReceiver = null;
    // Modern network callback (API >= 24)
    private ConnectivityManager.NetworkCallback mNetworkCallback = null;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null
                && intent.getAction() != null
                && intent.getAction().equals(ACTION_STOP))
            stopServer();
        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    public void onCreate() {
        mNM = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    }

    // -------------------------------------------------------------------------
    // Start / stop
    // -------------------------------------------------------------------------

    public void startServer(Handler handler) {
        ServerService.gHandler = handler;
        try {
            final SharedPreferences prefs =
                    PreferenceManager.getDefaultSharedPreferences(getApplicationContext());

            boolean httpsEnabled = prefs.getBoolean(getString(R.string.pk_https_enabled), false);

            // Resolve IP address
            ipAddress = resolveIpAddress();
            if (ipAddress.isEmpty()) {
                ipAddress = "127.0.0.1";
                StartActivity.putToLogScreen(
                        "Connected to loopback (127.0.0.1)\n" +
                                "Connect to WiFi or start Tethering, then restart.",
                        gHandler, true);
            }

            int port = parsePort(prefs.getString(getString(R.string.pk_port), "8080"));
            String docRoot = prefs.getString(getString(R.string.pk_document_root), "");

            if (httpsEnabled) {
                // HTTPS: create SSLServerSocket via SslHelper
                try {
                    ServerSocket sslSocket = SslHelper.createServerSocket(
                            getApplicationContext(), ipAddress, port);
                    server = new Server(gHandler, docRoot, sslSocket, getApplicationContext());
                    String fp = SslHelper.getCertificateFingerprint(getApplicationContext());
                    StartActivity.putToLogScreen(
                            "I: HTTPS server at https://" + ipAddress + ":" + port
                                    + "\nCert SHA-256: " + fp, gHandler);
                    startForegroundNotification("HTTPS " + ipAddress + ":" + port);
                } catch (Exception e) {
                    Log.e(LOG_TAG, "SSL setup failed, falling back to HTTP: " + e.getMessage());
                    StartActivity.putToLogScreen(
                            "E: HTTPS setup failed (" + e.getMessage() + "). Starting HTTP instead.", gHandler);
                    server = new Server(gHandler, docRoot, ipAddress, port, getApplicationContext());
                    startForegroundNotification("HTTP " + ipAddress + ":" + port);
                }
            } else {
                server = new Server(gHandler, docRoot, ipAddress, port, getApplicationContext());
                StartActivity.putToLogScreen(
                        "I: HTTP server at http://" + ipAddress + ":" + port, gHandler);
                startForegroundNotification("HTTP " + ipAddress + ":" + port);
            }

            isRunning = true;
            server.start();
            registerNetworkMonitor();

        } catch (Exception e) {
            isRunning = false;
            mNM.cancel(NOTIFICATION_ID);
            Log.e(LOG_TAG, "startServer: " + e.getMessage());
            StartActivity.putToLogScreen("E: " + e.getMessage(), gHandler);
        }
    }

    public void stopServer() {
        isRunning = false;
        ipAddress = "";
        mNM.cancel(NOTIFICATION_ID);
        unregisterNetworkMonitor();
        if (server != null) {
            server.stopServer();
            server.interrupt();
        }
        // API 33+ requires int flag; older APIs still accept the boolean overload
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            //noinspection deprecation
            stopForeground(true);
        }
        stopSelf();
    }

    // -------------------------------------------------------------------------
    // Network monitoring — modern (API 24+) and legacy paths
    // -------------------------------------------------------------------------

    @SuppressWarnings("deprecation")
    private void registerNetworkMonitor() {
        if (ipAddress.equals("127.0.0.1")) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            ConnectivityManager cm =
                    (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            mNetworkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onLost(Network network) {
                    if (isRunning) {
                        StartActivity.putToLogScreen(
                                "I: Server stopped — network lost.", gHandler);
                        stopServer();
                    }
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            cm.registerNetworkCallback(req, mNetworkCallback);
        } else {
            // Legacy broadcast path for API < 24
            mLegacyReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!isRunning || ipAddress.equals("127.0.0.1")) return;
                    android.net.NetworkInfo info =
                            intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO);
                    if (info != null &&
                            info.getState() == android.net.NetworkInfo.State.DISCONNECTED) {
                        StartActivity.putToLogScreen(
                                "I: Server stopped — WiFi disconnected.", gHandler);
                        stopServer();
                    }
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
            filter.addAction("android.net.wifi.WIFI_AP_STATE_CHANGED");
            registerReceiver(mLegacyReceiver, filter);
        }
    }

    private void unregisterNetworkMonitor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && mNetworkCallback != null) {
            try {
                ConnectivityManager cm =
                        (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(mNetworkCallback);
            } catch (Exception e) {
                Log.w(LOG_TAG, "unregister network callback: " + e.getMessage());
            }
            mNetworkCallback = null;
        } else if (mLegacyReceiver != null) {
            try {
                unregisterReceiver(mLegacyReceiver);
            } catch (IllegalArgumentException e) {
                Log.w(LOG_TAG, "unregister legacy receiver: " + e.getMessage());
            }
            mLegacyReceiver = null;
        }
    }

    // -------------------------------------------------------------------------
    // IP address resolution
    // -------------------------------------------------------------------------

    /**
     * Returns the best available local IP address.
     * Prefers a hotspot/AP address, then WiFi, then any site-local address.
     * Returns empty string if nothing is found (caller will fall back to loopback).
     */
    private String resolveIpAddress() {
        WifiManager wm = (WifiManager)
                getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null && isSharingWiFi(wm)) {
            String ap = getAPIpAddress();
            if (!ap.isEmpty()) return ap;
        }
        // Use ConnectivityManager + LinkProperties on API 29+ to avoid
        // deprecated WifiInfo.getIpAddress()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            String ip = getIpAddressModern();
            if (!ip.isEmpty()) return ip;
        }
        // Legacy WifiInfo path for API < 29
        if (wm != null) {
            //noinspection deprecation
            android.net.wifi.WifiInfo info = wm.getConnectionInfo();
            if (info != null) {
                int ipInt = info.getIpAddress();
                if (ipInt != 0) return intToIp(ipInt);
            }
        }
        return "";
    }

    @androidx.annotation.RequiresApi(api = Build.VERSION_CODES.Q)
    private String getIpAddressModern() {
        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return "";
        Network active = cm.getActiveNetwork();
        if (active == null) return "";
        android.net.LinkProperties lp = cm.getLinkProperties(active);
        if (lp == null) return "";
        for (android.net.LinkAddress la : lp.getLinkAddresses()) {
            InetAddress addr = la.getAddress();
            if (!addr.isLoopbackAddress() && addr instanceof java.net.Inet4Address) {
                return addr.getHostAddress();
            }
        }
        return "";
    }

    private static String intToIp(int i) {
        return ((i) & 0xFF) + "."
                + ((i >> 8) & 0xFF) + "."
                + ((i >> 16) & 0xFF) + "."
                + (i >> 24 & 0xFF);
    }

    @SuppressWarnings("JavaReflectionMemberAccess")
    private static boolean isSharingWiFi(final WifiManager manager) {
        try {
            final Method method = manager.getClass().getDeclaredMethod("isWifiApEnabled");
            method.setAccessible(true);
            return (Boolean) method.invoke(manager);
        } catch (final Throwable ignored) {}
        return false;
    }

    private String getAPIpAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                String name = ni.getName().toLowerCase();
                if (!name.contains("wlan") && !name.contains("ap")) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr.isSiteLocalAddress() && addr instanceof java.net.Inet4Address)
                        return addr.getHostAddress();
                }
            }
        } catch (SocketException e) {
            Log.e(LOG_TAG, "getAPIpAddress: " + e.getMessage());
        }
        return "";
    }

    // -------------------------------------------------------------------------
    // Foreground notification
    // -------------------------------------------------------------------------

    private void startForegroundNotification(String message) {
        if (message == null || message.isEmpty()) return;

        int pendingFlags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;

        PendingIntent contentIntent = PendingIntent.getActivity(
                this, MAIN_SCREEN_REQUEST,
                new Intent(this, StartActivity.class), pendingFlags);

        Intent stopIntent = new Intent(this, ServerService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPI = PendingIntent.getService(
                this, STOP_SERVICE_REQUEST, stopIntent, pendingFlags);

        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nb = new Notification.Builder(this, getString(R.string.notif_ch_id));
        } else {
            //noinspection deprecation
            nb = new Notification.Builder(this);
        }

        nb.setSmallIcon(R.mipmap.lws_ic)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.mipmap.lws_ic))
                .setContentTitle(getString(R.string.app_name))
                .setContentText(message)
                .setWhen(System.currentTimeMillis())
                .setContentIntent(contentIntent)
                .addAction(0, "Stop", stopPI)
                .setOngoing(true);

        startForeground(NOTIFICATION_ID, nb.build());
    }

    // -------------------------------------------------------------------------
    // Binder / lifecycle
    // -------------------------------------------------------------------------

    @Override
    public IBinder onBind(Intent intent) {
        if (!isRunning) mNM.cancel(NOTIFICATION_ID);
        return mBinder;
    }

    private final IBinder mBinder = new LocalBinder();

    public class LocalBinder extends Binder {
        ServerService getService() { return ServerService.this; }
    }

    public boolean isRunning() { return isRunning; }
    public String getIpAddress() { return ipAddress; }

    @Override
    public void onDestroy() {
        stopServer();
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopServer();
        super.onTaskRemoved(rootIntent);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static int parsePort(String s) {
        try {
            int p = Integer.parseInt(s);
            return (p >= 1024 && p <= 65535) ? p : 8080;
        } catch (NumberFormatException e) {
            return 8080;
        }
    }
}
