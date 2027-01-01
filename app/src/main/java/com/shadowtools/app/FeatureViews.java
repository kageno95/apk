package com.shadowtools.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Compact builder for the categorized Home, Download Hub, Alight Motion Hub,
 * and the new Viu, AM Bulk, AM Finder, and Enchanted HD screens.
 */
final class FeatureViews {
    static final int REQ_PICK_MEDIA = 4107;

    interface Host {
        void navigate(String viewId);
        void copy(String text);
        void openUrl(String url);
        void toast(String msg, String type);
        void paste(EditText target);
        void hideKeyboard();
        TouchFxOverlayView fx();
        ExecutorService exec();
        Handler handler();
    }

    private final Activity act;
    private final Host host;

    // Enchanted state
    private int hdMode = ImageEnhancer.MODE_2X;
    private boolean hdAsPng = false;
    private boolean hdBusy = false;
    private Uri selectedHdUri;
    private ImageEnhancer.EnhanceResult lastHdResult;
    private ImageView hdBeforePreview;
    private ImageView hdAfterPreview;
    private LinearLayout hdArrowRow;
    private LinearLayout hdAfterBox;
    private TextView hdStatus;
    private LinearLayout hdResultBox;
    private Button hdRunBtn;
    private Button hdSaveBtn;
    private ProgressBar hdSpin;
    private Button hdPickPhotoBtn;
    private Button hdPickVideoBtn;

    // AM Bulk cancel flag
    private final AtomicBoolean bulkCancel = new AtomicBoolean(false);
    private boolean bulkRunning = false;

    // Home card visibility refs (AM hidden for non-admin/sub-admin)
    private View homeDownloadCard;
    private View homeAmCard;

    FeatureViews(Activity act, Host host) {
        this.act = act;
        this.host = host;
    }

    void setAmVisible(boolean visible) {
        if (homeAmCard != null) {
            homeAmCard.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (homeDownloadCard != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(visible ? dp(6) : 0);
            homeDownloadCard.setLayoutParams(lp);
        }
    }

    // ===================== CATEGORY CARDS (HOME) =====================
    View buildCategoryHome() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("MEDIA TOOLKIT", ShadowTheme.RED2));

        TextView h1 = title("Shadow", "Tools", 38f, ShadowTheme.RED2);
        v.addView(h1, margins(wrap(), 0, 16, 0, 8));
        v.addView(subtitle("Pilih kategori fitur yang kamu butuhkan."), margins(match(), 0, 0, 0, 24));

        // 2x2 attractive category grid
        LinearLayout r1 = row();
        homeDownloadCard = categoryCard("Download", "16 Platform · Auto · Storage", "download",
                ShadowTheme.RED2, ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, "16+", "download-hub");
        homeAmCard = categoryCard("Alight Motion", "Premium · Bulk · Finder", "crown",
                ShadowTheme.GREEN, ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, "3 TOOL", "am-hub");
        r1.addView(homeDownloadCard, cellLp(true));
        r1.addView(homeAmCard, cellLp(false));
        v.addView(r1, margins(match(), 0, 0, 0, 12));

        LinearLayout r2 = row();
        r2.addView(categoryCard("Viu", "Akun Viu Premium Instan", "tv",
                ShadowTheme.GOLD, ShadowTheme.GOLD_SOFT, ShadowTheme.GOLD_BORDER, "NEW", "viu"), cellLp(true));
        r2.addView(categoryCard("Enchanted", "HD Foto 2x / 4x / V2", "wand",
                ShadowTheme.CYAN, ShadowTheme.CYAN_SOFT, ShadowTheme.CYAN_BORDER, "HD", "enchanted"), cellLp(false));
        v.addView(r2, margins(match(), 0, 0, 0, 12));

        // Featured Streaming Anime category card (switches to full standalone UI)
        v.addView(animeEntryCard(), margins(match(), 0, 0, 0, 16));

        // Quick hint strip
        LinearLayout tip = row();
        tip.setGravity(Gravity.CENTER_VERTICAL);
        tip.setPadding(dp(14), dp(12), dp(14), dp(12));
        tip.setBackground(ShadowTheme.rippleSurface(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(13), 0x22FF6277));
        ShadowIconView sIco = new ShadowIconView(act, "sparkles", ShadowTheme.RED2);
        tip.addView(sIco, margins(new LinearLayout.LayoutParams(dp(18), dp(18)), 0, 0, 10, 0));
        LinearLayout tc = col();
        TextView tt = text("Auto-Detect Cepat", 13.5f, ShadowTheme.TEXT, true);
        TextView ts = text("Tempel link apa saja & deteksi otomatis", 11.5f, ShadowTheme.MUTED, false);
        tc.addView(tt); tc.addView(ts);
        tip.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ShadowIconView arr = new ShadowIconView(act, "arrow_up_right", ShadowTheme.MUTED);
        tip.addView(arr, new LinearLayout.LayoutParams(dp(15), dp(15)));
        tip.setOnClickListener(x -> host.navigate("auto"));
        ShadowTheme.applyFx(tip, host.fx(), ShadowTheme.RED2, 13f, sIco, arr);
        v.addView(tip, match());

