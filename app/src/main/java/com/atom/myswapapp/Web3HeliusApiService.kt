package com.atom.myswapapp

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

interface Web3HeliusApiService {
    @POST("")
    suspend fun getUniswapDataByMethod(
        @Url rpcUrl: String,
        @Header("Authorization") token: String,
        @Body request: UniswapDataByMethodRequest,
    ): Response<UniswapDataByMethodResponse>
}