package com.atom.myswapapp

import com.google.gson.JsonParser

suspend fun <T> executeApiCall(apiCall: suspend () -> retrofit2.Response<T>): Result<T> {
    return try {
        val response = apiCall()
        if (response.isSuccessful) {
            response.body()?.let { Result.success(it) }
                ?: Result.failure(Exception("Empty response body"))
        } else {
            val errorBody = response.errorBody()?.string()
            val errorMessage = try {
                val jsonObj = JsonParser.parseString(errorBody).asJsonObject
                jsonObj["message"]?.asString ?: "Unknown error"
            } catch (e: Exception) {
                "Unknown error"
            }
            Result.failure(Exception("Error: ${response.code()} - $errorMessage"))
        }
    } catch (e: Exception) {
        LogUtil.d("$e")
        Result.failure(e)
    }
}