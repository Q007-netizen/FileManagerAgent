# Keep project-specific shrinking rules here when release minification is enabled.

# Shizuku loads this UserService class from the installed APK in a shell process.
-keep class com.example.filemanageragent.data.shizuku.QqFileUserService { *; }
-keep class com.example.filemanageragent.data.shizuku.IQqFileService$Stub { *; }
