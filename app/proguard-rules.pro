# R8 release rules for GasLK.
# Libraries in use (OkHttp, kotlinx.serialization, Room, Hilt, WorkManager, Compose) ship their
# own consumer rules; only project-specific additions live here.

# Readable crash stack traces (line numbers) without exposing original file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# jsoup references optional dependencies (re2j) that are not on the classpath.
-dontwarn org.jsoup.**

# Domain/network models are not reflection-serialized except @Serializable DTOs, whose
# serializers are generated at compile time and kept by kotlinx.serialization consumer rules.
