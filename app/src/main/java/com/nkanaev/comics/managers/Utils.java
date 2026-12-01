package com.nkanaev.comics.managers;

import android.app.ActivityManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Environment;
import android.util.DisplayMetrics;

import java.io.Closeable;
import java.io.IOException;
import java.security.MessageDigest;
import java.io.File;

import static android.content.Context.ACTIVITY_SERVICE;
import static android.content.pm.ApplicationInfo.FLAG_LARGE_HEAP;
import static android.os.Build.VERSION.SDK_INT;
import static android.os.Build.VERSION_CODES.HONEYCOMB;


public final class Utils {
    public static int getScreenDpWidth(Context context) {
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        return Math.round(displayMetrics.widthPixels / displayMetrics.density);
    }

    public static boolean isIceCreamSandwitchOrLater() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH;
    }

    public static boolean isHoneycombOrLater() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB;
    }

    public static boolean isHoneycombMR1orLater() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1;
    }

    public static boolean isKitKatOrLater() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT;
    }

    public static boolean isLollipopOrLater() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP;
    }

    public static int getHeapSize(Context context) {
        ActivityManager am = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        boolean isLargeHeap = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_LARGE_HEAP) != 0;
        int memoryClass = am.getMemoryClass();
        if (isLargeHeap && Utils.isHoneycombOrLater()) {
            memoryClass = am.getLargeMemoryClass();
        }
        return 1024 * memoryClass;
    }

    public static int calculateBitmapSize(Bitmap bitmap) {
        int sizeInBytes;
        if (Utils.isHoneycombMR1orLater()) {
            sizeInBytes = bitmap.getByteCount();
        }
        else {
            sizeInBytes = bitmap.getRowBytes() * bitmap.getHeight();
        }
        return sizeInBytes / 1024;
    }

    public static boolean isImage(String filename) {
        return filename.toLowerCase().matches(".*\\.(jpg|jpeg|bmp|gif|png|webp)$");
    }

    public static boolean isZip(String filename) {
        return filename.toLowerCase().matches(".*\\.(zip|cbz)$");
    }

    public static boolean isRar(String filename) {
        return filename.toLowerCase().matches(".*\\.(rar|cbr)$");
    }

    public static boolean isArchive(String filename) {
        return isZip(filename) || isRar(filename);
    }

    public static int getDeviceWidth(Context context) {
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        return Math.round(displayMetrics.widthPixels / displayMetrics.density);
    }

    public static int getDeviceHeight(Context context) {
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        return Math.round(displayMetrics.heightPixels / displayMetrics.density);
    }

    public static String MD5(String string) {
        try {
            byte[] strBytes = string.getBytes();
            MessageDigest messageDigest = MessageDigest.getInstance("MD5");
            byte[] digest = messageDigest.digest(strBytes);
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < digest.length; ++i) {
                sb.append(Integer.toHexString((digest[i] & 0xFF) | 0x100).substring(1,3));
            }
            return sb.toString();
        }
        catch (java.security.NoSuchAlgorithmException e) {
            return string.replace("/", ".");
        }
    }

    public static int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        // Raw height and width of image
        int height = options.outHeight;
        int width = options.outWidth;
        int inSampleSize = 1;

        if (height > reqHeight || width > reqWidth) {

            final int halfHeight = height / 2;
            final int halfWidth = width / 2;

            // Calculate the largest inSampleSize value that is a power of 2 and keeps both
            // height and width larger than the requested height and width.
            while ((halfHeight / inSampleSize) > reqHeight
                    && (halfWidth / inSampleSize) > reqWidth) {
                inSampleSize *= 2;
            }
        }

        return inSampleSize;
    }

    public static int calculateMemorySize(Context context, int percentage) {
        ActivityManager activityManager = (ActivityManager)context.getSystemService(ACTIVITY_SERVICE);
        int memoryClass = activityManager.getLargeMemoryClass();
        return 1024 * 1024 * memoryClass / percentage;
    }

    public static File getCacheFile(Context context, String identifier) {
        return new File(context.getExternalCacheDir(), Utils.MD5(identifier));
    }

    public static java.util.List<File> getStorageRoots(Context context) {
        java.util.List<File> roots = new java.util.ArrayList<>();
        java.util.Set<String> canonicalPaths = new java.util.HashSet<>();

        addUniqueRoot(roots, canonicalPaths, Environment.getExternalStorageDirectory());

        File[] externalFilesDirs = android.support.v4.content.ContextCompat.getExternalFilesDirs(context, null);
        if (externalFilesDirs != null) {
            for (File dir : externalFilesDirs) {
                if (dir != null) {
                    String path = dir.getAbsolutePath();
                    int androidDataIndex = path.indexOf("/Android/data/");
                    if (androidDataIndex != -1) {
                        addUniqueRoot(roots, canonicalPaths, new File(path.substring(0, androidDataIndex)));
                    }
                }
            }
        }

        String[] envVars = {"SECONDARY_STORAGE", "EXTERNAL_SDCARD_STORAGE", "EMMC_STORAGE"};
        for (String env : envVars) {
            String value = System.getenv(env);
            if (value != null && !value.isEmpty()) {
                for (String path : value.split(":")) {
                    addUniqueRoot(roots, canonicalPaths, new File(path.trim()));
                }
            }
        }

        java.io.BufferedReader reader = null;
        try {
            reader = new java.io.BufferedReader(new java.io.FileReader("/proc/mounts"));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("vfat") || line.contains("exfat") || line.contains("fuse") || line.contains("sdcardfs")) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 2) {
                        String mountPoint = parts[1];
                        if ((mountPoint.startsWith("/storage/") || mountPoint.startsWith("/mnt/"))
                                && !mountPoint.contains("/obb")
                                && !mountPoint.contains("/asec")
                                && !mountPoint.contains("/secure")
                                && !mountPoint.contains("/emulated/legacy")) {
                            addUniqueRoot(roots, canonicalPaths, new File(mountPoint));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (IOException ignored) {}
            }
        }

        String[] legacyPaths = {
                "/storage/extSdCard", "/mnt/extSdCard", "/storage/sdcard1",
                "/mnt/sdcard2", "/mnt/sdcard/external_sd", "/storage/external_SD",
                "/storage/MicroSD", "/mnt/media_rw"
        };
        for (String path : legacyPaths) {
            addUniqueRoot(roots, canonicalPaths, new File(path));
        }

        return roots;
    }

    private static void addUniqueRoot(java.util.List<File> roots, java.util.Set<String> canonicalPaths, File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory() || !dir.canRead()) {
            return;
        }
        File[] contents = dir.listFiles();
        if (contents == null || contents.length == 0) {
            return;
        }
        try {
            File canonical = dir.getCanonicalFile();
            String canonicalPath = canonical.getAbsolutePath();
            if (!canonicalPaths.contains(canonicalPath)) {
                canonicalPaths.add(canonicalPath);
                roots.add(canonical);
            }
        } catch (IOException e) {
            String absPath = dir.getAbsolutePath();
            if (!canonicalPaths.contains(absPath)) {
                canonicalPaths.add(absPath);
                roots.add(dir);
            }
        }
    }
}
