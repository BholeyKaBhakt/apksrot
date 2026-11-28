# gplayapi ships its own consumer rules (protobuf-lite fields) and kotlinx-serialization
# ships rules for every @Serializable class, so nothing else is needed for them here.

# OkHttp's optional TLS providers are not on the classpath.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
