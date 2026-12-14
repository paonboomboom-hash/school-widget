package ru.schoolwidget

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var weekEdit: EditText
    private lateinit var bellsEdit: EditText
    private lateinit var winterSwitch: Switch
    private lateinit var status: TextView
    private val dots = ArrayList<View>()
    private var accent = 0

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 13f, color: Int = 0xFF9FB3D1.toInt(), bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(12), 0, dp(4))
        }

    private fun editor(text: String, lines: Int) = EditText(this).apply {
        setText(text)
        setTextColor(Color.WHITE)
        textSize = 13f
        typeface = Typeface.MONOSPACE
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        minLines = lines
        gravity = Gravity.TOP or Gravity.START
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xFF16264A.toInt()) }
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text; isAllCaps = false; setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accent = Prefs.accent(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(32))
        }
        root.addView(label("Моя неделя", 24f, Color.WHITE, true))
        root.addView(label("Вставьте всю неделю или заполните дни по одному. Предметы через запятую, кабинет после @, окно — тире."))

        weekEdit = editor(Prefs.week(this), 8)
        root.addView(weekEdit)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(button("Вставить") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (t.isNullOrBlank()) toast("Буфер пуст") else { weekEdit.setText(t); save() }
        }, lp)
        row.addView(button("Копировать") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Расписание", weekEdit.text.toString()))
            toast("Скопировано")
        }, lp)
        row.addView(button("Поделиться") {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, weekEdit.text.toString()),
                "Расписание"
            ))
        }, lp)
        root.addView(row)

        root.addView(label("Свой цвет"))
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Prefs.COLORS.forEach { col ->
            val d = View(this)
            val p = LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(12) }
            d.setOnClickListener { accent = col; refreshDots() }
            d.tag = col
            colors.addView(d, p); dots += d
        }
        root.addView(colors)
        refreshDots()

        winterSwitch = Switch(this).apply {
            text = "Зимнее оформление"; setTextColor(Color.WHITE); isChecked = Prefs.winter(this@MainActivity)
            setPadding(0, dp(16), 0, dp(4))
        }
        root.addView(winterSwitch)

        root.addView(label("Звонки (по строке на урок: «1: 08:00-08:40»)"))
        bellsEdit = editor(Prefs.bells(this), 6)
        root.addView(bellsEdit)

        root.addView(Button(this).apply {
            text = "Сохранить и обновить виджет"; isAllCaps = false
            setOnClickListener { save() }
        })
        root.addView(label("Если виджет не обновляется сам — разрешите приложению работать в фоне:"))
        root.addView(Button(this).apply {
            text = "Разрешить работу в фоне"; isAllCaps = false
            setOnClickListener { allowBackground() }
        })
        status = label("", 13f, 0xFF5EEAD4.toInt())
        root.addView(status)
        root.addView(label("Чтобы добавить виджет: долгое нажатие на рабочем столе → Виджеты → «Расписание».", 12f))

        setContentView(ScrollView(this).apply { addView(root); isFillViewport = true })
    }

    private fun refreshDots() {
        dots.forEach { v ->
            val col = v.tag as Int
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(col)
                if (col == accent) setStroke(dp(3), Color.WHITE)
            }
        }
    }

    private fun allowBackground() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(android.net.Uri.parse("package:$packageName"))
                )
            }
        } catch (e: Exception) {
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.parse("package:$packageName")))
        }
        toast("Ещё: Настройки → Батарея → Запуск приложений → Расписание → «Вручную», включить всё")
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun save() {
        Prefs.save(this, weekEdit.text.toString(), bellsEdit.text.toString(), accent, winterSwitch.isChecked)
        val days = ScheduleParser.parse(weekEdit.text.toString()).size
        val bells = ScheduleParser.parseBells(bellsEdit.text.toString()).size
        status.text = "Сохранено: дней — $days, звонков — $bells"
        ScheduleWidget.updateAll(this)
    }

    override fun onPause() {
        super.onPause()
        if (::weekEdit.isInitialized) save()
    }
}
