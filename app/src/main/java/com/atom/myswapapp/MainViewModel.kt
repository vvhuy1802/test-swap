package com.atom.myswapapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Address
import org.web3j.abi.datatypes.DynamicStruct
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.generated.Uint160
import org.web3j.abi.datatypes.generated.Uint24
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.abi.datatypes.generated.Uint48
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.TransactionEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.protocol.http.HttpService
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.math.BigDecimal
import java.math.BigInteger
import java.util.concurrent.TimeUnit
import javax.inject.Inject

const val rpcUrl = "https://mq7qmj6i1g.execute-api.ap-southeast-3.amazonaws.com/dev/ankr-rpc/eth"

@HiltViewModel
class MainViewModel @Inject constructor() : ViewModel() {

    private fun getWeb3j(): Web3j {
        val okHttpClient = OkHttpClient.Builder().addInterceptor {
            val request = it.request()
            val newRequest = request.newBuilder().addHeader("Accept-Encoding", "identity").build()
            it.proceed(newRequest)
        }.build()
        return Web3j.build(HttpService(rpcUrl, okHttpClient))
    }

    fun uniswapTransfer() {
        viewModelScope.launch {
            try {
                val tokenIn = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
                val tokenOut = "0x6B175474E89094C44Da98b954EedeAC495271d0F"
                val quoterAddress = "0xb27308f9F90D607463bb33eA1BeBb41C27CE5AB6"
                val factoryAddress = "0x1F98431c8aD98523631AE4a59f267346ea31F984"
                val swapRouterAddress = "0xE592427A0AEce92De3Edee1F18E0157C05861564"
                val permit2Address = "0x000000000022D473030F116dDEE9F6B43aC78BA3"
                val universalRouterAddress = "0xEf1c6E67703c7BD7107eed8303Fbe6EC2554BF6B"
                val amountIn = "0.0001"
                val deadline = (System.currentTimeMillis() / 1000) + (60 * 60 * 24 * 7) // 7 days

                val (isApproved, decimals) = approveToken(
                    tokenIn = tokenIn,
                    amountIn = amountIn,
                    deadline = deadline,
                    permit2Address = permit2Address,
                    universalRouterAddress = universalRouterAddress,
                )

                if (isApproved) LogUtil.w("Approved")
                else {
                    LogUtil.e("Not Approved")
                    return@launch
                }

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
                    amountIn = parseUnits(amountIn, decimals),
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
                    amountIn = parseUnits(amountIn, decimals),
                    amountOutMinimum = getQuoteExactInputSingle, // this amount out not including slippage
                    sqrtPriceLimitX96 = 0,
                )

                val encodedTx = exactInputSingle(
                    swapRouterAddress = swapRouterAddress,
                    params = params,
                    slippage = 0.5, // 0.5%
                )
                LogUtil.w(">>>>>>>>>encodedTx: $encodedTx")
            } catch (e: Exception) {
                LogUtil.e("Error in uniswapTransfer: $e")
            }
        }
    }

    private suspend fun approveToken(
        tokenIn: String,
        amountIn: String,
        permit2Address: String,
        universalRouterAddress: String,
        deadline: Long,
    ): ApproveResult {
        val decimals = getDecimals(tokenIn)
        LogUtil.w(">>>>>>>>>decimals: $decimals")

        val maxAmount = parseUnits(amountIn, decimals)

        // approve for token contract (erc20 abi)
        val approveTokenFunction = Function(
            "approve", listOf(
                Address(permit2Address),
                Uint256(maxAmount),
            ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result = callContractFunction(
            abiAddress = tokenIn, function = approveTokenFunction
        )
        val isTokenApproved = hexToBool(result.orEmpty())
        LogUtil.w(">>>>>>>>>isTokenApproved: $isTokenApproved")

        // approve for permit2 contract (permit2 abi)
        val approvePermit2Function = Function(
            "approve", listOf(
                Address(tokenIn),
                Address(universalRouterAddress),
                Uint256(maxAmount),
                Uint48(deadline),
            ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val result2 = callContractFunction(
            abiAddress = permit2Address, function = approvePermit2Function
        )
        val isPermitApproved = hexToBool(result2.orEmpty())
        LogUtil.w(">>>>>>>>>isPermitApproved: $isPermitApproved")

        return ApproveResult(isApproved = isTokenApproved && isPermitApproved, decimals = decimals)
    }

    private suspend fun getDecimals(token: String): Int {
        val decimalsFunction = Function(
            "decimals", listOf(), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
        )
        val hexDecimals = callContractFunction(
            abiAddress = token, function = decimalsFunction
        )
        val decimals = hexToDecimal(hexDecimals.orEmpty()).toInt()
        LogUtil.w(">>>>>>>>>decimals: $decimals")
        return decimals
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
        slippage: Double,
    ): ByteArray? {
        try {
            val slippageAmount = BigInteger(((100 - slippage) / 100).toString())
            val amountOutMin = params.amountOutMinimum.multiply(slippageAmount) // apply slippage
            val function = Function(
                "exactInputSingle", listOf(
                    DynamicStruct(
                        Address(params.tokenIn),
                        Address(params.tokenOut),
                        Uint24(params.fee),
                        Address(params.recipient),
                        Uint256(params.amountIn),
                        Uint256(amountOutMin),
                        Uint160(params.sqrtPriceLimitX96)
                    )
                ), listOf<TypeReference<*>>(object : TypeReference<Uint256>() {})
            )
            val encodedFunction = FunctionEncoder.encode(function)

            val nonce = getNonce(address = params.tokenIn)
            LogUtil.w(">>>>>>>>>nonce: $nonce")

            val gasPrice = getGasPrice()
            LogUtil.w(">>>>>>>>>gasPrice: $gasPrice")

            val gasLimit = estimateGasLimit(
                fromAddress = params.tokenIn,
                toAddress = params.tokenOut,
                valueInWei = params.amountIn,
                gasPrice = gasPrice,
            )
            LogUtil.w(">>>>>>>>>gasLimit: $gasLimit")

            val rawTx = RawTransaction.createTransaction(
                nonce, gasPrice, gasLimit, swapRouterAddress, BigInteger.ZERO, encodedFunction
            )
            val encodedTx = TransactionEncoder.encode(rawTx)
            return encodedTx
        } catch (e: Exception) {
            LogUtil.e("Error in exactInputSingle: $e")
            return null
        }
    }

    private suspend fun getNonce(address: String): BigInteger = withContext(Dispatchers.IO) {
        val web3j = getWeb3j()
        val result = web3j.ethGetTransactionCount(
            address, DefaultBlockParameterName.PENDING
        ).send()

        if (result.hasError()) {
            LogUtil.e("Error getting nonce: ${result.error.message}")
            return@withContext BigInteger.ZERO
        }

        return@withContext result.transactionCount
    }

    private suspend fun getGasPrice(): BigInteger = withContext(Dispatchers.IO) {
        val web3j = getWeb3j()
        val result = web3j.ethGasPrice().send()

        if (result.hasError()) {
            LogUtil.e("Error getting gas price: ${result.error.message}")
            return@withContext BigInteger.ZERO
        }

        return@withContext result.gasPrice
    }

    private suspend fun estimateGasLimit(
        fromAddress: String,
        toAddress: String,
        valueInWei: BigInteger,
        gasPrice: BigInteger,
    ): BigInteger = withContext(Dispatchers.IO) {
        try {
            val web3j = getWeb3j()

            val transaction = Transaction.createEtherTransaction(
                fromAddress, null, gasPrice, null, toAddress, valueInWei
            )

            val result = web3j.ethEstimateGas(transaction).send()

            if (result.hasError()) {
                LogUtil.e("Error getting gas limit: ${result.error.message}")
                return@withContext BigInteger.ZERO
            }

            return@withContext result.amountUsed
        } catch (e: Exception) {
            LogUtil.e("Error getting gas limit: ${e.message}")
            return@withContext BigInteger.ZERO
        }
    }

    private suspend fun callContractFunction(
        abiAddress: String,
        function: Function,
    ): String? {
        val idToken =
//            "eyJraWQiOiIreStUa0xYRVBFWjNLclduZE5JRENNUEhHNEg2dUNFZEcwRml0Q1FFUERNPSIsImFsZyI6IlJTMjU2In0.eyJjdXN0b206dXNlcl9zdXNwZW5kZWRfdW50aWwiOiIwIiwiYXRfaGFzaCI6ImlzS0x3S29mXzN1WHVEQUx4Mlh5MlEiLCJzdWIiOiIwMTQ5YWQzNi1iMDUxLTcwOTctMTUzZS1mNmY2MGM0ODdiMTIiLCJlbWFpbF92ZXJpZmllZCI6dHJ1ZSwiY3VzdG9tOndkX2Rpc2FibGVkX3VudGlsIjoiMCIsImlzcyI6Imh0dHBzOlwvXC9jb2duaXRvLWlkcC5hcC1zb3V0aGVhc3QtMy5hbWF6b25hd3MuY29tXC9hcC1zb3V0aGVhc3QtM18yR2FVNGFYN1AiLCJjb2duaXRvOnVzZXJuYW1lIjoiZmxvcV82MjAyNSIsInByZWZlcnJlZF91c2VybmFtZSI6Imh1eTEyMzQzIiwibm9uY2UiOiJVdGRBX19qZzRLWWIxUkhsNEhNd1BNV213V2stT0d0amE4WjJSdXRFaFB3d3RnQ0ZwTFc2N240WDEwTFBudTFKZDhORUVTYjJuWXJ2MHRiX3REYVI1WlhnTmw1LWZvNXR4TmxhTHZxTlQ1NFR1MDBmU3JZbkExNjVQZjF5QmRZQi1heFVmREI3MUNLQm1iT2RxTEZnNHJBZVNFaDAwSXFBZ3NOSHBUbHdiTTAiLCJwaWN0dXJlIjoiaHR0cHM6XC9cL2xoMy5nb29nbGV1c2VyY29udGVudC5jb21cL2FcL0FDZzhvY0pSZTBldXBCeGlQd3B4c1JNLVZkNlBKZUlDTHdCNXRTR3l0X3BRX2ZERFh0a0Zoa3ZFPXM5Ni1jIiwib3JpZ2luX2p0aSI6Ijg1YjFhMDUxLThiZjUtNDM4Zi05NmU3LTBkY2YwYTA4NjZhNyIsImF1ZCI6IjdtZXRjODc5ZGJhOHJva2JrYjF1cW9vZG9jIiwiaWRlbnRpdGllcyI6W3siZGF0ZUNyZWF0ZWQiOiIxNzQxMDU3Nzk3MTY0IiwidXNlcklkIjoiMTE0ODQ2NTc2OTI4NTg5NTY2NjUzIiwicHJvdmlkZXJOYW1lIjoiR29vZ2xlIiwicHJvdmlkZXJUeXBlIjoiR29vZ2xlIiwiaXNzdWVyIjpudWxsLCJwcmltYXJ5IjoiZmFsc2UifV0sInRva2VuX3VzZSI6ImlkIiwiYXV0aF90aW1lIjoxNzU1NTA5NTM1LCJjdXN0b206aGFzaGVkX3Bpbl9jb2RlIjoiYmNiMTVmODIxNDc5YjRkNTc3MmJkMGNhODY2YzAwYWQ1ZjkyNmUzNTgwNzIwNjU5Y2M4MGQzOWM5ZDA5ODAyYSIsImV4cCI6MTc1NTU5NTkzNSwiaWF0IjoxNzU1NTA5NTM1LCJqdGkiOiIyMGM3OTA2My1mYTRjLTRhMGItODYyZC1jNTIyYzVjY2VmYTYiLCJlbWFpbCI6InZ1aHV5NjQ3MUBnbWFpbC5jb20ifQ.c9qPvSRVorxpnN6KcC1mjzjcbKWvovpF7mWs1EUcgQshC8EPkMBKkoJzML6qVaEvPYq7Vlt5GHbkk6vp9ptblhsMDw7gkqv_5Um09jDuf6RE-p6I0DysAWFA2ClTcnVjbx9jUEWH4m7U3F8IlqjImEeupRR9A3XyRlSurNaCy3bURdwCWngtkkSvV64lPb7_bciSzz66SfVrfbHTbzaeDkHxSISD3ob4OfxFaaJ9pBd9670KbhkJWjmmWN9KCXM7S1ehvn9HYdhBq2IXTF8ZykhVrPF9tBAoQKgtlXsy2afMPKXbikH0RzeYovy_99Akq-4Q3U04x70oseRfUzBinw"
            "eyJraWQiOiIreStUa0xYRVBFWjNLclduZE5JRENNUEhHNEg2dUNFZEcwRml0Q1FFUERNPSIsImFsZyI6IlJTMjU2In0.eyJzdWIiOiJjMTc5Y2QyNi00MDExLTcwZWEtN2QxMS1lMzE5ZDdlOTZjZWEiLCJjb2duaXRvOmdyb3VwcyI6WyJuZWVkX2t5YyJdLCJlbWFpbF92ZXJpZmllZCI6dHJ1ZSwiaXNzIjoiaHR0cHM6XC9cL2NvZ25pdG8taWRwLmFwLXNvdXRoZWFzdC0zLmFtYXpvbmF3cy5jb21cL2FwLXNvdXRoZWFzdC0zXzJHYVU0YVg3UCIsImNvZ25pdG86dXNlcm5hbWUiOiIyMjU2YjBhOC1hZmE4LTQxOTItOGY5YS0xNzczYjNlZjVjNTgiLCJwcmVmZXJyZWRfdXNlcm5hbWUiOiJmbG9xODQwNjY1MDIiLCJvcmlnaW5fanRpIjoiY2RiNmUzYTUtYzJjZS00ODljLTgxNDQtYjQwNTMyZDkxZGI1IiwiYXVkIjoiN21ldGM4NzlkYmE4cm9rYmtiMXVxb29kb2MiLCJldmVudF9pZCI6IjcyZmFlNjFmLTJlNzItNGNlNS04YjE2LTgzMTYyNGRlMGUwOSIsInRva2VuX3VzZSI6ImlkIiwiYXV0aF90aW1lIjoxNzU1NDg3ODU2LCJjdXN0b206aGFzaGVkX3Bpbl9jb2RlIjoieCIsImV4cCI6MTc1NTY2NDc3MywiaWF0IjoxNzU1NTc4MzczLCJqdGkiOiJmZjNmYWVlOC1mMjE3LTRiMTAtOGNhNi02NWMxYmUwOWQxMTIiLCJlbWFpbCI6ImVseXNpYXdvb29AZ21haWwuY29tIn0.fwE12nehqp-mtm0lz4irAWTcA2kafRSTwF3H6SU18suvTmLovHhqf1-2FvrRSGsPeCotz3OaDPKErayBXr4b1qA5NZ7cnWBHjlo5vrp_9UQcZIsdDQ92D6RjLe2rQOAGzdMxkKRsk8PyqVSEAMeLXK9rwVdap_mFJFnRcoEQIvlMg3Ig9rLgE3HMh6IrkngZ-WBAGLdWP50IscW_s_5dnDb_BElPymhL7a1kiDtlqGmadmXkbFwFLdgD9yI_UOatJpK1cYEalEYPnL1E4iB47m9JH8Qdd3LBIzcWDBIrAQWYSHfJAuD4BrWK954SDKw6vWa0a3vUyao04WNB0LC2iw"
        val encodedFunction = FunctionEncoder.encode(function)
        val result = getUniswapDataByMethod(
            idToken = idToken, request = UniswapDataByMethodRequest(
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

    private fun parseUnits(value: String, decimals: Int): BigInteger {
        val bdValue = BigDecimal(value)
        val multiplier = BigDecimal.TEN.pow(decimals)
        return bdValue.multiply(multiplier).toBigInteger()
    }

    private suspend fun getUniswapDataByMethod(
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

data class ApproveResult(
    val isApproved: Boolean,
    val decimals: Int,
)