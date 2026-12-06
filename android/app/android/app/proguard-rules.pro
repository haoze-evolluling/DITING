-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

-keep class com.haoze.diting.engine.** { *; }

-keep class androidx.startup.** { *; }
-keep class * implements androidx.startup.Initializer { *; }
-keep class androidx.work.WorkManagerInitializer { *; }

-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.haoze.diting.automation.ScheduleWork { *; }

-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

-renamesourcefileattribute SourceFile
