package com.atom.myswapapp

import android.util.Log

object LogUtil {
    private var isLogEnabled = true

    fun setLogEnable(enableLog: Boolean) {
        isLogEnabled = enableLog
    }

    private fun getTag(): String {
        val stackTrace = Throwable().stackTrace
        if (stackTrace.size > 2) {
            val element = stackTrace[2]
            return "${element.fileName}:${element.lineNumber}"
        }
        return LogUtil::class.java.simpleName
    }

    fun i(i: String?) {
        if (isLogEnabled) {
            Log.i(getTag(), i ?: "")
        }
    }

    fun w(w: String?) {
        if (isLogEnabled) {
            Log.w(getTag(), w ?: "")
        }
    }

    fun e(e: String?) {
        if (isLogEnabled) {
            Log.e(getTag(), e ?: "")
        }
    }

    fun d(d: String?) {
        if (isLogEnabled) {
            Log.d(getTag(), d ?: "")
        }
    }

    fun v(v: String?) {
        if (isLogEnabled) {
            Log.v(getTag(), v ?: "")
        }
    }

    fun printSeparator(level: Int, text: String) {
        val msg =
            ">>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>> $text <<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<"
        when (level) {
            Log.VERBOSE -> {
                v("  ")
                v(msg)
            }

            Log.INFO -> {
                i("  ")
                i(msg)
            }

            Log.WARN -> {
                w("  ")
                w(msg)
            }

            Log.DEBUG -> {
                d("  ")
                d(msg)
            }

            Log.ERROR -> {
                e("  ")
                e(msg)
            }
        }
    }
}