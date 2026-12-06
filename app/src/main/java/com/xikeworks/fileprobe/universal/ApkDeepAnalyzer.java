package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class ApkDeepAnalyzer {

    private static final String TAG = "ApkDeepAnalyzer";

    public static class ScanResult {
        public String appName = "Unknown";
        public String packageName = "Unknown";
        public String versionName = "Unknown";
        public long versionCode = 0;
        public long apkSize = 0;
        public int targetSdk = 0;
        public int minSdk = 0;
        public boolean isDebuggable = false;

        // 权限
        public List<String> allPermissions = new ArrayList<>();
        public List<String> dangerousPermissions = new ArrayList<>();
        public int normalPermissionCount = 0;

        // 组件
        public int activityCount = 0;
        public int serviceCount = 0;
        public int receiverCount = 0;
        public int providerCount = 0;
        public int totalComponents = 0;

        // 签名
        public String signatureMD5 = "Unknown";
        public String signatureSHA256 = "Unknown";
        public boolean isV1Signed = false;
        public boolean isV2Signed = false;
        public boolean isV3Signed = false;
    }

    public static ScanResult analyze(Context context, String apkPath) {
        if (context == null || apkPath == null) return null;
        File apkFile = new File(apkPath);
        if (!apkFile.exists()) return null;

        ScanResult result = new ScanResult();
        result.apkSize = apkFile.length();

        PackageManager pm = context.getPackageManager();
        int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES 
                  | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS 
                  | PackageManager.GET_PROVIDERS | PackageManager.GET_SIGNATURES;

        // 针对 Android 13+ 加上签名版本判断
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            flags |= PackageManager.GET_SIGNING_CERTIFICATES;
        }

        try {
            PackageInfo pInfo = pm.getPackageArchiveInfo(apkPath, flags);
            if (pInfo != null) {
                result.packageName = pInfo.packageName;
                result.versionName = pInfo.versionName;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    result.versionCode = pInfo.getLongVersionCode();
                } else {
                    result.versionCode = pInfo.versionCode;
                }

                ApplicationInfo appInfo = pInfo.applicationInfo;
                if (appInfo != null) {
                    appInfo.sourceDir = apkPath;
                    appInfo.publicSourceDir = apkPath;
                    result.appName = (String) pm.getApplicationLabel(appInfo);
                    result.targetSdk = appInfo.targetSdkVersion;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        result.minSdk = appInfo.minSdkVersion;
                    }
                    result.isDebuggable = (appInfo.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
                }

                // 1. 权限处理（区分危险和普通）
                if (pInfo.requestedPermissions != null) {
                    for (String perm : pInfo.requestedPermissions) {
                        result.allPermissions.add(perm);
                        if (isDangerousPermission(perm)) {
                            result.dangerousPermissions.add(perm);
                        } else {
                            result.normalPermissionCount++;
                        }
                    }
                }

                // 2. 组件处理
                if (pInfo.activities != null) result.activityCount = pInfo.activities.length;
                if (pInfo.services != null) result.serviceCount = pInfo.services.length;
                if (pInfo.receivers != null) result.receiverCount = pInfo.receivers.length;
                if (pInfo.providers != null) result.providerCount = pInfo.providers.length;
                result.totalComponents = result.activityCount + result.serviceCount + result.receiverCount + result.providerCount;

                // 3. 签名处理 (V1/V2/V3)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && pInfo.signingInfo != null) {
                    if (pInfo.signingInfo.hasMultipleSigners()) {
                        result.isV3Signed = true; // 多重签名通常伴随 V3
                    }
                    result.isV1Signed = pInfo.signingInfo.hasMultipleSigners() || pInfo.signingInfo.getApkContentsSigners().length > 0;
                    result.isV2Signed = pInfo.signingInfo.hasMultipleSigners() || pInfo.signingInfo.getSigningCertificateHistory().length > 0;
                    
                    Signature[] sigs = pInfo.signingInfo.getApkContentsSigners();
                    if (sigs != null && sigs.length > 0) {
                        result.signatureMD5 = getCertMD5(sigs[0].toByteArray());
                        result.signatureSHA256 = getCertSHA256(sigs[0].toByteArray());
                    }
                } else if (pInfo.signatures != null && pInfo.signatures.length > 0) {
                    // 老版本 API
                    result.isV1Signed = true;
                    result.signatureMD5 = getCertMD5(pInfo.signatures[0].toByteArray());
                    result.signatureSHA256 = getCertSHA256(pInfo.signatures[0].toByteArray());
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "APK Parse Failed: " + e.getMessage());
            return null;
        }
        return result;
    }

    // 简单粗暴的危险权限判定
    private static boolean isDangerousPermission(String perm) {
        if (perm == null) return false;
        String p = perm.toLowerCase();
        return p.contains("READ_SMS") || p.contains("SEND_SMS") || p.contains("RECEIVE_SMS")
            || p.contains("READ_CONTACTS") || p.contains("WRITE_CONTACTS")
            || p.contains("ACCESS_FINE_LOCATION") || p.contains("ACCESS_COARSE_LOCATION")
            || p.contains("READ_CALL_LOG") || p.contains("WRITE_CALL_LOG") || p.contains("CALL_PHONE")
            || p.contains("READ_EXTERNAL_STORAGE") || p.contains("WRITE_EXTERNAL_STORAGE")
            || p.contains("CAMERA") || p.contains("RECORD_AUDIO")
            || p.contains("READ_PHONE_STATE") || p.contains("BODY_SENSORS")
            || p.contains("READ_CALENDAR") || p.contains("WRITE_CALENDAR");
    }

    private static String getCertMD5(byte[] cert) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(cert);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02X:", b));
            return sb.toString().replaceAll(":$", "").toUpperCase();
        } catch (Exception e) { return "Error"; }
    }

    private static String getCertSHA256(byte[] cert) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(cert);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02X:", b));
            return sb.toString().replaceAll(":$", "").toUpperCase();
        } catch (Exception e) { return "Error"; }
    }
}