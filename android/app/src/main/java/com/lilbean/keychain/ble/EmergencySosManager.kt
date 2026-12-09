package com.lilbean.keychain.ble

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.lilbean.keychain.core.storage.AppStateStore

object EmergencySosManager {
    private const val TAG = "EmergencySos"
    private var lastSosTimestampMs: Long = 0L

    @SuppressLint("MissingPermission")
    fun dispatchEmergency(context: Context, triggerType: Int) {
        val now = System.currentTimeMillis()
        if (now - lastSosTimestampMs < 10_000L) {
            Log.w(TAG, "Suppressed duplicate SOS dispatch within 10s cooldown")
            return
        }
        lastSosTimestampMs = now

        Log.w(TAG, "DISPATCHING EMERGENCY SOS! triggerType=$triggerType")

        val store = AppStateStore(context)
        val state = store.load()
        if (!state.featureToggles.emergencySos) {
            Log.i(TAG, "Emergency SOS feature is disabled in settings; ignoring trigger.")
            return
        }
        val targetPhone = state.customFinderPhone
        if (targetPhone.isBlank()) return

        // 1. Show high-priority heads-up SOS notification + alarm vibration
        NotificationHelper.showEmergencySosAlert(context, triggerType, targetPhone)

        // 2. Obtain current GPS / Network location
        val loc = getLastKnownLocation(context)
        val locationLink = if (loc != null) {
            "https://maps.google.com/?q=${loc.latitude},${loc.longitude}"
        } else {
            "অবস্থান নির্ধারণ করা যায়নি (GPS Unavailable)"
        }

        val triggerDesc = if (triggerType == 1) "Voice Distress ('Help/বাঁচাও')" else "Silent Stealth Squeeze"
        val banglaMessage = "জরুরি সাহায্য প্রয়োজন! আমি বিপদে আছি।\nট্রিগার: $triggerDesc\nআমার বর্তমান অবস্থান: $locationLink\n(Lil Bean Emergency Lifeline)"

        // 3. Send automated background SMS via GSM cellular network
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                smsManager.sendTextMessage(targetPhone, null, banglaMessage, null, null)
                Log.i(TAG, "Emergency SMS sent to $targetPhone successfully.")
            } else {
                Log.e(TAG, "SEND_SMS permission not granted; cannot send emergency SMS.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send emergency SMS: ${e.message}")
        }

        // 4. Trigger auto-dialing phone call + speakerphone
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                val callIntent = Intent(Intent.ACTION_CALL).apply {
                    data = Uri.parse("tel:$targetPhone")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(callIntent)

                // Turn on speakerphone so surroundings are audible
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                audioManager?.let { am ->
                    am.mode = AudioManager.MODE_IN_CALL
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        am.availableCommunicationDevices
                            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                            ?.let { am.setCommunicationDevice(it) }
                    } else {
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = true
                    }
                }
                Log.i(TAG, "Emergency Call initiated to $targetPhone with speakerphone ON.")
            } else {
                Log.e(TAG, "CALL_PHONE permission not granted; cannot auto-dial emergency call.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate emergency call: ${e.message}")
        }

        // 5. WhatsApp Emergency Dispatch Option
        try {
            val cleanPhone = targetPhone.replace(Regex("[^0-9]"), "")
            val intlPhone = if (cleanPhone.startsWith("01")) "88$cleanPhone" else cleanPhone
            val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$intlPhone&text=${Uri.encode(banglaMessage)}")
            val waPackageIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage("com.whatsapp")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (waPackageIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waPackageIntent)
                Log.i(TAG, "Emergency WhatsApp direct app opened for $intlPhone with live GPS details.")
            } else if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
                Log.i(TAG, "Emergency WhatsApp web/app opened for $intlPhone with live GPS details.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp dispatch note: ${e.message}")
        }
    }

    private fun getLastKnownLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        var bestLocation: Location? = null
        for (provider in lm.getProviders(true)) {
            val l = try { lm.getLastKnownLocation(provider) } catch (_: SecurityException) { null } ?: continue
            if (bestLocation == null || l.accuracy < bestLocation.accuracy) {
                bestLocation = l
            }
        }
        return bestLocation
    }
}
