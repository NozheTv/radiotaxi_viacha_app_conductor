package com.example.a31deeneroconductor

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.mapbox.geojson.Point
import com.mapbox.geojson.Feature
import com.mapbox.geojson.LineString
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.locationcomponent.OnIndicatorPositionChangedListener
import com.mapbox.maps.plugin.locationcomponent.createDefault2DPuck
import com.mapbox.maps.plugin.locationcomponent.location
import org.json.JSONObject

class Seguimiento : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var pointAnnotationManager: PointAnnotationManager
    private var hasCenteredCamera = false
    private var currentLocation: Point? = null

    // Coordenadas recibidas
    private var origenLat: Double? = null
    private var origenLon: Double? = null
    private var destinoLat: Double? = null
    private var destinoLon: Double? = null

    // Estado de navegación
    private var mostrandoOrigen = true
    private var routeSourceId = "route-source"
    private var routeLayerId = "route-layer"

    private lateinit var btnDestino: Button

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val ok = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            enableLocationComponent()
        } else {
            Toast.makeText(this, "Se requieren permisos de ubicación", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_seguimiento)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        mapView = findViewById(R.id.mapView)
        btnDestino = findViewById<Button>(R.id.btnDestino) // ← TIPO EXPLÍCITO

        // Recibir coordenadas
        origenLat = intent.getDoubleExtra("LAT_ORIGEN", Double.NaN)
        origenLon = intent.getDoubleExtra("LON_ORIGEN", Double.NaN)
        destinoLat = intent.getDoubleExtra("LAT_DESTINO", Double.NaN)
        destinoLon = intent.getDoubleExtra("LON_DESTINO", Double.NaN)

        if (origenLat!!.isNaN() || destinoLat!!.isNaN()) {
            Toast.makeText(this, "Datos incompletos", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        btnDestino.setOnClickListener {
            cambiarDestino()
        }

        mapView.getMapboxMap().loadStyleUri(Style.MAPBOX_STREETS) { style ->
            pointAnnotationManager = mapView.annotations.createPointAnnotationManager() // ← CORREGIDO

            if (hasLocationPermission()) {
                enableLocationComponent()
            } else {
                pedirPermisosUbicacion()
            }
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun pedirPermisosUbicacion() {
        locationPermissionRequest.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun enableLocationComponent() {
        mapView.location.locationPuck = createDefault2DPuck(withBearing = true)
        mapView.location.enabled = true
        mapView.location.puckBearingEnabled = true

        mapView.location.addOnIndicatorPositionChangedListener(object : OnIndicatorPositionChangedListener {
            override fun onIndicatorPositionChanged(point: Point) {
                currentLocation = point
                if (!hasCenteredCamera) {
                    hasCenteredCamera = true
                    mostrarRutaActual()
                }
            }
        })
    }

    private fun mostrarRutaActual() {
        currentLocation?.let { ubicacionActual ->
            if (mostrandoOrigen) {
                obtenerRutaPorCarretera(ubicacionActual, Point.fromLngLat(origenLon!!, origenLat!!))
                agregarMarcador(Point.fromLngLat(origenLon!!, origenLat!!), R.drawable.ubi)
                btnDestino.text = "Ir al Destino"
            } else {
                obtenerRutaPorCarretera(ubicacionActual, Point.fromLngLat(destinoLon!!, destinoLat!!))
                agregarMarcador(Point.fromLngLat(destinoLon!!, destinoLat!!), R.drawable.ubi)
                btnDestino.text = "Finalizado"
            }
        }
    }

    private fun cambiarDestino() {
        mostrandoOrigen = !mostrandoOrigen
        pointAnnotationManager.deleteAll()

        mapView.getMapboxMap().getStyle()?.let { style ->
            // ← MÉTODOS CORRECTOS para Mapbox v11
            if (style.styleLayerExists(routeLayerId)) {
                style.removeStyleLayer(routeLayerId)
            }
            if (style.styleSourceExists(routeSourceId)) {
                style.removeStyleSource(routeSourceId)
            }
        }

        mostrarRutaActual()
    }




    private fun obtenerRutaPorCarretera(origen: Point, destino: Point) {
        val url = "https://api.mapbox.com/directions/v5/mapbox/driving/" +
                "${origen.longitude()}," +           // LON origen
                "${origen.latitude()};" +            // LAT origen + ;
                "${destino.longitude()}," +          // LON destino
                "${destino.latitude()}?" +           // LAT destino + ?
                "alternatives=false&geometries=geojson&" +
                "access_token=pk.eyJ1Ijoibm96aGUiLCJhIjoiY2x3Z2RjaDhrMDN0ZTJqcW1xdW5hbDcxMCJ9.9GLg27CrxP4E9xbOL-GiIg"

        Log.d("Seguimiento", "URL generada: $url") // ← VERIFICAR URL

        val queue = Volley.newRequestQueue(this)
        val stringRequest = StringRequest(
            Request.Method.GET, url,
            { response ->
                Log.d("Seguimiento", "✅ Respuesta OK: $response")
                try {
                    val jsonResponse = JSONObject(response)
                    if (jsonResponse.has("routes") && jsonResponse.getJSONArray("routes").length() > 0) {
                        val route = jsonResponse.getJSONArray("routes").getJSONObject(0)
                        val geometry = route.getJSONObject("geometry")
                        val coordinates = geometry.getJSONArray("coordinates")

                        val lngLats = mutableListOf<Point>()
                        for (i in 0 until coordinates.length()) {
                            val coord = coordinates.getJSONArray(i)
                            lngLats.add(Point.fromLngLat(coord.getDouble(0), coord.getDouble(1)))
                        }
                        val linea = LineString.fromLngLats(lngLats)
                        val feature = Feature.fromGeometry(linea)

                        dibujarRuta(feature)
                        Toast.makeText(this, "✅ Ruta por carretera lista", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Log.e("Seguimiento", "Parse error: ${e.message}")
                    Toast.makeText(this, "Parse error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            { error ->
                Log.e("Seguimiento", "❌ Error completo: ${error.networkResponse?.data?.toString(Charsets.UTF_8)}")
                Toast.makeText(this, "Error: ${error.message}", Toast.LENGTH_LONG).show()
            }
        )
        queue.add(stringRequest)
    }



    private fun dibujarRuta(feature: Feature) {
        mapView.getMapboxMap().getStyle()?.let { style ->
            style.addSource(geoJsonSource(routeSourceId) {
                feature(feature)
            })
            style.addLayer(
                lineLayer(routeLayerId, routeSourceId) {
                    lineColor("#696969")
                    lineWidth(8.0)
                    lineOpacity(0.8)
                }
            )
        }
    }



    private fun agregarMarcador(punto: Point, drawableId: Int) {
        val bitmap = BitmapFactory.decodeResource(resources, drawableId)
        val pointAnnotationOptions = PointAnnotationOptions()
            .withPoint(punto)
            .withIconImage(bitmap)
        pointAnnotationManager.create(pointAnnotationOptions)
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onStop() {
        super.onStop()
        mapView.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        mapView.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }
}
