package com.tvmatjip.android.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * "내 주변" 정렬(v0.9.0)에 쓰는 대략적 위치 조회.
 *
 * - ACCESS_COARSE_LOCATION(대략적 위치)만 쓰고, 정확한 위치(FINE)는 요청하지 않는다.
 * - 사용자가 "내 주변" 버튼을 눌렀을 때만 호출된다.
 * - 받은 위치는 거리 계산에만 쓰고 저장하거나 서버로 보내지 않는다.
 */
object NearbyLocation {

    private const val TIMEOUT_MS = 8_000L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /** 최근에 알려진 위치 중 가장 최신 값. 없으면 null. */
    private fun lastKnown(context: Context): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null
        return PROVIDERS
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /**
     * 현재 대략적 위치를 한 번 조회한다. 권한이 없거나 위치를 얻지 못하면 null.
     * 최근 위치가 있으면 바로 쓰고, 없으면 한 번만 현재 위치를 요청한다(최대 8초 대기).
     */
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Location? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null
        lastKnown(context)?.let { return@withContext it }

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null
        val provider = PROVIDERS.firstOrNull { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        } ?: return@withContext null

        withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val executor = Executors.newSingleThreadExecutor()
                val signal = CancellationSignal()
                cont.invokeOnCancellation {
                    runCatching { signal.cancel() }
                    executor.shutdown()
                }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        manager,
                        provider,
                        signal,
                        executor
                    ) { location ->
                        executor.shutdown()
                        if (cont.isActive) cont.resume(location)
                    }
                } catch (e: SecurityException) {
                    executor.shutdown()
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private val PROVIDERS = listOf(
        LocationManager.NETWORK_PROVIDER,
        LocationManager.GPS_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
}
