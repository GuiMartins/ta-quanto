package app.taquanto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.taquanto.ui.ajustes.AjustesTela
import app.taquanto.ui.buscar.BuscarTela
import app.taquanto.ui.mercados.MercadosTela
import app.taquanto.ui.tema.TaQuantoTema

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TaQuantoTema { Aplicativo() } }
    }
}

private enum class Aba(val rota: String, @StringRes val nome: Int, @DrawableRes val icone: Int) {
    BUSCAR("buscar", R.string.aba_buscar, R.drawable.ic_buscar),
    MERCADOS("mercados", R.string.aba_mercados, R.drawable.ic_mercado),
    AJUSTES("ajustes", R.string.aba_ajustes, R.drawable.ic_ajustes),
}

@Composable
private fun Aplicativo() {
    val navegacao = rememberNavController()
    val avisos = remember { SnackbarHostState() }
    val avisar: suspend (String) -> Unit = { avisos.showSnackbar(it) }

    Scaffold(
        snackbarHost = { SnackbarHost(avisos) },
        bottomBar = { Barra(navegacao) },
    ) { margens ->
        NavHost(
            navegacao,
            startDestination = Aba.BUSCAR.rota,
            modifier = Modifier.padding(margens).consumeWindowInsets(margens),
        ) {
            composable(Aba.BUSCAR.rota) {
                BuscarTela(avisar, { navegacao.abrir(Aba.MERCADOS) }, { navegacao.abrir(Aba.AJUSTES) })
            }
            composable(Aba.MERCADOS.rota) {
                MercadosTela(avisar, { navegacao.abrir(Aba.AJUSTES) })
            }
            composable(Aba.AJUSTES.rota) { AjustesTela() }
        }
    }
}

@Composable
private fun Barra(navegacao: NavHostController) {
    val atual by navegacao.currentBackStackEntryAsState()
    NavigationBar {
        Aba.entries.forEach { aba ->
            NavigationBarItem(
                selected = atual?.destination?.route == aba.rota,
                onClick = { navegacao.abrir(aba) },
                icon = { Icon(painterResource(aba.icone), contentDescription = null) },
                label = { Text(stringResource(aba.nome)) },
            )
        }
    }
}

/** Troca de aba sem empilhar telas e sem perder o que estava digitado. */
private fun NavHostController.abrir(aba: Aba) = navigate(aba.rota) {
    popUpTo(graph.startDestinationId) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
