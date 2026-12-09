# Keep AccessibilityService, Room entities, data prefs, update models, and backup models intact
-keep class com.rasid.balances.automation.** { *; }
-keep class com.rasid.balances.data.local.** { *; }
-keep class com.rasid.balances.data.prefs.** { *; }
-keep class com.rasid.balances.update.** { *; }
-keep class com.rasid.balances.util.BackupPayload { *; }
-keep class com.rasid.balances.util.RawTabularWorkbook { *; }
-keep class com.rasid.balances.util.RawTableSheet { *; }
-keep class com.rasid.balances.util.RawTableRow { *; }
-keepclassmembers class * {
    @androidx.room.Entity <fields>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn java.awt.**
-dontwarn javax.xml.**
-dontwarn org.w3c.**
-dontwarn org.xml.sax.**
