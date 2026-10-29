package android.content.pm;

public class PackageManager {
    public static class NameNotFoundException extends Exception {
        public NameNotFoundException() { super(); }
    }

    public PackageInfo getPackageInfo(String packageName, int flags) throws NameNotFoundException {
        PackageInfo info = new PackageInfo();
        info.versionName = System.getProperty("duelist.test.version", "headless");
        info.versionCode = Integer.getInteger("duelist.test.versionCode", 0);
        return info;
    }
}
