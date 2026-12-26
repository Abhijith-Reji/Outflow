# Project-specific R8 / ProGuard rules for Outflow.
# Verify sqlcipher-android, kotlinx.serialization, Room, Hilt, and FastExcel
# thoroughly in Phase 0 (SET-02) minified API 26 smoke test.

-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
