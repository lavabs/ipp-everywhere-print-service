# Native code looks these up by name (JNI FindClass/GetMethodID/GetFieldID).
-keep class com.android.bips.jni.* {
    *;
}
-keep class com.android.bips.ipp.Backend {
    *;
}
-keep class com.android.bips.ipp.CertificateValidator {
    public static int validate(java.lang.String, int, byte[][]);
}

# Release builds log nothing but errors: debug, info and warning calls (which may carry printer
# addresses or file names) are removed.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}
