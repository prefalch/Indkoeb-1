package dk.indkobsliste

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// ---------- Data ----------

data class Item(val id: String, val name: String)
data class Store(val id: String, val name: String, val items: List<Item>)

fun newId(): String = UUID.randomUUID().toString()

object Storage {
    private const val PREFS = "indkoeb"
    private const val KEY = "stores"

    fun load(ctx: Context): List<Store> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val items = s.getJSONArray("items")
                Store(
                    s.getString("id"),
                    s.getString("name"),
                    (0 until items.length()).map { j ->
                        val it = items.getJSONObject(j)
                        Item(it.getString("id"), it.getString("name"))
                    }
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, stores: List<Store>) {
        val arr = JSONArray()
        stores.forEach { s ->
            val items = JSONArray()
            s.items.forEach { items.put(JSONObject().put("id", it.id).put("name", it.name)) }
            arr.put(JSONObject().put("id", s.id).put("name", s.name).put("items", items))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}

// ---------- Activity ----------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (dark) {
                darkColorScheme(primary = Color(0xFF6FCF9A), onPrimary = Color(0xFF0D1A13))
            } else {
                lightColorScheme(primary = Color(0xFF1F4D3A), background = Color(0xFFEEF2EE))
            }
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App()
                }
            }
        }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var stores by remember { mutableStateOf(Storage.load(ctx)) }
    var currentId by rememberSaveable { mutableStateOf<String?>(null) }

    fun update(new: List<Store>) {
        stores = new
        Storage.save(ctx, new)
    }

    val current = stores.firstOrNull { it.id == currentId }
    BackHandler(enabled = current != null) { currentId = null }

    if (current == null) {
        StoreListScreen(
            stores = stores,
            onOpen = { currentId = it },
            onAdd = { name -> update(stores + Store(newId(), name, emptyList())) }
        )
    } else {
        StoreScreen(
            store = current,
            onBack = { currentId = null },
            onAddItem = { name ->
                update(stores.map { if (it.id == current.id) it.copy(items = it.items + Item(newId(), name)) else it })
            },
            onBought = { itemId ->
                update(stores.map { if (it.id == current.id) it.copy(items = it.items.filter { i -> i.id != itemId }) else it })
            },
            onDeleteStore = {
                currentId = null
                update(stores.filter { it.id != current.id })
            }
        )
    }
}

// ---------- Screens ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreListScreen(stores: List<Store>, onOpen: (String) -> Unit, onAdd: (String) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Mine butikker", fontWeight = FontWeight.ExtraBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp)) {
            AddField(placeholder = "Ny butik, fx Netto", button = "Opret", onAdd = onAdd)
            Spacer(Modifier.height(16.dp))
            if (stores.isEmpty()) {
                Text(
                    "Du har ingen butikker endnu.\nOpret en butik ovenfor for at komme i gang.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(stores, key = { it.id }) { store ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(store.id) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(store.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text("${store.items.size} varer", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    store: Store,
    onBack: () -> Unit,
    onAddItem: (String) -> Unit,
    onBought: (String) -> Unit,
    onDeleteStore: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(store.name, fontWeight = FontWeight.ExtraBold, maxLines = 1) },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ Tilbage") } },
                actions = {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Slet butik", color = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp)) {
            AddField(placeholder = "Tilføj vare", button = "Tilføj", onAdd = onAddItem)
            Spacer(Modifier.height(16.dp))
            if (store.items.isEmpty()) {
                Text(
                    "Listen er tom.\nTilføj de varer, du skal købe i ${store.name}.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            } else {
                Text(
                    "Stryg en vare til siden, når du har købt den.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(store.items, key = { it.id }) { item ->
                    SwipeItem(name = item.name, onBought = { onBought(item.id) })
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Slet ${store.name}?") },
            text = { Text("Butikken og alle dens varer bliver slettet.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDeleteStore() }) {
                    Text("Slet", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuller") } }
        )
    }
}

// ---------- Components ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeItem(name: String, onBought: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onBought()
                true
            } else false
        }
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFC0392B))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Købt", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
        }
    ) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(18.dp))
        }
    }
}

@Composable
fun AddField(placeholder: String, button: String, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun submit() {
        val v = text.trim()
        if (v.isNotEmpty()) {
            onAdd(v)
            text = ""
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(placeholder) },
            singleLine = true,
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() })
        )
        Button(onClick = { submit() }) { Text(button) }
    }
}
