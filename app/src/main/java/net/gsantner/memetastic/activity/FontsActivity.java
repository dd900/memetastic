package net.gsantner.memetastic.activity;

import android.content.Intent;
import android.os.Bundle;
import android.support.v7.app.AlertDialog;
import android.support.v7.app.AppCompatActivity;
import android.view.*;
import android.widget.*;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.util.PermissionChecker;
import io.github.dd900.memerrific.R;
import java.io.File;
import java.util.ArrayList;

public class FontsActivity extends AppCompatActivity {
    ListView list;
    TemplateActions actions;
    private AppSettings settings;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = AppSettings.get();
        actions = new TemplateActions(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Button add = new Button(this);
        add.setText(R.string.add_font);
        add.setOnClickListener(v -> {
            if (settings.privateFonts() || PermissionChecker.doIfPermissionGranted(this)) actions.choose();
        });
        root.addView(add, -1, -2);
        list = new ListView(this);
        list.setOnItemClickListener((parent, view, index, id) -> menu(((MemeData.Font) parent.getItemAtPosition(index)).fullPath));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        android.support.design.widget.BottomNavigationView nav = (android.support.design.widget.BottomNavigationView)
                getLayoutInflater().inflate(R.layout.bottom_navigation, root, false);
        nav.setSelectedItemId(R.id.nav_fonts);
        nav.setOnNavigationItemSelectedListener(item -> {
            if (item.getItemId() != R.id.nav_fonts) {
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.BOTTOM_NAV_TARGET, item.getItemId()));
                finish();
            }
            return false;
        });
        root.addView(nav);
        setContentView(root);
        if (state == null) actions.receiveShare();
        if (MemeData.isReady()) refresh();
        else android.os.AsyncTask.execute(() -> {
            new AssetUpdater.LoadAssetsThread(this).run();
            runOnUiThread(this::refresh);
        });
    }

    void refresh() {
        list.setAdapter(new ArrayAdapter<MemeData.Font>(this, android.R.layout.simple_list_item_2,
                android.R.id.text1, new ArrayList<>(MemeData.getFonts())) {
            @Override public View getView(int index, View row, ViewGroup parent) {
                View view = super.getView(index, row, parent);
                MemeData.Font font = getItem(index);
                String name = font.fullPath.getName();
                if (actions.isCustom(font.fullPath)) name = getString(R.string.custom_font_label, name);
                if (font.fullPath.equals(settings.getDefaultFont())) name = getString(R.string.default_font_label, name);
                ((TextView)view.findViewById(android.R.id.text1)).setText(name);
                TextView sample = view.findViewById(android.R.id.text2);
                sample.setTypeface(font.typeFace);
                sample.setText(R.string.font_sample);
                return view;
            }
        });
    }

    private void menu(File font) {
        boolean pinned = font.equals(settings.getDefaultFont());
        String pin = getString(pinned ? R.string.clear_font : R.string.pin_font);
        String[] items = actions.isCustom(font) ? new String[]{pin, getString(R.string.rename_font), getString(R.string.delete_font)} : new String[]{pin};
        new AlertDialog.Builder(this).setTitle(font.getName()).setItems(items, (d, which) -> {
            if (which == 0) {
                settings.setDefaultFont(pinned ? null : font);
                refresh();
            } else actions.manage(font, which == 2);
        }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == TemplateActions.PICK && result == RESULT_OK && data != null) actions.picked(data);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        actions.permissionResult(PermissionChecker.checkPermissionResult(this, code, permissions, results));
    }

    @Override protected void onDestroy() {
        actions.dismiss();
        super.onDestroy();
    }
}
