package com.example.locationlib.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.LatLng
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeQuery
import com.amap.api.services.geocoder.RegeocodeResult
import com.amap.api.services.help.Inputtips
import com.amap.api.services.help.InputtipsQuery
import com.amap.api.services.help.Tip
import com.example.locationlib.R
import com.example.locationlib.internal.TipAdapter

class SelectLocationActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var aMap: AMap
    private var selectedLatLng: LatLng? = null

    private lateinit var centerMarker: ImageView
    private lateinit var searchEditText: EditText
    private lateinit var searchRecyclerView: RecyclerView
    private lateinit var searchAdapter: com.example.locationlib.internal.TipAdapter
    private var tipsList: MutableList<Tip> = mutableListOf()

    private lateinit var tvAddress: TextView
    private var currentLatLng: LatLng = LatLng(39.909187, 116.397451)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // receive initial lat/lng (optional)
        val intentLat = intent.getDoubleExtra("current_lat", Double.NaN)
        val intentLng = intent.getDoubleExtra("current_lng", Double.NaN)
        if (!intentLat.isNaN() && !intentLng.isNaN()) {
            currentLatLng = LatLng(intentLat, intentLng)
        }

        mapView = MapView(this)
        setContentView(mapView)
        mapView.onCreate(savedInstanceState)
        aMap = mapView.map
        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, 15f))

        aMap.uiSettings.apply {
            isZoomControlsEnabled = false
            isZoomGesturesEnabled = true
            isScrollGesturesEnabled = true
            isRotateGesturesEnabled = true
            isTiltGesturesEnabled = true
        }

        centerMarker = ImageView(this).apply {
            setImageResource(R.drawable.ic_map_pin)
        }
        val markerParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER }
        addContentView(centerMarker, markerParams)

        tvAddress = TextView(this).apply {
            setBackgroundColor(Color.parseColor("#CCFFFFFF"))
            setPadding(16, 8, 16, 8)
            text = "加载中..."
        }
        val addrParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = 50
        }
        addContentView(tvAddress, addrParams)

        // search bar
        searchEditText = EditText(this).apply {
            hint = "搜索地点"
            setSingleLine(true)
            background = null
            setBackgroundColor(0xCCFFFFFF.toInt())
            setPadding(20, 20, 20, 20)
        }
        val editParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 120; leftMargin = 16; rightMargin = 16 }
        addContentView(searchEditText, editParams)

        // results list
        searchRecyclerView = RecyclerView(this).apply { visibility = View.GONE }
        searchAdapter = com.example.locationlib.internal.TipAdapter(tipsList) { tip ->
            selectedLatLng = LatLng(tip.point.latitude, tip.point.longitude)
            aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(selectedLatLng, 15f))
            updateCenterAddress(selectedLatLng!!)
        }
        searchRecyclerView.layoutManager = LinearLayoutManager(this)
        searchRecyclerView.adapter = searchAdapter
        val recyclerParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            500
        ).apply { topMargin = 180 }
        addContentView(searchRecyclerView, recyclerParams)

        searchEditText.setOnEditorActionListener { _, _, _ ->
            val keyword = searchEditText.text.toString()
            if (keyword.isNotEmpty()) searchTips(keyword)
            true
        }

        val confirmButton = Button(this).apply { text = "确定" }
        val confirmParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = 50
        }
        addContentView(confirmButton, confirmParams)

        confirmButton.setOnClickListener {
            selectedLatLng?.let { latLng ->
                val data = Intent().apply {
                    putExtra("lat", latLng.latitude)
                    putExtra("lng", latLng.longitude)
                }
                setResult(Activity.RESULT_OK, data)
                finish()
            } ?: run { Toast.makeText(this, "请先选择位置", Toast.LENGTH_SHORT).show() }
        }

        aMap.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: com.amap.api.maps.model.CameraPosition?) {}
            override fun onCameraChangeFinish(position: com.amap.api.maps.model.CameraPosition?) {
                position?.target?.let { latLng ->
                    selectedLatLng = latLng
                    updateCenterAddress(latLng)
                }
            }
        })

        updateCenterAddress(currentLatLng)
    }

    private fun updateCenterAddress(latLng: LatLng) {
        val geocoder = GeocodeSearch(this)
        val query = RegeocodeQuery(LatLonPoint(latLng.latitude, latLng.longitude), 50f, GeocodeSearch.AMAP)
        geocoder.setOnGeocodeSearchListener(object : GeocodeSearch.OnGeocodeSearchListener {
            override fun onRegeocodeSearched(result: RegeocodeResult?, rCode: Int) {
                val name = if (rCode == 1000 && result != null) {
                    result.regeocodeAddress.formatAddress
                } else {
                    "未知地点"
                }
                tvAddress.text = name
            }
            override fun onGeocodeSearched(result: com.amap.api.services.geocoder.GeocodeResult?, rCode: Int) {}
        })
        geocoder.getFromLocationAsyn(query)
    }

    private fun searchTips(keyword: String) {
        val query = InputtipsQuery(keyword, "")
        query.cityLimit = true
        query.location = LatLonPoint(currentLatLng.latitude, currentLatLng.longitude)
        val inputTips = Inputtips(this, query)
        inputTips.setInputtipsListener { tipList, rCode ->
            if (rCode == 1000) {
                tipsList.clear()
                tipsList.addAll(tipList)
                searchAdapter.notifyDataSetChanged()
                if (tipsList.isNotEmpty()) {
                    searchRecyclerView.setBackgroundColor(0xCCFFFFFF.toInt())
                    searchRecyclerView.visibility = View.VISIBLE
                } else {
                    searchRecyclerView.visibility = View.GONE
                }
            } else {
                searchRecyclerView.visibility = View.GONE
                Toast.makeText(this, "搜索失败: $rCode", Toast.LENGTH_SHORT).show()
            }
        }
        inputTips.requestInputtipsAsyn()
    }

    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { super.onPause(); mapView.onPause() }
    override fun onDestroy() { super.onDestroy(); mapView.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState) }
}
