package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
;
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private TextView wallpaperChoice;
    private TextView weatherCityChoice;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;
    private int columns;
    private String clockFormat;
    private boolean animations;
    private boolean advancedEffects;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        applyBlurredBackdrop();
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config config = Config.load(this);
        View reorderChoice = findViewById(R.id.reorderChoice);
        reorderChoice.setVisibility(config.launcherSettingsButton ? View.VISIBLE : View.GONE);
        reorderChoice.setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });
        columns = config.columns;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;

        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                changed();
                refresh();
            });
        }
;
;
int[] clockIds = {R.id.clockSystem, R.id.clock12, R.id.clock24};
        for (int i = 0; i < clockIds.length; i++) {
            final String value = CLOCK_FORMATS[i];
            clockChoices[i] = findViewById(clockIds[i]);
            clockChoices[i].setOnClickListener(v -> {
                if (value.equals(clockFormat)) return;
                clockFormat = value;
                choices.edit().putString(Config.CLOCK_FORMAT_KEY, value).apply();
                changed();
                refresh();
            });
        }
        // Mirror text alignment without globally opting the launcher into RTL. Numeric rows
        // still need explicit ordering in Android's no-supportsRtl compatibility mode.
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(clockChoices);
        }
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        weatherCityChoice = findViewById(R.id.weatherCityChoice);
        weatherCityChoice.setOnClickListener(v -> showWeatherCityPicker());
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            changed();
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
            } else {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
                    choices.edit().remove("columns").remove("animations").remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY);
            Config current = Config.load(this);
            columns = current.columns;
            clockFormat = current.clockFormat;
            animations = current.animations;
            advancedEffects = current.animations && current.advancedEffects;
            changed();
            refresh();
        });
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v ->
                open(new Intent(this, HomeSettingsActivity.class)));
        refresh();
        if (config.launcherSettingsButton) reorderChoice.requestFocus();
        else columnChoices[Math.max(0, Math.min(columns - 4, 3))].requestFocus();
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private static final String[][] PRESET_CITIES = {
            {"Томск", "56.4977", "84.9744"},
            {"Москва", "55.7558", "37.6173"},
            {"Санкт-Петербург", "59.9343", "30.3351"},
            {"Новосибирск", "55.0084", "82.9357"},
            {"Екатеринбург", "56.8389", "60.6057"},
            {"Казань", "55.7961", "49.1064"},
            {"Нижний Новгород", "56.3269", "44.0059"},
            {"Челябинск", "55.1644", "61.4368"},
            {"Самара", "53.1959", "50.1002"},
            {"Омск", "54.9885", "73.3242"},
            {"Ростов-на-Дону", "47.2357", "39.7015"},
            {"Уфа", "54.7388", "55.9721"},
            {"Красноярск", "56.0153", "92.8932"},
            {"Воронеж", "51.6720", "39.1843"},
            {"Пермь", "58.0105", "56.2502"},
            {"Волгоград", "48.7080", "44.5133"},
            {"Краснодар", "45.0355", "38.9753"},
            {"Тюмень", "57.1522", "65.5272"},
            {"Иркутск", "52.2869", "104.3050"},
            {"Владивосток", "43.1155", "131.8855"},
            {"Минск", "53.9006", "27.5590"},
            {"Алматы", "43.2389", "76.8897"},
            {"Астана", "51.1694", "71.4491"}
    };

    private void saveWeatherCity(String name, String lat, String lon) {
        choices.edit()
                .putString("weather_city_name", name)
                .putString("weather_city_lat", lat)
                .putString("weather_city_lon", lon)
                .apply();
        changed();
        refresh();
        Toast.makeText(this, "Город погоды: " + name, Toast.LENGTH_SHORT).show();
    }

    private void showWeatherCityPicker() {
        String current = choices.getString("weather_city_name", "Томск");
        String[] labels = new String[PRESET_CITIES.length + 1];
        int checked = -1;
        for (int i = 0; i < PRESET_CITIES.length; i++) {
            labels[i] = PRESET_CITIES[i][0];
            if (PRESET_CITIES[i][0].equalsIgnoreCase(current)) checked = i;
        }
        labels[PRESET_CITIES.length] = "Другой город (ввести название)...";

        new AlertDialog.Builder(this)
                .setTitle("Город для погоды")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == PRESET_CITIES.length) {
                        showCustomCityDialog();
                    } else {
                        saveWeatherCity(PRESET_CITIES[which][0], PRESET_CITIES[which][1], PRESET_CITIES[which][2]);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showCustomCityDialog() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Например: Сочи или Калининград");
        input.setSingleLine(true);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        new AlertDialog.Builder(this)
                .setTitle("Введите название города")
                .setView(box)
                .setPositiveButton("Найти", (dialog, which) -> {
                    String query = input.getText() != null ? input.getText().toString().trim() : "";
                    if (query.isEmpty()) return;
                    searchAndSaveCity(query);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void searchAndSaveCity(String query) {
        new Thread(() -> {
            try {
                String encoded = java.net.URLEncoder.encode(query, "UTF-8");
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                        "https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=1&language=ru&format=json"
                ).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                java.io.BufferedReader r = new java.io.BufferedReader(
                        new java.io.InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String ln;
                while ((ln = r.readLine()) != null) sb.append(ln);
                r.close();
                org.json.JSONObject rootJson = new org.json.JSONObject(sb.toString());
                org.json.JSONArray results = rootJson.optJSONArray("results");
                if (results != null && results.length() > 0) {
                    org.json.JSONObject first = results.getJSONObject(0);
                    String resolvedName = first.optString("name", query);
                    String lat = String.valueOf(first.getDouble("latitude"));
                    String lon = String.valueOf(first.getDouble("longitude"));
                    runOnUiThread(() -> saveWeatherCity(resolvedName, lat, lon));
                } else {
                    runOnUiThread(() -> Toast.makeText(this, "Город не найден: " + query, Toast.LENGTH_LONG).show());
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Ошибка поиска города (проверьте сеть)", Toast.LENGTH_LONG).show());
            }
        }, "city-search").start();
    }

    private void showWallpaperPicker() {
        File dir = Config.dir(this);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    changed();
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        changed();
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
for (int i = 0; i < clockChoices.length; i++) {
            clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
        }
        animationsChoice.setText(getString(R.string.animations_state,
                getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(getString(R.string.advanced_effects_state,
                getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        wallpaperChoice.setText(getString(R.string.wallpaper_state,
                "none".equals(wallpaperCurrent) ? getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : getString(R.string.wallpaper_theme_default)));
        String cityName = choices.getString("weather_city_name", "Томск");
        weatherCityChoice.setText("Город для погоды: " + cityName);
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        followThemeChoice.setSelected(!hasOnTvChoices());
    }

    private boolean hasOnTvChoices() {
                return choices.contains("columns") || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.CLOCK_FORMAT_KEY) || choices.contains(OpenOnStart.KEY);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    private void applyBlurredBackdrop() {
        android.widget.ImageView blurView = findViewById(R.id.blurBackdrop);
        if (blurView == null) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && getWindow() != null) {
            getWindow().setBackgroundBlurRadius(48);
        }
        try {
            android.graphics.Bitmap source = captureWallpaperOrFallback();
            if (source != null) {
                android.graphics.Bitmap blurred = fastBoxBlur(source, 8, 3);
                blurView.setImageBitmap(blurred);
            }
        } catch (Throwable ignored) {
        }
    }

    private android.graphics.Bitmap captureWallpaperOrFallback() {
        File dir = Config.dir(this);
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        String chosen = choices != null ? choices.getString(Config.WALLPAPER_CHOICE_KEY, null) : null;
        File target = null;
        if (!"none".equals(chosen)) {
            if (chosen != null && dir != null) {
                File f = new File(new File(dir, "wallpapers"), chosen);
                if (f.isFile()) target = f;
            }
            if (target == null && single != null && single.isFile()) {
                target = single;
            }
            if (target == null && dir != null) {
                List<File> imgs = WallpaperRotation.images(new File(dir, "wallpapers"));
                if (!imgs.isEmpty()) target = imgs.get(0);
            }
        }
        android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
        opts.inSampleSize = 4;
        if (target != null && target.isFile()) {
            android.graphics.Bitmap decoded = android.graphics.BitmapFactory.decodeFile(target.getAbsolutePath(), opts);
            if (decoded != null) return decoded;
        }
        android.graphics.Bitmap fallback = android.graphics.Bitmap.createBitmap(160, 90, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(fallback);
        c.drawColor(0xFF1B2631);
        return fallback;
    }

    private static android.graphics.Bitmap fastBoxBlur(android.graphics.Bitmap src, int radius, int passes) {
        int w = Math.max(1, src.getWidth() / 2);
        int h = Math.max(1, src.getHeight() / 2);
        android.graphics.Bitmap current = android.graphics.Bitmap.createScaledBitmap(src, w, h, true);
        if (current.getConfig() != android.graphics.Bitmap.Config.ARGB_8888) {
            android.graphics.Bitmap argb = current.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
            current.recycle();
            current = argb;
        } else if (!current.isMutable()) {
            android.graphics.Bitmap mut = current.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
            current.recycle();
            current = mut;
        }
        int r = Math.max(1, Math.min(radius, Math.min(w, h) / 2));
        int[] pixels = new int[w * h];
        int[] temp = new int[w * h];
        for (int p = 0; p < passes; p++) {
            current.getPixels(pixels, 0, w, 0, 0, w, h);
            int window = r * 2 + 1;
            for (int y = 0; y < h; y++) {
                int rowOff = y * w;
                int sumA = 0, sumR = 0, sumG = 0, sumB = 0;
                for (int i = -r; i <= r; i++) {
                    int px = pixels[rowOff + Math.max(0, Math.min(w - 1, i))];
                    sumA += (px >>> 24) & 0xFF;
                    sumR += (px >>> 16) & 0xFF;
                    sumG += (px >>> 8) & 0xFF;
                    sumB += px & 0xFF;
                }
                for (int x = 0; x < w; x++) {
                    temp[rowOff + x] = ((sumA / window) << 24)
                            | ((sumR / window) << 16)
                            | ((sumG / window) << 8)
                            | (sumB / window);
                    int addIdx = Math.min(w - 1, x + r + 1);
                    int remIdx = Math.max(0, x - r);
                    int addPx = pixels[rowOff + addIdx];
                    int remPx = pixels[rowOff + remIdx];
                    sumA += ((addPx >>> 24) & 0xFF) - ((remPx >>> 24) & 0xFF);
                    sumR += ((addPx >>> 16) & 0xFF) - ((remPx >>> 16) & 0xFF);
                    sumG += ((addPx >>> 8) & 0xFF) - ((remPx >>> 8) & 0xFF);
                    sumB += (addPx & 0xFF) - (remPx & 0xFF);
                }
            }
            for (int x = 0; x < w; x++) {
                int sumA = 0, sumR = 0, sumG = 0, sumB = 0;
                for (int i = -r; i <= r; i++) {
                    int idx = Math.max(0, Math.min(h - 1, i)) * w + x;
                    int px = temp[idx];
                    sumA += (px >>> 24) & 0xFF;
                    sumR += (px >>> 16) & 0xFF;
                    sumG += (px >>> 8) & 0xFF;
                    sumB += px & 0xFF;
                }
                for (int y = 0; y < h; y++) {
                    pixels[y * w + x] = ((sumA / window) << 24)
                            | ((sumR / window) << 16)
                            | ((sumG / window) << 8)
                            | (sumB / window);
                    int addIdx = Math.min(h - 1, y + r + 1) * w + x;
                    int remIdx = Math.max(0, y - r) * w + x;
                    int addPx = temp[addIdx];
                    int remPx = temp[remIdx];
                    sumA += ((addPx >>> 24) & 0xFF) - ((remPx >>> 24) & 0xFF);
                    sumR += ((addPx >>> 16) & 0xFF) - ((remPx >>> 16) & 0xFF);
                    sumG += ((addPx >>> 8) & 0xFF) - ((remPx >>> 8) & 0xFF);
                    sumB += (addPx & 0xFF) - (remPx & 0xFF);
                }
            }
            current.setPixels(pixels, 0, w, 0, 0, w, h);
        }
        return current;
    }
}
