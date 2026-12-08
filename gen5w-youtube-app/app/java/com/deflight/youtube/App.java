package com.deflight.youtube;

import java.io.File;

/**
 * The app's Application. On the head unit Android's "external storage" is the USB stick, and the
 * web engine asks for external storage at every start: everything the app keeps stays on the head
 * unit instead.
 */
public class App extends androidx.multidex.MultiDexApplication {
    static File internal(File base, String type) {
        File f = new File(base, type == null ? "external" : "external/" + type);
        f.mkdirs();
        return f;
    }
    /*
     * The web engine keeps its profile (sign-ins, cookies, site data) under the app's files folder.
     * NEMESIS updates delete that folder, so when /data/nemesis/youtube is there (made by the package's
     * setup script) the files folder is /data/nemesis/youtube/engine instead, and sign-ins stay through
     * updates.
     */
    static final File KEEP = new File("/data/nemesis/youtube/engine");

    @Override public File getFilesDir() {
        File parent = KEEP.getParentFile();
        if (parent.isDirectory() && parent.canWrite() && (KEEP.isDirectory() || KEEP.mkdirs()) && KEEP.canWrite()) return KEEP;
        return super.getFilesDir();
    }

    @Override public File getExternalFilesDir(String type) { return internal(getFilesDir(), type); }
    @Override public File[] getExternalFilesDirs(String type) { return new File[]{getExternalFilesDir(type)}; }
    @Override public File getExternalCacheDir() { return internal(getCacheDir(), null); }
    @Override public File[] getExternalCacheDirs() { return new File[]{getExternalCacheDir()}; }
}
