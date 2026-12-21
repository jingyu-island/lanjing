package cn.lanjing.test;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;
public class TestReceiver extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_test);
            v.setTextViewText(R.id.counter, "能搜到我");
            m.updateAppWidget(id, v);
        }
    }
}
