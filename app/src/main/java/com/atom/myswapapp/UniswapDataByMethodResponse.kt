package com.atom.myswapapp


import com.google.gson.annotations.SerializedName

data class UniswapDataByMethodResponse(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("jsonrpc")
    val jsonrpc: String = "",
    @SerializedName("result")
    val result: String = ""
)