package com.example.locationlib

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.example.locationlib.internal.LocationHelper

/**
 * LocationSDK - AAR 对外入口
 *
 * 用法（宿主）:
 *  val sdk = LocationSDK(context)
 *  sdk.setOnLocationChangedListener { address, lat, lon -> ... }
 *  sdk.start()           // 启动自动定位（前台时）
 *  sdk.stop()            // 停止定位
 *  sdk.refresh()         // 手动刷新（单次）
 *  sdk.showLocationOptions(activity)  // 弹出底部菜单（刷新/手动选点）
 *  // 如果宿主使用 startActivityForResult 方案:
 *  sdk.openPicker(activity) // 打开选点页面（需要宿主在 onActivityResult 转发）
 *  // 宿主在 onActivityResult 中必须调用:
 *  // sdk.onActivityResult(requestCode, resultCode, data)
 */
class LocationSDK(private val context: Context) {

    companion object {
        const val TAG = "LocationSDK"
        // 与 SelectLocationActivity 使用的 request code（宿主若需要可用）
        const val REQ_SELECT_LOCATION = 1001
    }

    private val helper = LocationHelper(context.applicationContext)

    /** 对外回调，address, lat, lon */
    fun setOnLocationChangedListener(listener: (String, Double, Double) -> Unit) {
        helper.setOnLocationListener(listener)
    }

    fun start() {
        Log.d(TAG, "start()")
        helper.startLocation()
    }

    fun stop() {
        Log.d(TAG, "stop()")
        helper.stopLocation()
    }

    /** 手动刷新一次并恢复自动刷新 */
    fun refresh() {
        Log.d(TAG, "refresh()")
        helper.refreshLocation()
    }

    /**
     * 打开选点 Activity（内部会 setManualLocation 并回调 listener）
     *
     * 注意：此方法使用 startActivityForResult，所以宿主 Activity 若覆盖 onActivityResult，
     * 需要将结果转发给 sdk.onActivityResult(...) —— 也可以直接让库内部处理（库也提供 onActivityResult 转发接口）
     */
    fun openPicker(activity: Activity) {
        helper.openPicker(activity)
    }

    /** 弹出 BottomSheet（刷新 / 手动选点） - 宿主只需传入 Activity */
    fun showLocationOptions(activity: Activity) {
        helper.showLocationOptions(activity)
    }

    /** 宿主在 onActivityResult 中应把结果转发到这里（如果使用 openPicker） */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_SELECT_LOCATION) {
            helper.handlePickerResult(resultCode, data)
        }
    }

    /** 释放资源（可选） */
    fun release() {
        helper.release()
    }
}
