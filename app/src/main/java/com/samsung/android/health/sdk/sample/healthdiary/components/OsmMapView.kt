package com.samsung.android.health.sdk.sample.healthdiary.components

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import com.samsung.android.health.sdk.sample.healthdiary.R

/**
 * Data class representing a location marker on the map.
 * 
 * @param id Unique identifier for the marker
 * @param latitude GPS latitude
 * @param longitude GPS longitude
 * @param title Display title (user name)
 * @param snippet Secondary text (e.g., "Última actualización: hace 5 min")
 * @param role User role: "patient" or "caregiver" - determines marker icon/color
 * @param isCurrentUser Whether this marker represents the current user
 * @param isStale Whether the location is older than 15 minutes (shows warning icon)
 * @param iconResId Optional custom icon resource (overrides role-based icon selection)
 */
data class MapMarker(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val title: String,
    val snippet: String? = null,
    val role: String = "patient",  // "patient" or "caregiver"
    val isCurrentUser: Boolean = false,
    val isStale: Boolean = false,
    val iconResId: Int? = null
) {
    /**
     * Get the appropriate icon resource based on role and stale status.
     * 
     * Priority:
     * 1. Custom iconResId if provided
     * 2. Stale patient marker (orange with warning)
     * 3. Patient marker (red with heart)
     * 4. Caregiver marker (blue with shield)
     */
    fun getMarkerIcon(): Int {
        iconResId?.let { return it }
        
        return when {
            role == "patient" && isStale -> R.drawable.ic_marker_patient_stale
            role == "patient" -> R.drawable.ic_marker_patient
            role == "caregiver" -> R.drawable.ic_marker_caregiver
            else -> R.drawable.ic_marker_patient  // Default fallback
        }
    }
}

/**
 * Composable wrapper for OpenStreetMap's MapView.
 *
 * Provides a full-featured map with:
 * - Multiple markers for different users
 * - Zoom controls
 * - Tile caching for offline use
 *
 * @param markers List of markers to display on the map
 * @param centerOnMarker ID of marker to center on (optional)
 * @param zoomLevel Initial zoom level (default: 15.0)
 * @param onMapReady Callback when map is ready
 * @param modifier Compose modifier
 */
@Composable
fun OsmMapView(
    markers: List<MapMarker>,
    centerOnMarker: String? = null,
    zoomLevel: Double = 15.0,
    onMapReady: ((MapView) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    // Initialize osmdroid configuration
    remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            // Cache tiles for offline use
            osmdroidTileCache = context.cacheDir
        }
    }
    
    // Create MapView instance
    val mapView = remember { 
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(zoomLevel)
            
            // Enable zoom buttons
            zoomController.setVisibility(
                org.osmdroid.views.CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT
            )
        }
    }
    
    // Handle lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        
        lifecycleOwner.lifecycle.addObserver(observer)
        
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }
    
    // Update markers when they change
    DisposableEffect(markers, centerOnMarker) {
        mapView.overlays.clear()
        
        markers.forEach { markerData ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(markerData.latitude, markerData.longitude)
                title = markerData.title
                snippet = markerData.snippet
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                
                // Use role-based icon selection (patient=red, caregiver=blue, stale=orange)
                icon = ContextCompat.getDrawable(context, markerData.getMarkerIcon())
            }
            mapView.overlays.add(marker)
            
            // Center on specific marker if requested
            if (markerData.id == centerOnMarker) {
                mapView.controller.animateTo(
                    GeoPoint(markerData.latitude, markerData.longitude)
                )
            }
        }
        
        // If no specific center, fit all markers in view (initial load behavior)
        if (centerOnMarker == null && markers.isNotEmpty()) {
            if (markers.size == 1) {
                // Single marker: center on it
                val singleMarker = markers.first()
                mapView.controller.setCenter(
                    GeoPoint(singleMarker.latitude, singleMarker.longitude)
                )
            } else {
                // Multiple markers: fit all in view with padding
                mapView.post {
                    mapView.zoomToFitMarkers(markers, 0.002)
                }
            }
        }
        
        mapView.invalidate()
        
        onDispose { }
    }
    
    // Notify when map is ready
    DisposableEffect(Unit) {
        onMapReady?.invoke(mapView)
        onDispose { }
    }
    
    AndroidView(
        factory = { mapView },
        modifier = modifier
    )
}

/**
 * Extension function to center the map on a specific location with animation.
 */
fun MapView.centerOnLocation(latitude: Double, longitude: Double, animate: Boolean = true) {
    val point = GeoPoint(latitude, longitude)
    if (animate) {
        controller.animateTo(point)
    } else {
        controller.setCenter(point)
    }
}

/**
 * Extension function to zoom to show all markers within bounds.
 */
fun MapView.zoomToFitMarkers(markers: List<MapMarker>, padding: Double = 0.01) {
    if (markers.isEmpty()) return
    
    if (markers.size == 1) {
        val marker = markers.first()
        controller.setCenter(GeoPoint(marker.latitude, marker.longitude))
        controller.setZoom(16.0)
        return
    }
    
    val minLat = markers.minOf { it.latitude } - padding
    val maxLat = markers.maxOf { it.latitude } + padding
    val minLon = markers.minOf { it.longitude } - padding
    val maxLon = markers.maxOf { it.longitude } + padding
    
    val boundingBox = org.osmdroid.util.BoundingBox(maxLat, maxLon, minLat, minLon)
    zoomToBoundingBox(boundingBox, true)
}
