package com.example.turismochocanoapp.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.turismochocanoapp.R
import com.example.turismochocanoapp.databinding.ActivityLoginBinding
import com.example.turismochocanoapp.ui.home.HomeActivity
import kotlinx.coroutines.launch
import kotlin.math.max

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarAjusteTeclado()
        configurarEventos()
        observarEstado()
    }

    private fun configurarAjusteTeclado() {
        val basePaddingBottom = binding.rootLoginContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLoginContent) { view, insets ->
            val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val systemBarsBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val extraBottom = max(imeHeight, systemBarsBottom)
            view.setPadding(
                view.paddingLeft,
                view.paddingTop,
                view.paddingRight,
                basePaddingBottom + extraBottom
            )
            insets
        }
    }

    private fun configurarEventos() {
        binding.btnIniciarSesion.setOnClickListener {
            viewModel.login(
                correo = binding.etCorreoLogin.text?.toString().orEmpty(),
                contrasena = binding.etContrasenaLogin.text?.toString().orEmpty(),
                errCorreoVacio = getString(R.string.err_correo_vacio),
                errCorreoInvalido = getString(R.string.err_correo_invalido),
                errContrasenaVacia = getString(R.string.err_contrasena_vacia),
                errContrasenaCorta = getString(R.string.err_contrasena_corta)
            )
        }

        binding.tvIrARegistro.setOnClickListener {
            viewModel.limpiarErrores()
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun observarEstado() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressLogin.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    binding.btnIniciarSesion.isEnabled = !state.isLoading

                    binding.tilCorreoLogin.error = state.correoError
                    binding.tilContrasenaLogin.error = state.contrasenaError

                    if (state.generalError != null) {
                        binding.tvErrorGeneralLogin.visibility = View.VISIBLE
                        binding.tvErrorGeneralLogin.text = state.generalError
                    } else {
                        binding.tvErrorGeneralLogin.visibility = View.GONE
                        binding.tvErrorGeneralLogin.text = null
                    }

                    if (state.isSuccess) {
                        startActivity(Intent(this@LoginActivity, HomeActivity::class.java))
                        finishAffinity()
                    }
                }
            }
        }
    }
}