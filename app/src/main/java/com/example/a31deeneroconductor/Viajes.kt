package com.example.a31deeneroconductor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.volley.Request
import com.android.volley.toolbox.JsonArrayRequest
import com.android.volley.toolbox.Volley
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.locationcomponent.OnIndicatorPositionChangedListener
import com.mapbox.maps.plugin.locationcomponent.createDefault2DPuck
import com.mapbox.maps.plugin.locationcomponent.location

class Viajes : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var pointAnnotationManager: PointAnnotationManager
    private val annotationToPedidoIdMap = mutableMapOf<PointAnnotation, Int>()
    private val annotationToTarifaMap = mutableMapOf<PointAnnotation, Double>()

    // ← NUEVAS VARIABLES para guardar coordenadas de origen y destino
    private val annotationToOrigenLatMap = mutableMapOf<PointAnnotation, Double>()
    private val annotationToOrigenLonMap = mutableMapOf<PointAnnotation, Double>()
    private val annotationToDestinoLatMap = mutableMapOf<PointAnnotation, Double>()
    private val annotationToDestinoLonMap = mutableMapOf<PointAnnotation, Double>()

    private lateinit var btnAceptar: Button
    private var hasCenteredCamera = false

    // Variables para guardar pedido seleccionado
    private var pedidoSeleccionadoId: Int? = null
    private var tarifaSeleccionada: Double? = null
    private var origenLatSeleccionado: Double? = null
    private var origenLonSeleccionado: Double? = null
    private var destinoLatSeleccionado: Double? = null
    private var destinoLonSeleccionado: Double? = null

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val ok = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            enableLocationComponent()
        } else {
            Toast.makeText(
                this,
                "Se requieren permisos de ubicación para funcionar correctamente",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private var conductorId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_viajes)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        btnAceptar = findViewById(R.id.btnAceptar)
        conductorId = intent.getStringExtra("ID_CONDUCTOR") ?: ""

        mapView = findViewById(R.id.mapView)

        mapView.getMapboxMap().loadStyleUri(Style.MAPBOX_STREETS) {
            pointAnnotationManager = mapView.annotations.createPointAnnotationManager()

            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                enableLocationComponent()
            } else {
                pedirPermisosUbicacion()
            }

            cargarPedidosEnMapa()
        }

        btnAceptar.setOnClickListener {
            if (pedidoSeleccionadoId != null && origenLatSeleccionado != null && origenLonSeleccionado != null &&
                destinoLatSeleccionado != null && destinoLonSeleccionado != null) {

                val intent = Intent(this, Seguimiento::class.java)
                intent.putExtra("LAT_ORIGEN", origenLatSeleccionado)
                intent.putExtra("LON_ORIGEN", origenLonSeleccionado)
                intent.putExtra("LAT_DESTINO", destinoLatSeleccionado)
                intent.putExtra("LON_DESTINO", destinoLonSeleccionado)
                startActivity(intent)
            } else {
                Toast.makeText(this, "Seleccione un pedido antes de aceptar", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pedirPermisosUbicacion() {
        locationPermissionRequest.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun enableLocationComponent() {
        mapView.location.locationPuck = createDefault2DPuck(withBearing = true)
        mapView.location.enabled = true
        mapView.location.puckBearingEnabled = true

        mapView.location.addOnIndicatorPositionChangedListener(object :
            OnIndicatorPositionChangedListener {
            override fun onIndicatorPositionChanged(point: Point) {
                if (!hasCenteredCamera) {
                    mapView.getMapboxMap().setCamera(
                        CameraOptions.Builder()
                            .center(point)
                            .zoom(14.0)
                            .build()
                    )
                    hasCenteredCamera = true
                    Toast.makeText(this@Viajes, "[translate:Ubicación actual centrada]", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun cargarPedidosEnMapa() {
        val url = "http://172.16.9.24/radiotaxi_viacha_mvc/public/api/listarPedidos.php"

        val queue = Volley.newRequestQueue(this)

        val jsonArrayRequest = JsonArrayRequest(
            Request.Method.GET, url, null,
            { pedidos ->
                pointAnnotationManager.deleteAll()
                annotationToPedidoIdMap.clear()
                annotationToTarifaMap.clear()
                annotationToOrigenLatMap.clear()
                annotationToOrigenLonMap.clear()
                annotationToDestinoLatMap.clear()
                annotationToDestinoLonMap.clear()

                for (i in 0 until pedidos.length()) {
                    val pedido = pedidos.getJSONObject(i)
                    val origen = pedido.getJSONObject("origen")
                    val destino = pedido.getJSONObject("destino") // ← OBTENER DESTINO
                    val latOrigen = origen.getDouble("latitud")
                    val lonOrigen = origen.getDouble("longitud")
                    val latDestino = destino.getDouble("latitud") // ← NUEVO
                    val lonDestino = destino.getDouble("longitud") // ← NUEVO
                    val idPedido = pedido.getInt("id")
                    val tarifa = pedido.getDouble("tarifa")

                    // ← MOSTRAR SOLO ORIGEN EN EL MAPA
                    val punto = Point.fromLngLat(lonOrigen, latOrigen)
                    val bitmap = BitmapFactory.decodeResource(resources, R.drawable.ubi)

                    val pointAnnotationOptions = PointAnnotationOptions()
                        .withPoint(punto)
                        .withIconImage(bitmap)

                    val marker = pointAnnotationManager.create(pointAnnotationOptions)

                    // ← GUARDAR TODOS LOS DATOS (origen Y destino)
                    annotationToPedidoIdMap[marker] = idPedido
                    annotationToTarifaMap[marker] = tarifa
                    annotationToOrigenLatMap[marker] = latOrigen
                    annotationToOrigenLonMap[marker] = lonOrigen
                    annotationToDestinoLatMap[marker] = latDestino
                    annotationToDestinoLonMap[marker] = lonDestino
                }

                pointAnnotationManager.addClickListener { clickedMarker ->
                    val tarifa = annotationToTarifaMap[clickedMarker]
                    val idPedido = annotationToPedidoIdMap[clickedMarker]
                    val latOrigen = annotationToOrigenLatMap[clickedMarker]
                    val lonOrigen = annotationToOrigenLonMap[clickedMarker]
                    val latDestino = annotationToDestinoLatMap[clickedMarker]
                    val lonDestino = annotationToDestinoLonMap[clickedMarker]

                    if (tarifa != null && idPedido != null) {
                        tarifaSeleccionada = tarifa
                        pedidoSeleccionadoId = idPedido
                        origenLatSeleccionado = latOrigen
                        origenLonSeleccionado = lonOrigen
                        destinoLatSeleccionado = latDestino
                        destinoLonSeleccionado = lonDestino

                        Toast.makeText(this, "Tarifa del pedido: $tarifa", Toast.LENGTH_SHORT).show()
                        true
                    } else {
                        false
                    }
                }

                Toast.makeText(this, "[Pedidos cargados en el mapa]", Toast.LENGTH_SHORT).show()
            },
            { error ->
                Toast.makeText(this, "[Error al cargar pedidos]: ${error.message}", Toast.LENGTH_LONG).show()
            }
        )
        queue.add(jsonArrayRequest)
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
