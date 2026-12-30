package org.nathalaunch.launcher.test;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;

/** A non-exported configuration activity reachable through AppWidgetHost. */
public class ConfigureWidget extends Activity {
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setResult(RESULT_CANCELED);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        if (id <= 0) {
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        Button save = new Button(this);
        save.setText(R.string.test_widget_configure);
        save.setOnClickListener(v -> {
            SharedPreferences values = TestWidget.state(this, id);
            values.edit().putInt("setup", values.getInt("setup", 0) + 1).apply();
            if (ListWidget.class.getName().equals(AppWidgetManager.getInstance(this)
                    .getAppWidgetInfo(id).provider.getClassName())) {
                ListWidget.render(this, id);
            } else {
                TestWidget.render(this, id);
            }
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            finish();
        });
        Button cancel = new Button(this);
        cancel.setText(R.string.test_widget_cancel);
        cancel.setOnClickListener(v -> finish());
        root.addView(save);
        root.addView(cancel);
        setContentView(root);
    }
}
