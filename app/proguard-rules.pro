# Keep project-specific shrinking rules here when release minification is enabled.

# Gson serializes these fields by their Kotlin property names. Preserve field names while still
# allowing R8 to rename and optimize the containing classes.
-keepclassmembers class com.example.filemanageragent.data.remote.** {
    <fields>;
}
-keepclassmembers class com.example.filemanageragent.data.security.StoredSession {
    <fields>;
}
-keepclassmembers class com.example.filemanageragent.data.preferences.CustomFileCategory {
    <fields>;
}

# Generic response types and Retrofit annotations are required at runtime.
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Shizuku loads this UserService class from the installed APK in a shell process.
-keep class com.example.filemanageragent.data.shizuku.QqFileUserService { *; }
-keep class com.example.filemanageragent.data.shizuku.IQqFileService$Stub { *; }
