/*
 * Copyright (C) 2017-2018 Mikhail Basov
 * Copyright (C) 2009-2014 Markus Bode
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

    // FIX: use a WeakReference-like cleanup strategy — periodic pruning of
    // closed sockets prevents unbounded growth when clients disconnect abruptly.
    private static final LinkedList<Socket> clientList = new LinkedList<>();

    public Server(Handler handler, String documentRoot, String ip, int port, Context context) throws IOException {
        super();
        this.documentRoot = documentRoot;
        this.context = context;
        Server.mHandler = handler;
        InetAddress ipAddress = InetAddress.getByName(ip);
        listener = new ServerSocket(port, 0, ipAddress);
    }

    @Override
    public void run() {
        int connectionCount = 0;
        while (running) {
            try {
                Socket client = listener.accept();
                new ServerHandler(documentRoot, context, client, Server.mHandler).start();
                synchronized (clientList) {
                    clientList.add(client);
                    // FIX: prune already-closed sockets every 50 connections
                    // to prevent clientList from growing indefinitely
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
                Log.e(LOG_TAG, e.getMessage());
            }
        }
    }

    public void stopServer() {
        running = false;
        try {
            listener.close();
        } catch (IOException e) {
            StartActivity.putToLogScreen("E: " + e.getMessage(), mHandler);
            Log.e("lWS", e.getMessage());
        }
    }

    public synchronized static void remove(Socket s) {
        synchronized (clientList) {
            clientList.remove(s);
        }
    }
}
