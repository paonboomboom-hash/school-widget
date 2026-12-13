package ru.schoolwidget

import android.content.Context

object Prefs {
    private const val FILE = "school"

    // Расписание 6б (по умолчанию). "—" = пустой слот. Кабинет после @, группы через "/".
    val DEFAULT_WEEK = """
Пн: —, —, —, —, —, Ров2с @101д, Англ.яз @121д/108е, Рус.яз @207д, Лит-ра @207д, Матем @107е, Ист @202д, Физ-ра @Зал 3.1
Вт: —, —, —, —, —, —, Рус.яз @207д, Лит-ра @207д, Рус.яз @207д, Био @219д, Матем @107е, Ист @202д
Ср: —, —, —, —, —, —, Англ.яз @121д/205е, Гео @101д, Труд @106в/101в, Труд @106в/101в, Матем @107е
Чт: —, —, —, —, —, Рмг2с @101д, Англ.яз @121д/108е, Рус.яз @207д, Лит-ра @207д, Изо @209д, Матем @107е, Физ-ра @Зал 3.1
Пт: —, —, —, —, —, —, Рус.яз @207д, Физ-ра @Зал 3.1, Рус.яз @207д, Матем @107е, Муз @2306, Ист @202д
""".trim()

    val DEFAULT_BELLS = """
1: 08:00-08:40
2: 09:00-09:40
3: 10:00-10:40
4: 10:55-11:35
5: 11:50-12:30
6: 12:40-13:20
7: 13:35-14:15
8: 14:35-15:15
9: 15:30-16:10
10: 16:25-17:05
11: 17:15-17:55
12: 18:05-18:45
""".trim()

    val COLORS = intArrayOf(
        0xFF5EEAD4.toInt(), 0xFF60A5FA.toInt(), 0xFFC4A1FF.toInt(),
        0xFFF472B6.toInt(), 0xFFFB923C.toInt(), 0xFFFDE047.toInt()
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun week(ctx: Context): String = sp(ctx).getString("week", DEFAULT_WEEK) ?: DEFAULT_WEEK
    fun bells(ctx: Context): String = sp(ctx).getString("bells", DEFAULT_BELLS) ?: DEFAULT_BELLS
    fun accent(ctx: Context): Int = sp(ctx).getInt("accent", COLORS[0])
    fun winter(ctx: Context): Boolean = sp(ctx).getBoolean("winter", true)

    fun save(ctx: Context, week: String, bells: String, accent: Int, winter: Boolean) {
        sp(ctx).edit().putString("week", week).putString("bells", bells)
            .putInt("accent", accent).putBoolean("winter", winter).apply()
    }
}
