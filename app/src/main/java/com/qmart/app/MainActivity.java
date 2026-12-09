package com.qmart.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int INK=Color.rgb(38,53,48), MUTED=Color.rgb(113,127,119), BG=Color.rgb(246,248,243), GREEN=Color.rgb(64,112,94);
    private static final int MAX_RESULTS = 80;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<FDroidRepository.App> apps = new ArrayList<>();
    private LinearLayout results, chips;
    private EditText search;
    private String category = "All";
    private String status = "Loading apps from F-Droid...";
    private String pendingInstall;
    private boolean downloading;
    private boolean awaitingPermission;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pendingInstall = state.getString("pendingInstall");
            awaitingPermission = state.getBoolean("awaitingPermission");
        }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20),dp(12),dp(20),0);
        page.setBackgroundColor(BG);
        setContentView(page);
        page.addView(label("QMart",30,INK,true));
        TextView sub = label("Open-source apps from F-Droid.",14,MUTED,false);
        LinearLayout.LayoutParams subp = new LinearLayout.LayoutParams(-1,-2);
        subp.bottomMargin=dp(18);
        page.addView(sub,subp);
        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(INK);
        search.setHintTextColor(MUTED);
        search.setHint("Search apps");
        search.setPadding(dp(16),0,dp(16),0);
        search.setBackground(shape(Color.WHITE,18,Color.rgb(232,237,230),1));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        page.addView(search,new LinearLayout.LayoutParams(-1,dp(52)));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { render(); }
            public void afterTextChanged(Editable e) {}
        });
        TextView title = label("Explore",19,INK,true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1,-2);
        tp.topMargin=dp(20);
        tp.bottomMargin=dp(10);
        page.addView(title,tp);
        HorizontalScrollView categoryScroll = new HorizontalScrollView(this);
        categoryScroll.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        categoryScroll.addView(chips);
        page.addView(categoryScroll,new LinearLayout.LayoutParams(-1,dp(42)));
        ScrollView list = new ScrollView(this);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setPadding(0,dp(10),0,dp(22));
        list.addView(results);
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        renderCategories();
        render();
        loadCatalog();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("pendingInstall", pendingInstall);
        state.putBoolean("awaitingPermission", awaitingPermission);
    }

    @Override protected void onResume() {
        super.onResume();
        if (awaitingPermission && Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls()) {
            awaitingPermission = false;
            installPending();
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private void loadCatalog() {
        worker.execute(() -> {
            try {
                List<FDroidRepository.App> loaded = FDroidRepository.load();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    apps.clear();
                    apps.addAll(loaded);
                    status = apps.isEmpty() ? "No compatible apps found in the F-Droid catalog." : null;
                    renderCategories();
                    render();
                });
            } catch (Exception e) {
                Log.e("QMart", "Failed to load the F-Droid catalog", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    status = "Could not load F-Droid. Check your connection and tap here to retry.";
                    render();
                });
            }
        });
    }

    private void renderCategories() {
        chips.removeAllViews();
        TreeSet<String> categories = new TreeSet<>();
        for (FDroidRepository.App app : apps) categories.addAll(app.categories);
        List<String> all = new ArrayList<>();
        all.add("All");
        all.addAll(categories);
        for (String c : all) {
            TextView chip = label(c,13,c.equals(category)?Color.WHITE:GREEN,true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16),0,dp(16),0);
            chip.setBackground(shape(c.equals(category)?GREEN:Color.WHITE,20,Color.TRANSPARENT,0));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2,dp(38));
            cp.rightMargin=dp(8);
            chips.addView(chip,cp);
            chip.setOnClickListener(v -> { category=c; renderCategories(); render(); });
        }
    }

    private void render() {
        if (results == null) return;
        results.removeAllViews();
        if (status != null) {
            TextView message = label(status,14,MUTED,false);
            message.setGravity(Gravity.CENTER);
            message.setPadding(0,dp(30),0,dp(30));
            if (status.startsWith("Could not")) message.setOnClickListener(v -> {
                status = "Loading apps from F-Droid...";
                render();
                loadCatalog();
            });
            results.addView(message);
            return;
        }
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int matches = 0;
        for (FDroidRepository.App app : apps) {
            if (!category.equals("All") && !app.categories.contains(category)) continue;
            if (!q.isEmpty() && !app.name.toLowerCase(Locale.ROOT).contains(q)
                    && !app.summary.toLowerCase(Locale.ROOT).contains(q)
                    && !app.packageName.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (matches++ < MAX_RESULTS) results.addView(card(app));
        }
        if (matches == 0) results.addView(label("No apps found. Try another search.",14,MUTED,false));
        else if (matches > MAX_RESULTS) results.addView(label("Showing the first " + MAX_RESULTS + " results. Search to narrow the list.",14,MUTED,false));
    }

    private View card(FDroidRepository.App app) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(13),dp(12),dp(12),dp(12));
        row.setBackground(shape(Color.WHITE,20,Color.rgb(235,239,233),1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1,dp(82));
        rp.bottomMargin=dp(9);
        row.setLayoutParams(rp);
        TextView icon = label(app.name.substring(0,1).toUpperCase(Locale.ROOT),24,GREEN,true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(shape(Color.rgb(237,244,237),15,Color.TRANSPARENT,0));
        row.addView(icon,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(12),0,dp(5),0);
        row.addView(copy,new LinearLayout.LayoutParams(0,-1,1));
        TextView name = label(app.name,15,INK,true);
        name.setSingleLine(true);
        copy.addView(name);
        TextView desc = label(app.summary,12,MUTED,false);
        desc.setSingleLine(true);
        LinearLayout.LayoutParams descp = new LinearLayout.LayoutParams(-1,-2);
        descp.topMargin=dp(4);
        copy.addView(desc,descp);
        TextView get = label("Get",13,GREEN,true);
        get.setGravity(Gravity.CENTER);
        get.setBackground(shape(Color.rgb(232,242,233),18,Color.TRANSPARENT,0));
        row.addView(get,new LinearLayout.LayoutParams(dp(58),dp(36)));
        get.setOnClickListener(v -> download(app));
        row.setOnClickListener(v -> download(app));
        return row;
    }

    private void download(FDroidRepository.App app) {
        if (downloading) {
            Toast.makeText(this,"A download is already in progress.",Toast.LENGTH_SHORT).show();
            return;
        }
        downloading = true;
        Toast.makeText(this,"Downloading " + app.name + "...",Toast.LENGTH_LONG).show();
        worker.execute(() -> {
            try {
                File apk = FDroidRepository.download(this, app);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    downloading = false;
                    pendingInstall = apk.getName();
                    if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                        awaitingPermission = true;
                        Toast.makeText(this,"Allow QMart to install apps, then return to continue.",Toast.LENGTH_LONG).show();
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                        } catch (ActivityNotFoundException e) {
                            awaitingPermission = false;
                            Toast.makeText(this,"Cannot open the install permission settings.",Toast.LENGTH_LONG).show();
                        }
                    } else installPending();
                });
            } catch (Exception e) {
                Log.e("QMart", "Failed to download or verify " + app.packageName, e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    downloading = false;
                    Toast.makeText(this,"APK download or verification failed. Please try again.",Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void installPending() {
        if (pendingInstall == null) return;
        File apk = new File(new File(getFilesDir(), "apks"), pendingInstall);
        if (!apk.isFile()) {
            pendingInstall = null;
            Toast.makeText(this,"The downloaded APK is no longer available.",Toast.LENGTH_LONG).show();
            return;
        }
        Uri uri = new Uri.Builder().scheme("content").authority(getPackageName()+".apks").appendPath(pendingInstall).build();
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri,"application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
            pendingInstall = null;
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,"No APK installer is available on this device.",Toast.LENGTH_LONG).show();
        }
    }

    private TextView label(String s,int size,int color,boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private GradientDrawable shape(int color,int radius,int stroke,int width) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        if (width>0) d.setStroke(dp(width),stroke);
        return d;
    }
    private int dp(int n) { return (int)(n*getResources().getDisplayMetrics().density+0.5f); }
}
