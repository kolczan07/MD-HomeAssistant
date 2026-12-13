package pl.mdinstal.mdha

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

/** Pozostałe aplikacje monitora, jego fabryczny ekran i ustawienia Androida. */
class AppsActivity : BaseActivity() {
    private class Item(val label: String, val icon: Drawable?, val open: () -> Unit)

    private var items: List<Item> = emptyList()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)
            val item = items[position]
            view.findViewById<ImageView>(R.id.image_app).setImageDrawable(item.icon)
            view.findViewById<TextView>(R.id.text_app).text = item.label
            return view
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_apps)
        findViewById<TextView>(R.id.text_screen_title).text = "Aplikacje"
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        val grid = findViewById<GridView>(R.id.grid_apps)
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, position, _ ->
            try {
                items[position].open()
            } catch (error: Exception) {
                AppLog.add("Aplikacje: ${error.message}")
                Toast.makeText(this, Lang.tr("Nie można otworzyć"), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val manager = packageManager
        val homes = Launcher.otherHomes(this).map { info ->
            Item("Ekran: ${info.loadLabel(manager)}", info.loadIcon(manager)) {
                Launcher.open(this, info, home = true)
            }
        }
        val apps = Launcher.apps(this)
            .map { info ->
                Item(info.loadLabel(manager).toString(), info.loadIcon(manager)) {
                    Launcher.open(this, info, home = false)
                }
            }
            .sortedBy { it.label.lowercase() }
        val settings = Item("Ustawienia Androida", getDrawable(android.R.drawable.ic_menu_manage)) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
        items = homes + apps + settings
        adapter.notifyDataSetChanged()
    }
}
