package com.dcm.jarvis.system.device

import android.content.Context
import android.content.Intent
import com.dcm.jarvis.MainActivity

/**
 * Enciende la pantalla unos instantes cuando el usuario lo activa en Ajustes.
 * Es opcional: por defecto JARVIS responde con la pantalla apagada. Nunca
 * desbloquea el teléfono ni pide credenciales; Android puede ignorar la
 * petición si la app está en segundo plano.
 */
class ScreenAwakener(private val context: Context) {

    fun lightUpBriefly(): Boolean {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            .putExtra(MainActivity.EXTRA_TURN_SCREEN_ON, true)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
