package org.nathalaunch.launcher.test;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.RemoteViews;

/** Uses only Android framework classes so the test APK can run as a separate provider process. */
public class TestWidget extends AppWidgetProvider {
    static SharedPreferences state(Context context, int id) {
        return context.getSharedPreferences("widget_" + id, Context.MODE_PRIVATE);
    }

    static void render(Context context, int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        Bundle size = manager.getAppWidgetOptions(id);
        SharedPreferences values = state(context, id);
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.test_widget);
        view.setTextViewText(R.id.status, context.getString(R.string.test_widget_status,
                values.getInt("setup", 0), values.getInt("count", 0)));
        view.setTextViewText(R.id.dimensions, context.getString(R.string.test_widget_dimensions,
                size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)));
        Intent increment = new Intent(context, TestWidget.class).setAction("tap")
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        view.setOnClickPendingIntent(R.id.counter,
                PendingIntent.getBroadcast(context, id, increment, PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, view);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if ("tap".equals(intent.getAction())) {
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
            SharedPreferences values = state(context, id);
            values.edit().putInt("count", values.getInt("count", 0) + 1).apply();
            render(context, id);
        } else {
            super.onReceive(context, intent);
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) render(context, id);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context, id);
    }

    @Override public void onDeleted(Context context, int[] ids) {
        for (int id : ids) state(context, id).edit().clear().apply();
    }
}
