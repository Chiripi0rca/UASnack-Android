package mx.uasnack.app.ui.navegacion

import android.net.Uri

object Rutas {

    // Grafos: agrupan pantallas para poder borrarlas juntas de la pila
    const val ACCESO = "acceso"
    const val PRINCIPAL = "principal"

    // Pantallas del grafo de acceso (sin sesión)
    const val LOGIN = "login"
    const val REGISTRO = "registro"

    // Verificación recibe el correo en la ruta. Al ir en la ruta, el ViewModel lo lee de su
    // SavedStateHandle y no se pierde aunque Android cierre la app en segundo plano.
    const val ARG_CORREO = "correo"

    // Segundos que hay que esperar para poder reenviar el código. Desde Registro llegan los que
    // mandó el servidor (reenviar_en_segundos); desde Login es 0, porque el código anterior pudo
    // haber vencido y el usuario debe poder pedir otro de inmediato.
    const val ARG_REENVIAR_EN = "reenviarEn"
    const val VERIFICACION = "verificacion/{$ARG_CORREO}?$ARG_REENVIAR_EN={$ARG_REENVIAR_EN}"

    // Arma la ruta real de Verificación. Uri.encode evita que un carácter del correo rompa la ruta.
    fun verificacion(correo: String, reenviarEnSegundos: Int = 0) =
        "verificacion/${Uri.encode(correo)}?$ARG_REENVIAR_EN=$reenviarEnSegundos"

    // Pantallas del grafo principal (con sesión)
    const val TIENDAS = "tiendas"

    // Destinos de la barra inferior (#229). Pagos abre el Historial de pagos (#72).
    const val PEDIDOS = "pedidos"
    const val PAGOS = "pagos"
    const val PERFIL = "perfil"

    // Catálogo de una tienda (#48). Empieza con "tiendas/" para que la barra marque la pestaña Tiendas.
    const val ARG_ID_TIENDA = "idTienda"
    const val CATALOGO = "tiendas/{$ARG_ID_TIENDA}"
    fun catalogo(idTienda: Int) = "tiendas/$idTienda"

    // Detalle de un producto (#51)
    const val ARG_ID_PRODUCTO = "idProducto"
    const val PRODUCTO = "productos/{$ARG_ID_PRODUCTO}"
    fun producto(idProducto: Int) = "productos/$idProducto"

    // Carrito (#170)
    const val CARRITO = "carrito"

    // --- Sprint 03 (esqueleto) ---

    // Elección de retiro (#55): franja o "voy saliendo" para el carrito de una tienda
    const val RETIRO = "retiro/{$ARG_ID_TIENDA}"
    fun retiro(idTienda: Int) = "retiro/$idTienda"

    // HU-33 (Josef). Sin sesión, en el grafo de acceso: "Olvidé mi contraseña" manda el código y
    // "Nueva contraseña" recibe el correo en la ruta (como Verificación) para pedir código y contraseña.
    const val OLVIDE_PASSWORD = "olvide-password"
    const val NUEVA_PASSWORD = "nueva-password/{$ARG_CORREO}"
    fun nuevaPassword(correo: String) = "nueva-password/${Uri.encode(correo)}"

    // HU-33 (Josef). Con sesión, desde el botón de Perfil (#220). Empieza con "perfil/" para que
    // la barra siga marcando la pestaña Perfil.
    const val CAMBIAR_PASSWORD = "perfil/cambiar-password"

    // --- Sprint 04 (esqueleto) ---

    // Confirmación y pago (#195). Recibe de Elección de retiro la tienda, el modo y la franja.
    const val ARG_MODO_RETIRO = "modoRetiro"
    const val ARG_FRANJA = "franja"
    const val CONFIRMACION = "confirmacion/{$ARG_ID_TIENDA}?$ARG_MODO_RETIRO={$ARG_MODO_RETIRO}&$ARG_FRANJA={$ARG_FRANJA}"
    fun confirmacion(idTienda: Int, modoRetiro: String, franja: String?) =
        "confirmacion/$idTienda?$ARG_MODO_RETIRO=$modoRetiro&$ARG_FRANJA=${Uri.encode(franja.orEmpty())}"

    // Pedido confirmado (#196). Todo lo que muestra viaja en la ruta: la consulta del pedido
    // (GET /pedidos/{codigo}) llega hasta el Sprint 5. hora y fin van vacíos en "voy saliendo".
    const val ARG_CODIGO_PEDIDO = "codigoPedido"
    const val ARG_HORA = "hora"
    const val ARG_FIN = "fin"
    const val ARG_TIENDA = "tienda"
    const val ARG_TOTAL = "total"
    const val PEDIDO_CONFIRMADO = "pedido-confirmado/{$ARG_CODIGO_PEDIDO}" +
        "?$ARG_HORA={$ARG_HORA}&$ARG_FIN={$ARG_FIN}&$ARG_TIENDA={$ARG_TIENDA}&$ARG_TOTAL={$ARG_TOTAL}"
    fun pedidoConfirmado(
        codigoPedido: String,
        hora: String?,
        fin: String? = null,
        tienda: String? = null,
        total: String? = null
    ) = "pedido-confirmado/${Uri.encode(codigoPedido)}" +
        "?$ARG_HORA=${Uri.encode(hora.orEmpty())}" +
        "&$ARG_FIN=${Uri.encode(fin.orEmpty())}" +
        "&$ARG_TIENDA=${Uri.encode(tienda.orEmpty())}" +
        "&$ARG_TOTAL=${Uri.encode(total.orEmpty())}"

    // Métodos de pago (#191). Empieza con "pagos/" para que la barra siga marcando la pestaña Pagos.
    const val METODOS_PAGO = "pagos/metodos"
}
