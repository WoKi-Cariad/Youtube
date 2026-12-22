package de.woki92.ytwrapper

import android.car.Car
import android.car.drivingstate.CarUxRestrictions
import android.car.drivingstate.CarUxRestrictionsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * F6: reports whether video must be hidden (CarUxRestrictions.UX_RESTRICTIONS_NO_VIDEO).
 * Only exists on Android Automotive; on phones/tablets [create] returns null.
 */
class DrivingRestrictionController private constructor(
    private val car: Car,
    private val manager: CarUxRestrictionsManager,
    private val onVideoBlockedChanged: (Boolean) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun start() {
        manager.registerListener { restrictions ->
            mainHandler.post { onVideoBlockedChanged(restrictions.blocksVideo()) }
        }
        onVideoBlockedChanged(manager.currentCarUxRestrictions.blocksVideo())
    }

    fun release() {
        try {
            manager.unregisterListener()
        } finally {
            car.disconnect()
        }
    }

    private fun CarUxRestrictions.blocksVideo(): Boolean =
        activeRestrictions and CarUxRestrictions.UX_RESTRICTIONS_NO_VIDEO != 0

    companion object {
        private const val TAG = "DrivingRestriction"

        fun create(context: Context, onVideoBlockedChanged: (Boolean) -> Unit): DrivingRestrictionController? {
            if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) return null
            return try {
                val car = Car.createCar(context) ?: return null
                val manager = car.getCarManager(Car.CAR_UX_RESTRICTION_SERVICE) as? CarUxRestrictionsManager
                if (manager == null) {
                    car.disconnect()
                    null
                } else {
                    DrivingRestrictionController(car, manager, onVideoBlockedChanged).also { it.start() }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Car UX restrictions not available", t)
                null
            }
        }
    }
}
