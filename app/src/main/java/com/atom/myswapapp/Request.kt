package com.atom.myswapapp

import okhttp3.Request

fun Request.curl(): String {
    val url = this.url
    val headers = this.headers

    val headerStringBuilder = StringBuilder()
    for (i in 0 until headers.size) {
        headerStringBuilder.append(" --header \'${headers.name(i)}: ${headers.value(i)}\' \\\n")
    }

    // data
    val requestBody = this.body
    val data = if (requestBody != null) {
        val buffer = okio.Buffer()
        requestBody.writeTo(buffer)
        "--data \'${buffer.readUtf8()}\'"
    } else {
        ""
    }

    return "curl --location \'$url\' \\ \n$headerStringBuilder$data"
}