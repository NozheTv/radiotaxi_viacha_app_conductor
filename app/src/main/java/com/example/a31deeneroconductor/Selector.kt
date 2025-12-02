package com.example.a31deeneroconductor

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class Selector : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_selector)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        val btnViaje = findViewById<Button>(R.id.btnViajes)
        val btnHistorial = findViewById<Button>(R.id.btnHistorial)
        val btnCerrarSesion = findViewById<Button>(R.id.btnCerrarCesion)
        val conductorId = intent.getStringExtra("ID_CONDUCTOR") ?: ""

        // Navegar a la pantalla para pedir viaje
        btnViaje.setOnClickListener {
            val intent = Intent(this, Viajes::class.java)
            intent.putExtra("ID_CONDUCTOR", conductorId)
            startActivity(intent)

        }

        // Navegar al historial de viajes
        btnHistorial.setOnClickListener {
            val intent = Intent(this, Historial::class.java)
            startActivity(intent)
        }

        // Cerrar sesión y volver al login
        btnCerrarSesion.setOnClickListener {
            // Aquí puedes limpiar datos de sesión o preferencias
            // Por ejemplo:
            // val prefs = getSharedPreferences("MisPreferencias", MODE_PRIVATE)
            // prefs.edit().clear().apply()

            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

}