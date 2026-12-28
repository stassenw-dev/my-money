package za.mymoney;

import android.app.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private JSONArray accounts;
    private LinearLayout home, list;
    private TextView total;
    private boolean editing;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        accounts = saved("data");
        home = column();
        home.setBackgroundColor(0xFF000000);
        list = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        home.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF303030);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(button("+", v -> addAccount()));
        total = text("", 22);
        total.setGravity(Gravity.END);
        bar.addView(total, new LinearLayout.LayoutParams(0, -2, 1));
        home.addView(bar);
        goHome();
    }

    private void goHome() {
        editing = false;
        setContentView(home);
        show();
    }

    @Override public void onBackPressed() {
        if (editing) goHome(); else super.onBackPressed();
    }

    private void addAccount() {
        LinearLayout box = column();
        EditText name = field(box, "Account name");
        EditText type = field(box, "Type, e.g. Debit Card or Cash");
        new AlertDialog.Builder(this).setTitle("New account").setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    try {
                        accounts.put(new JSONObject().put("name", n)
                                .put("type", type.getText().toString().trim())
                                .put("items", new JSONArray()));
                    } catch (JSONException e) { throw new RuntimeException(e); }
                    store("data", accounts);
                    show();
                }).show();
    }

    private void transaction(JSONObject start, Calendar when) {
        editing = true;
        JSONObject[] account = {start};
        boolean[] income = {false};
        LinearLayout screen = column();
        screen.setBackgroundColor(0xFF000000);
        LinearLayout form = column();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        form.addView(text("Transaction", 24));

        LinearLayout top = new LinearLayout(this);
        Button date = button("", null);
        Button time = button("", null);
        Runnable stamp = () -> {
            date.setText(new SimpleDateFormat("MMMM d, yyyy", Locale.US).format(when.getTime()));
            time.setText(new SimpleDateFormat("HH:mm", Locale.US).format(when.getTime()));
        };
        stamp.run();
        date.setOnClickListener(v -> new DatePickerDialog(this, (p, y, m, d) -> {
            when.set(y, m, d);
            stamp.run();
        }, when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH)).show());
        time.setOnClickListener(v -> new TimePickerDialog(this, (p, h, m) -> {
            when.set(Calendar.HOUR_OF_DAY, h);
            when.set(Calendar.MINUTE, m);
            stamp.run();
        }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), true).show());
        top.addView(date, new LinearLayout.LayoutParams(0, -2, 2));
        top.addView(time, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(top);

        TextView from = text("", 18);
        Runnable showAccount = () -> from.setText("Account\n" + account[0].optString("name")
                + "   " + money(balance(account[0])));
        showAccount.run();
        from.setOnClickListener(v -> {
            String[] names = new String[accounts.length()];
            for (int i = 0; i < names.length; i++) names[i] = accounts.optJSONObject(i).optString("name");
            new AlertDialog.Builder(this).setTitle("Account").setItems(names, (d, i) -> {
                account[0] = accounts.optJSONObject(i);
                showAccount.run();
            }).show();
        });
        form.addView(from);

        TextView payee = chooser(form, "Payee", "payees", "");
        TextView category = chooser(form, "Category", "categories", "");

        form.addView(text("Amount (ZAR)", 14));
        LinearLayout money = new LinearLayout(this);
        Button sign = button("−", null);
        sign.setTextSize(28);
        sign.setTextColor(0xFFEF5350);
        sign.setOnClickListener(v -> {
            income[0] = !income[0];
            sign.setText(income[0] ? "+" : "−");
            sign.setTextColor(income[0] ? 0xFF66BB6A : 0xFFEF5350);
        });
        money.addView(sign);
        EditText rands = digits("0", 9);
        rands.setGravity(Gravity.END);
        money.addView(rands, new LinearLayout.LayoutParams(0, -2, 3));
        money.addView(text(",", 20));
        EditText cents = digits("00", 2);
        money.addView(cents, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(money);

        EditText note = field(form, "Note");
        TextView project = chooser(form, "Project", "projects",
                getPreferences(MODE_PRIVATE).getString("project", ""));

        Runnable[] unused = {null};
        View.OnClickListener done = v -> {
            String r = rands.getText().toString();
            String c = (cents.getText().toString() + "00").substring(0, 2);
            long value = (r.isEmpty() ? 0 : Long.parseLong(r)) * 100 + Long.parseLong(c);
            if (value == 0) {
                Toast.makeText(this, "Enter an amount", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                List<JSONObject> items = new ArrayList<>();
                JSONArray old = account[0].getJSONArray("items");
                for (int i = 0; i < old.length(); i++) items.add(old.getJSONObject(i));
                items.add(new JSONObject()
                        .put("cents", income[0] ? value : -value)
                        .put("payee", (String) payee.getTag())
                        .put("category", (String) category.getTag())
                        .put("note", note.getText().toString())
                        .put("project", (String) project.getTag())
                        .put("time", when.getTimeInMillis()));
                Collections.sort(items, (a, b) -> Long.compare(a.optLong("time"), b.optLong("time")));
                account[0].put("items", new JSONArray(items));
            } catch (JSONException e) { throw new RuntimeException(e); }
            store("data", accounts);
            getPreferences(MODE_PRIVATE).edit().putString("project", (String) project.getTag()).apply();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
            if ("new".equals(v.getTag())) transaction(account[0], when); else goHome();
        };

        LinearLayout bottom = new LinearLayout(this);
        bottom.addView(button("Save", done), new LinearLayout.LayoutParams(0, -2, 1));
        Button more = button("Save&New", done);
        more.setTag("new");
        bottom.addView(more, new LinearLayout.LayoutParams(0, -2, 1));
        screen.addView(bottom);
        setContentView(screen);
    }

    private TextView chooser(LinearLayout form, String label, String key, String value) {
        TextView view = text("", 18);
        choose(view, label, value);
        view.setOnClickListener(v -> {
            JSONArray names = saved(key);
            String[] options = new String[names.length() + 1];
            options[0] = "None";
            for (int i = 0; i < names.length(); i++) options[i + 1] = names.optString(i);
            new AlertDialog.Builder(this).setTitle(label)
                    .setItems(options, (d, i) -> choose(view, label, i == 0 ? "" : options[i]))
                    .setPositiveButton("+ New", (d, w) -> {
                        LinearLayout box = column();
                        EditText name = field(box, label + " name");
                        new AlertDialog.Builder(this).setTitle("New " + label).setView(box)
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Add", (d2, w2) -> {
                                    String n = name.getText().toString().trim();
                                    if (n.isEmpty()) return;
                                    names.put(n);
                                    store(key, names);
                                    choose(view, label, n);
                                }).show();
                    }).show();
        });
        form.addView(view);
        return view;
    }

    private void choose(TextView view, String label, String value) {
        view.setTag(value);
        view.setText(label + "  ▾\n" + (value.isEmpty() ? "None" : value));
    }

    private void blotter(JSONObject account) {
        JSONArray items = account.optJSONArray("items");
        StringBuilder out = new StringBuilder();
        long running = balance(account);
        SimpleDateFormat date = new SimpleDateFormat("EEE, MMM d, HH:mm", Locale.US);
        for (int i = items.length() - 1; i >= 0; i--) {
            JSONObject t = items.optJSONObject(i);
            for (String key : new String[]{"project", "category", "payee", "note"}) {
                String s = t.optString(key);
                if (!s.isEmpty()) out.append(s).append('\n');
            }
            out.append(date.format(new Date(t.optLong("time")))).append('\n')
               .append(money(t.optLong("cents")))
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
        SimpleDateFormat date = new SimpleDateFormat("M/d/yy", Locale.US);
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject a = accounts.optJSONObject(i);
            long b = balance(a);
            sum += b;
            JSONArray items = a.optJSONArray("items");
            String last = items.length() == 0 ? "" :
                    date.format(new Date(items.optJSONObject(items.length() - 1).optLong("time")));
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(30, 10, 0, 10);
            View icon = new View(this);
            GradientDrawable card = new GradientDrawable();
            card.setColor(0xFF2196F3);
            card.setCornerRadius(12);
            icon.setBackground(card);
            row.addView(icon, new LinearLayout.LayoutParams(140, 95));
            String type = a.optString("type");
            TextView details = text((type.isEmpty() ? "Account" : type) + "\n"
                    + a.optString("name") + "\n" + last, 17);
            details.setTextColor(0xFFFFFFFF);
            row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
            TextView amount = text(money(b), 20);
            amount.setTextColor(b < 0 ? 0xFFEF5350 : 0xFF66BB6A);
            row.addView(amount);
            row.setOnClickListener(v -> transaction(a, Calendar.getInstance()));
            row.setOnLongClickListener(v -> { blotter(a); return true; });
            list.addView(row);
            View line = new View(this);
            line.setBackgroundColor(0xFF222222);
            list.addView(line, new LinearLayout.LayoutParams(-1, 3));
        }
        if (accounts.length() == 0) list.addView(text("Tap + to add your first account", 18));
        total.setText("Total " + money(sum));
        total.setTextColor(sum < 0 ? 0xFFEF5350 : 0xFF66BB6A);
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

    private JSONArray saved(String key) {
        try {
            return new JSONArray(getPreferences(MODE_PRIVATE).getString(key, "[]"));
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    private void store(String key, JSONArray value) {
        getPreferences(MODE_PRIVATE).edit().putString(key, value.toString()).apply();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private Button button(String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(action);
        return b;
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

    private EditText digits(String hint, int length) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        return e;
    }
}
