package com.yuzlyn.mdeditor.data.source

import android.content.Context
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal fun interface Transform {
    suspend fun evaluate(
        script: String,
        result: String,
        base: String,
        keyword: String,
        page: Int,
    ): String
}

/** A new isolate for each transformation. No WebView bridge, filesystem, cookies or host calls. */
internal class SourceScripts(context: Context) : Transform {
    private val app = context.applicationContext

    override suspend fun evaluate(
        script: String,
        result: String,
        base: String,
        keyword: String,
        page: Int,
    ): String {
        if (result.length > 512 * 1024 || script.length > 16 * 1024) fail(Problem.LIMIT)
        return lock.withLock {
            try {
                runInterruptible(Dispatchers.IO) {
                    if (!JavaScriptSandbox.isSupported()) fail(Problem.SCRIPT)
                    val sandbox =
                        shared
                            ?: JavaScriptSandbox.createConnectedInstanceAsync(app)
                                .get(5, TimeUnit.SECONDS)
                                .also { shared = it }
                    if (
                        !sandbox.isFeatureSupported(
                            JavaScriptSandbox.JS_FEATURE_ISOLATE_TERMINATION
                        )
                    )
                        fail(Problem.SCRIPT)
                    val limits = IsolateStartupParameters()
                    if (
                        sandbox.isFeatureSupported(
                            JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE
                        )
                    ) {
                        limits.setMaxHeapSizeBytes(16L * MB)
                    } else fail(Problem.SCRIPT)
                    if (
                        sandbox.isFeatureSupported(
                            JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT
                        )
                    ) {
                        limits.setMaxEvaluationReturnSizeBytes(MB)
                    } else fail(Problem.SCRIPT)
                    val init =
                        "var key=${JSONObject.quote(keyword)},page=$page,baseUrl=${JSONObject.quote(base)},result=${JSONObject.quote(result)};"
                    sandbox.createIsolate(limits).use { isolate ->
                        isolate
                            .evaluateJavaScriptAsync(
                                init + "String(eval(${JSONObject.quote(script)}))"
                            )
                            .get(1500, TimeUnit.MILLISECONDS)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                shared?.close()
                shared = null
                fail(Problem.SCRIPT)
            }
        }
    }

    private companion object {
        val lock = Mutex()
        // AndroidX allows one sandbox per process. Only the application context is bound.
        @android.annotation.SuppressLint("StaticFieldLeak") var shared: JavaScriptSandbox? = null
    }
}
