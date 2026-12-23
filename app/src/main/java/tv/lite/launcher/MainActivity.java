package tv.lite.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.net.*;
import org.json.JSONObject;

public class MainActivity extends Activity {
    static class Item { String pkg, name; ComponentName cn; Drawable art; boolean banner; }

    private final List<Item> items = new ArrayList<>();
    private SharedPreferences prefs;
    private LinearLayout rows;
    private TextView info;
    private Button weather;
    private long weatherTime;
    private ImageView wall;
    private String focused = "";
    private View restore, first;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("p", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(40), dp(24), dp(40), dp(16));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button gear = button("⚙", v -> start(new Intent(Settings.ACTION_SETTINGS)));
        gear.setOnLongClickListener(v -> { showHidden(); return true; });
        top.addView(gear);
        top.addView(button("🖼", v -> chooseWall()));
        top.addView(button("🔍", v -> search()));
        top.addView(button("▦", v -> chooseSize()));
        info = text("", 14);
        info.setGravity(Gravity.END);
        info.setPadding(0, 0, dp(16), 0);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        weather = button("🌤", v -> askCity());
        top.addView(weather);
        TextClock clock = new TextClock(this);
        clock.setTextSize(30);
        clock.setTextColor(-1);
        clock.setPadding(dp(18), 0, 0, 0);
        top.addView(clock);
        root.addView(top);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        root.addView(scroll, -1, -1);
        wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout screen = new FrameLayout(this);
        screen.addView(wall, -1, -1);
        screen.addView(root, -1, -1);
        setContentView(screen);
        showWall();
    }

    @Override protected void onResume() {
        super.onResume();
        load();
        if (System.currentTimeMillis() - weatherTime > 30 * 60 * 1000) updateWeather(null);
    }

    @Override public void onBackPressed() { }

    private void load() {
        PackageManager pm = getPackageManager();
        Set<String> hidden = set("hidden");
        Map<String, Item> found = new HashMap<>();
        String[] cats = { Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER };
        for (String cat : cats) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || hidden.contains(pkg) || found.containsKey(pkg)) continue;
                Item it = new Item();
                it.pkg = pkg;
                it.name = prefs.getString("name_" + pkg, r.loadLabel(pm).toString());
                it.cn = new ComponentName(pkg, r.activityInfo.name);
                it.art = r.activityInfo.loadBanner(pm);
                it.banner = it.art != null;
                if (!it.banner) it.art = r.loadIcon(pm);
                found.put(pkg, it);
            }
        }
        items.clear();
        items.addAll(found.values());
        Collections.sort(items, (a, c) -> {
            if (isFav(a.pkg) != isFav(c.pkg)) return isFav(a.pkg) ? -1 : 1;
            if (isFav(a.pkg)) {
                List<String> order = order();
                int diff = order.indexOf(a.pkg) - order.indexOf(c.pkg);
                if (diff != 0) return diff;
            }
            return a.name.compareToIgnoreCase(c.name);
        });
        draw();
    }

    private void draw() {
        rows.removeAllViews();
        restore = null;
        first = null;
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        String date = new java.text.SimpleDateFormat("EEEE, d MMMM", new Locale("ru")).format(new Date());
        info.setText(date + "\nСвободно: " + android.text.format.Formatter.formatShortFileSize(this, fs.getAvailableBytes()));

        List<Item> fav = new ArrayList<>(), apps = new ArrayList<>();
        for (Item it : items) {
            if (isFav(it.pkg)) fav.add(it);
            else apps.add(it);
        }
        row("Избранное", fav);
        row("Приложения", apps);
        View target = restore != null ? restore : first;
        if (target != null) target.post(target::requestFocus);
    }

    private void row(String title, List<Item> list) {
        if (list.isEmpty()) return;
        TextView head = text(title, 18);
        head.setPadding(dp(8), dp(18), 0, 0);
        rows.addView(head);
        float width = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int columns = Math.max(1, (int) ((width - 96) / (cardWidth() + 14)));
        LinearLayout line = null;
        int index = 0;
        for (Item it : list) {
            if (index++ % columns == 0) {
                line = new LinearLayout(this);
                line.setPadding(dp(8), dp(10), dp(8), dp(4));
                line.setClipToPadding(false);
                line.setClipChildren(false);
                rows.addView(line);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(3), dp(3), dp(3), dp(4));
            card.setFocusable(true);
            card.setClickable(true);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0x00000000);
            bg.setCornerRadius(dp(10));
            card.setBackground(bg);
            ImageView art = new ImageView(this);
            art.setImageDrawable(it.art);
            GradientDrawable tile = new GradientDrawable();
            tile.setColor(0xFF2B3145);
            tile.setCornerRadius(dp(8));
            art.setBackground(tile);
            art.setClipToOutline(true);
            if (it.banner) art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            else art.setPadding(dp(14), dp(14), dp(14), dp(14));
            card.addView(art, -1, dp(cardWidth() * 9 / 16));
            TextView name = text(it.name, 13);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            card.addView(name, -1, -2);
            name.setVisibility(View.INVISIBLE);
            String key = title + "/" + it.pkg;
            card.setOnFocusChangeListener((v, has) -> {
                if (has) focused = key;
                name.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
                bg.setStroke(has ? dp(3) : 0, -1);
                v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(120);
            });
            card.setOnClickListener(v -> open(it));
            card.setOnLongClickListener(v -> { menu(it); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(cardWidth()), -2);
            lp.rightMargin = dp(14);
            line.addView(card, lp);
            if (first == null) first = card;
            if (key.equals(focused)) restore = card;
        }
    }

    private void open(Item it) {
        start(new Intent(Intent.ACTION_MAIN).setComponent(it.cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(-1);
        return t;
    }

    private void menu(Item it) {
        String[] actions = { isFav(it.pkg) ? "Убрать из избранного" : "В избранное",
                "Скрыть", "О приложении", "Удалить",
                "Переименовать", "← Левее (избранное)", "Правее → (избранное)" };
        new AlertDialog.Builder(this).setTitle(it.name).setItems(actions, (d, w) -> {
            Uri uri = Uri.parse("package:" + it.pkg);
            if (w == 0) toggle("fav", it.pkg);
            if (w == 1) toggle("hidden", it.pkg);
            if (w == 2) start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri));
            if (w == 3) start(new Intent(Intent.ACTION_DELETE, uri));
            if (w == 4) rename(it);
            if (w == 5) move(it.pkg, -1);
            if (w == 6) move(it.pkg, 1);
            load();
        }).show();
    }

    private int cardWidth() {
        return new int[] { 130, 160, 200 }[prefs.getInt("size", 1)];
    }

    private void chooseSize() {
        String[] sizes = { "Маленькие", "Средние", "Крупные" };
        new AlertDialog.Builder(this).setTitle("Размер карточек")
            .setSingleChoiceItems(sizes, prefs.getInt("size", 1), (d, w) -> {
                prefs.edit().putInt("size", w).apply();
                d.dismiss();
                load();
            }).show();
    }

    private EditText field(String value) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setText(value);
        return e;
    }

    private void search() {
        EditText input = field("");
        new AlertDialog.Builder(this).setTitle("Поиск приложения").setView(input)
            .setPositiveButton("Найти", (d, w) -> {
                String q = input.getText().toString().trim().toLowerCase();
                List<Item> found = new ArrayList<>();
                for (Item it : items) if (it.name.toLowerCase().contains(q)) found.add(it);
                if (found.isEmpty()) { toast("Ничего не найдено"); return; }
                String[] names = new String[found.size()];
                for (int i = 0; i < names.length; i++) names[i] = found.get(i).name;
                new AlertDialog.Builder(this).setTitle("Найдено")
                    .setItems(names, (d2, i) -> open(found.get(i))).show();
            }).show();
    }

    private void rename(Item it) {
        EditText input = field(it.name);
        new AlertDialog.Builder(this).setTitle("Новое название (пусто = исходное)").setView(input)
            .setPositiveButton("OK", (d, w) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) prefs.edit().remove("name_" + it.pkg).apply();
                else prefs.edit().putString("name_" + it.pkg, name).apply();
                load();
            }).show();
    }

    private List<String> order() {
        return new ArrayList<>(Arrays.asList(prefs.getString("order", "").split(",")));
    }

    private void move(String pkg, int step) {
        if (!isFav(pkg)) { toast("Сначала добавьте в избранное"); return; }
        List<String> order = new ArrayList<>();
        for (Item it : items) if (isFav(it.pkg)) order.add(it.pkg);
        int i = order.indexOf(pkg), j = i + step;
        if (i < 0 || j < 0 || j >= order.size()) return;
        Collections.swap(order, i, j);
        prefs.edit().putString("order", android.text.TextUtils.join(",", order)).apply();
    }

    private void showHidden() {
        String[] list = set("hidden").toArray(new String[0]);
        if (list.length == 0) { toast("Скрытых приложений нет"); return; }
        String[] names = new String[list.length];
        PackageManager pm = getPackageManager();
        for (int i = 0; i < list.length; i++) {
            try {
                names[i] = pm.getApplicationInfo(list[i], 0).loadLabel(pm).toString();
            } catch (PackageManager.NameNotFoundException e) {
                names[i] = list[i];
            }
        }
        new AlertDialog.Builder(this).setTitle("Вернуть на экран")
            .setItems(names, (d, w) -> { toggle("hidden", list[w]); load(); }).show();
    }

    private Set<String> set(String key) {
        return new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
    }
    private boolean isFav(String pkg) { return set("fav").contains(pkg); }
    private void toggle(String key, String pkg) {
        Set<String> s = set(key);
        if (!s.remove(pkg)) s.add(pkg);
        prefs.edit().putStringSet(key, s).apply();
    }
    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setTextColor(-1);
        b.setStateListAnimator(null);
        b.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF242A3B);
        bg.setCornerRadius(dp(22));
        b.setBackground(bg);
        b.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? -1 : 0xFF242A3B);
            b.setTextColor(has ? 0xFF101218 : -1);
        });
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(44));
        lp.leftMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private static final String[] WALLS = { "Тёмные", "Океан", "Закат", "Лес" };
    private static final int[][] COLORS = {
        { 0xFF101218, 0xFF101218 }, { 0xFF0F2027, 0xFF2C5364 },
        { 0xFF2D1B4E, 0xFF8A3B4A }, { 0xFF0B1F17, 0xFF2F5D46 } };

    private void chooseWall() {
        String[] list = Arrays.copyOf(WALLS, WALLS.length + 1);
        list[WALLS.length] = "Своё фото…";
        new AlertDialog.Builder(this).setTitle("Обои").setItems(list, (d, w) -> {
            if (w < WALLS.length) {
                prefs.edit().putInt("wall", w).apply();
                showWall();
            } else {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 1);
                } catch (Exception e) {
                    toast("Установите файловый менеджер, например X-plore");
                }
            }
        }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            File tmp = new File(getFilesDir(), "wall.tmp");
            try {
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                }
                if (decode(tmp) == null || !tmp.renameTo(new File(getFilesDir(), "wall"))) throw new IOException();
                runOnUiThread(() -> { prefs.edit().putInt("wall", -1).apply(); showWall(); });
            } catch (Exception e) {
                tmp.delete();
                runOnUiThread(() -> toast("Не удалось открыть фото"));
            }
        }).start();
    }

    // уменьшаем большие фото, чтобы не тратить память
    private Bitmap decode(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / o.inSampleSize > 1920 || o.outHeight / o.inSampleSize > 1920) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private void showWall() {
        int w = prefs.getInt("wall", 0);
        Bitmap photo = w < 0 ? decode(new File(getFilesDir(), "wall")) : null;
        if (photo != null) {
            wall.setImageBitmap(photo);
            wall.setColorFilter(0x66000000, android.graphics.PorterDuff.Mode.SRC_ATOP);
        } else {
            wall.clearColorFilter();
            wall.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, COLORS[Math.max(w, 0)]));
        }
    }

    private void askCity() {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setText(prefs.getString("city", ""));
        new AlertDialog.Builder(this).setTitle("Ваш город").setView(input)
            .setPositiveButton("OK", (d, w) -> {
                String city = input.getText().toString().trim();
                if (!city.isEmpty()) updateWeather(city);
            }).show();
    }

    // newCity == null: обновить погоду для сохранённого города
    private void updateWeather(String newCity) {
        if (newCity == null && !prefs.contains("lat")) return;
        weatherTime = System.currentTimeMillis();
        new Thread(() -> {
            try {
                if (newCity != null) {
                    JSONObject c = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&name="
                        + URLEncoder.encode(newCity, "UTF-8")).getJSONArray("results").getJSONObject(0);
                    prefs.edit().putString("city", c.getString("name"))
                        .putString("lat", String.valueOf(c.getDouble("latitude")))
                        .putString("lon", String.valueOf(c.getDouble("longitude"))).apply();
                }
                JSONObject now = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&latitude="
                    + prefs.getString("lat", "") + "&longitude=" + prefs.getString("lon", "")).getJSONObject("current");
                int code = now.getInt("weather_code");
                String sky = code == 0 ? "☀" : code <= 3 ? "⛅" : code <= 48 ? "🌫"
                    : code <= 67 ? "🌧" : code <= 77 ? "❄" : code <= 82 ? "🌧"
                    : code <= 86 ? "❄" : "⛈";
                String label = sky + " " + Math.round(now.getDouble("temperature_2m")) + "°";
                runOnUiThread(() -> weather.setText(label));
            } catch (Exception e) {
                weatherTime = 0;
                runOnUiThread(() -> toast("Не удалось получить погоду"));
            }
        }).start();
    }

    private JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream(); Scanner sc = new Scanner(in, "UTF-8")) {
            return new JSONObject(sc.useDelimiter("\\A").next());
        } finally {
            c.disconnect();
        }
    }

    private void start(Intent i) {
        try { startActivity(i); } catch (Exception e) { toast("Не удалось открыть"); }
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
