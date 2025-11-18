package com.example.locationlib.internal

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener
import com.amap.api.maps.model.LatLng
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeQuery
import com.amap.api.services.geocoder.RegeocodeResult
import com.example.locationlib.LocationSDK
import com.example.locationlib.ui.SelectLocationActivity
import java.lang.ref.WeakReference

/**
 * LocationHelper (内部) - 封装定位 / 逆地理 / 前后台控制 / 去重逻辑
 *
 * 对外仅通过 LocationSDK 调用。
 *
 * 注意：
 * - 库不申请运行时权限，宿主需先申请权限后再调用 start()
 * - SelectLocationActivity 返回后会调用 setManualLocation 并回调 listener
 */
internal class LocationHelper(private val appContext: Context) : Application.ActivityLifecycleCallbacks {

    private var locationClient: AMapLocationClient? = null
    private var geocodeSearch: GeocodeSearch = GeocodeSearch(appContext)
    private var listener: ((String, Double, Double) -> Unit)? = null

    var lastLatLng: LatLng? = null
        private set

    private var lastAddress: String? = null
    private var isAutoRefreshEnabled = true
    private var isInForeground = true
    private var currentActivityRef: WeakReference<Activity>? = null

    private val locationInterval = 60_000L // 1 minute

    init {
        (appContext as? Application)?.registerActivityLifecycleCallbacks(this)
    }

    fun setOnLocationListener(cb: (String, Double, Double) -> Unit) {
        this.listener = cb
    }

    fun startLocation() {
        // 开启自动定位（前后台会控制是否实际 start）
        AMapLocationClient.updatePrivacyShow(appContext, true, true)
        AMapLocationClient.updatePrivacyAgree(appContext, true)

        if (locationClient == null) {
            locationClient = AMapLocationClient(appContext)
        }

        val option = AMapLocationClientOption().apply {
            locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
            isOnceLocation = false
            interval = locationInterval
            isNeedAddress = false
        }
        locationClient?.setLocationOption(option)
        locationClient?.setLocationListener(locationListener)
        if (isInForeground) {
            locationClient?.startLocation()
        }
    }

    private val locationListener = AMapLocationListener { loc ->
        if (loc != null && loc.errorCode == 0) {
            val lat = loc.latitude
            val lon = loc.longitude
            // 去重：当位置差异非常小时仍然可以继续（这里不基于 meters，基于地址去重）
            lastLatLng = LatLng(lat, lon)
            if (isAutoRefreshEnabled && isInForeground) {
                reverseGeocode(lat, lon)
            }
        } else {
            Log.e(LocationSDK.TAG, "定位失败: ${loc?.errorInfo}")
        }
    }

    private fun reverseGeocode(lat: Double, lon: Double) {
        val query = RegeocodeQuery(LatLonPoint(lat, lon), 50f, GeocodeSearch.AMAP)
        geocodeSearch.setOnGeocodeSearchListener(object : GeocodeSearch.OnGeocodeSearchListener {
            override fun onRegeocodeSearched(result: RegeocodeResult?, rCode: Int) {
                if (rCode == 1000 && result != null) {
                    val address = result.regeocodeAddress?.formatAddress ?: "$lat, $lon"
                    // simple dedupe: only callback when address changed
                    if (lastAddress != address) {
                        lastAddress = address
                        listener?.invoke(address, lat, lon)
                    }
                } else {
                    // fallback to lat,lon
                    listener?.invoke("$lat, $lon", lat, lon)
                }
            }

            override fun onGeocodeSearched(p0: com.amap.api.services.geocoder.GeocodeResult?, p1: Int) {}
        })
        geocodeSearch.getFromLocationAsyn(query)
    }

    fun stopLocation() {
        try {
            locationClient?.stopLocation()
            locationClient?.onDestroy()
        } catch (e: Exception) {
            Log.w(LocationSDK.TAG, "stopLocation error: ${e.message}")
        } finally {
            locationClient = null
        }
    }

    /** 手动刷新：单次定位并恢复自动刷新 */
    fun refreshLocation() {
        isAutoRefreshEnabled = true
        startSingleLocation()
    }

