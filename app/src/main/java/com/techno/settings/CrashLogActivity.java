package com.techno.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;

/** Shows crash.log written by App.java, with Share and Clear. Only the last 100 KB are shown. */
public class CrashLogActivity extends Activity {
    private static final int MAX = 100 * 1024;
    private TextView text;
    private File file;

    @Override protected void onCreate(Bundle b) {
        Larp.applyTheme(this);
        super.onCreate(b);
        setTitle("Crash log");
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        file = new File(getExternalFilesDir(null), "crash.log");
        ScrollView sv = new ScrollView(this);
        text = new TextView(this);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(11);
        text.setTextIsSelectable(true);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad, pad, pad);
        sv.addView(text);
        setContentView(sv);
    }

    @Override protected void onResume() {
        super.onResume();
        text.setText(read());
    }

    private String read() {
        if (!file.exists() || file.length() == 0) return "No crashes recorded.";
        try {
            RandomAccessFile f = new RandomAccessFile(file, "r");
            long len = f.length();
            long start = Math.max(0, len - MAX);
            byte[] buf = new byte[(int) (len - start)];
            f.seek(start);
            f.readFully(buf);
            f.close();
            return (start > 0 ? "[older entries cut]\n" : "") + new String(buf, "UTF-8");
        } catch (Exception e) {
            return "Couldn't read the log: " + e;
        }
    }

    @Override public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "Share").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        m.add(0, 2, 1, "Clear").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem mi) {
        switch (mi.getItemId()) {
            case android.R.id.home: finish(); return true;
            case 1:
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text.getText().toString()), "Share crash log"));
                return true;
            case 2:
                new AlertDialog.Builder(this).setTitle("Clear crash log").setMessage("Delete all recorded crashes?")
                        .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                file.delete();
                                text.setText(read());
                                Toast.makeText(CrashLogActivity.this, "Crash log cleared", Toast.LENGTH_SHORT).show();
                            }
                        }).setNegativeButton(android.R.string.cancel, null).show();
                return true;
        }
        return super.onOptionsItemSelected(mi);
    }
}
