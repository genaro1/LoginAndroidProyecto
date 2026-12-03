package com.example.login_android.frontend

import android.app.Activity
import android.os.Bundle
import android.database.sqlite.SQLiteConstraintException
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.login_android.backend.Login
import com.example.login_android.backend.Usuario
import kotlin.concurrent.thread
import android.app.AlertDialog
class MainActivity : Activity() {

    // Estilos
    private lateinit var login: Login
    private var ocupado = false
    private val azul = Color.rgb(42, 87, 190)
    private val oscuro = Color.rgb(35, 45, 65)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)

        WindowCompat.getInsetsController(
            window,
            window.decorView
        ).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        login = Login(applicationContext)
        mostrarLogin()
    }

    // Solicita las credenciales y abre la bienvenida.
    private fun mostrarLogin() {
        val panel = crearPanel(
            "Bienvenido",
            "Ingresa con tu usuario y contraseña."
        )

        val usuario = campo(panel, "Usuario")
        val clave = campo(panel, "Contraseña", true)

        boton(panel, "Iniciar sesión") {
            val nombre = usuario.text.toString()
            val contrasena = clave.text.toString()

            if (nombre.isBlank() || contrasena.isBlank()) {
                aviso("Completa todos los campos.")
            } else {
                tarea({
                    login.entrar(nombre, contrasena)
                }) { cuenta ->
                    if (cuenta.admin) {
                        mostrarAdministrador()
                    } else {
                        mostrarInicio(cuenta)
                    }
                }
            }
        }

        boton(panel, "Crear una cuenta") {
            mostrarRegistro()
        }
    }

    // Confirma la contraseña antes de registrar una cuenta.
    private fun mostrarRegistro() {
        val panel = crearPanel(
            "Crear cuenta",
            "Elige un usuario y una contraseña de al menos 6 caracteres."
        )

        val usuario = campo(panel, "Usuario")
        val clave = campo(panel, "Contraseña", true)
        val confirmar = campo(panel, "Repetir contraseña", true)

        boton(panel, "Registrarme") {
            val nombre = usuario.text.toString()
            val contrasena = clave.text.toString()

            if (contrasena != confirmar.text.toString()) {
                aviso("Las contraseñas no coinciden.")
            } else {
                tarea({
                    login.registrar(nombre, contrasena)
                }) {
                    aviso("Cuenta registrada. Ya puedes iniciar sesión.")
                    mostrarLogin()
                }
            }
        }

        boton(panel, "Volver") {
            mostrarLogin()
        }
    }

    // Muestra la bienvenida y permite cerrar la sesión.
    private fun mostrarInicio(cuenta: Usuario) {
        val panel = crearPanel(
            "Hola, ${cuenta.nombre}",
            "Has iniciado sesión correctamente."
        )

        boton(panel, "Cerrar sesión") {
            login.cerrarSesion()
            mostrarLogin()
        }
    }

    // Ejecuta las consultas.

    // Consulta las cuentas normales y muestra sus opciones.
    private fun mostrarAdministrador() {
        tarea({
            login.listarUsuarios()
        }) { usuarios ->
            val panel = crearPanel(
                "Administración",
                "Consulta, modifica o elimina usuarios."
            )

            boton(panel, "Cerrar sesión") {
                login.cerrarSesion()
                mostrarLogin()
            }

            if (usuarios.isEmpty()) {
                texto(panel, "Todavía no hay usuarios registrados.")
            }

            usuarios.forEach { cuenta ->
                texto(panel, "Usuario: ${cuenta.nombre}")

                boton(panel, "Modificar") {
                    mostrarEdicion(cuenta)
                }

                boton(panel, "Eliminar") {
                    confirmarEliminacion(cuenta)
                }
            }
        }
    }

    // Permite cambiar el nombre de usuario y su contraseña.
    private fun mostrarEdicion(cuenta: Usuario) {
        val panel = crearPanel(
            "Modificar usuario",
            "Deja la contraseña vacía para conservar la actual."
        )

        val usuario = campo(panel, "Usuario").apply {
            setText(cuenta.nombre)
        }

        val clave = campo(panel, "Nueva contraseña", true)

        boton(panel, "Guardar cambios") {
            val nombre = usuario.text.toString()
            val contrasena = clave.text.toString()

            tarea({
                login.modificarUsuario(
                    cuenta.id,
                    nombre,
                    contrasena
                )
            }) {
                aviso("Cambios guardados.")
                mostrarAdministrador()
            }
        }

        boton(panel, "Cancelar") {
            mostrarAdministrador()
        }
    }

    // Solicita confirmación antes de eliminar una cuenta.
    private fun confirmarEliminacion(cuenta: Usuario) {
        AlertDialog.Builder(this)
            .setTitle("Eliminar usuario")
            .setMessage(
                "¿Eliminar la cuenta de ${cuenta.nombre}?"
            )
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->
                tarea({
                    login.eliminarUsuario(cuenta.id)
                }) {
                    aviso("Usuario eliminado.")
                    mostrarAdministrador()
                }
            }
            .show()
    }

    private fun <T> tarea(
        accion: () -> T,
        terminado: (T) -> Unit
    ) {
        if (ocupado) return
        ocupado = true

        thread {
            val resultado = runCatching { accion() }

            runOnUiThread {
                ocupado = false

                if (!isFinishing && !isDestroyed) {
                    resultado.fold(
                        onSuccess = {
                            terminado(it)
                        },
                        onFailure = {
                            val mensaje = when (it) {
                                is SQLiteConstraintException ->
                                    "Ese usuario ya está registrado."

                                is IllegalArgumentException,
                                is IllegalStateException ->
                                    it.message ?: "Revisa los datos."

                                else ->
                                    "No se pudo completar la operación."
                            }

                            aviso(mensaje)
                        }
                    )
                }
            }
        }
    }

    // Estilos teclado
    private fun crearPanel(
        titulo: String,
        descripcion: String
    ): LinearLayout {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(Color.rgb(244, 247, 252))
        }

        ViewCompat.setOnApplyWindowInsetsListener(scroll) { vista, insets ->
            val espacios = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
            )

            vista.setPadding(
                espacios.left,
                espacios.top,
                espacios.right,
                espacios.bottom
            )

            insets
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(32), dp(28), dp(32))
        }

        scroll.addView(
            panel,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        texto(panel, titulo, true)
        texto(panel, descripcion)

        setContentView(scroll)
        ViewCompat.requestApplyInsets(scroll)

        return panel
    }

    // Estilos
    private fun texto(
        panel: LinearLayout,
        contenido: String,
        titulo: Boolean = false
    ) {
        panel.addView(TextView(this).apply {
            text = contenido
            textSize = if (titulo) 28f else 16f
            setTextColor(oscuro)
            setPadding(0, dp(14), 0, dp(12))

            if (titulo) {
                setTypeface(null, Typeface.BOLD)
            }
        })
    }

    private fun campo(
        panel: LinearLayout,
        titulo: String,
        esClave: Boolean = false
    ): EditText {
        val entrada = EditText(this).apply {
            hint = titulo
            textSize = 16f
            setTextColor(oscuro)
            setHintTextColor(Color.rgb(105, 115, 130))
            setSingleLine(true)
            setPadding(dp(16), 0, dp(16), 0)

            inputType = InputType.TYPE_CLASS_TEXT or (
                    if (esClave) {
                        InputType.TYPE_TEXT_VARIATION_PASSWORD
                    } else {
                        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    }
                    )

            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.rgb(210, 218, 230))
            }

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(56)
            ).apply {
                topMargin = dp(12)
            }
        }

        panel.addView(entrada)
        return entrada
    }

    private fun boton(
        panel: LinearLayout,
        titulo: String,
        accion: () -> Unit
    ) {
        panel.addView(Button(this).apply {
            text = titulo
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = null

            background = GradientDrawable().apply {
                setColor(azul)
                cornerRadius = dp(12).toFloat()
            }

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply {
                topMargin = dp(12)
            }

            setOnClickListener {
                if (!ocupado) {
                    accion()
                }
            }
        })
    }

    // Ajuste de dispositivo
    private fun aviso(mensaje: String) {
        Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
    }

    private fun dp(valor: Int): Int {
        return (valor * resources.displayMetrics.density).toInt()
    }
}