        v.addView(footer(), match());
        return v;
    }

    private View animeEntryCard() {
        int blue = Color.parseColor("#60A5FA");
        int blueSoft = Color.parseColor("#2A3B82F6");
        int blueBorder = Color.parseColor("#8060A5FA");

        LinearLayout c = row();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#383B82F6"), Color.parseColor("#111726"), ShadowTheme.PANEL});
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), blueBorder);
        c.setBackground(bg);
        c.setContentDescription("ShadowNime");

        FrameLayout icoBox = new FrameLayout(act);
        icoBox.setBackground(ShadowTheme.roundRect(blueSoft, blueBorder, dp(1), dp(12)));
        ShadowIconView iv = new ShadowIconView(act, "play_fill", blue);
        icoBox.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        c.addView(icoBox, margins(new LinearLayout.LayoutParams(dp(44), dp(44)), 0, 0, 14, 0));

        LinearLayout mid = col();
        LinearLayout titleRow = row();
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView ttl = text("ShadowNime", 16.5f, ShadowTheme.TEXT, true);
        ttl.setLetterSpacing(-0.02f);
        titleRow.addView(ttl, margins(wrap(), 0, 0, 8, 0));
        TextView bd = text("SUB INDO", 9f, blue, true);
        bd.setLetterSpacing(0.08f);
        bd.setPadding(dp(7), dp(2), dp(7), dp(2));
        bd.setBackground(ShadowTheme.pill(blueSoft, blueBorder, dp(1)));
        titleRow.addView(bd);
        mid.addView(titleRow);

        TextView sub = text("Streaming anime Sub Indo gratis · Player cepat & tanpa login", 11.5f, ShadowTheme.MUTED, false);
        sub.setMaxLines(2);
        mid.addView(sub, margins(match(), 0, 3, 0, 0));
        c.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ShadowIconView arr = new ShadowIconView(act, "arrow_up_right", blue);
        c.addView(arr, margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 8, 0, 0, 0));

        c.setOnClickListener(x -> host.navigate("anime"));
        ShadowTheme.applyFx(c, host.fx(), blue, 16f, icoBox, arr);
        return c;
    }

    private View categoryCard(String name, String desc, String icon, int accent, int softBg, int border, String badge, String target) {
        LinearLayout c = col();
        c.setPadding(dp(14), dp(16), dp(14), dp(16));
        c.setMinimumHeight(dp(138));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ShadowTheme.alphaColor(accent, 28), ShadowTheme.PANEL});
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), border);
        c.setBackground(bg);
        c.setContentDescription(name);

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout icoBox = new FrameLayout(act);
        icoBox.setBackground(ShadowTheme.roundRect(softBg, border, dp(1), dp(11)));
        ShadowIconView iv = new ShadowIconView(act, icon, accent);
        icoBox.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        top.addView(icoBox, new LinearLayout.LayoutParams(dp(38), dp(38)));
        top.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView bd = text(badge, 9.5f, accent, true);
        bd.setLetterSpacing(0.08f);
        bd.setPadding(dp(7), dp(3), dp(7), dp(3));
        bd.setBackground(ShadowTheme.pill(softBg, border, dp(1)));
        top.addView(bd);
        c.addView(top, margins(match(), 0, 0, 0, 16));

        TextView ttl = text(name, 16.5f, ShadowTheme.TEXT, true);
        ttl.setLetterSpacing(-0.02f);
        c.addView(ttl);

        TextView sub = text(desc, 11.5f, ShadowTheme.MUTED, false);
        sub.setMaxLines(2);
        c.addView(sub, margins(match(), 0, 4, 0, 12));

        LinearLayout foot = row();
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.addView(text("Buka", 11.5f, accent, true));
        foot.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        ShadowIconView arr = new ShadowIconView(act, "arrow_up_right", accent);
        foot.addView(arr, new LinearLayout.LayoutParams(dp(14), dp(14)));
        c.addView(foot, match());

        c.setOnClickListener(x -> host.navigate(target));
        ShadowTheme.applyFx(c, host.fx(), accent, 16f, icoBox, arr);
        return c;
    }

    // ===================== DOWNLOAD HUB =====================
    View buildDownloadHub() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("DOWNLOAD", ShadowTheme.RED2));
        v.addView(title("Download ", "Media", 32f, ShadowTheme.RED2), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("16 platform media, Auto-Detect & Riwayat."), margins(match(), 0, 0, 0, 18));

        // Top shortcuts: Auto + History
        LinearLayout shortcuts = row();
        shortcuts.addView(actionTile("Auto-Detect", "Deteksi link otomatis", "sparkles", ShadowTheme.RED2,
                ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, "auto"), cellLp(true));
        shortcuts.addView(actionTile("Riwayat", "Tautan tersimpan lokal", "clock", ShadowTheme.GOLD,
                ShadowTheme.GOLD_SOFT, ShadowTheme.GOLD_BORDER, "history"), cellLp(false));
        v.addView(shortcuts, margins(match(), 0, 0, 0, 10));

        LinearLayout storageRow = row();
        storageRow.addView(actionTile("Storage Manager", "Kelola video & foto terunduh", "storage", ShadowTheme.CYAN,
                ShadowTheme.CYAN_SOFT, ShadowTheme.CYAN_BORDER, "storage"), match());
        v.addView(storageRow, margins(match(), 0, 0, 0, 16));

        // Platform 2-col grid
        List<ToolCatalog.Tool> platforms = new ArrayList<>();
        for (ToolCatalog.Tool t : ToolCatalog.TOOLS) {
            if ("Download".equals(t.group) && !t.isSpecialView && !"auto".equals(t.id)) platforms.add(t);
        }
        for (int i = 0; i < platforms.size(); i += 2) {
            LinearLayout r = row();
            r.addView(toolChip(platforms.get(i), ShadowTheme.RED2), cellLp(true));
            if (i + 1 < platforms.size()) r.addView(toolChip(platforms.get(i + 1), ShadowTheme.RED2), cellLp(false));
            else r.addView(new View(act), cellLp(false));
            v.addView(r, margins(match(), 0, 0, 0, 9));
        }

        v.addView(backBtn(), margins(match(), 0, 10, 0, 0));
        v.addView(footer(), match());
        return v;
    }

    // ===================== ALIGHT MOTION HUB =====================
    View buildAmHub() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("ALIGHT MOTION", ShadowTheme.GREEN));
        v.addView(title("Alight ", "Motion", 32f, ShadowTheme.GREEN), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("Pilih fitur Alight Motion yang ingin digunakan."), margins(match(), 0, 0, 0, 20));

        v.addView(featureRowCard("AM Premium", "Kirim magic link & aktivasi premium manual (2 langkah).",
                "crown", ShadowTheme.GREEN, ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, "amprem"), margins(match(), 0, 0, 0, 10));
        v.addView(featureRowCard("AM Bulk Auto", "Buat email sementara & klaim banyak akun otomatis.",
                "layers", ShadowTheme.GREEN, ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, "ambulk"), margins(match(), 0, 0, 0, 10));
        v.addView(featureRowCard("AM Preset Finder", "Scan komentar & balasan TikTok untuk link preset AM.",
                "search", ShadowTheme.CYAN, ShadowTheme.CYAN_SOFT, ShadowTheme.CYAN_BORDER, "amfinder"), margins(match(), 0, 0, 0, 14));

        v.addView(backBtn(), match());
        v.addView(footer(), match());
        return v;
    }

    // ===================== VIU PREMIUM (viuakun.js) =====================
    View buildViuView() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("VIU PREMIUM", ShadowTheme.GOLD));
        v.addView(title("Viu ", "Premium", 32f, ShadowTheme.GOLD), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("Ambil akun Viu Premium gratis. Kosongkan Device ID untuk akun baru acak."), margins(match(), 0, 0, 0, 18));

        LinearLayout card = subCard();
        card.addView(label("Device ID / Seed (Opsional)"));
        LinearLayout inpRow = inputRow("Kosongkan untuk acak, atau isi 32 hex / teks seed");
        EditText input = (EditText) inpRow.getTag();
        card.addView(inpRow, margins(match(), 0, 0, 0, 12));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button btnGen = accentBtn("Generate Akun Viu", 0xFFD99B26, ShadowTheme.GOLD, ShadowTheme.LOADER_BG);
        FrameLayout bWrap = btnWithSpin(btnGen, spin);
        card.addView(bWrap, match());

        TextView notice = banner();
        card.addView(notice, margins(match(), 0, 12, 0, 0));

        LinearLayout resBox = col();
        resBox.setVisibility(View.GONE);
        card.addView(resBox, margins(match(), 0, 12, 0, 0));

        Button btnLogin = secBtn("Buka viu.com", ShadowTheme.GOLD);
        btnLogin.setOnClickListener(x -> host.openUrl("https://viu.com"));
        card.addView(btnLogin, margins(match(), 0, 10, 0, 0));
        card.addView(backBtn(), margins(match(), 0, 8, 0, 0));

        btnGen.setOnClickListener(x -> {
            host.hideKeyboard();
            String raw = input.getText().toString().trim();
            setBusy(btnGen, spin, true, "Mengambil akun...");
            setBanner(notice, null, "info");
            resBox.setVisibility(View.GONE);
            resBox.removeAllViews();
            host.exec().execute(() -> {
                try {
                    JSONObject data = ExtraApi.fetchViuAccount(raw);
                    host.handler().post(() -> {
                        setBusy(btnGen, spin, false, "Generate Akun Viu");
                        resBox.setVisibility(View.VISIBLE);
                        String badge = data.optBoolean("is_new") ? "AKUN BARU" : "AKUN EXISTING";
                        TextView st = text(badge + " · " + data.optString("message"), 11f, ShadowTheme.GOLD, true);
                        st.setPadding(dp(9), dp(4), dp(9), dp(4));
                        st.setBackground(ShadowTheme.pill(ShadowTheme.GOLD_SOFT, ShadowTheme.GOLD_BORDER, dp(1)));
                        resBox.addView(st, margins(wrap(), 0, 0, 0, 10));
                        resBox.addView(kvCopyRow("Email", data.optString("email"), ShadowTheme.GOLD));
                        resBox.addView(kvCopyRow("Password", data.optString("password"), ShadowTheme.GOLD));
                        resBox.addView(kvCopyRow("Device ID", data.optString("device_id"), ShadowTheme.GOLD));
                        resBox.addView(text("Diambil: " + data.optString("fetched_at") + "\nSimpan Device ID untuk login ulang ke akun yang sama.",
                                11.5f, ShadowTheme.MUTED, false), margins(match(), 0, 8, 0, 0));
                        host.toast("Akun Viu berhasil diambil!", "success");
                    });
                } catch (Exception e) {
                    host.handler().post(() -> {
                        setBusy(btnGen, spin, false, "Generate Akun Viu");
                        setBanner(notice, "Gagal: " + e.getMessage(), "error");
                    });
                }
            });
        });

        v.addView(card, match());
        v.addView(footer(), match());
        return v;
    }

    // ===================== AM BULK (multiakunam.js) =====================
    View buildAmBulkView() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("ALIGHT MOTION", ShadowTheme.GREEN));
        v.addView(title("AM Bulk ", "Auto", 32f, ShadowTheme.GREEN), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("Otomatis buat temp-mail, tunggu magic link & klaim AM Premium (~1 menit/akun)."), margins(match(), 0, 0, 0, 18));

        LinearLayout card = subCard();
        card.addView(label("Jumlah Akun (1 – 5)"));
        final int[] count = {1};
        LinearLayout seg = segGroup();
        List<Button> segBtns = new ArrayList<>();
        for (int n = 1; n <= 5; n++) {
            final int val = n;
            Button b = segBtn(n + " Akun", n == 1, ShadowTheme.GREEN);
            b.setOnClickListener(x -> {
                count[0] = val;
                for (int i = 0; i < segBtns.size(); i++) styleSeg(segBtns.get(i), i + 1 == val, ShadowTheme.GREEN);
            });
            segBtns.add(b);
            seg.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(seg, margins(match(), 0, 0, 0, 12));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button btnStart = accentBtn("Mulai Klaim Otomatis", 0xFF28A988, ShadowTheme.GREEN, ShadowTheme.LOADER_BG);
        card.addView(btnWithSpin(btnStart, spin), match());

        Button btnStop = secBtn("Hentikan Proses", ShadowTheme.RED2);
        btnStop.setVisibility(View.GONE);
        btnStop.setOnClickListener(x -> {
            bulkCancel.set(true);
            host.toast("Menghentikan setelah langkah saat ini...", "info");
        });
        card.addView(btnStop, margins(match(), 0, 8, 0, 0));

        TextView status = banner();
        card.addView(status, margins(match(), 0, 12, 0, 0));

        LinearLayout results = col();
        card.addView(results, margins(match(), 0, 10, 0, 0));

        Button btnTut = secBtn("Tutorial Login AM", ShadowTheme.GREEN);
        btnTut.setOnClickListener(x -> host.openUrl(ExtraApi.AM_TUTORIAL));
        card.addView(btnTut, margins(match(), 0, 10, 0, 0));
        card.addView(backTo("am-hub", "← Kembali ke Alight Motion"), margins(match(), 0, 8, 0, 0));

        btnStart.setOnClickListener(x -> {
            if (bulkRunning) return;
            bulkRunning = true;
            bulkCancel.set(false);
            results.removeAllViews();
            setBusy(btnStart, spin, true, "Memproses...");
            btnStop.setVisibility(View.VISIBLE);
            final int total = count[0];
            host.exec().execute(() -> {
                int ok = 0;
                for (int i = 1; i <= total; i++) {
                    if (bulkCancel.get()) break;
                    final int idx = i;
                    ExtraApi.BulkResult r = ExtraApi.claimAmBulkOne(bulkCancel,
                            msg -> host.handler().post(() -> setBanner(status, "Akun #" + idx + "/" + total + ": " + msg, "info")));
                    if (r.ok) ok++;
                    final ExtraApi.BulkResult fr = r;
                    host.handler().post(() -> results.addView(bulkResultCard(idx, fr), margins(match(), 0, 0, 0, 8)));
                    if (i < total && !bulkCancel.get()) {
                        try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                    }
                }
                final int fOk = ok;
                host.handler().post(() -> {
                    bulkRunning = false;
                    setBusy(btnStart, spin, false, "Mulai Klaim Otomatis");
                    btnStop.setVisibility(View.GONE);
                    setBanner(status, "Selesai: " + fOk + "/" + total + " akun berhasil diklaim.", fOk > 0 ? "success" : "error");
                    host.toast("AM Bulk selesai: " + fOk + "/" + total, fOk > 0 ? "success" : "error");
                });
            });
        });

        v.addView(card, match());
        v.addView(footer(), match());
        return v;
    }

    private View bulkResultCard(int idx, ExtraApi.BulkResult r) {
        LinearLayout box = col();
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        box.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG,
                r.ok ? ShadowTheme.GREEN_BORDER : ShadowTheme.ERR_BORDER, dp(1), dp(10)));
        box.addView(text("AKUN #" + idx + (r.ok ? "  ·  PREMIUM ✓" : "  ·  GAGAL ✕"),
                12f, r.ok ? ShadowTheme.GREEN : ShadowTheme.RED2, true));
        if (r.email != null) box.addView(text(r.email, 12.5f, ShadowTheme.TEXT, false), margins(match(), 0, 4, 0, 6));
        if (!r.ok && r.error != null) box.addView(text(r.error, 11.5f, ShadowTheme.RED2, false), margins(match(), 0, 0, 0, 6));
        LinearLayout actRow = row();
        if (r.email != null) {
            Button bCp = secBtn("Salin Email", ShadowTheme.GREEN);
            bCp.setOnClickListener(x -> host.copy(r.email));
            actRow.addView(bCp, cellLp(true));
        }
        if (r.inbox != null) {
            Button bIn = secBtn("Buka Inbox", ShadowTheme.CYAN);
            bIn.setOnClickListener(x -> host.openUrl(r.inbox));
            actRow.addView(bIn, cellLp(r.email == null));
        }
        if (actRow.getChildCount() > 0) box.addView(actRow, match());
        return box;
    }

    // ===================== AM FINDER (amfinder2.js) =====================
    View buildAmFinderView() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("ALIGHT MOTION", ShadowTheme.CYAN));
        v.addView(title("AM Preset ", "Finder", 32f, ShadowTheme.CYAN), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("Tempel link video TikTok untuk mencari link preset Alight Motion di komentar."), margins(match(), 0, 0, 0, 18));

        LinearLayout card = subCard();
        card.addView(label("Link Video TikTok"));
        LinearLayout inpRow = inputRow("https://vt.tiktok.com/...");
        EditText input = (EditText) inpRow.getTag();
        card.addView(inpRow, margins(match(), 0, 0, 0, 12));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button btnScan = accentBtn("Cari Preset AM", 0xFF1D9EB3, ShadowTheme.CYAN, ShadowTheme.LOADER_BG);
        card.addView(btnWithSpin(btnScan, spin), match());

        TextView status = banner();
        card.addView(status, margins(match(), 0, 12, 0, 0));

        LinearLayout resBox = col();
        card.addView(resBox, margins(match(), 0, 10, 0, 0));
        card.addView(backTo("am-hub", "← Kembali ke Alight Motion"), margins(match(), 0, 8, 0, 0));

        btnScan.setOnClickListener(x -> {
            String raw = input.getText().toString().trim();
            if (raw.isEmpty()) { setBanner(status, "Masukkan link TikTok terlebih dahulu.", "warn"); return; }
            host.hideKeyboard();
            resBox.removeAllViews();
            setBusy(btnScan, spin, true, "Memindai...");
            setBanner(status, "Menyiapkan pemindaian komentar...", "info");
            host.exec().execute(() -> {
                try {
                    JSONObject data = ExtraApi.findAmPresets(raw,
                            msg -> host.handler().post(() -> setBanner(status, msg, "info")));
                    host.handler().post(() -> {
                        setBusy(btnScan, spin, false, "Cari Preset AM");
                        JSONObject meta = data.optJSONObject("meta");
                        JSONArray presets = data.optJSONArray("presets");
                        int total = presets != null ? presets.length() : 0;
                        setBanner(status, "Selesai! Discan " + data.optInt("main_scanned") + " komentar & "
                                + data.optInt("reply_scanned") + " balasan · " + total + " preset ditemukan.",
                                total > 0 ? "success" : "warn");
                        if (meta != null) {
                            resBox.addView(text(meta.optString("author") + "  ·  " + ExtraApi.fmtNum(meta.optLong("views")) + " views",
                                    12f, ShadowTheme.TEXT_SOFT, true), margins(match(), 0, 0, 0, 8));
                        }
                        if (presets != null) {
                            for (int i = 0; i < presets.length(); i++) {
                                JSONObject p = presets.optJSONObject(i);
                                if (p == null) continue;
                                resBox.addView(presetCard(i + 1, p), margins(match(), 0, 0, 0, 8));
                            }
                        }
                    });
                } catch (Exception e) {
                    host.handler().post(() -> {
                        setBusy(btnScan, spin, false, "Cari Preset AM");
                        setBanner(status, "Gagal: " + e.getMessage(), "error");
                    });
                }
            });
        });

        v.addView(card, match());
        v.addView(footer(), match());
        return v;
    }

    private View presetCard(int num, JSONObject p) {
        LinearLayout b = col();
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.CYAN_BORDER, dp(1), dp(10)));
        String url = p.optString("url");
        b.addView(text("#" + num + "  ·  " + p.optString("source"), 11.5f, ShadowTheme.CYAN, true));
        TextView u = text(url, 12f, ShadowTheme.TEXT, false);
        u.setMaxLines(2);
        u.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        b.addView(u, margins(match(), 0, 4, 0, 4));
        b.addView(text(p.optString("author") + " · ❤ " + p.optString("likes") + " · " + p.optString("date"),
                11f, ShadowTheme.MUTED, false), margins(match(), 0, 0, 0, 8));
        LinearLayout r = row();
        Button cp = secBtn("Salin", ShadowTheme.CYAN);
        cp.setOnClickListener(x -> host.copy(url));
        Button op = accentBtn("Buka Preset", 0xFF1D9EB3, ShadowTheme.CYAN, ShadowTheme.LOADER_BG);
        op.setOnClickListener(x -> host.openUrl(url));
        r.addView(cp, cellLp(true));
        r.addView(op, cellLp(false));
        b.addView(r, match());
        return b;
    }

    // ===================== ENCHANTED HD (hd.js) =====================
    View buildEnchantedView() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.addView(eyebrow("ENCHANTED HD", ShadowTheme.CYAN));
        v.addView(title("Enchanted ", "HD", 32f, ShadowTheme.CYAN), margins(wrap(), 0, 14, 0, 6));
        v.addView(subtitle("Perbesar & pertajam foto langsung di HP (tanpa limit, 100% lokal)."), margins(match(), 0, 0, 0, 18));

        LinearLayout card = subCard();
        card.addView(label("Mode Enhance"));
        LinearLayout seg = segGroup();
        Button b2 = segBtn("2x HD", true, ShadowTheme.CYAN);
        Button b4 = segBtn("4x Ultra", false, ShadowTheme.CYAN);
        Button bv = segBtn("V2 Crisp", false, ShadowTheme.CYAN);
        Runnable syncMode = () -> {
            styleSeg(b2, hdMode == ImageEnhancer.MODE_2X, ShadowTheme.CYAN);
            styleSeg(b4, hdMode == ImageEnhancer.MODE_4X, ShadowTheme.CYAN);
            styleSeg(bv, hdMode == ImageEnhancer.MODE_V2, ShadowTheme.CYAN);
            if (lastHdResult != null && selectedHdUri != null) runEnhance();
        };
        b2.setOnClickListener(x -> { hdMode = ImageEnhancer.MODE_2X; syncMode.run(); });
        b4.setOnClickListener(x -> { hdMode = ImageEnhancer.MODE_4X; syncMode.run(); });
        bv.setOnClickListener(x -> { hdMode = ImageEnhancer.MODE_V2; syncMode.run(); });
        seg.addView(b2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(b4, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(bv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(seg, margins(match(), 0, 0, 0, 10));

        card.addView(label("Format Output"));
        LinearLayout fmtSeg = segGroup();
        Button fJpg = segBtn("JPG (Q95)", true, ShadowTheme.CYAN);
        Button fPng = segBtn("PNG (Dokumen)", false, ShadowTheme.CYAN);
        Runnable syncFmt = () -> {
            styleSeg(fJpg, !hdAsPng, ShadowTheme.CYAN);
            styleSeg(fPng, hdAsPng, ShadowTheme.CYAN);
            if (lastHdResult != null && selectedHdUri != null) runEnhance();
        };
        fJpg.setOnClickListener(x -> { hdAsPng = false; syncFmt.run(); });
        fPng.setOnClickListener(x -> { hdAsPng = true; syncFmt.run(); });
        fmtSeg.addView(fJpg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fmtSeg.addView(fPng, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(fmtSeg, margins(match(), 0, 0, 0, 14));

        hdPickPhotoBtn = secBtn("Pilih Foto", ShadowTheme.CYAN);
        hdPickPhotoBtn.setMinimumHeight(dp(46));
        hdPickPhotoBtn.setOnClickListener(x -> openPicker("image/*"));
        card.addView(hdPickPhotoBtn, match());

        hdSpin = new ProgressBar(act);
        hdSpin.setVisibility(View.GONE);
        hdRunBtn = accentBtn("Enchanted", 0xFF1D9EB3, ShadowTheme.CYAN, ShadowTheme.LOADER_BG);
        hdRunBtn.setEnabled(false);
        hdRunBtn.setAlpha(0.55f);
        hdRunBtn.setOnClickListener(x -> runEnhance());
        card.addView(btnWithSpin(hdRunBtn, hdSpin), margins(match(), 0, 8, 0, 0));

        hdPickVideoBtn = secBtn("Cek Info Video (HD Video)", ShadowTheme.CYAN);
        hdPickVideoBtn.setOnClickListener(x -> openPicker("video/*"));
        card.addView(hdPickVideoBtn, margins(match(), 0, 8, 0, 0));

        hdStatus = banner();
        card.addView(hdStatus, margins(match(), 0, 12, 0, 0));

        hdResultBox = col();
        hdResultBox.setVisibility(View.GONE);

        // Top: Sebelum
        hdResultBox.addView(label("SEBELUM ENCHANTED"));
        hdBeforePreview = new ImageView(act);
        hdBeforePreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hdBeforePreview.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(12)));
        hdResultBox.addView(hdBeforePreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        // Arrow between the 2 photos
        hdArrowRow = row();
        hdArrowRow.setGravity(Gravity.CENTER);
        hdArrowRow.setVisibility(View.GONE);
        TextView arrowPill = text("↓", 18f, ShadowTheme.CYAN, true);
        arrowPill.setGravity(Gravity.CENTER);
        arrowPill.setBackground(ShadowTheme.circle(ShadowTheme.CYAN_SOFT, ShadowTheme.CYAN_BORDER, dp(1)));
        hdArrowRow.addView(arrowPill, new LinearLayout.LayoutParams(dp(36), dp(36)));
        hdResultBox.addView(hdArrowRow, margins(match(), 0, 10, 0, 10));

        // Bottom: Sesudah
        hdAfterBox = col();
        hdAfterBox.setVisibility(View.GONE);
        hdAfterBox.addView(label("SESUDAH ENCHANTED"));
        hdAfterPreview = new ImageView(act);
        hdAfterPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hdAfterPreview.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.CYAN_BORDER, dp(1), dp(12)));
        hdAfterBox.addView(hdAfterPreview, margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)), 0, 0, 0, 10));

        hdSaveBtn = accentBtn("Simpan Galeri", 0xFF28A988, ShadowTheme.GREEN, ShadowTheme.LOADER_BG);
        hdSaveBtn.setOnClickListener(x -> {
            if (lastHdResult == null) return;
            host.exec().execute(() -> {
                try {
                    String path = ImageEnhancer.saveToGallery(act, lastHdResult);
                    host.handler().post(() -> host.toast("Tersimpan: " + path, "success"));
                } catch (Exception e) {
                    host.handler().post(() -> host.toast("Gagal menyimpan: " + e.getMessage(), "error"));
                }
            });
        });
        hdAfterBox.addView(hdSaveBtn, match());
        hdResultBox.addView(hdAfterBox, match());
        card.addView(hdResultBox, margins(match(), 0, 12, 0, 0));

        card.addView(backBtn(), margins(match(), 0, 12, 0, 0));
        v.addView(card, match());
        v.addView(footer(), match());
        return v;
    }

    private void openPicker(String mime) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mime);
            act.startActivityForResult(i, REQ_PICK_MEDIA);
        } catch (Exception e) {
            host.toast("Tidak bisa membuka pemilih file.", "error");
        }
    }

    void handlePickedMedia(Uri uri) {
        if (uri == null || hdStatus == null) return;
        String mime = act.getContentResolver().getType(uri);
        if (mime != null && mime.startsWith("video/")) {
            setBusy(hdRunBtn, hdSpin, true, "Membaca video...");
            host.exec().execute(() -> {
                ImageEnhancer.VideoMeta m = ImageEnhancer.probeVideo(act, uri);
                host.handler().post(() -> {
                    setBusy(hdRunBtn, hdSpin, false, "Enchanted");
                    hdRunBtn.setEnabled(selectedHdUri != null);
                    hdRunBtn.setAlpha(selectedHdUri != null ? 1f : 0.55f);
                    setBanner(hdStatus, "VIDEO TERDETEKSI\n• Resolusi: " + m.width + "×" + m.height
                            + "\n• Durasi: " + ImageEnhancer.fmtDur(m.durationMs)
                            + (m.fps > 0 ? "\n• FPS: " + m.fps : "")
                            + "\n• Ukuran: " + ImageEnhancer.fmtBytes(m.sizeBytes)
                            + "\n\nCatatan: Engine ffmpeg untuk re-encode video belum disertakan di APK ringan ini. Gunakan Pilih Foto untuk HD lokal.",
                            "warn");
                });
            });
            return;
        }
        selectedHdUri = uri;
        lastHdResult = null;
        hdArrowRow.setVisibility(View.GONE);
        hdAfterBox.setVisibility(View.GONE);
        hdBeforePreview.setImageURI(uri);
        hdResultBox.setVisibility(View.VISIBLE);
        hdRunBtn.setEnabled(true);
        hdRunBtn.setAlpha(1f);
        hdRunBtn.setText("Enchanted");
        setBanner(hdStatus, "Foto dipilih. Pilih mode lalu tekan tombol \"Enchanted\".", "info");
    }

    private void runEnhance() {
        if (selectedHdUri == null || hdBusy) return;
        hdBusy = true;
        final Uri uri = selectedHdUri;
        final int mode = hdMode;
        final boolean asPng = hdAsPng;
        final String modeLabel = mode == ImageEnhancer.MODE_4X ? "4x Ultra" : mode == ImageEnhancer.MODE_V2 ? "V2 Crisp" : "2x HD";
        setBusy(hdRunBtn, hdSpin, true, "Memproses " + modeLabel + "...");
        hdRunBtn.setAlpha(0.85f);
        setBanner(hdStatus, "Mengoptimasi foto (" + modeLabel + ")...", "info");
        host.exec().execute(() -> {
            try {
                ImageEnhancer.EnhanceResult r = ImageEnhancer.enhancePhoto(act, uri, mode, asPng);
                host.handler().post(() -> {
                    hdBusy = false;
                    lastHdResult = r;
                    setBusy(hdRunBtn, hdSpin, false, "Enchanted");
                    hdRunBtn.setAlpha(1f);
                    hdBeforePreview.setImageBitmap(r.original);
                    hdAfterPreview.setImageBitmap(r.enhanced);
                    hdArrowRow.setVisibility(View.VISIBLE);
                    hdAfterBox.setVisibility(View.VISIBLE);
                    hdResultBox.setVisibility(View.VISIBLE);
                    setBanner(hdStatus, "Berhasil (" + modeLabel + ")!\n" + r.srcW + "×" + r.srcH + " → " + r.outW + "×" + r.outH
                            + "  ·  " + ImageEnhancer.fmtBytes(r.srcBytes) + " → " + ImageEnhancer.fmtBytes(r.outBytes), "success");
                    host.toast("Foto HD (" + modeLabel + ") siap disimpan!", "success");
                });
            } catch (Exception e) {
                host.handler().post(() -> {
                    hdBusy = false;
                    setBusy(hdRunBtn, hdSpin, false, "Enchanted");
                    hdRunBtn.setAlpha(1f);
                    setBanner(hdStatus, "Gagal: " + e.getMessage(), "error");
                });
            }
        });
    }

    // ===================== COMPACT UI HELPERS =====================
    private View actionTile(String name, String sub, String icon, int accent, int soft, int border, String target) {
        LinearLayout c = row();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        c.setBackground(ShadowTheme.roundRect(soft, border, dp(1), dp(13)));
        ShadowIconView iv = new ShadowIconView(act, icon, accent);
        c.addView(iv, margins(new LinearLayout.LayoutParams(dp(19), dp(19)), 0, 0, 10, 0));
        LinearLayout tc = col();
        tc.addView(text(name, 13.5f, ShadowTheme.TEXT, true));
        tc.addView(text(sub, 10.5f, ShadowTheme.MUTED, false));
        c.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.setOnClickListener(x -> host.navigate(target));
        ShadowTheme.applyFx(c, host.fx(), accent, 13f, iv, null);
        return c;
    }

    private View toolChip(ToolCatalog.Tool tool, int accent) {
        LinearLayout c = row();
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(dp(50));
        c.setPadding(dp(10), dp(12), dp(10), dp(12));
        c.setBackground(ShadowTheme.rippleSurface(ShadowTheme.PANEL, ShadowTheme.LINE, dp(1), dp(11),
                ShadowTheme.alphaColor(accent, 48)));
        ShadowIconView ico = new ShadowIconView(act, tool.icon, accent);
        c.addView(ico, margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 7, 0));
        TextView lbl = text(tool.shortName, 13f, ShadowTheme.TEXT, true);
        lbl.setMaxLines(1); lbl.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(lbl, wrap());
        ShadowIconView arr = new ShadowIconView(act, "arrow_up_right", ShadowTheme.MUTED);
        c.addView(arr, margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 5, 0, 0, 0));
        c.setOnClickListener(x -> host.navigate(tool.id));
        ShadowTheme.applyFx(c, host.fx(), accent, 11f, ico, arr);
        return c;
    }

    private View featureRowCard(String name, String desc, String icon, int accent, int soft, int border, String target) {
        LinearLayout c = row();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, border, dp(1), dp(14)));
        FrameLayout box = new FrameLayout(act);
        box.setBackground(ShadowTheme.roundRect(soft, border, dp(1), dp(11)));
        ShadowIconView iv = new ShadowIconView(act, icon, accent);
        box.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        c.addView(box, margins(new LinearLayout.LayoutParams(dp(42), dp(42)), 0, 0, 12, 0));
        LinearLayout tc = col();
        tc.addView(text(name, 14.5f, ShadowTheme.TEXT, true));
        tc.addView(text(desc, 11.5f, ShadowTheme.MUTED, false), margins(match(), 0, 2, 0, 0));
        c.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ShadowIconView arr = new ShadowIconView(act, "arrow_up_right", accent);
        c.addView(arr, margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 8, 0, 0, 0));
        c.setOnClickListener(x -> host.navigate(target));
        ShadowTheme.applyFx(c, host.fx(), accent, 14f, box, arr);
        return c;
    }

    private View kvCopyRow(String k, String val, int accent) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(11), dp(9), dp(8), dp(9));
        r.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
        LinearLayout tc = col();
        tc.addView(text(k.toUpperCase(Locale.US), 9.5f, ShadowTheme.SUB_BRAND, true));
        TextView vt = text(val, 12.5f, ShadowTheme.TEXT, true);
        vt.setMaxLines(2); vt.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tc.addView(vt, margins(match(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button cp = secBtn("Salin", accent);
        cp.setOnClickListener(x -> host.copy(val));
        r.addView(cp, margins(wrap(), 8, 0, 0, 0));
        LinearLayout.LayoutParams lp = match();
        lp.bottomMargin = dp(7);
        r.setLayoutParams(lp);
        return r;
    }

    private LinearLayout inputRow(String hint) {
        LinearLayout shell = row();
        shell.setGravity(Gravity.CENTER_VERTICAL);
        shell.setPadding(dp(12), dp(3), dp(5), dp(3));
        shell.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(11)));
        EditText et = new EditText(act);
        et.setHint(hint);
        et.setHintTextColor(ShadowTheme.FOOTER_TEXT);
        et.setTextColor(ShadowTheme.TEXT);
        et.setTextSize(13.5f);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        et.setBackground(null);
        et.setMinimumHeight(dp(44));
        shell.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button p = secBtn("Tempel", ShadowTheme.RED2);
        p.setOnClickListener(x -> host.paste(et));
        shell.addView(p, margins(wrap(), 6, 0, 0, 0));
        shell.setTag(et);
        return shell;
    }

    private FrameLayout btnWithSpin(Button b, ProgressBar spin) {
        FrameLayout f = new FrameLayout(act);
        f.addView(b, match());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL | Gravity.END);
        lp.setMarginEnd(dp(14));
        f.addView(spin, lp);
        return f;
    }

    private void setBusy(Button b, ProgressBar spin, boolean busy, String label) {
        b.setEnabled(!busy);
        b.setText(label);
        spin.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private LinearLayout eyebrow(String txt, int color) {
        LinearLayout pill = row();
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(13), dp(7), dp(13), dp(7));
        pill.setBackground(ShadowTheme.pill(ShadowTheme.SIDEBAR_BG, ShadowTheme.LINE_SOFT, dp(1)));
        View d = new View(act);
        d.setBackground(ShadowTheme.circle(color, 0, 0));
        pill.addView(d, margins(new LinearLayout.LayoutParams(dp(7), dp(7)), 0, 0, 8, 0));
        TextView t = text(txt, 10f, ShadowTheme.TEXT_SOFT, true);
        t.setLetterSpacing(0.14f);
        pill.addView(t);
        return pill;
    }

    private TextView title(String pre, String acc, float sp, int color) {
        TextView tv = new TextView(act);
        tv.setText(ShadowTheme.accentTitle(pre, acc, "", color));
        tv.setTextColor(ShadowTheme.TEXT);
        tv.setTextSize(sp);
        tv.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tv.setLetterSpacing(-0.028f);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private TextView subtitle(String s) {
        TextView tv = text(s, 13.5f, ShadowTheme.MUTED, false);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private TextView label(String s) {
        TextView tv = text(s, 12f, ShadowTheme.TEXT_SOFT, true);
        tv.setPadding(0, 0, 0, dp(6));
        return tv;
    }

    private LinearLayout subCard() {
        LinearLayout c = col();
        c.setPadding(dp(16), dp(18), dp(16), dp(18));
        c.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(14)));
        return c;
    }

    private LinearLayout segGroup() {
        LinearLayout g = row();
        g.setPadding(dp(3), dp(3), dp(3), dp(3));
        g.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
        return g;
    }

    private Button segBtn(String txt, boolean actv, int accent) {
        Button b = new Button(act);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextSize(11.5f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setPadding(dp(6), dp(6), dp(6), dp(6));
        b.setMinimumHeight(dp(36));
        b.setMinWidth(0);
        styleSeg(b, actv, accent);
        ShadowTheme.applyFx(b, host.fx(), accent, 8f, null, null);
        return b;
    }

    private void styleSeg(Button b, boolean actv, int accent) {
        b.setTextColor(actv ? Color.WHITE : ShadowTheme.MUTED);
        b.setBackground(actv ? ShadowTheme.roundRect(ShadowTheme.alphaColor(accent, 42),
                ShadowTheme.alphaColor(accent, 140), dp(1), dp(8)) : null);
    }

    private Button accentBtn(String txt, int start, int end, int fg) {
        Button b = new Button(act);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(13.5f);
        b.setTypeface(ShadowTheme.SANS_BOLD);
        b.setMinimumHeight(dp(46));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(ShadowTheme.accentButtonDrawable(act, start, end));
        ShadowTheme.applyFx(b, host.fx(), end, 11f, null, null);
        return b;
    }

    private Button secBtn(String txt, int accent) {
        Button b = new Button(act);
        b.setText(txt);
        b.setAllCaps(false);
        b.setTextColor(ShadowTheme.TEXT);
        b.setTextSize(12.5f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setMinimumHeight(dp(40));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setBackground(ShadowTheme.rippleSurface(ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(10),
                ShadowTheme.alphaColor(accent, 52)));
        ShadowTheme.applyFx(b, host.fx(), accent, 10f, null, null);
        return b;
    }

    private Button backBtn() { return backTo("home", "← Kembali ke Beranda"); }

    private Button backTo(String target, String label) {
        Button b = secBtn(label, ShadowTheme.RED2);
        b.setMinimumHeight(dp(44));
        b.setOnClickListener(x -> host.navigate(target));
        return b;
    }

    private TextView banner() {
        TextView tv = text("", 12.5f, ShadowTheme.TEXT_SOFT, false);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setVisibility(View.GONE);
        return tv;
    }

    private void setBanner(TextView tv, String msg, String type) {
        if (msg == null || msg.isEmpty()) { tv.setVisibility(View.GONE); return; }
        int fg = "error".equals(type) ? ShadowTheme.RED2 : "success".equals(type) ? ShadowTheme.GREEN
                : "warn".equals(type) ? ShadowTheme.WARN : ShadowTheme.TEXT_SOFT;
        int bg = "error".equals(type) ? ShadowTheme.ERR_SOFT : "success".equals(type) ? ShadowTheme.GREEN_SOFT
                : "warn".equals(type) ? ShadowTheme.WARN_SOFT : ShadowTheme.PANEL_ELEVATED;
        int bd = "error".equals(type) ? ShadowTheme.ERR_BORDER : "success".equals(type) ? ShadowTheme.GREEN_BORDER
                : "warn".equals(type) ? ShadowTheme.WARN_BORDER : ShadowTheme.LINE;
        tv.setTextColor(fg);
        tv.setBackground(ShadowTheme.roundRect(bg, bd, dp(1), dp(10)));
        tv.setText(msg);
        tv.setVisibility(View.VISIBLE);
    }

    private TextView footer() {
        TextView f = text("ShadowTools · Hormati hak cipta dan ketentuan layanan sumber konten.", 11f, ShadowTheme.FOOTER_TEXT, false);
        f.setGravity(Gravity.CENTER);
        f.setPadding(dp(8), dp(26), dp(8), dp(8));
        return f;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(act);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(bold ? ShadowTheme.SANS_BOLD : ShadowTheme.SANS);
        return tv;
    }

    private LinearLayout col() { LinearLayout l = new LinearLayout(act); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(act); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    private LinearLayout.LayoutParams match() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); }
    private LinearLayout.LayoutParams cellLp(boolean left) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (left) lp.setMarginEnd(dp(5)); else lp.setMarginStart(dp(5));
        return lp;
    }
    private LinearLayout.LayoutParams margins(LinearLayout.LayoutParams lp, int l, int t, int r, int b) {
        lp.setMargins(dp(l), dp(t), dp(r), dp(b)); return lp;
    }
    private int dp(float v) { return ShadowTheme.dp(act, v); }
}
