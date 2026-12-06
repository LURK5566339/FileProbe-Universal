package com.xikeworks.fileprobe.universal;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;

public class HashUtil {

    public static String md5(File file) {
        return hash(file, "MD5");
    }

    public static String sha256(File file) {
        return hash(file, "SHA-256");
    }

    private static String hash(File file, String algo) {
        if (file == null || !file.exists()) return null;
        try (InputStream is = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance(algo);
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) {
                digest.update(buf, 0, len);
            }
            byte[] out = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }
}