package com.example.login_android.backend

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Usuario(
    val id: Int,
    val nombre: String,
    val admin: Boolean
)

class Login(context: Context) {

    // Guarda la cuenta que tiene una sesión abierta.
    private var sesion: Usuario? = null

    // Crea la base de datos y el administrador.
    private val base = object : SQLiteOpenHelper(
        context.applicationContext,
        "login_usuarios.db",
        null,
        1
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE usuarios (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nombre TEXT NOT NULL UNIQUE,
                    clave BLOB NOT NULL,
                    sal BLOB NOT NULL,
                    admin INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )

            val administrador = prepararDatos("admin", "Admin123!")
            administrador.put("admin", 1)

            db.insertOrThrow("usuarios", null, administrador)
        }

        override fun onUpgrade(
            db: SQLiteDatabase,
            oldVersion: Int,
            newVersion: Int
        ) {
            // nose
        }
    }

    // El registro crea cuentas y revisa.
    fun registrar(nombre: String, clave: String) {
        val usuario = normalizar(nombre)
        validarDatos(usuario, clave)

        base.writableDatabase.insertOrThrow(
            "usuarios",
            null,
            prepararDatos(usuario, clave)
        )
    }

    // Busca la cuenta y compara el hash de la contraseña.
    fun entrar(nombre: String, clave: String): Usuario {
        sesion = null

        base.readableDatabase.rawQuery(
            "SELECT * FROM usuarios WHERE nombre = ?",
            arrayOf(normalizar(nombre))
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val sal = cursor.getBlob(
                    cursor.getColumnIndexOrThrow("sal")
                )

                val claveGuardada = cursor.getBlob(
                    cursor.getColumnIndexOrThrow("clave")
                )

                val claveIngresada = generarHash(clave, sal)

                if (MessageDigest.isEqual(claveGuardada, claveIngresada)) {
                    val cuenta = Usuario(
                        cursor.getInt(
                            cursor.getColumnIndexOrThrow("id")
                        ),
                        cursor.getString(
                            cursor.getColumnIndexOrThrow("nombre")
                        ),
                        cursor.getInt(
                            cursor.getColumnIndexOrThrow("admin")
                        ) == 1
                    )

                    sesion = cuenta
                    return cuenta
                }
            }
        }

        throw IllegalArgumentException(
            "Usuario o contraseña incorrectos."
        )
    }

    //  Admin.
    fun listarUsuarios(): List<Usuario> {
        comprobarAdministrador()
        val usuarios = mutableListOf<Usuario>()

        base.readableDatabase.rawQuery(
            """
            SELECT id, nombre FROM usuarios
            WHERE admin = 0 ORDER BY nombre
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                usuarios.add(
                    Usuario(
                        cursor.getInt(0),
                        cursor.getString(1),
                        false
                    )
                )
            }
        }

        return usuarios
    }

    fun modificarUsuario(
        id: Int,
        nombre: String,
        nuevaClave: String
    ) {
        comprobarAdministrador()

        val usuario = normalizar(nombre)
        validarDatos(usuario, nuevaClave, permitirVacia = true)

        val valores = if (nuevaClave.isEmpty()) {
            ContentValues().apply {
                put("nombre", usuario)
            }
        } else {
            prepararDatos(usuario, nuevaClave)
        }

        val cambios = base.writableDatabase.update(
            "usuarios",
            valores,
            "id = ? AND admin = 0",
            arrayOf(id.toString())
        )

        require(cambios == 1) {
            "No se pudo modificar el usuario."
        }
    }

    fun eliminarUsuario(id: Int) {
        comprobarAdministrador()

        val cambios = base.writableDatabase.delete(
            "usuarios",
            "id = ? AND admin = 0",
            arrayOf(id.toString())
        )

        require(cambios == 1) {
            "No se pudo eliminar el usuario."
        }
    }

    fun cerrarSesion() {
        sesion = null
    }

    // Compruebar el permiso
    private fun comprobarAdministrador() {
        val cuenta = sesion

        check(cuenta != null && cuenta.admin) {
            "Necesitas iniciar sesión como administrador."
        }

        base.readableDatabase.rawQuery(
            "SELECT id FROM usuarios WHERE id = ? AND admin = 1",
            arrayOf(cuenta.id.toString())
        ).use { cursor ->
            check(cursor.moveToFirst()) {
                "La cuenta de administrador ya no existe."
            }
        }
    }

    // Define el usuario y la longitud de su contraseña.
    private fun normalizar(nombre: String): String {
        return nombre.trim().lowercase(Locale.ROOT)
    }

    private fun validarDatos(
        nombre: String,
        clave: String,
        permitirVacia: Boolean = false
    ) {
        require(nombre.matches(Regex("[a-z0-9_]{3,20}"))) {
            "El usuario debe tener de 3 a 20 letras sin acentos, números o guion bajo."
        }

        require(
            (permitirVacia && clave.isEmpty()) || clave.length >= 6
        ) {
            "La contraseña debe tener al menos 6 caracteres."
        }
    }

    // Prepara el registro sin guardar la contraseña como texto.
    private fun prepararDatos(
        nombre: String,
        clave: String
    ): ContentValues {
        val sal = ByteArray(16)
        SecureRandom().nextBytes(sal)

        return ContentValues().apply {
            put("nombre", nombre)
            put("sal", sal)
            put("clave", generarHash(clave, sal))
        }
    }

    private fun generarHash(
        clave: String,
        sal: ByteArray
    ): ByteArray {
        val especificacion = PBEKeySpec(
            clave.toCharArray(),
            sal,
            120_000,
            256
        )

        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(especificacion)
                .encoded
        } finally {
            especificacion.clearPassword()
        }
    }
}