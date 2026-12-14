# رموز محتاجة تفضل: Room بيولّد كلاس بيعتمد على أسماء الأعمدة، وWorkManager بيرفع بالاسم.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class *
-keepclassmembers class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class eg.masaad.app.work.** { *; }
# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
