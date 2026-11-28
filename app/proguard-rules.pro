# Rules of R8 for the release build. Libraries bring their own rules.

# Classes stay in their packages. Only androidx, kotlin and kotlinx are optimized here (see
# packageScope in build.gradle.kts), and moving classes out of them broke the app: the parts of a
# Kotlin multi-file class extend each other and are visible inside their package only, so a part
# moved to another package could not load (IllegalAccessError on the first start).
-dontrepackage
