/*
 * Copyright (C) 2017-2018 Mikhail Basov
 * Copyright (C) 2009-2014 Markus Bode
 *
 * Licensed under the GNU General Public License v3
 */
package net.basov.lws;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Iterator;
import java.util.LinkedList;

import android.content.Context;
import android.os.Handler;
import android.util.Log;

import static net.basov.lws.Constants.*;

class Server extends Thread {
    private ServerSocket listener = null;
    private boolean running = true;
    private final String documentRoot;
    private static Handler mHandler;
    private final Context context;
    private final boolean isHttps;

    private static final LinkedList<Socket> clientList = new LinkedList<>();

    /** Plain HTTP constructor */
    public Server(Handler handler, String documentRoot,
                  String ip, int port, Context context) throws IOException {
        super();
        this.documentRoot = documentRoot;
        this.context = context;
        this.isHttps = false;
        Server.mHandler = handler;
        listener = new ServerSocket(port, 0, InetAddress.getByName(ip));
    }

    /** HTTPS constructor — receives an already-configured SSLServerSocket */
    public Server(Handler handler, String documentRoot,
                  ServerSocket sslServerSocket, Context context) {
        super();
        this.documentRoot = documentRoot;
        this.context = context;
        this.isHttps = true;
        Server.mHandler = handler;
        this.listener = sslServerSocket;
    }

    public boolean isHttps() { return isHttps; }

    @Override
    public void run() {
        int connectionCount = 0;
        while (running) {
            try {
                Socket client = listener.accept();
                new ServerHandler(documentRoot, context, client, Server.mHandler).start();
                synchronized (clientList) {
                    clientList.add(client);
                    connectionCount++;
                    if (connectionCount % 50 == 0) {
                        Iterator<Socket> it = clientList.iterator();
                        while (it.hasNext()) {
                            if (it.next().isClosed()) it.remove();
                        }
                    }
                }
            } catch (IOException e) {
                StartActivity.putToLogScreen("I: " + e.getMessage(), mHandler);
                Log.e(LOG_TAG, e.getMessage() != null ? e.getMessage() : "accept error");
            }
        }
    }

    public void stopServer() {
        running = false;
        try {
            listener.close();
        } catch (IOException e) {
            StartActivity.putToLogScreen("E: " + e.getMessage(), mHandler);
            Log.e("lWS", e.getMessage() != null ? e.getMessage() : "stop error");
        }
    }

    public synchronized static void remove(Socket s) {
        synchronized (clientList) {
            clientList.remove(s);
        }
    }
}
