package pl.mdinstal.mdha

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.roundToInt

/** Lista świateł i przełączników. Przytrzymanie światła ustawia jasność. */
class LightsActivity : EntityScreen() {
    private var ids: List<String> = emptyList()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = ids.size
        override fun getItem(position: Int) = ids[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView
                ?: layoutInflater.inflate(R.layout.item_tile, parent, false)
            bind(view, ids[position])
            return view
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lights)
        setUpHeader(Lang.tr("Światła i przełączniki"))
        val grid = findViewById<GridView>(R.id.grid)
        grid.adapter = adapter
        grid.emptyView = findViewById(R.id.text_empty)
        grid.setOnItemClickListener { _, _, position, _ ->
            app.entities[ids[position]]?.let { app.entities.toggle(it) }
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            val entity = app.entities[ids[position]]
            if (entity != null && entity.available && entity.dimmable) {
                askBrightness(entity)
                true
            } else {
                false
            }
        }
    }

    override fun render() {
        ids = (app.prefs.selection(Group.LIGHTS) + app.prefs.selection(Group.SWITCHES)).distinct()
        adapter.notifyDataSetChanged()
        renderConnection()
    }

    private fun bind(view: View, id: String) {
        val entity = app.entities[id]
        val state = view.findViewById<TextView>(R.id.text_tile_state)
        val name = view.findViewById<TextView>(R.id.text_tile_name)
        val on = entity?.isOn == true
        view.setBackgroundResource(if (on) R.drawable.bg_tile_on else R.drawable.bg_card)
        view.findViewById<ImageView>(R.id.image_tile).apply {
            setImageResource(if (id.startsWith("light.")) R.drawable.ic_bulb else R.drawable.ic_power)
            backgroundTintList = ColorStateList.valueOf(
                if (on) getColor(R.color.yellow) else themed(R.attr.mdSecondary)
            )
            imageTintList = ColorStateList.valueOf(
                if (on) getColor(R.color.on_yellow) else themed(R.attr.mdMuted)
            )
        }
        name.text = entity?.name ?: id
        state.text = when {
            entity == null || !entity.available -> Lang.tr("Niedostępne")
            !on -> Lang.tr("Wyłączone")
            else -> entity.number("brightness")
                ?.let { Lang.tr("Włączone · %d%%", (it * 100 / 255).roundToInt()) }
                ?: Lang.tr("Włączone")
        }
        view.alpha = if (entity?.available == true) 1f else 0.5f
    }

    private fun askBrightness(entity: Entity) {
        val view = layoutInflater.inflate(R.layout.dialog_brightness, null)
        val bar = view.findViewById<SeekBar>(R.id.seek_brightness)
        val label = view.findViewById<TextView>(R.id.text_brightness)
        val start = ((entity.number("brightness") ?: 255.0) * 100 / 255).roundToInt()
        bar.progress = start
        label.text = "$start%"
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                label.text = "${progress.coerceAtLeast(1)}%"
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit

            override fun onStopTrackingTouch(bar: SeekBar) {
                app.entities.setBrightness(entity.id, bar.progress)
            }
        })
        AlertDialog.Builder(this)
            .setTitle(entity.name)
            .setView(view)
            .setPositiveButton("Zamknij", null)
            .show()
    }
}
