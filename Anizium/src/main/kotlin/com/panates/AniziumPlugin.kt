package com.panates

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking

@CloudstreamPlugin
class AniziumPlugin: Plugin() {
    override fun load(context: Context) {
        Anizium.currentContext = context.applicationContext
        registerMainAPI(Anizium())

        openSettings = { ctx: Context ->
            val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val userField = EditText(ctx).apply { hint = "Kullanıcı adı / e-posta" }
            val passField = EditText(ctx).apply { hint = "Şifre" }
            box.addView(userField)
            box.addView(passField)
            AlertDialog.Builder(ctx)
                .setTitle("Anizium oturumu")
                .setMessage("Kendi hesabınla giriş yap. Oturum yalnızca bu cihazda saklanır.")
                .setView(box)
                .setPositiveButton("Giriş yap", null)
                .setNegativeButton("İptal", null)
                .show()
                .apply {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val user = userField.text.toString().trim()
                        val pass = passField.text.toString()
                        if (user.isBlank() || pass.isBlank()) {
                            Toast.makeText(ctx, "Kullanıcı adı ve şifre gerekli", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        runBlocking {
                            withContext(Dispatchers.IO) {
                                val (ok, msg) = Anizium.login(ctx, user, pass)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                                    if (ok) dismiss()
                                    getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                }
                            }
                        }
                    }
                }
        }
    }
}
