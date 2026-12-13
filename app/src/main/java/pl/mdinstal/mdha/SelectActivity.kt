package pl.mdinstal.mdha

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** Wybór encji z Home Assistanta pokazywanych na monitorze. */
class SelectActivity : BaseActivity() {
    private var group = Group.LIGHTS
    private var all: List<Entity> = emptyList()
    private var hidden: Set<String> = emptySet()
    private var assistant: Set<String> = emptySet()
    private var shown: List<Entity> = emptyList()
    private val tabs = HashMap<Group, Button>()
    private val haListener = HaClient.Listener { status ->
        if (status == HaClient.Status.ONLINE && all.isEmpty()) load()
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView
                ?: layoutInflater.inflate(R.layout.item_select, parent, false)
            val entity = shown[position]
            val selected = entity.id in app.prefs.selection(group)
            view.findViewById<TextView>(R.id.text_select_name).text = entity.name
            view.findViewById<TextView>(R.id.text_select_id).text = entity.id
            view.findViewById<TextView>(R.id.text_select_mark).apply {
                text = if (selected) "Pokazywane" else "Ukryte"
                setTextColor(themed(if (selected) R.attr.mdSelected else R.attr.mdMuted))
            }
            return view
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setContentView(R.layout.activity_select)
        group = Group.entries.firstOrNull { it.key == intent.getStringExtra(EXTRA_GROUP) }
            ?: Group.LIGHTS
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        val column = findViewById<LinearLayout>(R.id.tabs)
        for (item in Group.entries) {
            val button = layoutInflater.inflate(R.layout.item_tab, column, false) as Button
            button.text = item.title
            button.setOnClickListener { select(item) }
            column.addView(button)
            tabs[item] = button
        }
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.emptyView = findViewById(R.id.text_empty)
        list.setOnItemClickListener { _, _, position, _ -> flip(shown[position].id) }
        findViewById<EditText>(R.id.edit_search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filter()
        })
        HaService.start(this)
        select(group)
    }

    override fun onStart() {
        super.onStart()
        app.ha.addListener(haListener)
        load()
    }

    override fun onStop() {
        app.ha.removeListener(haListener)
        app.entities.selectionChanged()
        super.onStop()
    }

    private fun load() {
        message(Lang.tr("Pobieram listę z Home Assistanta…"))
        app.ha.command(JSONObject().put("type", "config/entity_registry/list")) { registry ->
            // Ukryte i konfiguracyjne encje tylko zaśmiecałyby listę
            val entries = registry.result as? JSONArray
            hidden = if (entries == null) emptySet() else (0 until entries.length())
                .map { entries.getJSONObject(it) }
                .filter { !it.isNull("hidden_by") || it.optString("entity_category") == "diagnostic" }
                .map { it.optString("entity_id") }
                .toSet()
            assistant = if (entries == null) emptySet() else (0 until entries.length())
                .map { entries.getJSONObject(it) }
                .filter { it.optString("platform") == "music_assistant" }
                .map { it.optString("entity_id") }
                .toSet()
            app.ha.command(JSONObject().put("type", "get_states")) { reply ->
                val states = reply.result as? JSONArray
                if (!reply.ok || states == null) {
                    message(Lang.tr("Nie można pobrać listy: %s", reply.error))
                    return@command
                }
                all = (0 until states.length()).map {
                    val data = states.getJSONObject(it)
                    Entity(
                        data.optString("entity_id"),
                        data.optString("state"),
                        data.optJSONObject("attributes") ?: JSONObject(),
                    )
                }
                message("Nic nie pasuje")
                filter()
            }
        }
    }

    private fun select(next: Group) {
        group = next
        for ((item, button) in tabs) {
            val active = item == next
            button.setBackgroundResource(if (active) R.drawable.bg_orange else R.drawable.bg_card)
            button.setTextColor(themed(if (active) R.attr.mdOnAccent else R.attr.mdText))
        }
        filter()
    }

    private fun filter() {
        val query = findViewById<EditText>(R.id.edit_search).text.toString().trim()
        val selected = app.prefs.selection(group)
        shown = all
            .filter { it.domain in group.domains }
            .filter { it.id !in hidden || it.id in selected }
            .filter {
                query.isEmpty() || it.name.contains(query, ignoreCase = true) ||
                    it.id.contains(query, ignoreCase = true)
            }
            // Najpierw zaznaczone, potem rodzajami; czujniki temperatury przed pozostałymi
            .sortedWith(
                compareBy<Entity> { it.id !in selected }
                    .thenBy { rank(it) }
                    .thenBy { it.name.lowercase() }
            )
        adapter.notifyDataSetChanged()
        findViewById<ListView>(R.id.list).setSelection(0)
    }

    private fun rank(entity: Entity): Int {
        if (group == Group.MUSIC) return if (entity.id in assistant) 0 else 1
        val index = group.domains.indexOf(entity.domain) * 2
        return if (entity.domain == "sensor" && entity.text("device_class") != "temperature") {
            group.domains.size * 2
        } else {
            index
        }
    }

    private fun flip(id: String) {
        val selected = app.prefs.selection(group)
        app.prefs.setSelection(group, if (id in selected) selected - id else selected + id)
        adapter.notifyDataSetChanged()
    }

    private fun message(text: String) {
        findViewById<TextView>(R.id.text_empty).text = text
    }

    companion object {
        private const val EXTRA_GROUP = "group"

        fun intent(context: Context, group: Group): Intent =
            Intent(context, SelectActivity::class.java).putExtra(EXTRA_GROUP, group.key)
    }
}
