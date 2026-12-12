package com.example.turismochocanoapp.ui.home

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.example.turismochocanoapp.databinding.ActivitySalaryBinding
import java.util.Locale

class SalaryActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySalaryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySalaryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnVolverSalario.setOnClickListener {
            finish()
        }

        binding.btnCalcularSalario.setOnClickListener {
            calcular()
        }
    }

    private fun calcular() {
        val dias = binding.etDiasSalario.text?.toString()?.trim()?.toDoubleOrNull()
        val pagoDia = binding.etPagoDiaSalario.text?.toString()?.trim()?.toDoubleOrNull()
        val bonosTexto = binding.etBonosSalario.text?.toString()?.trim().orEmpty()
        val bonos = if (bonosTexto.isEmpty()) 0.0 else bonosTexto.toDoubleOrNull()

        binding.tilDiasSalario.error = if (dias == null || dias <= 0.0) "Ingresa días válidos" else null
        binding.tilPagoDiaSalario.error = if (pagoDia == null || pagoDia <= 0.0) "Ingresa un pago válido" else null
        binding.tilBonosSalario.error = if (bonos == null || bonos < 0.0) "Monto inválido" else null

        if (dias == null || dias <= 0.0 || pagoDia == null || pagoDia <= 0.0 || bonos == null || bonos < 0.0) {
            return
        }

        val basico = dias * pagoDia
        val total = basico + bonos

        binding.cardResultadoSalario.visibility = View.VISIBLE
        binding.tvSalarioBasico.text = String.format(Locale.getDefault(), "Salario básico: S/ %.2f", basico)
        binding.tvSalarioBonos.text = String.format(Locale.getDefault(), "Bonos adicionales: S/ %.2f", bonos)
        binding.tvSalarioTotal.text = String.format(Locale.getDefault(), "Total a pagar: S/ %.2f", total)
    }
}