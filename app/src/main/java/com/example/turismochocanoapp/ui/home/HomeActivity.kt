package com.example.turismochocanoapp.ui.home

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.turismochocanoapp.data.local.ChocanoDbHelper
import com.example.turismochocanoapp.databinding.ActivityHomeBinding
import com.example.turismochocanoapp.ui.auth.LoginActivity
import com.example.turismochocanoapp.ui.booking.SearchTripActivity
import com.example.turismochocanoapp.ui.encomiendas.EncomiendaRegisterActivity
import com.example.turismochocanoapp.ui.encomiendas.EncomiendaTrackingActivity
import kotlinx.coroutines.launch

class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarMenu()
        configurarAcciones()
        observarEstado()
    }

    override fun onResume() {
        super.onResume()
        ChocanoDbHelper(this).sincronizarPendientes()
        viewModel.cargarDatosUsuario()
    }

    private fun configurarMenu() {
        binding.btnAbrirMenu.setOnClickListener {
            binding.drawerLayoutHome.openDrawer(GravityCompat.START)
        }

        binding.btnCerrarMenu.setOnClickListener {
            binding.drawerLayoutHome.closeDrawer(GravityCompat.START)
        }
    }

    private fun configurarAcciones() {
        binding.itemMiPerfil.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, ProfileActivity::class.java))
        }

        binding.itemReservarAsiento.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, SearchTripActivity::class.java))
        }
        binding.cardQuickReservar.setOnClickListener {
            startActivity(Intent(this, SearchTripActivity::class.java))
        }

        binding.itemPasajesHoy.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, PasajesHoyActivity::class.java))
        }
        binding.cardQuickPasajesHoy.setOnClickListener {
            startActivity(Intent(this, PasajesHoyActivity::class.java))
        }

        binding.itemCalcularSalario.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, SalaryActivity::class.java))
        }
        binding.cardQuickSalario.setOnClickListener {
            startActivity(Intent(this, SalaryActivity::class.java))
        }

        binding.cardQuickCierreCaja.setOnClickListener {
            val nombreVendedora = viewModel.uiState.value.nombreUsuario
            startActivity(
                Intent(this, CierreCajaActivity::class.java).apply {
                    putExtra("NOMBRE_VENDEDORA", nombreVendedora)
                }
            )
        }

        binding.cardQuickReportes.setOnClickListener {
            startActivity(Intent(this, ReportesActivity::class.java))
        }

        binding.cardQuickManifiesto.setOnClickListener {
            val nombreUsuario = viewModel.uiState.value.nombreUsuario
            startActivity(
                Intent(this, ManifiestoActivity::class.java).apply {
                    putExtra("NOMBRE_USUARIO", nombreUsuario)
                }
            )
        }

        binding.itemEncomiendas.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, EncomiendaRegisterActivity::class.java))
        }
        binding.cardQuickEncomiendas.setOnClickListener {
            startActivity(Intent(this, EncomiendaRegisterActivity::class.java))
        }

        binding.itemSeguimientoEncomiendas.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, EncomiendaTrackingActivity::class.java))
        }
        binding.cardQuickSeguimientoEncomiendas.setOnClickListener {
            startActivity(Intent(this, EncomiendaTrackingActivity::class.java))
        }

        binding.itemUbicacion.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, UbicacionActivity::class.java))
        }

        binding.itemAcercaDe.setOnClickListener {
            cerrarDrawer()
            startActivity(Intent(this, AboutActivity::class.java))
        }

        binding.itemCerrarSesion.setOnClickListener {
            cerrarDrawer()
            viewModel.cerrarSesion()
        }
    }

    private fun observarEstado() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvSaludoUsuario.text = "¡Hola, ${state.nombreUsuario}!"
                    binding.tvMetricPasajesVendidos.text = state.pasajesVendidosHoy.toString()
                    binding.tvMetricEncomiendas.text = state.encomiendasHoy.toString()
                    binding.tvMetricReservas.text = state.reservasHoy.toString()

                    if (state.sesionCerrada) {
                        startActivity(Intent(this@HomeActivity, LoginActivity::class.java))
                        finishAffinity()
                    }
                }
            }
        }
    }

    private fun cerrarDrawer() {
        if (binding.drawerLayoutHome.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayoutHome.closeDrawer(GravityCompat.START)
        }
    }
}