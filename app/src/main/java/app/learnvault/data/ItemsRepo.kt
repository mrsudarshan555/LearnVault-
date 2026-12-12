package app.learnvault.data

import android.content.Context
import app.learnvault.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native replacement for the global ITEMS array of index.html. Items stay in Store (SharedPreferences),
 * but screens observe a StateFlow so item writes from the tracker, link flow and editor all redraw at once.
 */
object ItemsRepo {
    private var app: Context? = null
    private var storeRef: Store? = null
    private val _items = MutableStateFlow<List<JSONObject>>(emptyList())
    val items: StateFlow<List<JSONObject>> = _items.asStateFlow()

    @Synchronized
    fun init(ctx: Context) {
        if (storeRef == null) {
            val a = ctx.applicationContext
            app = a
            storeRef = Store(a)
            Store.onChange = { reload() }
        }
        reload()
    }

    fun context(): Context? = app
    fun store(): Store? = storeRef

    @Synchronized
    fun reload() {
        val s = storeRef ?: return
        _items.value = s.all().objList()
    }

    fun list(): List<JSONObject> = _items.value

    fun get(id: String): JSONObject? = storeRef?.get(id)

    fun add(o: JSONObject): Boolean = storeRef?.add(o) ?: false

    fun update(id: String, fields: JSONObject) {
        storeRef?.update(id, fields)
    }

    fun setMeta(id: String, fields: JSONObject) {
        storeRef?.update(id, fields)
    }

    fun setClass(id: String, cls: Int) {
        storeRef?.setClass(id, cls)
    }

    fun delete(id: String) {
        storeRef?.delete(id)
    }

    fun replaceAll(a: JSONArray) {
        storeRef?.replaceAll(a)
    }
}
