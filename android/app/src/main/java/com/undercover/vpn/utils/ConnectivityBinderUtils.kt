package com.undercover.vpn.utils

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.util.Log

object ConnectivityBinderUtils {
    private const val TAG = "ConnectivityBinderUtils"

    @Volatile
    private var cachedBinder: IBinder? = null

    fun getBinder(context: Context): IBinder? {
        val existing = cachedBinder
        if (existing != null && existing.isBinderAlive) {
            return existing
        }
        // Prefer ServiceManager.getService("connectivity"): ConnectivityManager.mService is
        // max-target-p and triggers ART hiddenapi denial errors on Android 9+ (API 28+).
        val fromServiceManager = try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getMethod("getService", String::class.java)
            getService.invoke(null, Context.CONNECTIVITY_SERVICE) as? IBinder
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to get binder from ServiceManager", e)
            null
        }
        if (fromServiceManager != null) {
            cachedBinder = fromServiceManager
            return fromServiceManager
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return null
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return try {
            val field = cm.javaClass.getDeclaredField("mService")
            field.isAccessible = true
            val service = field.get(cm) as? android.os.IInterface
            service?.asBinder()?.also { cachedBinder = it }
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to get ConnectivityManager service binder", e)
            null
        }
    }

    inline fun <T> withParcel(block: (data: Parcel, reply: Parcel) -> T): T {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            block(data, reply)
        } finally {
            reply.recycle()
            data.recycle()
        }
    }
}
