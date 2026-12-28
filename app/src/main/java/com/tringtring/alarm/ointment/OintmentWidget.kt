package com.tringtring.alarm.ointment

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.tringtring.alarm.R
import com.tringtring.alarm.appContainer
import java.time.LocalDateTime

/** Widget voor het startscherm: welke zalf is vandaag aan de beurt. */
class OintmentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context.applicationContext))
    }

    companion object {
        fun updateAll(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx) ?: return
            val component = ComponentName(ctx, OintmentWidget::class.java)
            if (manager.getAppWidgetIds(component).isNotEmpty()) manager.updateAppWidget(component, views(ctx))
        }

        private fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.ointment_widget)
            v.setOnClickPendingIntent(R.id.ointment_root, OintmentReminder.openApp(ctx))
            val s = ctx.appContainer.settings.current.ointment
            val day = OintmentPlan.dayFor(s, OintmentPlan.today(LocalDateTime.now()))
            if (day == null) {
                v.setTextViewText(R.id.ointment_title, "Zalf")
                v.setTextViewText(R.id.ointment_name, "Reminder uit")
                v.setTextColor(R.id.ointment_name, ctx.getColor(R.color.ointment_text))
                v.setViewVisibility(R.id.ointment_done, View.GONE)
                return v
            }
            val done = OintmentPlan.isDone(s, day.date)
            v.setTextViewText(R.id.ointment_title, if (done) "Vandaag gesmeerd" else "Vandaag smeren")
            v.setTextViewText(R.id.ointment_name, day.ointment.label)
            v.setTextColor(
                R.id.ointment_name,
                ctx.getColor(if (day.ointment == Ointment.DERMOVATE) R.color.ointment_dermovate else R.color.ointment_tacrolimus),
            )
            v.setViewVisibility(R.id.ointment_done, if (done) View.GONE else View.VISIBLE)
            v.setOnClickPendingIntent(R.id.ointment_done, OintmentReminder.doneIntent(ctx, day.date, widget = true))
            return v
        }
    }
}
