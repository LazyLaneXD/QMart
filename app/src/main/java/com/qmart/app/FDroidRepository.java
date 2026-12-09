package com.qmart.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.JsonReader;
import android.util.JsonToken;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;

final class FDroidRepository {
    private static final String REPO = "https://f-droid.org/repo/";
    private static final long MAX_APK_SIZE = 512L * 1024 * 1024;

    static final class App {
        String packageName, name, summary = "";
        List<String> categories = new ArrayList<>();
        Version version;
    }

    static final class Version {
        String apkName, hash, hashType;
        long versionCode;
        int minSdk, maxSdk;
        List<String> nativeCode = new ArrayList<>();
    }

    static List<App> load() throws IOException {
        return loadIndex(open(REPO + "index-v1.jar"));
    }

    static List<App> loadIndex(InputStream input) throws IOException {
        Map<String, App> apps = new HashMap<>();
        Map<String, Version> versions = new HashMap<>();
        try (JarInputStream jar = new JarInputStream(new BufferedInputStream(input))) {
            JarEntry entry;
            boolean found = false;
            while ((entry = jar.getNextJarEntry()) != null) {
                if (!entry.getName().equals("index-v1.json")) continue;
                found = true;
                JsonReader reader = new JsonReader(new InputStreamReader(jar, StandardCharsets.UTF_8));
                reader.beginObject();
                while (reader.hasNext()) {
                    switch (reader.nextName()) {
                        case "apps": readApps(reader, apps); break;
                        case "packages": readPackages(reader, versions); break;
                        default: reader.skipValue();
                    }
                }
                reader.endObject();
                // Consume the entire entry so the JAR signature is checked.
                while (jar.read() != -1) { }
                break;
            }
            if (!found) throw new IOException("F-Droid index is missing");
        }
        List<App> result = new ArrayList<>();
        for (App app : apps.values()) {
            app.version = versions.get(app.packageName);
            if (app.version != null) result.add(app);
        }
        Collections.sort(result, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return result;
    }

    private static void readApps(JsonReader reader, Map<String, App> apps) throws IOException {
        reader.beginArray();
        while (reader.hasNext()) {
            App app = new App();
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (reader.peek() == JsonToken.NULL) { reader.nextNull(); continue; }
                switch (field) {
                    case "packageName": app.packageName = reader.nextString(); break;
                    case "name": app.name = reader.nextString(); break;
                    case "summary": app.summary = reader.nextString(); break;
                    case "categories": app.categories = readStrings(reader); break;
                    default: reader.skipValue();
                }
            }
            reader.endObject();
            if (app.packageName != null && app.packageName.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
                    && app.name != null && !app.name.trim().isEmpty()) apps.put(app.packageName, app);
        }
        reader.endArray();
    }

    private static void readPackages(JsonReader reader, Map<String, Version> versions) throws IOException {
        reader.beginObject();
        while (reader.hasNext()) {
            String packageName = reader.nextName();
            Version best = null;
            reader.beginArray();
            while (reader.hasNext()) {
                Version version = new Version();
                reader.beginObject();
                while (reader.hasNext()) {
                    String field = reader.nextName();
                    if (reader.peek() == JsonToken.NULL) { reader.nextNull(); continue; }
                    switch (field) {
                        case "apkName": version.apkName = reader.nextString(); break;
                        case "hash": version.hash = reader.nextString(); break;
                        case "hashType": version.hashType = reader.nextString(); break;
                        case "versionCode": version.versionCode = reader.nextLong(); break;
                        case "minSdkVersion": version.minSdk = reader.nextInt(); break;
                        case "maxSdkVersion": version.maxSdk = reader.nextInt(); break;
                        case "nativecode": version.nativeCode = readStrings(reader); break;
                        default: reader.skipValue();
                    }
                }
                reader.endObject();
                if (compatible(version) && (best == null || version.versionCode > best.versionCode)) best = version;
            }
            reader.endArray();
            if (best != null) versions.put(packageName, best);
        }
        reader.endObject();
    }

    private static List<String> readStrings(JsonReader reader) throws IOException {
        List<String> values = new ArrayList<>();
        reader.beginArray();
        while (reader.hasNext()) values.add(reader.nextString());
        reader.endArray();
        return values;
    }

    private static boolean compatible(Version v) {
        return compatible(v, Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS);
    }

    static boolean compatible(Version v, int sdk, String[] supportedAbis) {
        if (v.apkName == null || !v.apkName.matches("[A-Za-z0-9._+\\-]+\\.apk") || v.apkName.contains("..")
                || v.hash == null || !v.hash.matches("(?i)[a-f0-9]{64}") || !"sha256".equalsIgnoreCase(v.hashType)
                || v.minSdk > sdk || (v.maxSdk > 0 && v.maxSdk < sdk)) return false;
        if (v.nativeCode.isEmpty()) return true;
        for (String abi : supportedAbis) if (v.nativeCode.contains(abi)) return true;
        return false;
    }

    static File download(Context context, App app) throws Exception {
        File directory = new File(context.getFilesDir(), "apks");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create APK directory");
        File temp = File.createTempFile("download-", ".apk", directory);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = open(REPO + app.version.apkName);
                 FileOutputStream output = new FileOutputStream(temp)) {
                byte[] buffer = new byte[32768];
                long total = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_APK_SIZE) throw new IOException("APK is too large");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                }
            }
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            if (!hash.toString().equalsIgnoreCase(app.version.hash)) throw new IOException("APK hash mismatch");
            PackageInfo info = context.getPackageManager().getPackageArchiveInfo(temp.getAbsolutePath(), 0);
            if (info == null || !app.packageName.equals(info.packageName)) throw new IOException("APK package mismatch");
            File apk = new File(directory, app.packageName + "-" + hash + ".apk");
            if (apk.exists() && !apk.delete()) throw new IOException("Cannot replace APK");
            if (!temp.renameTo(apk)) throw new IOException("Cannot save APK");
            return apk;
        } finally {
            if (temp.exists() && !temp.delete()) temp.deleteOnExit();
        }
    }

    private static InputStream open(String address) throws IOException {
        URL url = new URL(address);
        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IOException("HTTPS required");
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) throw new IOException("Missing redirect location");
                url = new URL(url, location);
            } else if (status == HttpURLConnection.HTTP_OK) {
                return connection.getInputStream();
            } else {
                connection.disconnect();
                throw new IOException("HTTP " + status);
            }
        }
        throw new IOException("Too many redirects");
    }
}
