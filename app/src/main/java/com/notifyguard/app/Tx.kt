package com.notifyguard.app

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Looks up user-visible text from string resources so that logic classes
 * (and unit tests) can produce localized text without holding a Context.
 */
object Tx {
    interface Resolver {
        fun string(@StringRes id: Int, args: Array<out Any?>): String
        fun plural(@PluralsRes id: Int, count: Int, args: Array<out Any?>): String
    }

    @Volatile
    var resolver: Resolver? = null

    /** Installs a resolver backed by the application context (follows the current locale). */
    fun init(context: Context) {
        val app = context.applicationContext
        resolver = object : Resolver {
            override fun string(id: Int, args: Array<out Any?>): String =
                if (args.isEmpty()) app.getString(id) else app.getString(id, *args)

            override fun plural(id: Int, count: Int, args: Array<out Any?>): String =
                app.resources.getQuantityString(id, count, *args)
        }
    }

    fun t(@StringRes id: Int, vararg args: Any?): String =
        (resolver ?: error("Tx is not initialised")).string(id, args)

    fun p(@PluralsRes id: Int, count: Int, vararg args: Any?): String =
        (resolver ?: error("Tx is not initialised")).plural(id, count, args)
}
