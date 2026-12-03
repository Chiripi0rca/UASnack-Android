package mx.uasnack.app.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.first
import mx.uasnack.app.data.repositorio.SesionRepository
import mx.uasnack.app.ui.acceso.LoginPantalla
import mx.uasnack.app.ui.acceso.RegistroPantalla
import mx.uasnack.app.ui.acceso.VerificacionPantalla
import mx.uasnack.app.ui.catalogo.CatalogoPantalla
import mx.uasnack.app.ui.catalogo.DetalleProductoPantalla
import mx.uasnack.app.ui.componentes.PantallaPendiente
import mx.uasnack.app.ui.pedido.CarritoPantalla
import mx.uasnack.app.ui.pedido.EleccionRetiroPantalla
import mx.uasnack.app.ui.tiendas.TiendasPantalla
import mx.uasnack.app.ui.perfil.PerfilPantalla
import mx.uasnack.app.ui.acceso.OlvidePasswordPantalla
import mx.uasnack.app.ui.acceso.NuevaPasswordPantalla
import mx.uasnack.app.ui.perfil.CambiarPasswordPantalla
import mx.uasnack.app.ui.pedido.ConfirmacionPagoPantalla
import mx.uasnack.app.ui.pedido.PedidoConfirmadoPantalla
import mx.uasnack.app.ui.pagos.HistorialPagosPantalla
import mx.uasnack.app.ui.pagos.MetodosPagoPantalla

