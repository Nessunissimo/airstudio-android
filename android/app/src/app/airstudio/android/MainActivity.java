package app.airstudio.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private BluetoothAdapter adapter;

    // Scan / picker
    private int pendingScanId = -1;
    private JSONObject pendingScanOpts;
    private BluetoothLeScanner scanner;
    private AlertDialog picker;
    private ArrayAdapter<String> pickerAdapter;
    private final Map<String, ScanResult> found = new HashMap<String, ScanResult>();
    private final List<String> foundIds = new ArrayList<String>();

    // GATT sessions, one per device address
    private static class Session {
        BluetoothDevice device;
        BluetoothGatt gatt;
        boolean connected;
        boolean discovering;
        final ArrayDeque<Op> queue = new ArrayDeque<Op>();
        Op current;
    }
    private interface Op { void start(Session s, Done done); }
    private interface Done { void ok(JSONObject r); void fail(String name, String msg); }
    private final Map<String, Session> sessions = new HashMap<String, Session>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm != null ? bm.getAdapter() : null;
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(11, 11, 16));
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        WebView.setWebContentsDebuggingEnabled(false);
        web.addJavascriptInterface(new Bridge(), "AndroidBle");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("localhost".equals(u.getHost())) {
                    // Bundled-firmware URLs are relative (./firmware/...): send them to the
                    // real Studio site so firmware is downloaded online, never from the APK.
                    String p = u.getPath();
                    if (p != null && p.startsWith("/firmware/")) {
                        String loc = "https://studio.airpodsreplicas.com" + p
                                + (u.getQuery() != null ? "?" + u.getQuery() : "");
                        return new WebResourceResponse("text/plain", "UTF-8", 302, "Found",
                                Collections.singletonMap("Location", loc),
                                new ByteArrayInputStream(new byte[0]));
                    }
                    return serveAsset(p);
                }
                return null; // firmware catalog/downloads go to the real https server
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return false;
            }
        });
        setContentView(web);
        applyImmersive();
        if (b == null) web.loadUrl("https://localhost/");
        else web.restoreState(b);
    }


    /** Full-screen immersive: no status/navigation bars, content edge-to-edge
     *  around the centred hole-punch. Swipe from an edge shows bars transiently.
     *  Applied after setContentView and re-applied (posted) on resume/focus:
     *  calling it before the decor view is attached left OriginOS showing the
     *  status bar, because getInsetsController() is not ready that early. */
    private void applyImmersive() {
        final Window w = getWindow();
        if (w == null) return;
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        final View decor = w.getDecorView();
        Runnable hide = new Runnable() {
            @Override public void run() {
                if (Build.VERSION.SDK_INT >= 30) {
                    w.setDecorFitsSystemWindows(false);
                    WindowInsetsController c = w.getInsetsController();
                    if (c != null) {
                        c.setSystemBarsBehavior(
                                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                        c.hide(WindowInsets.Type.statusBars()
                                | WindowInsets.Type.navigationBars());
                    }
                }
                // Legacy flags too: some OEM skins (OriginOS) honour these
                // more reliably than the insets controller alone.
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        };
        hide.run();
        decor.post(hide);
        decor.postDelayed(hide, 350);
    }

    @Override protected void onResume() { super.onResume(); applyImmersive(); }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }
    @Override public void onConfigurationChanged(Configuration cfg) {
        super.onConfigurationChanged(cfg);
        applyImmersive();
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() {
        stopScan();
        for (Session s : sessions.values()) { try { if (s.gatt != null) { s.gatt.disconnect(); s.gatt.close(); } } catch (Exception ignored) {} }
        super.onDestroy();
    }

    private WebResourceResponse serveAsset(String path) {
        if (path == null || path.equals("/")) path = "/index.html";
        String rel = path.startsWith("/") ? path.substring(1) : path;
        try {
            InputStream in = getAssets().open("www/" + rel);
            return new WebResourceResponse(mime(rel), "UTF-8", in);
        } catch (Exception e) {
            // SPA fallback for extensionless routes; real missing files 404.
            if (!rel.contains(".")) {
                try { return new WebResourceResponse("text/html", "UTF-8", getAssets().open("www/index.html")); }
                catch (Exception ignored) {}
            }
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                    Collections.singletonMap("Cache-Control", "no-store"),
                    new ByteArrayInputStream(new byte[0]));
        }
    }
    private String mime(String p) {
        String l = p.toLowerCase();
        if (l.endsWith(".html")) return "text/html";
        if (l.endsWith(".js")) return "text/javascript";
        if (l.endsWith(".css")) return "text/css";
        if (l.endsWith(".json") || l.endsWith(".webmanifest")) return "application/json";
        if (l.endsWith(".png")) return "image/png";
        if (l.endsWith(".webp")) return "image/webp";
        if (l.endsWith(".svg")) return "image/svg+xml";
        if (l.endsWith(".ico")) return "image/x-icon";
        if (l.endsWith(".woff2")) return "font/woff2";
        if (l.endsWith(".mp3")) return "audio/mpeg";
        if (l.endsWith(".wav")) return "audio/wav";
        if (l.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    private void js(final String code) { ui.post(new Runnable() { public void run() { web.evaluateJavascript(code, null); } }); }
    private void resolve(int id, boolean ok, JSONObject payload) {
        js("window.__bleResolve && window.__bleResolve(" + id + "," + ok + "," +
           JSONObject.quote(payload != null ? payload.toString() : "") + ")");
    }
    private void resolveErr(int id, String name, String msg) {
        JSONObject o = new JSONObject();
        try { o.put("name", name); o.put("message", msg); } catch (Exception ignored) {}
        resolve(id, false, o);
    }
    private void event(String type, String dev, String svc, String chr, String b64) {
        js("window.__bleEvent && window.__bleEvent(" + JSONObject.quote(type) + "," + JSONObject.quote(dev) + "," +
           JSONObject.quote(svc != null ? svc : "") + "," + JSONObject.quote(chr != null ? chr : "") + "," +
           JSONObject.quote(b64 != null ? b64 : "") + ")");
    }

    public class Bridge {
        @JavascriptInterface public void call(final int id, final String method, final String argsJson) {
            ui.post(new Runnable() { public void run() {
                JSONObject args;
                try { args = new JSONObject(argsJson != null ? argsJson : "{}"); }
                catch (Exception e) { resolveErr(id, "SyntaxError", "Bad bridge args"); return; }
                try {
                    if ("requestDevice".equals(method)) requestDevice(id, args);
                    else if ("connect".equals(method)) connect(id, args.optString("deviceId"));
                    else if ("startNotifications".equals(method)) setNotify(id, args, true);
                    else if ("stopNotifications".equals(method)) setNotify(id, args, false);
                    else if ("write".equals(method)) write(id, args);
                    else if ("read".equals(method)) read(id, args);
                    else resolveErr(id, "NotSupportedError", "Unknown method " + method);
                } catch (SecurityException e) {
                    resolveErr(id, "NotAllowedError", "Bluetooth permission denied");
                } catch (Exception e) {
                    resolveErr(id, "NetworkError", String.valueOf(e.getMessage()));
                }
            }});
        }
        @JavascriptInterface public void disconnect(final String deviceId) {
            ui.post(new Runnable() { public void run() {
                Session s = sessions.get(deviceId);
                if (s != null && s.gatt != null) { try { s.gatt.disconnect(); } catch (Exception ignored) {} }
            }});
        }
    }

    private boolean hasPerms() {
        if (Build.VERSION.SDK_INT >= 31) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private void askPerms() {
        if (Build.VERSION.SDK_INT >= 31)
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, 42);
        else
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 42);
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 42 && pendingScanId >= 0) {
            int id = pendingScanId; JSONObject opts = pendingScanOpts;
            pendingScanId = -1; pendingScanOpts = null;
            if (hasPerms()) startPicker(id, opts);
            else resolveErr(id, "NotAllowedError", "Bluetooth permission denied");
        }
    }

    private void requestDevice(int id, JSONObject opts) {
        if (adapter == null || !adapter.isEnabled()) {
            resolveErr(id, "NotFoundError", "Bluetooth is off or unavailable"); return;
        }
        if (!hasPerms()) { pendingScanId = id; pendingScanOpts = opts; askPerms(); return; }
        startPicker(id, opts);
    }

    private boolean matches(ScanResult r, JSONObject opts) {
        if (opts.optBoolean("acceptAllDevices")) return true;
        JSONArray filters = opts.optJSONArray("filters");
        if (filters == null || filters.length() == 0) return true;
        String name = null;
        try { name = r.getDevice().getName(); } catch (SecurityException ignored) {}
        if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
        List<ParcelUuid> uuids = r.getScanRecord() != null ? r.getScanRecord().getServiceUuids() : null;
        for (int i = 0; i < filters.length(); i++) {
            JSONObject f = filters.optJSONObject(i); if (f == null) continue;
            boolean ok = true;
            String prefix = f.optString("namePrefix", null);
            if (prefix != null && !prefix.equals("null") && !prefix.isEmpty())
                ok = name != null && name.startsWith(prefix);
            String exact = f.optString("name", null);
            if (ok && exact != null && !exact.equals("null") && !exact.isEmpty())
                ok = exact.equals(name);
            JSONArray svcs = f.optJSONArray("services");
            if (ok && svcs != null && svcs.length() > 0) {
                ok = false;
                if (uuids != null) for (int j = 0; j < svcs.length() && !ok; j++)
                    for (ParcelUuid pu : uuids)
                        if (pu.getUuid().toString().equalsIgnoreCase(svcs.optString(j))) { ok = true; break; }
            }
            if (ok) return true;
        }
        return false;
    }

    private final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) { onFound(r); }
        @Override public void onBatchScanResults(List<ScanResult> rs) { for (ScanResult r : rs) onFound(r); }
        @Override public void onScanFailed(int code) {
            if (pendingScanId >= 0) { int id = pendingScanId; pendingScanId = -1; dismissPicker();
                resolveErr(id, "NotFoundError", "BLE scan failed (" + code + ")"); }
        }
    };
    private void onFound(final ScanResult r) {
        if (pendingScanId < 0 || !matches(r, pendingScanOpts)) return;
        String addr = r.getDevice().getAddress();
        boolean isNew = !found.containsKey(addr);
        found.put(addr, r);
        if (isNew) foundIds.add(addr);
        refreshPicker();
    }
    private String label(ScanResult r) {
        String name = null;
        try { name = r.getDevice().getName(); } catch (SecurityException ignored) {}
        if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
        return (name != null ? name : "(senza nome)") + "\n" + r.getDevice().getAddress() + "  ·  " + r.getRssi() + " dBm";
    }
    private void refreshPicker() {
        if (pickerAdapter == null) return;
        Collections.sort(foundIds, new Comparator<String>() {
            public int compare(String a, String b) { return found.get(b).getRssi() - found.get(a).getRssi(); }
        });
        pickerAdapter.clear();
        for (String id : foundIds) pickerAdapter.add(label(found.get(id)));
        pickerAdapter.notifyDataSetChanged();
    }
    private void startPicker(final int id, JSONObject opts) {
        pendingScanId = id; pendingScanOpts = opts;
        found.clear(); foundIds.clear();
        pickerAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        picker = new AlertDialog.Builder(this)
            .setTitle("Scegli dispositivo Bluetooth")
            .setAdapter(pickerAdapter, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    String addr = foundIds.get(which);
                    ScanResult r = found.get(addr);
                    String name = null;
                    try { name = r.getDevice().getName(); } catch (SecurityException ignored) {}
                    if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
                    Session s = sessions.get(addr);
                    if (s == null) { s = new Session(); sessions.put(addr, s); }
                    s.device = r.getDevice();
                    int pid = pendingScanId; pendingScanId = -1; pendingScanOpts = null;
                    stopScan();
                    JSONObject o = new JSONObject();
                    try { o.put("id", addr); if (name != null) o.put("name", name); } catch (Exception ignored) {}
                    resolve(pid, true, o);
                }
            })
            .setNegativeButton("Annulla", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { cancelPicker(); }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) { cancelPicker(); }
            })
            .create();
        picker.show();
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { cancelPicker(); return; }
        try { scanner.startScan(scanCb); }
        catch (SecurityException e) { int pid = pendingScanId; pendingScanId = -1; dismissPicker();
            resolveErr(pid, "NotAllowedError", "Bluetooth permission denied"); }
    }
    private void cancelPicker() {
        if (pendingScanId < 0) return;
        int id = pendingScanId; pendingScanId = -1; pendingScanOpts = null;
        stopScan();
        resolveErr(id, "NotFoundError", "User cancelled the requestDevice() chooser.");
    }
    private void dismissPicker() { if (picker != null && picker.isShowing()) picker.dismiss(); picker = null; }
    private void stopScan() {
        try { if (scanner != null) scanner.stopScan(scanCb); } catch (Exception ignored) {}
        dismissPicker();
    }

    private Session session(String deviceId) {
        Session s = sessions.get(deviceId);
        if (s == null) {
            s = new Session();
            try { s.device = adapter.getRemoteDevice(deviceId); } catch (Exception ignored) {}
            sessions.put(deviceId, s);
        }
        return s;
    }
    private void enqueue(final Session s, Op op) {
        s.queue.add(op);
        pump(s);
    }
    private void pump(final Session s) {
        if (s.current != null) return;
        final Op op = s.queue.poll();
        if (op == null) return;
        s.current = op;
        final boolean[] finished = {false};
        Done done = new Done() {
            public void ok(JSONObject r) { finish(r, null, null); }
            public void fail(String n, String m) { finish(null, n, m); }
            private void finish(final JSONObject r, final String n, final String m) {
                ui.post(new Runnable() { public void run() {
                    if (finished[0]) return; finished[0] = true;
                    s.current = null;
                    // The op itself resolves its JS promise via captured id wrappers below.
                    pump(s);
                }});
            }
        };
        try { op.start(s, done); }
        catch (SecurityException e) { done.fail("NotAllowedError", "Bluetooth permission denied"); }
        catch (Exception e) { done.fail("NetworkError", String.valueOf(e.getMessage())); }
    }
    // Wrap a JS promise id into an Op whose Done resolves it.
    private abstract class JsOp implements Op {
        final int id; Done done;
        JsOp(int id) { this.id = id; }
        public final void start(Session s, final Done d) {
            this.done = new Done() {
                public void ok(JSONObject r) { resolve(id, true, r); d.ok(r); }
                public void fail(String n, String m) { resolveErr(id, n, m); d.fail(n, m); }
            };
            run(s);
        }
        abstract void run(Session s);
    }

    private BluetoothGattCharacteristic findChar(Session s, String svc, String chr) {
        if (s.gatt == null) return null;
        BluetoothGattService service = s.gatt.getService(UUID.fromString(svc));
        if (service == null) return null;
        return service.getCharacteristic(UUID.fromString(chr));
    }
    private JSONObject servicesJson(Session s) throws Exception {
        JSONObject services = new JSONObject();
        if (s.gatt != null) for (BluetoothGattService svc : s.gatt.getServices()) {
            JSONObject chars = new JSONObject();
            for (BluetoothGattCharacteristic c : svc.getCharacteristics()) {
                int p = c.getProperties();
                JSONObject props = new JSONObject();
                props.put("read", (p & BluetoothGattCharacteristic.PROPERTY_READ) != 0);
                props.put("write", (p & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0);
                props.put("writeWithoutResponse", (p & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0);
                props.put("notify", (p & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0);
                props.put("indicate", (p & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0);
                chars.put(c.getUuid().toString(), props);
            }
            services.put(svc.getUuid().toString(), chars);
        }
        JSONObject out = new JSONObject();
        out.put("services", services);
        return out;
    }

    private final Map<BluetoothGatt, Session> byGatt = new HashMap<BluetoothGatt, Session>();
    private Done connectDone;
    private Session connecting;
    private boolean mtuSettled;

    private void connect(final int id, final String deviceId) {
        final Session s = session(deviceId);
        if (s.device == null) { resolveErr(id, "NotFoundError", "Unknown device"); return; }
        enqueue(s, new JsOp(id) {
            void run(final Session sess) {
                if (sess.connected && sess.gatt != null) {
                    try { done.ok(servicesJson(sess)); } catch (Exception e) { done.fail("NetworkError", e.getMessage()); }
                    return;
                }
                connecting = sess; connectDone = done; mtuSettled = false;
                sess.discovering = false;
                try {
                    sess.gatt = sess.device.connectGatt(MainActivity.this, false, gattCb, BluetoothDevice.TRANSPORT_LE);
                    if (sess.gatt != null) byGatt.put(sess.gatt, sess);
                    else { connecting = null; connectDone = null; done.fail("NetworkError", "connectGatt failed"); }
                } catch (SecurityException e) {
                    connecting = null; connectDone = null;
                    done.fail("NotAllowedError", "Bluetooth permission denied");
                }
            }
        });
    }
    private void discover(Session s) {
        if (s.discovering || s.gatt == null) return;
        s.discovering = true;
        boolean started = false;
        try { started = s.gatt.discoverServices(); } catch (SecurityException ignored) {}
        if (!started && connectDone != null) {
            Done d = connectDone; connectDone = null; connecting = null;
            d.fail("NetworkError", "Service discovery failed to start");
        }
    }

    private final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(final BluetoothGatt g, int status, final int newState) {
            ui.post(new Runnable() { public void run() {
                Session s = byGatt.get(g);
                if (s == null) return;
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    s.connected = true;
                    mtuSettled = false;
                    boolean asked = false;
                    try { asked = g.requestMtu(517); } catch (Exception ignored) {}
                    if (!asked) { mtuSettled = true; discover(s); }
                    else ui.postDelayed(new Runnable() { public void run() {
                        if (!mtuSettled && s.connected) { mtuSettled = true; discover(s); }
                    }}, 2000);
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    boolean was = s.connected;
                    s.connected = false; s.discovering = false;
                    if (connecting == s && connectDone != null) {
                        Done d = connectDone; connectDone = null; connecting = null;
                        d.fail("NetworkError", "GATT disconnected during connect");
                    }
                    failCurrent(s, "NetworkError", "GATT disconnected");
                    try { g.close(); } catch (Exception ignored) {}
                    if (s.gatt == g) s.gatt = null;
                    byGatt.remove(g);
                    if (was || true) event("gattserverdisconnected", s.device.getAddress(), "", "", "");
                }
            }});
        }
        @Override public void onMtuChanged(final BluetoothGatt g, int mtu, int status) {
            ui.post(new Runnable() { public void run() {
                Session s = byGatt.get(g);
                if (s != null && !mtuSettled) { mtuSettled = true; discover(s); }
            }});
        }
        @Override public void onServicesDiscovered(final BluetoothGatt g, final int status) {
            ui.post(new Runnable() { public void run() {
                Session s = byGatt.get(g);
                if (s == null) return;
                s.discovering = false;
                if (connecting == s && connectDone != null) {
                    Done d = connectDone; connectDone = null; connecting = null;
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        try { d.ok(servicesJson(s)); } catch (Exception e) { d.fail("NetworkError", e.getMessage()); }
                    } else d.fail("NetworkError", "Service discovery failed (" + status + ")");
                }
            }});
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            byte[] v = c.getValue();
            Session s = byGatt.get(g);
            if (s == null) return;
            event("characteristicvaluechanged", s.device.getAddress(),
                  c.getService().getUuid().toString(), c.getUuid().toString(),
                  Base64.encodeToString(v != null ? v : new byte[0], Base64.NO_WRAP));
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            Session s = byGatt.get(g);
            if (s != null) completeCurrent(s, status, null);
        }
        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            Session s = byGatt.get(g);
            if (s == null) return;
            JSONObject o = new JSONObject();
            try { o.put("value", Base64.encodeToString(c.getValue() != null ? c.getValue() : new byte[0], Base64.NO_WRAP)); }
            catch (Exception ignored) {}
            completeCurrent(s, status, o);
        }
        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            Session s = byGatt.get(g);
            if (s != null) completeCurrent(s, status, null);
        }
    };
    private Done currentDone;
    private final Map<Session, Done> currentDones = new HashMap<Session, Done>();
    private void completeCurrent(final Session s, final int status, final JSONObject result) {
        ui.post(new Runnable() { public void run() {
            Done d = currentDones.remove(s);
            if (d == null) return;
            if (status == BluetoothGatt.GATT_SUCCESS) d.ok(result != null ? result : new JSONObject());
            else d.fail("NetworkError", "GATT operation failed (" + status + ")");
        }});
    }
    private void failCurrent(Session s, String name, String msg) {
        Done d = currentDones.remove(s);
        if (d != null) d.fail(name, msg);
    }
    private void registerCurrent(Session s, Done d) { currentDones.put(s, d); }

    private void setNotify(final int id, final JSONObject args, final boolean enable) {
        final Session s = session(args.optString("deviceId"));
        enqueue(s, new JsOp(id) {
            void run(Session sess) {
                BluetoothGattCharacteristic c = findChar(sess, args.optString("service"), args.optString("characteristic"));
                if (c == null) { done.fail("NotFoundError", "Characteristic not found"); return; }
                try {
                    if (!sess.gatt.setCharacteristicNotification(c, enable)) {
                        done.fail("NetworkError", "setCharacteristicNotification failed"); return;
                    }
                    BluetoothGattDescriptor d = c.getDescriptor(CCCD);
                    if (d == null) { done.ok(new JSONObject()); return; }
                    boolean indicate = (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                            && (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0;
                    d.setValue(!enable ? BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                            : indicate ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                                       : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    registerCurrent(sess, done);
                    if (!sess.gatt.writeDescriptor(d)) { currentDones.remove(sess); done.fail("NetworkError", "CCCD write failed to start"); }
                } catch (SecurityException e) { done.fail("NotAllowedError", "Bluetooth permission denied"); }
            }
        });
    }
    private void write(final int id, final JSONObject args) {
        final Session s = session(args.optString("deviceId"));
        enqueue(s, new JsOp(id) {
            void run(Session sess) {
                BluetoothGattCharacteristic c = findChar(sess, args.optString("service"), args.optString("characteristic"));
                if (c == null) { done.fail("NotFoundError", "Characteristic not found"); return; }
                byte[] value = Base64.decode(args.optString("value", ""), Base64.DEFAULT);
                boolean withResp = args.optBoolean("withResponse");
                c.setWriteType(withResp ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                                        : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
                c.setValue(value);
                try {
                    registerCurrent(sess, done);
                    if (!sess.gatt.writeCharacteristic(c)) {
                        currentDones.remove(sess);
                        done.fail("NetworkError", "writeCharacteristic failed to start");
                    }
                } catch (SecurityException e) { currentDones.remove(sess); done.fail("NotAllowedError", "Bluetooth permission denied"); }
            }
        });
    }
    private void read(final int id, final JSONObject args) {
        final Session s = session(args.optString("deviceId"));
        enqueue(s, new JsOp(id) {
            void run(Session sess) {
                BluetoothGattCharacteristic c = findChar(sess, args.optString("service"), args.optString("characteristic"));
                if (c == null) { done.fail("NotFoundError", "Characteristic not found"); return; }
                try {
                    registerCurrent(sess, done);
                    if (!sess.gatt.readCharacteristic(c)) {
                        currentDones.remove(sess);
                        done.fail("NetworkError", "readCharacteristic failed to start");
                    }
                } catch (SecurityException e) { currentDones.remove(sess); done.fail("NotAllowedError", "Bluetooth permission denied"); }
            }
        });
    }
}
