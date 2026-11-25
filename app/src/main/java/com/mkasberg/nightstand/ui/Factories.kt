package com.mkasberg.nightstand.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkasberg.nightstand.AppContainer

/** Creates (or reuses) a ViewModel whose dependencies come from [container]; no DI framework. */
@Composable
inline fun <reified VM : ViewModel> containerViewModel(
    container: AppContainer,
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM = viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
