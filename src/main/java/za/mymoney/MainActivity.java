package za.mymoney;

import android.app.*;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private JSONArray accounts;
    private LinearLayout list;
    private TextView total;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            accounts = new JSONArray(getPreferences(MODE_PRIVATE).getString("data", "[]"));
        } catch (JSONException e) { throw new RuntimeException(e); }
        LinearLayout root = column();
        list = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        total = text("", 22);
        root.addView(total);
        Button add = new Button(this);
        add.setText("+ Account");
        add.setOnClickListener(v -> addAccount());
        root.addView(add);
        setContentView(root);
        show();
    }

    private void addAccount() {
        LinearLayout box = column();
        EditText name = field(box, "Account name");
        dialog("New account", box, () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) return;
            accounts.put(new JSONObject().put("name", n).put("items", new JSONArray()));
            save();
        });
    }

    private void addTransaction(JSONObject account) {
        LinearLayout box = column();
        CheckBox income = new CheckBox(this);
        income.setText("Income (unticked = expense)");
        box.addView(income);
        EditText amount = field(box, "Amount, e.g. 200,50");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,"));
        EditText note = field(box, "Description");
        EditText project = field(box, "Project (budget month)");
        project.setText(getPreferences(MODE_PRIVATE).getString("project", ""));
        dialog(account.optString("name"), box, () -> {
            long cents;
            try {
                cents = new BigDecimal(amount.getText().toString().replace(',', '.'))
                        .movePointRight(2).longValueExact();
            } catch (RuntimeException e) {
                Toast.makeText(this, "Not saved: check the amount", Toast.LENGTH_LONG).show();
                return;
            }
            account.getJSONArray("items").put(new JSONObject()
                    .put("cents", income.isChecked() ? cents : -cents)
                    .put("note", note.getText().toString())
                    .put("project", project.getText().toString())
                    .put("time", System.currentTimeMillis()));
            getPreferences(MODE_PRIVATE).edit().putString("project", project.getText().toString()).apply();
            save();
        });
    }

    private void blotter(JSONObject account) {
        JSONArray items = account.optJSONArray("items");
        StringBuilder out = new StringBuilder();
        long running = balance(account);
        SimpleDateFormat date = new SimpleDateFormat("EEE, MMM d, HH:mm", Locale.US);
        for (int i = items.length() - 1; i >= 0; i--) {
            JSONObject t = items.optJSONObject(i);
            out.append(t.optString("note")).append("  ").append(t.optString("project"))
               .append('\n').append(date.format(new Date(t.optLong("time"))))
               .append("\n").append(money(t.optLong("cents")))
               .append("   (balance ").append(money(running)).append(")\n\n");
            running -= t.optLong("cents");
        }
        new AlertDialog.Builder(this).setTitle(account.optString("name"))
                .setMessage(out.length() == 0 ? "No transactions yet" : out.toString())
                .setPositiveButton("Close", null).show();
    }

    private void show() {
        list.removeAllViews();
        long sum = 0;
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject a = accounts.optJSONObject(i);
            long b = balance(a);
            sum += b;
            TextView row = text(a.optString("name") + "\n" + money(b), 20);
            row.setTextColor(b < 0 ? 0xFFEF5350 : 0xFF66BB6A);
            row.setOnClickListener(v -> addTransaction(a));
            row.setOnLongClickListener(v -> { blotter(a); return true; });
            list.addView(row);
        }
        if (accounts.length() == 0) list.addView(text("Add your first account below", 18));
        total.setText("Total: " + money(sum));
    }

    private long balance(JSONObject account) {
        JSONArray items = account.optJSONArray("items");
        long sum = 0;
        for (int i = 0; i < items.length(); i++) sum += items.optJSONObject(i).optLong("cents");
        return sum;
    }

    private static String money(long cents) {
        long abs = Math.abs(cents);
        String rand = String.format(Locale.US, "%,d", abs / 100).replace(',', ' ');
        return String.format(Locale.US, "%sR %s,%02d", cents < 0 ? "-" : "", rand, abs % 100);
    }

    private void save() {
        getPreferences(MODE_PRIVATE).edit().putString("data", accounts.toString()).apply();
        show();
    }

    interface Action { void run() throws JSONException; }

    private void dialog(String title, View view, Action ok) {
        new AlertDialog.Builder(this).setTitle(title).setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    try { ok.run(); } catch (JSONException e) { throw new RuntimeException(e); }
                }).show();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setPadding(32, 24, 32, 24);
        return t;
    }

    private EditText field(LinearLayout box, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        box.addView(e);
        return e;
    }
}
