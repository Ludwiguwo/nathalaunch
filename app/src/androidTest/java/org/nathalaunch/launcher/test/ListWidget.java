package org.nathalaunch.launcher.test;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Build;
import android.widget.RemoteViews;

/** Exercises optional configuration and nested scrolling with Android 12 collection items. */
public class ListWidget extends AppWidgetProvider {
    static void render(Context context, int id) {
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.test_list_widget);
        int setup = TestWidget.state(context, id).getInt("setup", 0);
        view.setTextViewText(R.id.status, context.getString(R.string.test_list_status, setup));
        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews.RemoteCollectionItems.Builder list = new RemoteViews.RemoteCollectionItems.Builder();
            for (int i = 1; i <= 25; i++) {
                RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.test_list_row);
                row.setTextViewText(R.id.row, context.getString(R.string.test_list_row, i));
                list.addItem(i, row);
            }
            view.setRemoteAdapter(R.id.list, list.setHasStableIds(true).build());
        }
        AppWidgetManager.getInstance(context).updateAppWidget(id, view);
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) render(context, id);
    }

    @Override public void onDeleted(Context context, int[] ids) {
        for (int id : ids) TestWidget.state(context, id).edit().clear().apply();
    }
}