    private fun startSingleLocation() {
        val singleClient = AMapLocationClient(appContext)
        val option = AMapLocationClientOption().apply {
            locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
            isOnceLocation = true
            isNeedAddress = false
        }
        singleClient.setLocationOption(option)
        singleClient.setLocationListener { loc ->
            if (loc != null && loc.errorCode == 0) {
                val lat = loc.latitude
                val lon = loc.longitude
                lastLatLng = LatLng(lat, lon)
                // 逆地理并回调（不去重）
                val query = RegeocodeQuery(LatLonPoint(lat, lon), 50f, GeocodeSearch.AMAP)
                geocodeSearch.setOnGeocodeSearchListener(object : GeocodeSearch.OnGeocodeSearchListener {
                    override fun onRegeocodeSearched(result: RegeocodeResult?, rCode: Int) {
                        if (rCode == 1000 && result != null) {
                            val address = result.regeocodeAddress?.formatAddress ?: "$lat, $lon"
                            lastAddress = address
                            listener?.invoke(address, lat, lon)
                        } else {
                            listener?.invoke("$lat, $lon", lat, lon)
                        }
                    }
                    override fun onGeocodeSearched(p0: com.amap.api.services.geocoder.GeocodeResult?, p1: Int) {}
                })
                geocodeSearch.getFromLocationAsyn(query)
            } else {
                Log.e(LocationSDK.TAG, "singleLocation fail: ${loc?.errorInfo}")
            }
            try {
                singleClient.stopLocation()
                singleClient.onDestroy()
            } catch (_: Exception) {}
        }
        singleClient.startLocation()
    }

    /**
     * 打开选点 Activity（库内部提供 UI）
     * 需要 Activity（宿主）传入
     */
    fun openPicker(activity: Activity) {
        val i = Intent(activity, SelectLocationActivity::class.java)
        activity.startActivityForResult(i, LocationSDK.REQ_SELECT_LOCATION)
    }

    /** 显示库内的 BottomSheet（包含 刷新 / 手动选点） */
    fun showLocationOptions(activity: Activity) {
        LocationBottomSheet.show(activity, object : LocationBottomSheet.Callback {
            override fun onRefresh() {
                refreshLocation()
            }
            override fun onManualPick() {
                openPicker(activity)
            }
        })
    }

    /**
     * 宿主在 onActivityResult 中转发 select activity 的结果到这里
     * （如果宿主使用 openPicker）
     */
    fun handlePickerResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            val lat = data.getDoubleExtra("lat", 0.0)
            val lon = data.getDoubleExtra("lng", 0.0)
            // 手动选点后禁用自动刷新并回调
            isAutoRefreshEnabled = false
            stopLocation()
            // reverse geocode immediately and callback (reuse single flow)
            val query = RegeocodeQuery(LatLonPoint(lat, lon), 50f, GeocodeSearch.AMAP)
            geocodeSearch.setOnGeocodeSearchListener(object : GeocodeSearch.OnGeocodeSearchListener {
                override fun onRegeocodeSearched(result: RegeocodeResult?, rCode: Int) {
                    val address = if (rCode == 1000 && result != null) {
                        result.regeocodeAddress?.formatAddress ?: "$lat, $lon"
                    } else {
                        "$lat, $lon"
                    }
                    lastLatLng = LatLng(lat, lon)
                    lastAddress = address
                    listener?.invoke(address, lat, lon)
                }
                override fun onGeocodeSearched(p0: com.amap.api.services.geocoder.GeocodeResult?, p1: Int) {}
            })
            geocodeSearch.getFromLocationAsyn(query)
        }
    }

    /** 前后台检测: 当应用退后台暂停定位；回前台则恢复（仅当 isAutoRefreshEnabled 为 true） */
    override fun onActivityResumed(activity: Activity) {
        currentActivityRef = WeakReference(activity)
        isInForeground = true
        if (isAutoRefreshEnabled) {
            startLocation()
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (activity == currentActivityRef?.get()) {
            isInForeground = false
            stopLocation()
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}

    fun release() {
        stopLocation()
        try {
            (appContext as? Application)?.unregisterActivityLifecycleCallbacks(this)
        } catch (_: Exception) {}
    }
}
