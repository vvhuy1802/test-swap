package com.atom.myswapapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Address
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.generated.Uint160
import org.web3j.abi.datatypes.generated.Uint24
import org.web3j.abi.datatypes.generated.Uint256
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.math.BigInteger
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor() : ViewModel() {
    fun uniswapTransfer() {
        viewModelScope.launch {
            try {
                val tokenIn = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
                val tokenOut = "0x6B175474E89094C44Da98b954EedeAC495271d0F"
                val quoterAddress = "0xb27308f9F90D607463bb33eA1BeBb41C27CE5AB6"
                val factoryAddress = "0x1F98431c8aD98523631AE4a59f267346ea31F984"
                val swapRouterAddress = "0xE592427A0AEce92De3Edee1F18E0157C05861564"
                val amountIn = BigInteger.valueOf(1000000)
                val deadline = (System.currentTimeMillis() / 1000) + (60 * 10)

                val isApproved = approveToken(
                    tokenIn = tokenIn,
                    amountIn = amountIn,
                    swapRouterAddress = swapRouterAddress,
                )
                LogUtil.w(">>>>>>>>>isApproved: $isApproved")

                val poolAddress = getPool(
                    tokenIn = tokenIn, tokenOut = tokenOut, factoryAddress = factoryAddress
                )
                LogUtil.w(">>>>>>>>>poolAddress: $poolAddress")

                val fee = getFee(
                    poolAddress = poolAddress,
                )
                LogUtil.w(">>>>>>>>>fee: $fee")

                val getQuoteExactInputSingle = getQuoteExactInputSingle(
                    tokenIn = tokenIn,
                    tokenOut = tokenOut,
                    fee = fee,
                    amountIn = amountIn,
                    sqrtPriceLimitX96 = 0,
                    quoterAddress = quoterAddress
                )
                LogUtil.w(">>>>>>>>>getQuoteExactInputSingle: $getQuoteExactInputSingle")

                val params = ExactInputSingleParams(
                    tokenIn = tokenIn,
                    tokenOut = tokenOut,
                    fee = fee,
                    recipient = "0x8EaDD70E0af62C1d872F28Be38d412120783a1b4",
                    deadline = deadline,
                    amountIn = amountIn,
                    amountOutMinimum = getQuoteExactInputSingle,
                    sqrtPriceLimitX96 = 0,
                )

                exactInputSingle(
                    swapRouterAddress = swapRouterAddress, params = params
                )
            } catch (e: Exception) {
                LogUtil.e("Error in uniswapTransfer: $e")
            }
        }
    }

    private suspend fun approveToken(
        tokenIn: String,
        amountIn: BigInteger,
        swapRouterAddress: String,
    ): Boolean {
        // erc20 abi
        val function = Function(
            "approve", listOf(
                Address(swapRouterAddress),
                Uint256(amountIn),
            ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result = callContractFunction(
            abiAddress = tokenIn, function = function
        )
        val isApproved = hexToBool(result.orEmpty())
        return isApproved
    }

    private suspend fun getPool(
        tokenIn: String,
        tokenOut: String,
        factoryAddress: String,
    ): String {
        // factory abi
        val function = Function(
            "getPool", listOf(
                Address(tokenIn), Address(tokenOut), Uint24(3000)
            ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result = callContractFunction(
            abiAddress = factoryAddress, function = function
        )
        val address = result.orEmpty().removePrefix("0x").takeLast(40)
        return "0x$address"
    }

    private suspend fun getFee(
        poolAddress: String,
    ): Long {
        // pool abi
        val function = Function(
            "fee", listOf(), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result = callContractFunction(
            abiAddress = poolAddress, function = function
        )
        return hexToDecimal(result.orEmpty()).toLong()
    }

    private suspend fun getQuoteExactInputSingle(
        tokenIn: String,
        tokenOut: String,
        fee: Long,
        amountIn: BigInteger,
        sqrtPriceLimitX96: Long,
        quoterAddress: String,
    ): BigInteger {
        // quoter abi
        val function = Function(
            "quoteExactInputSingle", listOf(
                Address(tokenIn),
                Address(tokenOut),
                Uint24(fee),
                Uint256(amountIn),
                Uint160(sqrtPriceLimitX96),
            ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result = callContractFunction(
            abiAddress = quoterAddress, function = function
        )
        return hexToDecimal(result.orEmpty())
    }

    private suspend fun exactInputSingle(
        swapRouterAddress: String,
        params: ExactInputSingleParams,
    ) {
        try {
            val function = Function(
                "exactInputSingle", listOf(
                    Address(params.tokenIn),
                    Address(params.tokenOut),
                    Uint24(params.fee),
                    Address(params.recipient),
                    Uint256(params.amountIn),
                    Uint256(params.amountOutMinimum),
                    Uint160(params.sqrtPriceLimitX96),
                ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
            )
            val result = callContractFunction(
                abiAddress = swapRouterAddress, function = function
            )
            LogUtil.d(">>>>>>>>>exactInputSingle: $result")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private suspend fun callContractFunction(
        abiAddress: String,
        function: Function,
    ): String? {
        val idToken =
            "eyJraWQiOiIreStUa0xYRVBFWjNLclduZE5JRENNUEhHNEg2dUNFZEcwRml0Q1FFUERNPSIsImFsZyI6IlJTMjU2In0.eyJjdXN0b206dXNlcl9zdXNwZW5kZWRfdW50aWwiOiIwIiwiYXRfaGFzaCI6ImlzS0x3S29mXzN1WHVEQUx4Mlh5MlEiLCJzdWIiOiIwMTQ5YWQzNi1iMDUxLTcwOTctMTUzZS1mNmY2MGM0ODdiMTIiLCJlbWFpbF92ZXJpZmllZCI6dHJ1ZSwiY3VzdG9tOndkX2Rpc2FibGVkX3VudGlsIjoiMCIsImlzcyI6Imh0dHBzOlwvXC9jb2duaXRvLWlkcC5hcC1zb3V0aGVhc3QtMy5hbWF6b25hd3MuY29tXC9hcC1zb3V0aGVhc3QtM18yR2FVNGFYN1AiLCJjb2duaXRvOnVzZXJuYW1lIjoiZmxvcV82MjAyNSIsInByZWZlcnJlZF91c2VybmFtZSI6Imh1eTEyMzQzIiwibm9uY2UiOiJVdGRBX19qZzRLWWIxUkhsNEhNd1BNV213V2stT0d0amE4WjJSdXRFaFB3d3RnQ0ZwTFc2N240WDEwTFBudTFKZDhORUVTYjJuWXJ2MHRiX3REYVI1WlhnTmw1LWZvNXR4TmxhTHZxTlQ1NFR1MDBmU3JZbkExNjVQZjF5QmRZQi1heFVmREI3MUNLQm1iT2RxTEZnNHJBZVNFaDAwSXFBZ3NOSHBUbHdiTTAiLCJwaWN0dXJlIjoiaHR0cHM6XC9cL2xoMy5nb29nbGV1c2VyY29udGVudC5jb21cL2FcL0FDZzhvY0pSZTBldXBCeGlQd3B4c1JNLVZkNlBKZUlDTHdCNXRTR3l0X3BRX2ZERFh0a0Zoa3ZFPXM5Ni1jIiwib3JpZ2luX2p0aSI6Ijg1YjFhMDUxLThiZjUtNDM4Zi05NmU3LTBkY2YwYTA4NjZhNyIsImF1ZCI6IjdtZXRjODc5ZGJhOHJva2JrYjF1cW9vZG9jIiwiaWRlbnRpdGllcyI6W3siZGF0ZUNyZWF0ZWQiOiIxNzQxMDU3Nzk3MTY0IiwidXNlcklkIjoiMTE0ODQ2NTc2OTI4NTg5NTY2NjUzIiwicHJvdmlkZXJOYW1lIjoiR29vZ2xlIiwicHJvdmlkZXJUeXBlIjoiR29vZ2xlIiwiaXNzdWVyIjpudWxsLCJwcmltYXJ5IjoiZmFsc2UifV0sInRva2VuX3VzZSI6ImlkIiwiYXV0aF90aW1lIjoxNzU1NTA5NTM1LCJjdXN0b206aGFzaGVkX3Bpbl9jb2RlIjoiYmNiMTVmODIxNDc5YjRkNTc3MmJkMGNhODY2YzAwYWQ1ZjkyNmUzNTgwNzIwNjU5Y2M4MGQzOWM5ZDA5ODAyYSIsImV4cCI6MTc1NTU5NTkzNSwiaWF0IjoxNzU1NTA5NTM1LCJqdGkiOiIyMGM3OTA2My1mYTRjLTRhMGItODYyZC1jNTIyYzVjY2VmYTYiLCJlbWFpbCI6InZ1aHV5NjQ3MUBnbWFpbC5jb20ifQ.c9qPvSRVorxpnN6KcC1mjzjcbKWvovpF7mWs1EUcgQshC8EPkMBKkoJzML6qVaEvPYq7Vlt5GHbkk6vp9ptblhsMDw7gkqv_5Um09jDuf6RE-p6I0DysAWFA2ClTcnVjbx9jUEWH4m7U3F8IlqjImEeupRR9A3XyRlSurNaCy3bURdwCWngtkkSvV64lPb7_bciSzz66SfVrfbHTbzaeDkHxSISD3ob4OfxFaaJ9pBd9670KbhkJWjmmWN9KCXM7S1ehvn9HYdhBq2IXTF8ZykhVrPF9tBAoQKgtlXsy2afMPKXbikH0RzeYovy_99Akq-4Q3U04x70oseRfUzBinw"
        val rpcUrl = "https://mq7qmj6i1g.execute-api.ap-southeast-3.amazonaws.com/dev/ankr-rpc/eth"
        val encodedFunction = FunctionEncoder.encode(function)
        val result = getUniswapDataByMethod(
            rpcUrl = rpcUrl, idToken = idToken, request = UniswapDataByMethodRequest(
                jsonrpc = "2.0", method = "eth_call", id = 1, params = listOf(
                    ParamsAbi(
                        to = abiAddress, data = encodedFunction
                    ), "latest"
                )
            )
        ).getOrNull()?.result
        return result
    }

    private fun hexToDecimal(hex: String): BigInteger {
        val cleanHex = hex.removePrefix("0x").removePrefix("0X")
        return BigInteger(cleanHex, 16)
    }

    private fun hexToBool(hex: String): Boolean {
        val cleanHex = hex.removePrefix("0x")
        val lastByte = cleanHex.takeLast(2)
        return lastByte != "00"
    }

    private suspend fun getUniswapDataByMethod(
        rpcUrl: String,
        idToken: String,
        request: UniswapDataByMethodRequest,
    ): Result<UniswapDataByMethodResponse?> {
        val gson = Gson()
        val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS).addInterceptor {
                LogUtil.d(it.request().curl())
                return@addInterceptor it.proceed(it.request())
            }.build()

        val retrofit = Retrofit.Builder().baseUrl("https://auth.flqdev.com/")
            .addConverterFactory(GsonConverterFactory.create(gson)).client(client).build()
        return executeApiCall {
            retrofit.create(Web3HeliusApiService::class.java).getUniswapDataByMethod(
                rpcUrl = rpcUrl, token = "Bearer $idToken", request = request
            )
        }
    }
}

data class ExactInputSingleParams(
    val tokenIn: String,
    val tokenOut: String,
    val fee: Long,
    val recipient: String,
    val deadline: Long,
    val amountIn: BigInteger,
    val amountOutMinimum: BigInteger,
    val sqrtPriceLimitX96: Long,
)