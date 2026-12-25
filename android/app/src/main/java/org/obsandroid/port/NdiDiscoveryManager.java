// SPDX-License-Identifier: GPL-2.0-or-later
package org.obsandroid.port;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class NdiDiscoveryManager {
    private static final String TAG = "ObsNdiDiscovery";
    private static final String NDI_SERVICE_TYPE = "_ndi._tcp.";
    private static final String OMT_SERVICE_TYPE = "_omt._tcp.";
    private static final Map<String, String> sDiscovered = new ConcurrentHashMap<>();
    private static final Map<String, String> sDiscoveredOmt = new ConcurrentHashMap<>();
    private static NsdManager sNsdManager;
    private static NsdManager.DiscoveryListener sListener;
    private static NsdManager.DiscoveryListener sOmtListener;
    private static WifiManager.MulticastLock sMulticastLock;
    private static final long DISCOVERY_WINDOW_MS = 20_000L;
    private static final Handler sMain = new Handler(Looper.getMainLooper());
    private static final Runnable sAutoStop = NdiDiscoveryManager::stopDiscovery;
    private static Context sAppCtx;
    private static long sLastScanStartedMs = 0L;
    private static boolean sRunning = false;
    private static boolean sOmtRunning = false;

    public static synchronized void initContext(Context ctx) {
        if (ctx != null) sAppCtx = ctx.getApplicationContext();
    }

    public static synchronized void startDiscovery(Context ctx) {
        if (ctx != null) sAppCtx = ctx.getApplicationContext();
        Context app = sAppCtx;
        if (app == null) return;
        sLastScanStartedMs = SystemClock.uptimeMillis();
        sMain.removeCallbacks(sAutoStop);
        sMain.postDelayed(sAutoStop, DISCOVERY_WINDOW_MS);
        if (sRunning) return;
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                sMulticastLock = wm.createMulticastLock("obs-ndi-mdns");
                sMulticastLock.setReferenceCounted(false);
                sMulticastLock.acquire();
            }
            sNsdManager = (NsdManager) app.getSystemService(Context.NSD_SERVICE);
            if (sNsdManager == null) return;
            sListener = new NsdManager.DiscoveryListener() {
                @Override
                public void onDiscoveryStarted(String regType) {
                    Log.i(TAG, "mDNS NDI discovery started: " + regType);
                }

                @Override
                public void onServiceFound(NsdServiceInfo service) {
                    if (service == null || service.getServiceName() == null) return;
                    final String rawName = service.getServiceName();
                    sDiscovered.putIfAbsent(rawName, "");
                    try {
                        sNsdManager.resolveService(service, new NsdManager.ResolveListener() {
                            @Override
                            public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
                                Log.d(TAG, "mDNS resolve failed (" + errorCode + ") for " + rawName);
                            }

                            @Override
                            public void onServiceResolved(NsdServiceInfo resolved) {
                                InetAddress host = resolved.getHost();
                                int port = resolved.getPort();
                                String addr = (host != null && host.getHostAddress() != null)
                                    ? (host.getHostAddress() + ":" + port) : "";
                                String name = resolved.getServiceName() != null ? resolved.getServiceName() : rawName;
                                sDiscovered.put(name, addr);
                                Log.i(TAG, "mDNS NDI source resolved: " + name + " -> " + addr);
                            }
                        });
                    } catch (Throwable ignored) {}
                }

                @Override
                public void onServiceLost(NsdServiceInfo service) {
                    if (service != null && service.getServiceName() != null) {
                        sDiscovered.remove(service.getServiceName());
                    }
                }

                @Override
                public void onDiscoveryStopped(String serviceType) {}

                @Override
                public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                    Log.w(TAG, "mDNS start failed: " + errorCode);
                    sRunning = false;
                }

                @Override
                public void onStopDiscoveryFailed(String serviceType, int errorCode) {}
            };
            sNsdManager.discoverServices(NDI_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, sListener);
            sRunning = true;

            if (!sOmtRunning) {
                sOmtListener = new NsdManager.DiscoveryListener() {
                    @Override
                    public void onDiscoveryStarted(String regType) {
                        Log.i(TAG, "mDNS OMT discovery started: " + regType);
                    }

                    @Override
                    public void onServiceFound(NsdServiceInfo service) {
                        if (service == null || service.getServiceName() == null) return;
                        final String rawName = service.getServiceName();
                        sDiscoveredOmt.putIfAbsent(rawName, "");
                        try {
                            sNsdManager.resolveService(service, new NsdManager.ResolveListener() {
                                @Override
                                public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
                                    Log.d(TAG, "mDNS OMT resolve failed (" + errorCode + ") for " + rawName);
                                }

                                @Override
                                public void onServiceResolved(NsdServiceInfo resolved) {
                                    InetAddress host = resolved.getHost();
                                    int port = resolved.getPort();
                                    String addr = (host != null && host.getHostAddress() != null && port > 0)
                                        ? ("omt://" + host.getHostAddress() + ":" + port) : "";
                                    String name = resolved.getServiceName() != null ? resolved.getServiceName() : rawName;
                                    sDiscoveredOmt.put(name, addr);
                                    Log.i(TAG, "mDNS OMT source resolved: " + name + " -> " + addr);
                                }
                            });
                        } catch (Throwable ignored) {}
                    }

                    @Override
                    public void onServiceLost(NsdServiceInfo service) {
                        if (service != null && service.getServiceName() != null) {
                            sDiscoveredOmt.remove(service.getServiceName());
                        }
                    }

                    @Override
                    public void onDiscoveryStopped(String serviceType) {}

                    @Override
                    public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                        Log.w(TAG, "mDNS OMT start failed: " + errorCode);
                        sOmtRunning = false;
                    }

                    @Override
                    public void onStopDiscoveryFailed(String serviceType, int errorCode) {}
                };
                try {
                    sNsdManager.discoverServices(OMT_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, sOmtListener);
                    sOmtRunning = true;
                } catch (Throwable t) {
                    Log.w(TAG, "OMT mDNS discoverServices failed: " + t.getMessage());
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "startDiscovery failed", t);
        }
    }

    public static synchronized void stopDiscovery() {
        sMain.removeCallbacks(sAutoStop);
        try {
            if (sRunning && sNsdManager != null && sListener != null) {
                sNsdManager.stopServiceDiscovery(sListener);
            }
        } catch (Throwable ignored) {}
        try {
            if (sOmtRunning && sNsdManager != null && sOmtListener != null) {
                sNsdManager.stopServiceDiscovery(sOmtListener);
            }
        } catch (Throwable ignored) {}
        sRunning = false;
        sOmtRunning = false;
        sListener = null;
        sOmtListener = null;
        try {
            if (sMulticastLock != null && sMulticastLock.isHeld()) {
                sMulticastLock.release();
            }
        } catch (Throwable ignored) {}
        sMulticastLock = null;
    }

    private static void triggerOnDemandScanIfStale() {
        Context app = sAppCtx;
        if (app != null && !sRunning && (SystemClock.uptimeMillis() - sLastScanStartedMs) > DISCOVERY_WINDOW_MS) {
            startDiscovery(app);
        }
    }

    public static String listMdnsSources() {
        triggerOnDemandScanIfStale();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sDiscovered.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue() != null ? e.getValue() : "").append('\n');
        }
        return sb.toString();
    }

    public static String listOmtMdnsSources() {
        triggerOnDemandScanIfStale();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sDiscoveredOmt.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue() != null ? e.getValue() : "").append('\n');
        }
        return sb.toString();
    }

    public static File getInternalNdiLibFile(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "obs-studio/ndi");
        if (!dir.isDirectory()) dir.mkdirs();
        return new File(dir, "libndi.so");
    }

    public static void syncExternalDropInNdiLib(Context ctx) {
        try {
            File[] mediaDirs = ctx.getExternalMediaDirs();
            if (mediaDirs == null || mediaDirs.length == 0 || mediaDirs[0] == null) return;
            File ndiDir = new File(mediaDirs[0], "ndi");
            if (!ndiDir.isDirectory()) ndiDir.mkdirs();
            File[] candidates = new File[]{
                new File(ndiDir, "libndi.so"),
                new File(mediaDirs[0], "plugins/libndi.so")
            };
            for (File f : candidates) {
                if (f.isFile() && f.length() > 65536) {
                    File dst = getInternalNdiLibFile(ctx);
                    if (!dst.exists() || dst.length() != f.length()) {
                        String res = installNdiLibrary(ctx, f.getAbsolutePath());
                        Log.i(TAG, "Drop-in libndi.so sync -> " + res);
                    }
                    break;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "syncExternalDropInNdiLib failed", t);
        }
    }

    private static final int MAX_NDI_ZIP_ENTRIES = 512;
    private static final long MAX_NDI_LIB_BYTES = 64L * 1024L * 1024L;

    static String checkArm64Elf(byte[] data) {
        if (data == null || data.length < 64) return "File is too small to be libndi.so.";
        if (data[0] == 'M' && data[1] == 'Z') return "Es un binario de Windows (.dll), no libndi.so para Android ARM64.";
        if (data[0] != 0x7F || data[1] != 'E' || data[2] != 'L' || data[3] != 'F') return "The file is not a valid ELF (.so) binary.";
        if ((data[4] & 0xFF) != 2 || (data[5] & 0xFF) != 1) return "A 64-bit ELF (arm64-v8a) is required.";
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int type = bb.getShort(16) & 0xFFFF;
        if (type != 3) return "The ELF binary is not a shared library (ET_DYN).";
        int machine = bb.getShort(18) & 0xFFFF;
        if (machine != 183) return "Incompatible architecture (e_machine=" + machine + "); libndi.so for Android ARM64 (arm64-v8a) is required.";
        long phoff = bb.getLong(32);
        int phentsize = bb.getShort(54) & 0xFFFF;
        int phnum = bb.getShort(56) & 0xFFFF;
        if (phoff < 64 || phentsize < 56 || phnum <= 0 || phnum > 64) {
            return "Invalid ELF segment header.";
        }
        long phEnd = phoff + (long) phentsize * phnum;
        if (phEnd <= data.length) {
            for (int i = 0; i < phnum; i++) {
                int off = (int) (phoff + (long) i * phentsize);
                int pType = bb.getInt(off);
                int pFlags = bb.getInt(off + 4);
                // Reject PT_LOAD segments that are both writable and executable (W+X).
                if (pType == 1 && (pFlags & 0x3) == 0x3) {
                    return "The ELF binary contains prohibited W+X segments.";
                }
            }
        }
        return null;
    }

    private static boolean containsAsciiToken(File f, String token) throws IOException {
        byte[] needle = token.getBytes(StandardCharsets.US_ASCII);
        if (needle.length == 0) return false;
        byte[] buf = new byte[65536];
        int match = 0;
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            int r;
            while ((r = in.read(buf)) != -1) {
                for (int i = 0; i < r; i++) {
                    if (buf[i] == needle[match]) {
                        if (++match == needle.length) return true;
                    } else {
                        match = (buf[i] == needle[0]) ? 1 : 0;
                    }
                }
            }
        }
        return false;
    }

    private static String validateStagedNdiFile(File staged) throws IOException {
        if (staged.length() < 64 || staged.length() > MAX_NDI_LIB_BYTES) {
            return "libndi.so size is outside the allowed range (max. 64 MiB).";
        }
        byte[] head = new byte[(int) Math.min(staged.length(), 8192)];
        try (InputStream in = new FileInputStream(staged)) {
            int off = 0, r;
            while (off < head.length && (r = in.read(head, off, head.length - off)) > 0) off += r;
        }
        String elfErr = checkArm64Elf(head);
        if (elfErr != null) return elfErr;
        if (!containsAsciiToken(staged, "NDIlib_initialize")
                || !containsAsciiToken(staged, "NDIlib_find_create")) {
            return "The ELF binary does not export the required NDI runtime symbols (NDIlib_initialize).";
        }
        return null;
    }

    public static String installNdiLibrary(Context ctx, String sourcePath) {
        if (ctx == null || sourcePath == null || sourcePath.isEmpty()) {
            return "ERR\tFile path is empty.";
        }
        File src = new File(sourcePath);
        if (!src.isFile() || !src.canRead()) {
            return "ERR\tCannot read the file: " + sourcePath;
        }
        File dst = getInternalNdiLibFile(ctx);
        File tmp = new File(dst.getParentFile(), "libndi.so.tmp." + System.nanoTime());
        String lower = src.getName().toLowerCase(Locale.US);
        try {
            if (lower.endsWith(".zip") || lower.endsWith(".aar") || lower.endsWith(".apk")) {
                String matchEntry = null;
                try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(src)))) {
                    ZipEntry e;
                    int entries = 0;
                    while ((e = zis.getNextEntry()) != null) {
                        if (++entries > MAX_NDI_ZIP_ENTRIES) {
                            return "ERR\tArchive exceeds the entry limit (" + MAX_NDI_ZIP_ENTRIES + ").";
                        }
                        String n = e.getName().replace('\\', '/');
                        if (e.isDirectory() || n.contains("..") || !n.toLowerCase(Locale.US).endsWith("libndi.so")) continue;
                        ByteArrayOutputStream head = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int tot = 0, r;
                        while (tot < 8192 && (r = zis.read(buf, 0, Math.min(buf.length, 8192 - tot))) > 0) {
                            head.write(buf, 0, r);
                            tot += r;
                        }
                        if (checkArm64Elf(head.toByteArray()) == null) {
                            if (matchEntry == null || n.toLowerCase(Locale.US).contains("arm64")) {
                                matchEntry = n;
                            }
                        }
                    }
                }
                if (matchEntry == null) {
                    return "ERR\tThe package does not contain a valid libndi.so for Android ARM64 (arm64-v8a).";
                }
                try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(src)))) {
                    ZipEntry e;
                    byte[] buf = new byte[65536];
                    int entries = 0;
                    while ((e = zis.getNextEntry()) != null) {
                        if (++entries > MAX_NDI_ZIP_ENTRIES) {
                            return "ERR\tArchive exceeds the entry limit.";
                        }
                        if (e.getName().replace('\\', '/').equals(matchEntry)) {
                            long written = 0L;
                            try (FileOutputStream out = new FileOutputStream(tmp)) {
                                int r;
                                while ((r = zis.read(buf)) != -1) {
                                    written += r;
                                    if (written > MAX_NDI_LIB_BYTES) {
                                        return "ERR\tlibndi.so exceeds the 64 MiB limit.";
                                    }
                                    out.write(buf, 0, r);
                                }
                            }
                            break;
                        }
                    }
                }
            } else {
                if (src.length() > MAX_NDI_LIB_BYTES) {
                    return "ERR\tlibndi.so exceeds the 64 MiB limit.";
                }
                try (InputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    long written = 0L;
                    int r;
                    while ((r = in.read(buf)) != -1) {
                        written += r;
                        if (written > MAX_NDI_LIB_BYTES) {
                            return "ERR\tlibndi.so exceeds the 64 MiB limit.";
                        }
                        out.write(buf, 0, r);
                    }
                }
            }
            String valErr = validateStagedNdiFile(tmp);
            if (valErr != null) {
                tmp.delete();
                return "ERR\t" + valErr;
            }
            tmp.setReadable(false, false);
            tmp.setReadable(true, true);
            tmp.setExecutable(false, false);
            tmp.setExecutable(true, true);
            tmp.setWritable(false, false);
            if (!tmp.renameTo(dst)) {
                tmp.delete();
                return "ERR\tCould not atomically replace libndi.so.";
            }
            Log.i(TAG, "Installed libndi.so -> " + dst.getAbsolutePath() + " (" + dst.length() + " bytes)");
            return "OK\t" + dst.getAbsolutePath();
        } catch (Exception e) {
            tmp.delete();
            Log.e(TAG, "installNdiLibrary failed", e);
            return "ERR\tError instalando libndi.so: " + e.getMessage();
        }
    }

    private NdiDiscoveryManager() {}
}
