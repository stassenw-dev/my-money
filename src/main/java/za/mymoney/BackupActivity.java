package za.mymoney;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class BackupActivity extends Activity {
    private static final String[] LISTS = {"data", "payees", "categories", "projects"};

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Button save = new Button(this);
        save.setText("Back up");
        save.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "my-money-"
                        + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date())
                        + ".json"), 1));
        Button restore = new Button(this);
        restore.setText("Restore");
        restore.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*"), 2));
        box.addView(save);
        box.addView(restore);
        setContentView(box);
    }

    @Override protected void onActivityResult(int request, int result, Intent intent) {
        if (result != RESULT_OK || intent == null) return;
        if (request == 1) backUp(intent.getData());
        else read(intent.getData());
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("MainActivity", MODE_PRIVATE);
    }

    private void backUp(Uri uri) {
        try {
            JSONObject all = new JSONObject();
            for (String key : LISTS) all.put(key, new JSONArray(prefs().getString(key, "[]")));
            all.put("project", prefs().getString("project", ""));
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                out.write(all.toString().getBytes("UTF-8"));
            }
            toast("Backup saved");
        } catch (Exception e) {
            toast("Backup failed");
        }
    }

    private void read(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            int n;
            while ((n = in.read(part)) != -1) bytes.write(part, 0, n);
            JSONObject all = new JSONObject(bytes.toString("UTF-8"));
            for (String key : LISTS) all.getJSONArray(key);
            JSONArray accounts = all.getJSONArray("data");
            for (int i = 0; i < accounts.length(); i++) {
                accounts.getJSONObject(i).getString("name");
                accounts.getJSONObject(i).getJSONArray("items");
            }
            new AlertDialog.Builder(this)
                    .setTitle("Replace everything with this backup?")
                    .setMessage("Accounts in backup: " + accounts.length())
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Restore", (d, w) -> restore(all))
                    .show();
        } catch (Exception e) {
            toast("That is not a My-money backup");
        }
    }

    private void restore(JSONObject all) {
        SharedPreferences.Editor edit = prefs().edit();
        for (String key : LISTS) edit.putString(key, all.optJSONArray(key).toString());
        edit.putString("project", all.optString("project")).commit();
        toast("Restored");
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
