package app.taquanto.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.taquanto.TaQuantoApp

/** Fábrica de ViewModels com acesso às dependências do app. */
inline fun <reified VM : ViewModel> fabrica(crossinline criar: (TaQuantoApp) -> VM): ViewModelProvider.Factory =
    viewModelFactory {
        initializer { criar(checkNotNull(this[APPLICATION_KEY]) as TaQuantoApp) }
    }
