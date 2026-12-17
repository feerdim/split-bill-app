# Keep ML Kit bundled text recognition classes
-keep class com.google.mlkit.vision.text.** { *; }

# Keep Room entities & DAOs
-keep class com.splitgrab.app.data.local.** { *; }

# Keep domain models & enums deserialized by name via valueOf
-keep class com.splitgrab.app.domain.model.** { *; }
