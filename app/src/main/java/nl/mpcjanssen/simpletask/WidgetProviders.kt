package nl.mpcjanssen.simpletask

import android.appwidget.AppWidgetProvider

/*
 * One AppWidgetProvider per widget grid size so the launcher's widget picker
 * offers every size from 2x2 up to 4x6.
 *
 * All providers share the implementation in MyAppWidgetProvider. The 2x2
 * provider is MyAppWidgetProvider itself so existing widget instances keep
 * working after an update.
 */

class Widget2x3 : MyAppWidgetProvider()
class Widget2x4 : MyAppWidgetProvider()
class Widget2x5 : MyAppWidgetProvider()
class Widget2x6 : MyAppWidgetProvider()
class Widget3x2 : MyAppWidgetProvider()
class Widget3x3 : MyAppWidgetProvider()
class Widget3x4 : MyAppWidgetProvider()
class Widget3x5 : MyAppWidgetProvider()
class Widget3x6 : MyAppWidgetProvider()
class Widget4x2 : MyAppWidgetProvider()
class Widget4x3 : MyAppWidgetProvider()
class Widget4x4 : MyAppWidgetProvider()
class Widget4x5 : MyAppWidgetProvider()
class Widget4x6 : MyAppWidgetProvider()

/** All widget providers, used when refreshing every widget on the home screen. */
val ALL_WIDGET_PROVIDERS: List<Class<out AppWidgetProvider>> = listOf(
    MyAppWidgetProvider::class.java,
    Widget2x3::class.java,
    Widget2x4::class.java,
    Widget2x5::class.java,
    Widget2x6::class.java,
    Widget3x2::class.java,
    Widget3x3::class.java,
    Widget3x4::class.java,
    Widget3x5::class.java,
    Widget3x6::class.java,
    Widget4x2::class.java,
    Widget4x3::class.java,
    Widget4x4::class.java,
    Widget4x5::class.java,
    Widget4x6::class.java,
)
