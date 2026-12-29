package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.domain.TrackingMath
import java.util.Locale

object AndroidIntents {
    fun openExternalUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openGoogleMapsDirections(context: Context, latitude: Double, longitude: Double) {
        val coords = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
        openExternalUrl(context, "https://www.google.com/maps/dir/?api=1&destination=$coords")
    }

    fun shareVehicleLocation(
        context: Context,
        vehicleName: String,
        latitude: Double,
        longitude: Double,
        formattedSpeed: String,
        statusLabel: String,
        lastUpdateMs: Long
    ) {
        val coords = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
        val mapsUrl = "https://maps.google.com/?q=$coords"
        val timeText = TrackingMath.formatLocalTime(lastUpdateMs)
        val message = listOf(
            "ViewTrack Live Location: $vehicleName",
            "Status: $statusLabel \u00b7 $formattedSpeed",
            "Updated: $timeText",
            "Map: $mapsUrl"
        ).joinToString("\n")

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Live location: $vehicleName")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, "Share $vehicleName location").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            copyToClipboard(context, "Location", message)
        }
    }

    fun callPhone(context: Context, phone: String): Boolean {
        val sanitized = phone.trim()
        if (sanitized.isEmpty()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendEmail(context: Context, email: String, subject: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:$email")
                putExtra(Intent.EXTRA_SUBJECT, subject)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun copyToClipboard(context: Context, label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
    }
}
