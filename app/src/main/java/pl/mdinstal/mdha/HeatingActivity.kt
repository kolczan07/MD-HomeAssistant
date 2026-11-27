package pl.mdinstal.mdha

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Dwie kolumny: ciepła woda i ogrzewanie domu. */
class HeatingActivity : EntityScreen() {
    private lateinit var water: Column
    private lateinit var heating: Column

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_heating)
        setUpHeader("CWU i ogrzewanie", Group.WATER)
        water = Column(findViewById(R.id.column_water), Group.WATER, "Ciepła woda (CWU)")
        heating = Column(findViewById(R.id.column_heating), Group.HEATING, "Ogrzewanie domu")
    }

    override fun render() {
        water.render()
        heating.render()
        renderConnection()
    }

    private inner class Column(
        private val root: View,
        private val group: Group,
        private val heading: String,
    ) {
        private val rows = root.findViewById<LinearLayout>(R.id.rows)
        private val rowViews = LinkedHashMap<String, View>()
        private var primaryId: String? = null
        private val titleView = root.findViewById<TextView>(R.id.text_column_title)
        private val big = root.findViewById<TextView>(R.id.text_big)
        private val source = root.findViewById<TextView>(R.id.text_source)
        private val control = root.findViewById<View>(R.id.control)
        private val target = root.findViewById<TextView>(R.id.text_target)
        private val mode = root.findViewById<Button>(R.id.button_mode)
        private val empty = root.findViewById<Button>(R.id.button_empty)

        init {
            root.findViewById<View>(R.id.button_minus).setOnClickListener {
                primaryId?.let { app.entities.adjust(it, -1) }
            }
            root.findViewById<View>(R.id.button_plus).setOnClickListener {
                primaryId?.let { app.entities.adjust(it, 1) }
            }
            empty.setOnClickListener {
                startActivity(SelectActivity.intent(this@HeatingActivity, group))
            }
            mode.setOnClickListener {
                primaryId?.let { app.entities[it] }?.let { askMode(it) }
            }
        }

        fun render() {
            val ids = app.prefs.selection(group)
            show(empty, ids.isEmpty())
            val known = ids.mapNotNull { app.entities[it] }
            // Główny element wybieramy po nazwie encji, więc nie zmienia się, gdy znika z HA
            primaryId = ids.firstOrNull { it.startsWith("climate.") || it.startsWith("water_heater.") }
                ?: ids.firstOrNull { it.startsWith("number.") || it.startsWith("input_number.") }
            val primary = primaryId?.let { app.entities[it] }

            // Duża liczba: pomiar z termostatu, a bez niego czujnik temperatury
            val sensor = if (primary?.isThermostat == true && primary.number("current_temperature") != null) {
                null
            } else {
                known.firstOrNull { it.domain == "sensor" && it.text("device_class") == "temperature" }
                    ?: known.firstOrNull { it.domain == "sensor" }
            }
            val heats = primary?.text("hvac_action") == "heating"
            titleView.text = if (heats) "$heading · grzeje" else heading
            val reading = sensor?.reading() ?: primary?.takeIf { it.isThermostat }?.reading()
            big.text = reading ?: "—"
            show(big, ids.isNotEmpty())
            source.text = sensor?.name ?: primary?.name ?: ""
            show(source, ids.isNotEmpty())

            val value = primary?.let { app.entities.target(it) }
            show(control, value != null)
            if (primary != null && value != null) {
                val formatted = Format.value(value, primary.setpoint()?.unit ?: "")
                target.text = "Zadana $formatted"
            }
            val modes = primary?.let { modesOf(it) }.orEmpty()
            show(mode, modes.isNotEmpty())
            if (primary != null) {
                val current = if (primary.domain == "climate") primary.state
                else primary.text("operation_mode") ?: primary.state
                mode.text = "Tryb: ${Format.mode(current)}"
            }

            renderRows(ids.filter { it != primaryId && it != sensor?.id })
        }

        private fun renderRows(ids: List<String>) {
            // Wiersze tworzymy tylko po zmianie listy, żeby dotknięcie nie ginęło przy odświeżaniu
            if (rowViews.keys.toList() != ids) {
                rows.removeAllViews()
                rowViews.clear()
                for (id in ids) {
                    val row = layoutInflater.inflate(R.layout.item_row, rows, false)
                    row.findViewById<View>(R.id.button_row_minus).setOnClickListener {
                        app.entities.adjust(id, -1)
                    }
                    row.findViewById<View>(R.id.button_row_plus).setOnClickListener {
                        app.entities.adjust(id, 1)
                    }
                    row.findViewById<View>(R.id.button_row_toggle).setOnClickListener {
                        app.entities[id]?.let { app.entities.toggle(it) }
                    }
                    row.findViewById<View>(R.id.text_row_name).setOnClickListener {
                        app.entities[id]?.takeIf { modesOf(it).isNotEmpty() }?.let { askMode(it) }
                    }
                    rows.addView(row)
                    rowViews[id] = row
                }
            }
            for ((id, row) in rowViews) {
                val entity = app.entities[id]
                val value = entity?.let { app.entities.target(it) }
                val toggle = row.findViewById<Button>(R.id.button_row_toggle)
                row.findViewById<TextView>(R.id.text_row_name).text = entity?.name ?: id
                row.findViewById<TextView>(R.id.text_row_value).text = when {
                    entity == null || !entity.available -> "niedostępne"
                    entity.isToggle -> ""
                    entity.isThermostat -> listOfNotNull(
                        entity.reading(),
                        value?.let { "→ " + Format.value(it, "°C") },
                    ).joinToString(" ").ifEmpty { Format.mode(entity.state) }
                    value != null -> Format.value(value, entity.unit)
                    else -> entity.reading() ?: entity.state
                }
                show(row.findViewById(R.id.button_row_minus), value != null)
                show(row.findViewById(R.id.button_row_plus), value != null)
                show(toggle, entity?.isToggle == true && entity.available)
                toggle.text = if (entity?.isOn == true) "Włączone" else "Wyłączone"
                toggle.setBackgroundResource(
                    if (entity?.isOn == true) R.drawable.bg_yellow else R.drawable.bg_secondary
                )
                toggle.setTextColor(
                    getColor(if (entity?.isOn == true) R.color.on_yellow else R.color.text)
                )
            }
        }
    }

    private fun modesOf(entity: Entity): List<String> = when {
        !entity.available -> emptyList()
        entity.domain == "climate" -> entity.list("hvac_modes")
        entity.domain == "water_heater" -> entity.list("operation_list")
        else -> emptyList()
    }

    private fun askMode(entity: Entity) {
        val modes = modesOf(entity)
        AlertDialog.Builder(this)
            .setTitle(entity.name)
            .setItems(modes.map { Format.mode(it) }.toTypedArray()) { _, which ->
                app.entities.setMode(entity, modes[which])
            }
            .show()
    }

    private fun show(view: View, visible: Boolean) {
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }
}
