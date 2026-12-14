# Keep accessibility + system services referenced from the manifest
-keep class app.thematic.system.** { *; }
-keep class app.thematic.overlay.** { *; }

# Names stay readable so a report copied from a phone says where the app was held up
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# QuietA11y switches Compose's screen picture off while only our own service is on
-keepclassmembers class androidx.compose.ui.platform.AndroidComposeView { *** composeAccessibilityDelegate; }
-keepclassmembers class androidx.compose.ui.platform.AndroidComposeViewAccessibilityDelegateCompat { java.util.List enabledServices; }
