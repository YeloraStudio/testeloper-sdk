# Entry points referenced only from the merged manifest, and the public API (kept for wrappers that call it by reflection or JNI).
-keep class com.yelora.testeloper.sdk.TesteloperInitProvider { <init>(); }
-keep class com.yelora.testeloper.sdk.PairActivity { <init>(); }
-keep class com.yelora.testeloper.sdk.ReportActivity { <init>(); }
-keep class com.yelora.testeloper.sdk.Testeloper { public *; }
