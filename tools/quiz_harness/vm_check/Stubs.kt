package androidx.compose.runtime
import kotlin.reflect.KProperty
interface MutableState<T> { var value: T }
class SnapState<T>(@Volatile override var value: T) : MutableState<T>
fun <T> mutableStateOf(v: T): MutableState<T> = SnapState(v)
fun mutableIntStateOf(v: Int): MutableState<Int> = SnapState(v)
operator fun <T> MutableState<T>.getValue(o: Any?, p: KProperty<*>): T = value
operator fun <T> MutableState<T>.setValue(o: Any?, p: KProperty<*>, v: T) { value = v }
fun <K, V> mutableStateMapOf(): MutableMap<K, V> = java.util.concurrent.ConcurrentHashMap()
