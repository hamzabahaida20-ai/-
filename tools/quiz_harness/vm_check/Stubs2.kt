package androidx.lifecycle
import kotlinx.coroutines.*
import java.util.concurrent.Executors
open class ViewModel
private val mainLike = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
private val scopes = java.util.WeakHashMap<ViewModel, CoroutineScope>()
val ViewModel.viewModelScope: CoroutineScope get() = synchronized(scopes) { scopes.getOrPut(this) { CoroutineScope(SupervisorJob() + mainLike) } }
interface ViewModelProvider { interface Factory }
