# kotlin-logging's optional coroutine MDC helpers reference this class. SMEDIT
# does not use those helpers and intentionally does not ship the SLF4J coroutine
# context artifact; keep release shrinking strict for every other reference.
-dontwarn kotlinx.coroutines.slf4j.MDCContext

# SMEDIT maps several runtime/project enums by name and Kotlin's generated
# valueOf methods delegate to java.lang.Enum reflection. ProGuard enum
# simplification removes that runtime identity unless these small declarations
# remain intact.
-keep enum com.supermetroid.editor.** { *; }

# SLF4J discovers this provider through META-INF/services rather than an
# ordinary code reference.
-keep class org.slf4j.simple.SimpleServiceProvider { *; }
