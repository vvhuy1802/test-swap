package com.atom.myswapapp


import com.google.gson.annotations.SerializedName

data class UniswapDataByMethodRequest(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("jsonrpc")
    val jsonrpc: String = "",
    @SerializedName("method")
    val method: String = "",
    @SerializedName("params")
    val params: List<Any> = listOf()
)

data class ParamsAbi(
    @SerializedName("to")
    val to: String = "",
    @SerializedName("data")
    val data: String = ""
)
