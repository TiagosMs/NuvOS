# ProGuard / R8 rules for NuvOS

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

-keep class com.decklauncher.data.UpdateInfo { *; }
