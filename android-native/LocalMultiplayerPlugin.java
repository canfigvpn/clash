package com.canfigvpn.clashoffline;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.NetworkInfo;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pDeviceList;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;
import android.util.Log;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(
    name = "LocalMultiplayer",
    permissions = {
        @Permission(alias = "nearby", strings = { Manifest.permission.NEARBY_WIFI_DEVICES }),
        @Permission(alias = "location", strings = { Manifest.permission.ACCESS_FINE_LOCATION })
    }
)
public class LocalMultiplayerPlugin extends Plugin implements WifiP2pManager.PeerListListener,
        WifiP2pManager.ConnectionInfoListener {
    private static final String TAG = "ClashLocal";
    private static final int PORT = 47831;
    private static final int MAX_PACKET_BYTES = 60000;

    private WifiP2pManager manager;
    private WifiP2pManager.Channel channel;
    private BroadcastReceiver receiver;
    private boolean receiverRegistered = false;
    private volatile boolean stopped = true;
    private volatile boolean connected = false;
    private volatile int maxPlayers = 2;
    private ServerSocket serverSocket;
    private final List<Socket> sockets = Collections.synchronizedList(new ArrayList<>());
    private final ExecutorService io = Executors.newCachedThreadPool();

    @Override
    public void load() {
        super.load();
        manager = (WifiP2pManager) getContext().getSystemService(Context.WIFI_P2P_SERVICE);
        if (manager == null) {
            notifyListeners("networkError", event("message", "Wi-Fi Direct روی این دستگاه در دسترس نیست."));
            return;
        }
        channel = manager.initialize(getContext(), getContext().getMainLooper(), () -> {
            connected = false;
            notifyListeners("networkStatus", event("state", "channel_lost"));
        });
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
        filter.addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION);
        filter.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
        filter.addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION);
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION.equals(action)) {
                    if (manager != null && channel != null) manager.requestPeers(channel, LocalMultiplayerPlugin.this);
                } else if (WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(action)) {
                    NetworkInfo network = intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO);
                    if (network != null && network.isConnected()) {
                        manager.requestConnectionInfo(channel, LocalMultiplayerPlugin.this);
                    } else {
                        connected = false;
                        notifyListeners("networkStatus", event("state", "disconnected"));
                    }
                }
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else getContext().registerReceiver(receiver, filter);
            receiverRegistered = true;
        } catch (Exception e) {
            Log.e(TAG, "Receiver registration failed", e);
        }
    }

    private JSObject event(String key, String value) {
        JSObject obj = new JSObject();
        obj.put(key, value);
        return obj;
    }

    private void withWifiPermission(PluginCall call, String callbackName, Runnable action) {
        String alias = Build.VERSION.SDK_INT >= 33 ? "nearby" : "location";
        if (getPermissionState(alias).toString().equals("granted")) {
            action.run();
        } else if (Build.VERSION.SDK_INT >= 33) {
            requestPermissionForAlias("nearby", call, callbackName);
        } else {
            requestPermissionForAlias("location", call, callbackName);
        }
    }

    private boolean permissionGranted(PluginCall call) {
        String alias = Build.VERSION.SDK_INT >= 33 ? "nearby" : "location";
        if (getPermissionState(alias).toString().equals("granted")) return true;
        call.reject("برای اتصال محلی، مجوز دستگاه‌های نزدیک لازم است.");
        return false;
    }

    @PermissionCallback
    private void discoverPermission(PluginCall call) { if (permissionGranted(call)) discover(call); }

    @PermissionCallback
    private void hostPermission(PluginCall call) { if (permissionGranted(call)) createGroup(call); }

    @PermissionCallback
    private void connectPermission(PluginCall call) { if (permissionGranted(call)) connectToPeer(call); }

    @PluginMethod
    public void discoverPeers(PluginCall call) {
        withWifiPermission(call, "discoverPermission", () -> discover(call));
    }

    private void discover(PluginCall call) {
        if (manager == null || channel == null) { call.reject("Wi-Fi Direct در دسترس نیست."); return; }
        manager.discoverPeers(channel, new WifiP2pManager.ActionListener() {
            @Override public void onSuccess() {
                JSObject result = new JSObject(); result.put("started", true); call.resolve(result);
            }
            @Override public void onFailure(int reason) { call.reject("جست‌وجوی دستگاه‌ها شروع نشد: " + reason); }
        });
    }

    @PluginMethod
    public void startHost(PluginCall call) {
        withWifiPermission(call, "hostPermission", () -> createGroup(call));
    }

    private void createGroup(PluginCall call) {
        maxPlayers = "2v2".equals(call.getString("mode", "1v1")) ? 4 : 2;
        stopSockets();
        stopped = false;
        if (manager == null || channel == null) { call.reject("Wi-Fi Direct در دسترس نیست."); return; }
        manager.createGroup(channel, new WifiP2pManager.ActionListener() {
            @Override public void onSuccess() {
                JSObject result = new JSObject(); result.put("started", true); result.put("role", "host"); call.resolve(result);
                notifyListeners("networkStatus", event("state", "hosting"));
            }
            @Override public void onFailure(int reason) { call.reject("ساخت اتاق ناموفق بود: " + reason); }
        });
    }

    @PluginMethod
    public void connectPeer(PluginCall call) {
        withWifiPermission(call, "connectPermission", () -> connectToPeer(call));
    }

    private void connectToPeer(PluginCall call) {
        String address = call.getString("deviceAddress", "");
        if (address.isEmpty()) { call.reject("شناسه دستگاه انتخاب نشده است."); return; }
        stopSockets();
        stopped = false;
        WifiP2pConfig config = new WifiP2pConfig();
        config.deviceAddress = address;
        manager.connect(channel, config, new WifiP2pManager.ActionListener() {
            @Override public void onSuccess() {
                JSObject result = new JSObject(); result.put("started", true); result.put("role", "client"); call.resolve(result);
            }
            @Override public void onFailure(int reason) { call.reject("اتصال برقرار نشد: " + reason); }
        });
    }

    @Override
    public void onPeersAvailable(WifiP2pDeviceList peerList) {
        JSArray peers = new JSArray();
        for (WifiP2pDevice device : peerList.getDeviceList()) {
            JSObject p = new JSObject();
            p.put("name", device.deviceName == null || device.deviceName.isEmpty() ? "Android player" : device.deviceName);
            p.put("deviceAddress", device.deviceAddress);
            p.put("status", device.status);
            peers.put(p);
        }
        JSObject result = new JSObject(); result.put("peers", peers);
        notifyListeners("peers", result);
    }

    @Override
    public void onConnectionInfoAvailable(WifiP2pInfo info) {
        if (!info.groupFormed || stopped) return;
        notifyListeners("networkStatus", event("state", "group_formed"));
        if (info.isGroupOwner) startServer();
        else connectClient(info.groupOwnerAddress.getHostAddress());
    }

    private void startServer() {
        io.execute(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                serverSocket.setReuseAddress(true);
                notifyListeners("networkStatus", event("state", "waiting_for_players"));
                while (!stopped && !serverSocket.isClosed()) {
                    Socket socket = serverSocket.accept();
                    if (sockets.size() >= maxPlayers - 1) { socket.close(); continue; }
                    socket.setTcpNoDelay(true);
                    sockets.add(socket);
                    connected = true;
                    notifyConnected("host", sockets.size());
                    io.execute(() -> readLoop(socket));
                }
            } catch (IOException e) {
                if (!stopped) notifyError("سرور محلی متوقف شد: " + e.getMessage());
            }
        });
    }

    private void connectClient(String host) {
        io.execute(() -> {
            try {
                Socket socket = new Socket();
                socket.connect(new InetSocketAddress(host, PORT), 12000);
                socket.setTcpNoDelay(true);
                sockets.add(socket);
                connected = true;
                notifyConnected("client", 1);
                readLoop(socket);
            } catch (IOException e) {
                notifyError("اتصال به میزبان ناموفق بود: " + e.getMessage());
            }
        });
    }

    private void readLoop(Socket socket) {
        try {
            DataInputStream input = new DataInputStream(socket.getInputStream());
            while (!stopped && !socket.isClosed()) {
                String packet = input.readUTF();
                if (packet.getBytes(StandardCharsets.UTF_8).length > MAX_PACKET_BYTES) continue;
                JSObject data = new JSObject(); data.put("data", packet);
                notifyListeners("packet", data);
            }
        } catch (IOException e) {
            if (!stopped) notifyError("ارتباط با یکی از بازیکنان قطع شد.");
        } finally {
            sockets.remove(socket);
            try { socket.close(); } catch (IOException ignored) {}
            if (sockets.isEmpty()) {
                connected = false;
                notifyListeners("networkStatus", event("state", "disconnected"));
            }
        }
    }

    private void notifyConnected(String role, int count) {
        JSObject obj = new JSObject(); obj.put("role", role); obj.put("connectedPlayers", count);
        notifyListeners("connected", obj);
        notifyListeners("networkStatus", event("state", "connected"));
    }

    private void notifyError(String message) { notifyListeners("networkError", event("message", message)); }

    @PluginMethod
    public void sendPacket(PluginCall call) {
        String data = call.getString("data", "");
        if (data.isEmpty()) { call.reject("بسته خالی است."); return; }
        if (data.getBytes(StandardCharsets.UTF_8).length > MAX_PACKET_BYTES) { call.reject("اندازه بسته بیش از حد مجاز است."); return; }
        int sent = 0;
        synchronized (sockets) {
            for (Socket socket : new ArrayList<>(sockets)) {
                try {
                    DataOutputStream output = new DataOutputStream(socket.getOutputStream());
                    output.writeUTF(data); output.flush(); sent++;
                } catch (IOException e) { Log.w(TAG, "Packet send failed", e); }
            }
        }
        if (sent == 0) { call.reject("هیچ بازیکن متصلی وجود ندارد."); return; }
        JSObject result = new JSObject(); result.put("sentTo", sent); call.resolve(result);
    }

    @PluginMethod
    public void stop(PluginCall call) {
        stopped = true;
        stopSockets();
        if (manager != null && channel != null) {
            manager.removeGroup(channel, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() { call.resolve(); }
                @Override public void onFailure(int reason) { call.resolve(); }
            });
        } else call.resolve();
        connected = false;
        notifyListeners("networkStatus", event("state", "stopped"));
    }

    private void stopSockets() {
        stopped = true;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        synchronized (sockets) {
            for (Socket socket : new ArrayList<>(sockets)) {
                try { socket.close(); } catch (IOException ignored) {}
            }
            sockets.clear();
        }
    }

    @Override
    protected void handleOnDestroy() {
        stopped = true;
        stopSockets();
        if (receiverRegistered && receiver != null) {
            try { getContext().unregisterReceiver(receiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        io.shutdownNow();
        super.handleOnDestroy();
    }
}
