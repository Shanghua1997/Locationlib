package com.example.locationlib.internal

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.example.locationlib.R

internal object LocationBottomSheet {

    interface Callback {
        fun onRefresh()
        fun onManualPick()
    }

    fun show(activity: Activity, cb: Callback) {
        val dialog = BottomSheetDialog(activity)
        val v: View = LayoutInflater.from(activity).inflate(R.layout.bottom_sheet_location_options, null)
        dialog.setContentView(v)

        val llRefresh = v.findViewById<View>(R.id.llRefreshLocation)
        val llManual = v.findViewById<View>(R.id.llManualLocation)

        llRefresh.setOnClickListener {
            dialog.dismiss()
            cb.onRefresh()
        }
        llManual.setOnClickListener {
            dialog.dismiss()
            cb.onManualPick()
        }
        dialog.show()
    }
}