// Todas las pantallas de la app y cómo se pasa de una a otra.
// sesionRepository: se usa para saber, al abrir la app, si ya hay una sesión guardada (#161).
@Composable
fun NavegacionUASnack(sesionRepository: SesionRepository) {
    // ¿Hay sesión guardada? null mientras se lee DataStore; después true o false.
    // produceState corre el bloque una sola vez y redibuja la pantalla cuando cambia "value".
    // first() espera a que DataStore lea el disco y toma el token guardado (o null).
    val haySesion = produceState<Boolean?>(initialValue = null) {
        value = sesionRepository.tokenGuardado().first() != null
    }.value

    // Mientras se lee DataStore (unos milisegundos) no se dibuja nada: solo se ve el fondo del tema.
    // Si se dibujara el NavHost antes, quien ya tenía sesión vería un parpadeo del login.
    if (haySesion == null) return

    val navController = rememberNavController()

    // Con sesión guardada la app abre directo en el grafo principal (Tiendas);
    // sin sesión, en el grafo de acceso (Login).
    NavHost(
        navController = navController,
        startDestination = if (haySesion) Rutas.PRINCIPAL else Rutas.ACCESO
    ) {

        // Grafo de acceso: pantallas para quien no tiene sesión
        navigation(startDestination = Rutas.LOGIN, route = Rutas.ACCESO) {

            composable(Rutas.LOGIN) {
                LoginPantalla(
                    alIniciarSesion = {
                        navController.entrarAlPrincipal()
                    },
                    alIrARegistro = {
                        navController.navigate(Rutas.REGISTRO)
                    },
                    alIrAVerificacion = { correo ->
                        navController.navigate(Rutas.verificacion(correo))
                    },
                    alOlvidarPassword = {
                        navController.navigate(Rutas.OLVIDE_PASSWORD)
                    }
                )
            }

            composable(Rutas.REGISTRO) {
                RegistroPantalla(
                    alCrearCuenta = { correo, reenviarEnSegundos ->
                        navController.navigate(Rutas.verificacion(correo, reenviarEnSegundos))
                    },
                    alIrALogin = { navController.popBackStack() }
                )
            }

            composable(
                route = Rutas.VERIFICACION,
                arguments = listOf(
                    navArgument(Rutas.ARG_CORREO) { type = NavType.StringType },
                    navArgument(Rutas.ARG_REENVIAR_EN) {
                        type = NavType.IntType
                        defaultValue = 0
                    }
                )
            ) {
                VerificacionPantalla(alVerificar = { navController.entrarAlPrincipal() })
            }
            // Recuperación de contraseña: solicitar código por correo.
            composable(Rutas.OLVIDE_PASSWORD) {

                OlvidePasswordPantalla(

                    alVolverLogin = {
                        navController.popBackStack()
                    },

                    alIrANuevaPassword = { correo ->

                        navController.navigate(
                            Rutas.nuevaPassword(correo)
                        )
                    }
                )
            }

            // Recuperación de contraseña: introducir código y contraseña nueva.
            composable(
                route = Rutas.NUEVA_PASSWORD,
                arguments = listOf(
                    navArgument(Rutas.ARG_CORREO) {
                        type = NavType.StringType
                    }
                )
            ) {

                NuevaPasswordPantalla(

                    alVolverARecuperacion = {
                        navController.popBackStack()
                    },

                    alIrALogin = {

                        navController.navigate(Rutas.LOGIN) {

                            popUpTo(Rutas.LOGIN) {
                                inclusive = false
                            }

                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        // Grafo principal: pantallas para quien ya inició sesión.
        // Cada pantalla va dentro de ConBarraInferior para que tenga la barra de navegación (#229).
        navigation(startDestination = Rutas.TIENDAS, route = Rutas.PRINCIPAL) {
            composable(Rutas.TIENDAS) {
                ConBarraInferior(navController) {
                    TiendasPantalla(alAbrirTienda = { idTienda -> navController.navigate(Rutas.catalogo(idTienda)) })
                }
            }

            // Catálogo de una tienda (#48): el id va en la ruta y el ViewModel lo lee de SavedStateHandle
            composable(
                route = Rutas.CATALOGO,
                arguments = listOf(navArgument(Rutas.ARG_ID_TIENDA) { type = NavType.IntType })
            ) {
                ConBarraInferior(navController) {
                    CatalogoPantalla(
                        alAbrirProducto = { idProducto -> navController.navigate(Rutas.producto(idProducto)) },
                        alVolver = { navController.popBackStack() },
                        // Desde la #170 ya hay a dónde ir: aparece el botón "Ver carrito"
                        alIrACarrito = { navController.navigate(Rutas.CARRITO) }
                    )
                }
            }

            // Detalle de producto (#51)
            composable(
                route = Rutas.PRODUCTO,
                arguments = listOf(navArgument(Rutas.ARG_ID_PRODUCTO) { type = NavType.IntType })
            ) {
                ConBarraInferior(navController) {
                    DetalleProductoPantalla(alVolver = { navController.popBackStack() })
                }
            }

            // Carrito (#170)
            composable(Rutas.CARRITO) {
                ConBarraInferior(navController) {
                    CarritoPantalla(
                        // Al quitar la última línea (o "Agregar más productos"): al catálogo de esa tienda,
                        // sacando Carrito de la pila para que atrás no regrese a un carrito vacío
                        alRegresarACatalogo = { idTienda ->
                            navController.navigate(Rutas.catalogo(idTienda)) {
                                popUpTo(Rutas.CARRITO) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        alIrATiendas = {
                            navController.navigate(Rutas.TIENDAS) {
                                popUpTo(Rutas.TIENDAS)
                                launchSingleTop = true
                            }
                        },
                        alContinuar = { idTienda -> navController.navigate(Rutas.retiro(idTienda)) }
                    )
                }
            }

            // Elección de retiro (#55)
            composable(
                route = Rutas.RETIRO,
                arguments = listOf(
                    navArgument(Rutas.ARG_ID_TIENDA) {
                        type = NavType.IntType
                    }
                )
            ) { entrada ->

                val idTienda = checkNotNull(
                    entrada.arguments?.getInt(Rutas.ARG_ID_TIENDA)
                )

                ConBarraInferior(navController) {
                    EleccionRetiroPantalla(
                        alVolver = {
                            navController.popBackStack()
                        },
                        alContinuar = { modoRetiro, franja ->

                            navController.navigate(
                                Rutas.confirmacion(
                                    idTienda = idTienda,
                                    modoRetiro = modoRetiro,
                                    franja = franja
                                )
                            )
                        }
                    )
                }
            }

            // Confirmación y pago (#195).
            composable(
                route = Rutas.CONFIRMACION,
                arguments = listOf(
                    navArgument(Rutas.ARG_ID_TIENDA) {
                        type = NavType.IntType
                    },
                    navArgument(Rutas.ARG_MODO_RETIRO) {
                        type = NavType.StringType
                    },
                    navArgument(Rutas.ARG_FRANJA) {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) {

                ConBarraInferior(navController) {

                    ConfirmacionPagoPantalla(
                        alVolver = {
                            navController.popBackStack()
                        },
                        alPedidoConfirmado = { confirmado ->

                            navController.navigate(
                                Rutas.pedidoConfirmado(
                                    codigoPedido = confirmado.codigoPedido,
                                    hora = confirmado.hora,
                                    fin = confirmado.fin,
                                    tienda = confirmado.tienda,
                                    total = confirmado.total
                                )
                            ) {
                                // El pedido ya fue creado; no regresar al carrito
                                // como si todavía no existiera.
                                popUpTo(Rutas.CARRITO) {
                                    inclusive = true
                                }

                                launchSingleTop = true
                            }
                        }
                    )
                }
            }

            // Pedido confirmado (#196). Los datos llegan en la ruta; los vacíos se toman como null.
            composable(
                route = Rutas.PEDIDO_CONFIRMADO,
                arguments = listOf(
                    navArgument(Rutas.ARG_CODIGO_PEDIDO) { type = NavType.StringType },
                    navArgument(Rutas.ARG_HORA) { type = NavType.StringType; defaultValue = "" },
                    navArgument(Rutas.ARG_FIN) { type = NavType.StringType; defaultValue = "" },
                    navArgument(Rutas.ARG_TIENDA) { type = NavType.StringType; defaultValue = "" },
                    navArgument(Rutas.ARG_TOTAL) { type = NavType.StringType; defaultValue = "" }
                )
            ) { entrada ->
                val argumentos = entrada.arguments
                fun argumento(nombre: String) = argumentos?.getString(nombre)?.takeIf { it.isNotBlank() }

                ConBarraInferior(navController) {
                    PedidoConfirmadoPantalla(
                        codigoPedido = argumento(Rutas.ARG_CODIGO_PEDIDO).orEmpty(),
                        horaInicio = argumento(Rutas.ARG_HORA),
                        horaFin = argumento(Rutas.ARG_FIN),
                        tienda = argumento(Rutas.ARG_TIENDA),
                        total = argumento(Rutas.ARG_TOTAL),
                        // Al inicio (Tiendas), sacando de la pila todo lo del pedido ya pagado
                        alIrAlInicio = {
                            navController.navigate(Rutas.TIENDAS) {
                                popUpTo(Rutas.TIENDAS) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }

            // Destinos de la barra que aún no tienen pantalla (#229)
            composable(Rutas.PEDIDOS) { ConBarraInferior(navController) { PantallaPendiente("Pedidos") } }
            // Historial de pagos (#72). Desde ahí se abre Métodos de pago (#191).
            composable(Rutas.PAGOS) {
                ConBarraInferior(navController) {
                    HistorialPagosPantalla(alIrAMetodosPago = { navController.navigate(Rutas.METODOS_PAGO) })
                }
            }
            // Métodos de pago (#191).
            composable(Rutas.METODOS_PAGO) { ConBarraInferior(navController) { MetodosPagoPantalla() } }
            composable(Rutas.PERFIL) {
                ConBarraInferior(navController) {
                    PerfilPantalla(
                        alCambiarPassword = {
                            navController.navigate(Rutas.CAMBIAR_PASSWORD)
                        },
                        alCerrarSesion = {
                            navController.navigate(Rutas.ACCESO) {
                                popUpTo(Rutas.PRINCIPAL) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }
            // Cambiar contraseña desde Perfil (#216).
            composable(Rutas.CAMBIAR_PASSWORD) {

                ConBarraInferior(navController) {

                    CambiarPasswordPantalla(

                        alVolverPerfil = {
                            navController.popBackStack()
                        }
                    )
                }
            }
        }
    }
}

// Va al grafo principal y borra todo el grafo de acceso,
// así el botón atrás no regresa al login, al registro ni a la verificación.
private fun NavController.entrarAlPrincipal() {
    navigate(Rutas.PRINCIPAL) {
        popUpTo(Rutas.ACCESO) { inclusive = true }
    }
}
