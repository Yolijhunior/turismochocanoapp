package com.example.turismochocanoapp.ui.auth
import com.example.turismochocanoapp.ui.home.HomeActivity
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
import com.example.turismochocanoapp.databinding.ActivityRegisterBinding
import kotlinx.coroutines.launch
import kotlin.math.max

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarAjusteTeclado()
        configurarEventos()
        observarEstado()
    }

    private fun configurarAjusteTeclado() {
        val basePaddingBottom = binding.rootRegisterContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootRegisterContent) { view, insets ->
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
        binding.btnRegistrarse.setOnClickListener {
            viewModel.registro(
                nombre = binding.etNombreRegister.text?.toString().orEmpty(),
                correo = binding.etCorreoRegister.text?.toString().orEmpty(),
                contrasena = binding.etContrasenaRegister.text?.toString().orEmpty(),
                errNombreVacio = getString(R.string.err_nombre_vacio),
                errNombreCorto = getString(R.string.err_nombre_corto),
                errCorreoVacio = getString(R.string.err_correo_vacio),
                errCorreoInvalido = getString(R.string.err_correo_invalido),
                errContrasenaVacia = getString(R.string.err_contrasena_vacia),
                errContrasenaCorta = getString(R.string.err_contrasena_corta)
            )
        }

        binding.tvIrALogin.setOnClickListener {
            finish()
        }
    }

    private fun observarEstado() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.progressRegister.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    binding.btnRegistrarse.isEnabled = !state.isLoading

                    binding.tilNombreRegister.error = state.nombreError
                    binding.tilCorreoRegister.error = state.correoError
                    binding.tilContrasenaRegister.error = state.contrasenaError

                    if (state.generalError != null) {
                        binding.tvErrorGeneralRegister.visibility = View.VISIBLE
                        binding.tvErrorGeneralRegister.text = state.generalError
                    } else {
                        binding.tvErrorGeneralRegister.visibility = View.GONE
                        binding.tvErrorGeneralRegister.text = null
                    }

                    if (state.isSuccess) {
                        startActivity(Intent(this@RegisterActivity, HomeActivity::class.java))
                        finishAffinity()
                    }
                }
            }
        }
    }
}