package com.hardcode.rangebuddy.logic

import android.content.Context
import org.osmdroid.bonuspack.routing.OSRMRoadManager
import org.osmdroid.bonuspack.routing.Road
import org.osmdroid.bonuspack.routing.RoadManager
import org.osmdroid.util.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoutingManager(context: Context) {
    private val roadManager = OSRMRoadManager(context, "RangeBuddy")

    suspend fun getRoute(waypoints: ArrayList<GeoPoint>, mode: String): Road? = withContext(Dispatchers.IO) {
        when (mode) {
            "Driving" -> roadManager.setMean(OSRMRoadManager.MEAN_BY_CAR)
            "Walking" -> roadManager.setMean(OSRMRoadManager.MEAN_BY_FOOT)
            else -> roadManager.setMean(OSRMRoadManager.MEAN_BY_CAR)
        }
        
        return@withContext try {
            roadManager.getRoad(waypoints)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
