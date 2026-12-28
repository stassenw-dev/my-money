package za.mymoney;

import android.app.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Html;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private JSONArray accounts;
    private Runnable back;

    interface Action { void run() throws JSONException; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        accounts = saved("data");
        goHome();
    }

    @Override public void onBackPressed() {
        if (back != null) back.run(); else super.onBackPressed();
    }

    private void goHome() {
        back = null;
        LinearLayout list = column();
        long sum = 0;
        SimpleDateFormat date = new SimpleDateFormat("M/d/yy", Locale.US);
        List<JSONObject> order = new ArrayList<>();
        for (int i = 0; i < accounts.length(); i++) order.add(accounts.optJSONObject(i));
        Collections.sort(order, (x, y) -> Boolean.compare(x.optBoolean("closed"), y.optBoolean("closed")));
        for (JSONObject a : order) {
            long b = balance(a);
            if (a.optBoolean("inTotal", true)) sum += b;
            JSONArray items = a.optJSONArray("items");
            String last = items.length() == 0 ? "" :
                    date.format(new Date(items.optJSONObject(items.length() - 1).optLong("time")));
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(30, 10, 0, 10);
            View icon = new View(this);
            GradientDrawable card = new GradientDrawable();
            card.setColor(a.optBoolean("closed") ? 0xFF666666 : 0xFF2196F3);
            card.setCornerRadius(12);
            icon.setBackground(card);
            row.addView(icon, new LinearLayout.LayoutParams(140, 95));
            String type = a.optString("type");
            row.addView(text((type.isEmpty() ? "Account" : type)
                    + (a.optBoolean("closed") ? " (closed)" : "") + "\n" + a.optString("name")
                    + "\n" + last, 17), new LinearLayout.LayoutParams(0, -2, 1));
            TextView amount = text(money(b), 20);
            amount.setTextColor(colour(b));
            row.addView(amount);
            row.setOnClickListener(v -> transaction(a, Calendar.getInstance(), null, this::goHome));
            row.setOnLongClickListener(v -> { menu(a); return true; });
            list.addView(row);
            line(list);
        }
        if (accounts.length() == 0) list.addView(text("Tap + to add your first account", 18));
        page(list, v -> accountForm(null), "Total " + money(sum), sum);
    }

    private void menu(JSONObject a) {
        boolean closed = a.optBoolean("closed");
        String[] options = {"Blotter", "Info", "Transaction", "Transfer", "Balance", "Edit",
                closed ? "Reopen account" : "Close account", "Delete account"};
        new AlertDialog.Builder(this).setTitle(a.optString("name")).setItems(options, (d, i) -> {
            if (i == 0) blotter(a);
            if (i == 1) new AlertDialog.Builder(this).setTitle(a.optString("name"))
                    .setMessage("Type: " + a.optString("type")
                            + "\nTransactions: " + a.optJSONArray("items").length()
                            + "\nBalance: " + money(balance(a))
                            + "\nIn totals: " + (a.optBoolean("inTotal", true) ? "Yes" : "No"))
                    .setPositiveButton("OK", null).show();
            if (i == 2) transaction(a, Calendar.getInstance(), null, this::goHome);
            if (i == 3) transfer(a);
            if (i == 4) correct(a);
            if (i == 5) accountForm(a);
            if (i == 6) ask((closed ? "Reopen " : "Close ") + a.optString("name") + "?", null, "Yes", () -> {
                a.put("closed", !closed);
                finishChange();
            });
            if (i == 7) ask("Delete " + a.optString("name") + " and all its transactions?", null, "Delete", () -> {
                for (int n = accounts.length() - 1; n >= 0; n--)
                    if (accounts.optJSONObject(n) == a) accounts.remove(n);
                finishChange();
            });
        }).show();
    }

    private void accountForm(JSONObject a) {
        LinearLayout box = column();
        EditText name = field(box, "Account name");
        EditText type = field(box, "Type, e.g. Debit Card or Cash");
        CheckBox inTotal = new CheckBox(this);
        inTotal.setText("Include in totals");
        inTotal.setChecked(a == null || a.optBoolean("inTotal", true));
        box.addView(inTotal);
        if (a != null) {
            name.setText(a.optString("name"));
            type.setText(a.optString("type"));
        }
        ask(a == null ? "New account" : "Edit account", box, "Save", () -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) return;
            JSONObject target = a;
            if (target == null) {
                target = new JSONObject().put("items", new JSONArray());
                accounts.put(target);
            }
            target.put("name", n).put("type", type.getText().toString().trim())
                    .put("inTotal", inTotal.isChecked());
            finishChange();
        });
    }

    private void transfer(JSONObject from) {
        List<JSONObject> others = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject o = accounts.optJSONObject(i);
            if (o == from || o.optBoolean("closed")) continue;
            others.add(o);
            names.add(o.optString("name"));
        }
        if (others.isEmpty()) {
            toast("Add a second account first");
            return;
        }
        LinearLayout box = column();
        box.addView(text("To account", 14));
        Spinner to = new Spinner(this);
        to.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        box.addView(to);
        EditText amount = moneyField(box, "Amount");
        EditText note = field(box, "Note");
        ask("Transfer from " + from.optString("name"), box, "Save", () -> {
            Long value = parse(amount);
            if (value == null || value <= 0) {
                toast("Not saved: check the amount");
                return;
            }
            JSONObject target = others.get(to.getSelectedItemPosition());
            long now = System.currentTimeMillis();
            String id = UUID.randomUUID().toString();
            String n = note.getText().toString();
            rebuild(from, null, new JSONObject().put("cents", -value).put("time", now).put("note", n)
                    .put("id", id).put("transfer", "» " + target.optString("name")));
            rebuild(target, null, new JSONObject().put("cents", value.longValue()).put("time", now)
                    .put("note", n).put("id", id).put("transfer", "« " + from.optString("name")));
            finishChange();
        });
    }

    private void correct(JSONObject a) {
        LinearLayout box = column();
        box.addView(text("Balance now: " + money(balance(a)), 16));
        EditText real = moneyField(box, "Real balance");
        ask("Balance", box, "Save", () -> {
            Long value = parse(real);
            if (value == null) {
                toast("Not saved: check the amount");
                return;
            }
            long difference = value - balance(a);
            if (difference != 0) rebuild(a, null, new JSONObject().put("cents", difference)
                    .put("time", System.currentTimeMillis()).put("note", "Balance adjustment"));
            finishChange();
        });
    }

    private void blotter(JSONObject account) {
        back = this::goHome;
        LinearLayout list = column();
        list.addView(text(account.optString("name") + " · Blotter", 24));
        JSONArray items = account.optJSONArray("items");
        long running = balance(account);
        SimpleDateFormat date = new SimpleDateFormat("EEE, MMM d, HH:mm", Locale.US);
        for (int i = items.length() - 1; i >= 0; i--) {
            JSONObject t = items.optJSONObject(i);
            long value = t.optLong("cents");
            Calendar when = Calendar.getInstance();
            when.setTimeInMillis(t.optLong("time"));
            int day = when.get(Calendar.DAY_OF_WEEK);
            String weekend = day == Calendar.SATURDAY || day == Calendar.SUNDAY ? "#E57373" : "#888888";
            String title = paint("#FF9800", t.optString("transfer")) + " "
                    + paint("#FFFFFF", t.optString("category") + " " + t.optString("note"))
                    + " " + paint("#33B5E5", t.optString("payee"));
            String left = account.optString("name") + " " + paint("#FFD740", t.optString("project"))
                    + "<br>" + title + "<br>" + paint(weekend, date.format(when.getTime()));
            String right = paint(value < 0 ? "#EF5350" : "#66BB6A", money(value))
                    + "<br>" + paint("#888888", money(running));
            running -= value;

            LinearLayout row = new LinearLayout(this);
            TextView details = text("", 16);
            details.setText(Html.fromHtml(left, Html.FROM_HTML_MODE_LEGACY));
            row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
            TextView amounts = text("", 16);
            amounts.setText(Html.fromHtml(right, Html.FROM_HTML_MODE_LEGACY));
            amounts.setGravity(Gravity.END);
            row.addView(amounts);
            row.setOnClickListener(v -> {
                if (!t.has("transfer")) {
                    transaction(account, when, t, () -> blotter(account));
                    return;
                }
                ask("Delete this transfer from both accounts?", null, "Delete", () -> {
                    for (int a = 0; a < accounts.length(); a++) {
                        JSONObject other = accounts.getJSONObject(a);
                        JSONArray all = other.getJSONArray("items");
                        for (int n = all.length() - 1; n >= 0; n--) {
                            JSONObject item = all.getJSONObject(n);
                            if (item.optString("id").equals(t.optString("id"))) rebuild(other, item, null);
                        }
                    }
                    store("data", accounts);
                    blotter(account);
                });
            });
            list.addView(row);
            line(list);
        }
        long total = balance(account);
        page(list, v -> transaction(account, Calendar.getInstance(), null, () -> blotter(account)),
                money(total), total);
    }

    private void page(LinearLayout list, View.OnClickListener add, String total, long sum) {
        LinearLayout screen = column();
        screen.setBackgroundColor(0xFF000000);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF303030);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(button("+", add));
        bar.addView(button("⋮", v -> startActivity(new android.content.Intent(this, BackupActivity.class))));
        TextView amount = text(total, 22);
        amount.setGravity(Gravity.END);
        amount.setTextColor(colour(sum));
        bar.addView(amount, new LinearLayout.LayoutParams(0, -2, 1));
        screen.addView(bar);
        setContentView(screen);
    }

    private void transaction(JSONObject start, Calendar when, JSONObject old, Runnable ret) {
        back = ret;
        JSONObject[] account = {start};
        boolean[] income = {old != null && old.optLong("cents") > 0};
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

        JSONObject was = old == null ? new JSONObject() : old;
        TextView payee = chooser(form, "Payee", "payees", was.optString("payee"));
        TextView category = chooser(form, "Category", "categories", was.optString("category"));

        form.addView(text("Amount (ZAR)", 14));
        LinearLayout amountRow = new LinearLayout(this);
        Button sign = button(income[0] ? "+" : "−", null);
        sign.setTextSize(28);
        sign.setTextColor(income[0] ? 0xFF66BB6A : 0xFFEF5350);
        sign.setOnClickListener(v -> {
            income[0] = !income[0];
            sign.setText(income[0] ? "+" : "−");
            sign.setTextColor(income[0] ? 0xFF66BB6A : 0xFFEF5350);
        });
        amountRow.addView(sign);
        EditText rands = digits("0", 9);
        rands.setGravity(Gravity.END);
        amountRow.addView(rands, new LinearLayout.LayoutParams(0, -2, 3));
        amountRow.addView(text(",", 20));
        EditText cents = digits("00", 2);
        amountRow.addView(cents, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(amountRow);
        EditText note = field(form, "Note");
        if (old != null) {
            long abs = Math.abs(old.optLong("cents"));
            rands.setText(String.valueOf(abs / 100));
            cents.setText(String.format(Locale.US, "%02d", abs % 100));
            note.setText(old.optString("note"));
        }
        TextView project = chooser(form, "Project", "projects", old != null ? old.optString("project")
                : getPreferences(MODE_PRIVATE).getString("project", ""));

        View.OnClickListener done = v -> {
            String r = rands.getText().toString();
            String c = (cents.getText().toString() + "00").substring(0, 2);
            long value = (r.isEmpty() ? 0 : Long.parseLong(r)) * 100 + Long.parseLong(c);
            if (value == 0) {
                toast("Enter an amount");
                return;
            }
            try {
                JSONObject item = new JSONObject()
                        .put("cents", income[0] ? value : -value)
                        .put("payee", (String) payee.getTag())
                        .put("category", (String) category.getTag())
                        .put("note", note.getText().toString())
                        .put("project", (String) project.getTag())
                        .put("time", when.getTimeInMillis());
                if (old != null) rebuild(start, old, null);
                rebuild(account[0], null, item);
            } catch (JSONException e) { throw new RuntimeException(e); }
            store("data", accounts);
            if (old == null) getPreferences(MODE_PRIVATE).edit()
                    .putString("project", (String) project.getTag()).apply();
            toast("Saved");
            if ("new".equals(v.getTag())) transaction(account[0], when, null, ret); else ret.run();
        };

        LinearLayout bottom = new LinearLayout(this);
        bottom.addView(button("Save", done), new LinearLayout.LayoutParams(0, -2, 1));
        Button second = button(old == null ? "Save&New" : "Delete", done);
        second.setTag("new");
        if (old != null) second.setOnClickListener(v ->
                ask("Delete this transaction?", null, "Delete", () -> {
                    rebuild(start, old, null);
                    store("data", accounts);
                    ret.run();
                }));
        bottom.addView(second, new LinearLayout.LayoutParams(0, -2, 1));
        screen.addView(bottom);
        setContentView(screen);
    }

    private void rebuild(JSONObject account, JSONObject remove, JSONObject add) throws JSONException {
        List<JSONObject> items = new ArrayList<>();
        JSONArray current = account.getJSONArray("items");
        for (int i = 0; i < current.length(); i++) items.add(current.getJSONObject(i));
        items.remove(remove);
        if (add != null) items.add(add);
        Collections.sort(items, (a, b) -> Long.compare(a.optLong("time"), b.optLong("time")));
        account.put("items", new JSONArray(items));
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
                        ask("New " + label, box, "Add", () -> {
                            String n = name.getText().toString().trim();
                            if (n.isEmpty()) return;
                            names.put(n);
                            store(key, names);
                            choose(view, label, n);
                        });
                    }).show();
        });
        form.addView(view);
        return view;
    }

    private void choose(TextView view, String label, String value) {
        view.setTag(value);
        view.setText(label + "  ▾\n" + (value.isEmpty() ? "None" : value));
    }

    private void ask(String title, View view, String ok, Action action) {
        new AlertDialog.Builder(this).setTitle(title).setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(ok, (d, w) -> {
                    try { action.run(); } catch (JSONException e) { throw new RuntimeException(e); }
                }).show();
    }

    private void finishChange() {
        store("data", accounts);
        goHome();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static Long parse(EditText field) {
        try {
            return new BigDecimal(field.getText().toString().trim().replace(',', '.'))
                    .movePointRight(2).longValueExact();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private EditText moneyField(LinearLayout box, String hint) {
        EditText e = field(box, hint);
        e.setKeyListener(DigitsKeyListener.getInstance("0123456789.,-"));
        return e;
    }

    private static String paint(String colour, String s) {
        return "<font color='" + colour + "'>" + TextUtils.htmlEncode(s) + "</font>";
    }

    private static int colour(long value) {
        return value < 0 ? 0xFFEF5350 : 0xFF66BB6A;
    }

    private void line(LinearLayout list) {
        View line = new View(this);
        line.setBackgroundColor(0xFF222222);
        list.addView(line, new LinearLayout.LayoutParams(-1, 3));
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
        t.setTextColor(0xFFFFFFFF);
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
