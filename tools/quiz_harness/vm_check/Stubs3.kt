package androidx.lifecycle.viewmodel
import androidx.lifecycle.*
class CreationExtras
class InitializerViewModelFactoryBuilder { var made: (() -> ViewModel)? = null }
fun viewModelFactory(b: InitializerViewModelFactoryBuilder.() -> Unit): ViewModelProvider.Factory { InitializerViewModelFactoryBuilder().b(); return object : ViewModelProvider.Factory {} }
inline fun <reified VM : ViewModel> InitializerViewModelFactoryBuilder.initializer(noinline f: CreationExtras.() -> VM) {}
