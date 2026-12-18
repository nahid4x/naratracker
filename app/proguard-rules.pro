# Strip all logging in release (no tokens / private data in logs)
-assumenosideeffects class android.util.Log { public static *** v(...); public static *** d(...); public static *** i(...); public static *** w(...); public static *** e(...); }
-keep class app.nara.tracker.BuildConfig { *; }
