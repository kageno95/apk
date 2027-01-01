package com.shadowtools.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * Native UI views for Login, Register, First-Run Admin Setup, and Admin User Management.
 * Styled with {@link ShadowTheme} tokens so it blends seamlessly with the existing app.
 */
final class AuthViews {

    interface Host {
        void onAuthSuccess(AuthManager.UserRecord user);
        void onOAuthClicked(String provider);
        void toast(String msg, String type);
        void hideKeyboard();
        void navigateHome();
        void refreshAccessUi();
        TouchFxOverlayView fx();
        ExecutorService exec();
        Handler handler();
    }

    private final Activity act;
    private final AuthManager auth;
    private final Host host;

    private String authMode = "login"; // setup | login | register

    // Auth Gate container
    private FrameLayout gateOverlay;
    private LinearLayout gateCardHost;

    // Admin management view refs
    private LinearLayout adminUsersList;
    private TextView adminStatsText;
    private LinearLayout adminOAuthHost;

    AuthViews(Activity act, AuthManager auth, Host host) {
        this.act = act;
        this.auth = auth;
        this.host = host;
    }

    // ===================== AUTH GATE OVERLAY (LOGIN / REGISTER / SETUP) =====================

    View buildAuthGate() {
        gateOverlay = new FrameLayout(act);
        gateOverlay.setBackgroundColor(ShadowTheme.BG);
        gateOverlay.setClickable(true);
        gateOverlay.setFocusable(true);

        ScrollView scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout center = col();
        center.setGravity(Gravity.CENTER);
        center.setPadding(dp(20), dp(36), dp(20), dp(36));

        gateCardHost = col();
        gateCardHost.setGravity(Gravity.CENTER_HORIZONTAL);
        center.addView(gateCardHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll.addView(center, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gateOverlay.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        refreshGate();
        return gateOverlay;
    }

    void refreshGate() {
        if (gateOverlay == null || gateCardHost == null) return;
        if (auth.isLoggedIn()) {
            gateOverlay.setVisibility(View.GONE);
            return;
        }
        gateOverlay.setVisibility(View.VISIBLE);
        if (!auth.hasAdminAccount()) {
            authMode = "setup";
        } else if ("setup".equals(authMode)) {
            authMode = "login";
        }
        renderAuthMode();
    }

    boolean isGateVisible() {
        return gateOverlay != null && gateOverlay.getVisibility() == View.VISIBLE;
    }

    private void renderAuthMode() {
        gateCardHost.removeAllViews();

        // Brand header
        TextView eyebrow = eyebrowBadge(
                "setup".equals(authMode) ? "SETUP AWAL" : ("register".equals(authMode) ? "REGISTRASI" : "AUTENTIKASI"),
                "setup".equals(authMode) ? ShadowTheme.GOLD : ShadowTheme.RED2
        );
        gateCardHost.addView(eyebrow, margins(wrap(), 0, 0, 0, 12));

        TextView title = new TextView(act);
        title.setText(ShadowTheme.accentTitle("Shadow", "Tools", ""));
        title.setTextColor(ShadowTheme.TEXT);
        title.setTextSize(32f);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setLetterSpacing(-0.025f);
        title.setGravity(Gravity.CENTER);
        gateCardHost.addView(title, margins(wrap(), 0, 0, 0, 6));

        TextView sub = new TextView(act);
        sub.setTextColor(ShadowTheme.MUTED);
        sub.setTextSize(13f);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(dp(2), 1.1f);
        if ("setup".equals(authMode)) {
            sub.setText("Buat akun Admin pertama kali untuk mengelola akses & fitur Alight Motion.");
        } else if ("register".equals(authMode)) {
            sub.setText("Daftar akun baru sebagai Member.");
        } else {
            sub.setText("Masuk untuk mengakses ShadowTools.");
        }
        gateCardHost.addView(sub, margins(match(), 0, 0, 0, 22));

        LinearLayout card = makeCard();
        if ("setup".equals(authMode)) {
            buildSetupForm(card);
        } else if ("register".equals(authMode)) {
            buildRegisterForm(card);
        } else {
            buildLoginForm(card);
        }
        gateCardHost.addView(card, match());

        TextView foot = new TextView(act);
        foot.setText("Fitur Alight Motion hanya terbuka untuk Admin & Sub Admin.");
        foot.setTextColor(ShadowTheme.FOOTER_TEXT);
        foot.setTextSize(11f);
        foot.setGravity(Gravity.CENTER);
        gateCardHost.addView(foot, margins(match(), 0, 16, 0, 0));
    }

    private void buildSetupForm(LinearLayout card) {
        TextView info = banner("Belum ada Admin. Akun ini akan mendapat akses penuh (Admin) dan dapat mengangkat Sub Admin.", ShadowTheme.GOLD, ShadowTheme.GOLD_SOFT, ShadowTheme.GOLD_BORDER);
        card.addView(info, margins(match(), 0, 0, 0, 14));

        card.addView(fieldLabel("Nama Admin"));
        EditText nameInput = inputField("Contoh: Admin Shadow", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        card.addView(nameInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Email atau Username"));
        EditText idInput = inputField("admin@shadowtools.id", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        card.addView(idInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Password (min. 6 karakter)"));
        EditText pwInput = inputField("••••••••", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pwInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Konfirmasi Password"));
        EditText pw2Input = inputField("Ulangi password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pw2Input, margins(match(), 0, 0, 0, 14));

        TextView feedback = feedbackView();
        card.addView(feedback, margins(match(), 0, 0, 0, 10));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button submit = primaryBtn("Buat Akun Admin");
        FrameLayout btnWrap = buttonWithSpinner(submit, spin);
        submit.setOnClickListener(v -> {
            host.hideKeyboard();
            String name = txt(nameInput);
            String id = txt(idInput);
            String pw = rawTxt(pwInput);
            String pw2 = rawTxt(pw2Input);
            setBusy(submit, spin, true);
            showFeedback(feedback, null, false);
            host.exec().execute(() -> {
                AuthManager.AuthResult res = auth.setupInitialAdmin(name, id, pw, pw2);
                host.handler().post(() -> {
                    setBusy(submit, spin, false);
                    if (res.ok) {
                        host.toast(res.message, "success");
                        host.onAuthSuccess(res.user);
                    } else {
                        showFeedback(feedback, res.message, true);
                    }
                });
            });
        });
        card.addView(btnWrap, match());
    }

    private void buildLoginForm(LinearLayout card) {
        card.addView(fieldLabel("Email atau Username"));
        EditText idInput = inputField("email@contoh.com atau username", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        card.addView(idInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Password"));
        EditText pwInput = inputField("Masukkan password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pwInput, margins(match(), 0, 0, 0, 14));

        TextView feedback = feedbackView();
        card.addView(feedback, margins(match(), 0, 0, 0, 10));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button loginBtn = primaryBtn("Masuk");
        FrameLayout btnWrap = buttonWithSpinner(loginBtn, spin);
        loginBtn.setOnClickListener(v -> {
            host.hideKeyboard();
            String id = txt(idInput);
            String pw = rawTxt(pwInput);
            setBusy(loginBtn, spin, true);
            showFeedback(feedback, null, false);
            host.exec().execute(() -> {
                SupabaseAuthClient sb = auth.getSupabase();
                if (sb != null && sb.isConfigured()) {
                    SupabaseAuthClient.Result sRes = sb.signInWithEmail(id, pw);
                    host.handler().post(() -> {
                        setBusy(loginBtn, spin, false);
                        if (sRes.ok && sRes.user != null) {
                            auth.startExternalSession(sRes.user);
                            pwInput.setText("");
                            host.toast(sRes.message, "success");
                            host.onAuthSuccess(sRes.user);
                        } else {
                            showFeedback(feedback, sRes.message, true);
                        }
                    });
                    return;
                }
                AuthManager.AuthResult res = auth.login(id, pw);
                host.handler().post(() -> {
                    setBusy(loginBtn, spin, false);
                    if (res.ok) {
                        pwInput.setText("");
                        host.toast("Selamat datang, " + res.user.name + " (" + AuthManager.roleDisplayName(res.user.role) + ")", "success");
                        host.onAuthSuccess(res.user);
                    } else {
                        showFeedback(feedback, res.message, true);
                    }
                });
            });
        });
        card.addView(btnWrap, match());

        // Divider for OAuth
        card.addView(orDivider("ATAU MASUK DENGAN"), margins(match(), 0, 16, 0, 12));

        // OAuth provider buttons: Google, GitHub, Facebook
        card.addView(oauthButton("Lanjutkan dengan Google", AuthManager.PROVIDER_GOOGLE, Color.parseColor("#EA4335")),
                margins(match(), 0, 0, 0, 8));
        card.addView(oauthButton("Lanjutkan dengan GitHub", AuthManager.PROVIDER_GITHUB, Color.parseColor("#E6EDF3")),
                margins(match(), 0, 0, 0, 8));
        card.addView(oauthButton("Lanjutkan dengan Facebook", AuthManager.PROVIDER_FACEBOOK, Color.parseColor("#1877F2")),
                margins(match(), 0, 0, 0, 14));

        // Switch to Register
        Button toReg = secondaryBtn("Belum punya akun? Daftar sekarang", ShadowTheme.TEXT_SOFT);
        toReg.setOnClickListener(v -> {
            authMode = "register";
            renderAuthMode();
        });
        card.addView(toReg, match());
    }

    private void buildRegisterForm(LinearLayout card) {
        card.addView(fieldLabel("Nama Lengkap"));
        EditText nameInput = inputField("Nama kamu", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        card.addView(nameInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Email atau Username"));
        EditText idInput = inputField("email@contoh.com atau username", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        card.addView(idInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Password (min. 6 karakter)"));
        EditText pwInput = inputField("Minimal 6 karakter", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pwInput, margins(match(), 0, 0, 0, 12));

        card.addView(fieldLabel("Konfirmasi Password"));
        EditText pw2Input = inputField("Ulangi password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pw2Input, margins(match(), 0, 0, 0, 14));

        TextView note = banner("Akun baru otomatis terdaftar sebagai Member.", ShadowTheme.CYAN, ShadowTheme.CYAN_SOFT, ShadowTheme.CYAN_BORDER);
        card.addView(note, margins(match(), 0, 0, 0, 12));

        TextView feedback = feedbackView();
        card.addView(feedback, margins(match(), 0, 0, 0, 10));

        ProgressBar spin = new ProgressBar(act);
        spin.setVisibility(View.GONE);
        Button regBtn = primaryBtn("Daftar Member");
        FrameLayout btnWrap = buttonWithSpinner(regBtn, spin);
        regBtn.setOnClickListener(v -> {
            host.hideKeyboard();
            String name = txt(nameInput);
            String id = txt(idInput);
            String pw = rawTxt(pwInput);
            String pw2 = rawTxt(pw2Input);
            setBusy(regBtn, spin, true);
            showFeedback(feedback, null, false);
            host.exec().execute(() -> {
                SupabaseAuthClient sb = auth.getSupabase();
                if (sb != null && sb.isConfigured()) {
                    if (!pw.equals(pw2)) {
                        host.handler().post(() -> {
                            setBusy(regBtn, spin, false);
                            showFeedback(feedback, "Konfirmasi password tidak cocok.", true);
                        });
                        return;
                    }
                    SupabaseAuthClient.Result sRes = sb.signUpWithEmail(name, id, pw);
                    host.handler().post(() -> {
                        setBusy(regBtn, spin, false);
                        if (sRes.ok && sRes.user != null) {
                            auth.startExternalSession(sRes.user);
                            host.toast(sRes.message, "success");
                            host.onAuthSuccess(sRes.user);
                        } else {
                            showFeedback(feedback, sRes.message, true);
                        }
                    });
                    return;
                }
                AuthManager.AuthResult res = auth.registerMember(name, id, pw, pw2);
                host.handler().post(() -> {
                    setBusy(regBtn, spin, false);
                    if (res.ok) {
                        host.toast(res.message, "success");
                        host.onAuthSuccess(res.user);
                    } else {
                        showFeedback(feedback, res.message, true);
                    }
                });
            });
        });
        card.addView(btnWrap, match());

        // Divider for OAuth
        card.addView(orDivider("ATAU DAFTAR DENGAN"), margins(match(), 0, 16, 0, 12));

        card.addView(oauthButton("Google", AuthManager.PROVIDER_GOOGLE, Color.parseColor("#EA4335")),
                margins(match(), 0, 0, 0, 8));
        card.addView(oauthButton("GitHub", AuthManager.PROVIDER_GITHUB, Color.parseColor("#E6EDF3")),
                margins(match(), 0, 0, 0, 8));
        card.addView(oauthButton("Facebook", AuthManager.PROVIDER_FACEBOOK, Color.parseColor("#1877F2")),
                margins(match(), 0, 0, 0, 14));

        Button toLogin = secondaryBtn("Sudah punya akun? Masuk", ShadowTheme.TEXT_SOFT);
        toLogin.setOnClickListener(v -> {
            authMode = "login";
            renderAuthMode();
        });
        card.addView(toLogin, match());
    }

    // ===================== ADMIN DATA & USER MANAGEMENT VIEW =====================

    View buildAdminView() {
        LinearLayout v = col();
        v.setGravity(Gravity.CENTER_HORIZONTAL);

        v.addView(eyebrowBadge("ADMIN PANEL", ShadowTheme.GOLD));
        TextView h = new TextView(act);
        h.setText(ShadowTheme.accentTitle("Data ", "Admin & User", "", ShadowTheme.GOLD));
        h.setTextColor(ShadowTheme.TEXT);
        h.setTextSize(30f);
        h.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        h.setLetterSpacing(-0.025f);
        h.setGravity(Gravity.CENTER);
        v.addView(h, margins(wrap(), 0, 14, 0, 6));

        TextView sub = new TextView(act);
        sub.setText("Kelola role Admin, Sub Admin, Member, dan slot konfigurasi OAuth.");
        sub.setTextColor(ShadowTheme.MUTED);
        sub.setTextSize(13f);
        sub.setGravity(Gravity.CENTER);
        v.addView(sub, margins(match(), 0, 0, 0, 18));

        // Stats card
        LinearLayout statsCard = makeCard();
        adminStatsText = new TextView(act);
        adminStatsText.setTextColor(ShadowTheme.TEXT_SOFT);
        adminStatsText.setTextSize(13f);
        adminStatsText.setLineSpacing(dp(3), 1.15f);
        statsCard.addView(adminStatsText, match());
        v.addView(statsCard, margins(match(), 0, 0, 0, 12));

        // Users card
        LinearLayout usersCard = makeCard();
        TextView uTitle = new TextView(act);
        uTitle.setText("Daftar Akun Terdaftar");
        uTitle.setTextColor(ShadowTheme.TEXT);
        uTitle.setTextSize(15f);
        uTitle.setTypeface(ShadowTheme.SANS_BOLD);
        usersCard.addView(uTitle, margins(match(), 0, 0, 0, 10));

        adminUsersList = col();
        usersCard.addView(adminUsersList, match());
        v.addView(usersCard, margins(match(), 0, 0, 0, 12));

        // Supabase OAuth Config card (simple 2-field setup)
        LinearLayout oauthCard = makeCard();
        TextView oTitle = new TextView(act);
        oTitle.setText("Supabase Auth (Google / GitHub / Facebook)");
        oTitle.setTextColor(ShadowTheme.TEXT);
        oTitle.setTextSize(14.5f);
        oTitle.setTypeface(ShadowTheme.SANS_BOLD);
        oauthCard.addView(oTitle, margins(match(), 0, 0, 0, 6));

        TextView oDesc = new TextView(act);
        oDesc.setText("Cukup isi Project URL & Anon Key dari Supabase. Tidak perlu deploy backend sendiri.\n"
                + "Redirect URL di Supabase: " + SupabaseAuthClient.REDIRECT_URI);
        oDesc.setTextColor(ShadowTheme.MUTED);
        oDesc.setTextSize(12f);
        oDesc.setLineSpacing(dp(2), 1.15f);
        oauthCard.addView(oDesc, margins(match(), 0, 0, 0, 12));

        adminOAuthHost = col();
        oauthCard.addView(adminOAuthHost, match());
        v.addView(oauthCard, margins(match(), 0, 0, 0, 14));

        Button back = secondaryBtn("← Kembali ke Beranda", ShadowTheme.TEXT_SOFT);
        back.setOnClickListener(x -> host.navigateHome());
        v.addView(back, match());

        return v;
    }

    void renderAdminData() {
        if (adminUsersList == null || adminStatsText == null || adminOAuthHost == null) return;
        adminUsersList.removeAllViews();
        adminOAuthHost.removeAllViews();

        if (!auth.isAdmin()) {
            adminStatsText.setText("Akses ditolak. Hanya Admin yang dapat membuka halaman ini.");
            return;
        }

        List<AuthManager.UserRecord> users = auth.listUsersForAdmin();
        int admins = 0, subAdmins = 0, members = 0;
        for (AuthManager.UserRecord u : users) {
            if (AuthManager.ROLE_ADMIN.equals(u.role)) admins++;
            else if (AuthManager.ROLE_SUB_ADMIN.equals(u.role)) subAdmins++;
            else members++;
        }
        SupabaseAuthClient sb = auth.getSupabase();
        String sbStatus = (sb != null && sb.isConfigured()) ? "Terhubung (Aktif)" : "Belum diisi (Mode Lokal)";
        adminStatsText.setText(
                "Total Akun: " + users.size()
                        + "\n• Admin: " + admins
                        + "   • Sub Admin: " + subAdmins
                        + "   • Member: " + members
                        + "\n\nSupabase Auth: " + sbStatus
                        + "\nHak Akses AM: Hanya Admin & Sub Admin"
        );

        for (AuthManager.UserRecord u : users) {
            adminUsersList.addView(buildUserRow(u), margins(match(), 0, 0, 0, 8));
        }

        buildSupabaseConfigForm(adminOAuthHost);
    }

    private void buildSupabaseConfigForm(LinearLayout hostBox) {
        SupabaseAuthClient sb = auth.getSupabase();
        hostBox.addView(fieldLabel("Supabase Project URL"));
        EditText urlInput = inputField("https://xxxx.supabase.co", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setText(sb.getUrl());
        hostBox.addView(urlInput, margins(match(), 0, 0, 0, 10));

        hostBox.addView(fieldLabel("Supabase Anon Key (Publishable)"));
        EditText keyInput = inputField("eyJhbGciOiJIUzI1NiIs...", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyInput.setText(sb.getAnonKey());
        hostBox.addView(keyInput, margins(match(), 0, 0, 0, 12));

        LinearLayout btnRow = row();
        Button saveBtn = primaryBtn("Simpan Supabase");
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sLp.setMarginEnd(dp(8));
        saveBtn.setOnClickListener(v -> {
            host.hideKeyboard();
            AuthManager.AuthResult res = sb.saveConfig(txt(urlInput), txt(keyInput));
            host.toast(res.message, res.ok ? "success" : "error");
            renderAdminData();
        });
        btnRow.addView(saveBtn, sLp);

        Button testBtn = secondaryBtn("Test Koneksi", ShadowTheme.CYAN);
        testBtn.setOnClickListener(v -> {
            host.hideKeyboard();
            sb.saveConfig(txt(urlInput), txt(keyInput));
            host.toast("Menghubungi Supabase...", "info");
            host.exec().execute(() -> {
                SupabaseAuthClient.Result res = sb.testConnection();
                host.handler().post(() -> host.toast(res.message, res.ok ? "success" : "error"));
            });
        });
        btnRow.addView(testBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hostBox.addView(btnRow, match());
    }

    private View buildUserRow(AuthManager.UserRecord u) {
        LinearLayout row = col();
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        int roleColor = AuthManager.ROLE_ADMIN.equals(u.role) ? ShadowTheme.GOLD
                : AuthManager.ROLE_SUB_ADMIN.equals(u.role) ? ShadowTheme.GREEN : ShadowTheme.MUTED;
        row.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(12)));

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout info = col();
        TextView nm = new TextView(act);
        nm.setText(u.name);
        nm.setTextColor(ShadowTheme.TEXT);
        nm.setTextSize(14f);
        nm.setTypeface(ShadowTheme.SANS_BOLD);
        info.addView(nm);

        TextView idt = new TextView(act);
        idt.setText(u.identifier + " · " + AuthManager.providerDisplayName(u.provider));
        idt.setTextColor(ShadowTheme.MUTED);
        idt.setTextSize(11.5f);
        info.addView(idt);
        top.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(act);
        badge.setText(AuthManager.roleDisplayName(u.role).toUpperCase());
        badge.setTextColor(roleColor);
        badge.setTextSize(9.5f);
        badge.setTypeface(ShadowTheme.SANS_BOLD);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setBackground(ShadowTheme.pill(ShadowTheme.alphaColor(roleColor, 28), ShadowTheme.alphaColor(roleColor, 110), dp(1)));
        top.addView(badge);
        row.addView(top, match());

        if (!AuthManager.ROLE_ADMIN.equals(u.role)) {
            LinearLayout actions = row();
            actions.setGravity(Gravity.END);

            boolean isSub = AuthManager.ROLE_SUB_ADMIN.equals(u.role);
            Button toggleRole = new Button(act);
            toggleRole.setAllCaps(false);
            toggleRole.setText(isSub ? "Turunkan ke Member" : "Jadikan Sub Admin");
            toggleRole.setTextColor(isSub ? ShadowTheme.WARN : ShadowTheme.GREEN);
            toggleRole.setTextSize(11.5f);
            toggleRole.setTypeface(ShadowTheme.SANS_BOLD);
            toggleRole.setPadding(dp(10), dp(6), dp(10), dp(6));
            toggleRole.setMinimumHeight(dp(34));
            int tc = isSub ? ShadowTheme.WARN : ShadowTheme.GREEN;
            toggleRole.setBackground(ShadowTheme.rippleSurface(
                    ShadowTheme.alphaColor(tc, 22), ShadowTheme.alphaColor(tc, 95), dp(1), dp(8), ShadowTheme.alphaColor(tc, 50)));
            toggleRole.setOnClickListener(v -> {
                String nextRole = isSub ? AuthManager.ROLE_MEMBER : AuthManager.ROLE_SUB_ADMIN;
                AuthManager.AuthResult res = auth.updateUserRole(u.id, nextRole);
                host.toast(res.message, res.ok ? "success" : "error");
                renderAdminData();
                host.refreshAccessUi();
            });
            LinearLayout.LayoutParams tLp = wrap();
            tLp.setMarginEnd(dp(8));
            actions.addView(toggleRole, tLp);

            Button delBtn = new Button(act);
            delBtn.setAllCaps(false);
            delBtn.setText("Hapus");
            delBtn.setTextColor(ShadowTheme.RED2);
            delBtn.setTextSize(11.5f);
            delBtn.setTypeface(ShadowTheme.SANS_BOLD);
            delBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            delBtn.setMinimumHeight(dp(34));
            delBtn.setBackground(ShadowTheme.rippleSurface(
                    ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, dp(1), dp(8), 0x33FF6277));
            delBtn.setOnClickListener(v -> new AlertDialog.Builder(act)
                    .setTitle("Hapus Akun")
                    .setMessage("Hapus akun " + u.name + " (" + u.identifier + ")?")
                    .setPositiveButton("Hapus", (d, w) -> {
                        AuthManager.AuthResult res = auth.deleteUser(u.id);
                        host.toast(res.message, res.ok ? "success" : "error");
                        renderAdminData();
                    })
                    .setNegativeButton("Batal", null)
                    .show());
            actions.addView(delBtn, wrap());

            row.addView(actions, margins(match(), 0, 10, 0, 0));
        }

        return row;
    }

    private void buildOAuthConfigRow(LinearLayout hostBox, String provider) {
        String label = AuthManager.providerDisplayName(provider);
        hostBox.addView(fieldLabel(label + " OAuth URL (HTTPS)"));
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        EditText input = inputField("https://backend-kamu.com/auth/" + provider, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(auth.getOAuthEndpoint(provider));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        iLp.setMarginEnd(dp(8));
        r.addView(input, iLp);

        Button save = new Button(act);
        save.setAllCaps(false);
        save.setText("Simpan");
        save.setTextColor(ShadowTheme.TEXT);
        save.setTextSize(12f);
        save.setTypeface(ShadowTheme.SANS_BOLD);
        save.setPadding(dp(12), dp(8), dp(12), dp(8));
        save.setMinimumHeight(dp(44));
        save.setBackground(ShadowTheme.rippleSurface(ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(10), 0x33FF6277));
        save.setOnClickListener(v -> {
            AuthManager.AuthResult res = auth.setOAuthEndpoint(provider, txt(input));
            host.toast(res.message, res.ok ? "success" : "error");
        });
        r.addView(save, wrap());
        hostBox.addView(r, margins(match(), 0, 0, 0, 10));
    }

    // ===================== UI Helpers =====================

    private Button oauthButton(String label, String provider, int accentColor) {
        boolean configured = auth.isOAuthConfigured(provider);
        Button b = new Button(act);
        b.setAllCaps(false);
        b.setText(configured ? label : label + " (Perlu Setup)");
        b.setTextColor(ShadowTheme.TEXT);
        b.setTextSize(13f);
        b.setTypeface(ShadowTheme.SANS_BOLD);
        b.setMinimumHeight(dp(46));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED,
                ShadowTheme.alphaColor(accentColor, configured ? 140 : 80),
                dp(1),
                dp(11),
                ShadowTheme.alphaColor(accentColor, 48)
        ));
        b.setOnClickListener(v -> host.onOAuthClicked(provider));
        ShadowTheme.applyFx(b, host.fx(), accentColor, 11f, null, null);
        return b;
    }

    private LinearLayout orDivider(String text) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        View l = new View(act);
        l.setBackgroundColor(ShadowTheme.LINE);
        r.addView(l, new LinearLayout.LayoutParams(0, dp(1), 1f));
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextColor(ShadowTheme.FOOTER_TEXT);
        t.setTextSize(10f);
        t.setLetterSpacing(0.12f);
        t.setTypeface(ShadowTheme.SANS_BOLD);
        t.setPadding(dp(10), 0, dp(10), 0);
        r.addView(t);
        View rr = new View(act);
        rr.setBackgroundColor(ShadowTheme.LINE);
        r.addView(rr, new LinearLayout.LayoutParams(0, dp(1), 1f));
        return r;
    }

    private LinearLayout makeCard() {
        LinearLayout card = col();
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL, ShadowTheme.LINE, dp(1), dp(16)));
        return card;
    }

    private TextView eyebrowBadge(String text, int color) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(10f);
        tv.setLetterSpacing(0.14f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        tv.setPadding(dp(12), dp(5), dp(12), dp(5));
        tv.setBackground(ShadowTheme.pill(
                ShadowTheme.alphaColor(color, 26),
                ShadowTheme.alphaColor(color, 110),
                dp(1)
        ));
        return tv;
    }

    private TextView fieldLabel(String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(ShadowTheme.TEXT_SOFT);
        tv.setTextSize(12f);
        tv.setTypeface(ShadowTheme.SANS_MEDIUM);
        LinearLayout.LayoutParams lp = match();
        lp.bottomMargin = dp(5);
        tv.setLayoutParams(lp);
        return tv;
    }

    private EditText inputField(String hint, int inputType) {
        EditText et = new EditText(act);
        et.setHint(hint);
        et.setHintTextColor(ShadowTheme.FOOTER_TEXT);
        et.setTextColor(ShadowTheme.TEXT);
        et.setTextSize(14f);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setMinimumHeight(dp(46));
        et.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(11)));
        return et;
    }

    private Button primaryBtn(String label) {
        Button b = new Button(act);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14f);
        b.setTypeface(ShadowTheme.SANS_BOLD);
        b.setMinimumHeight(dp(48));
        b.setBackground(ShadowTheme.primaryButtonDrawable(act));
        ShadowTheme.applyFx(b, host.fx(), ShadowTheme.RED2, 11f, null, null);
        return b;
    }

    private Button secondaryBtn(String label, int color) {
        Button b = new Button(act);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextColor(color);
        b.setTextSize(13f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setMinimumHeight(dp(44));
        b.setBackground(ShadowTheme.rippleSurface(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(11), 0x22FFFFFF));
        ShadowTheme.applyFx(b, host.fx(), ShadowTheme.RED2, 11f, null, null);
        return b;
    }

    private FrameLayout buttonWithSpinner(Button btn, ProgressBar spin) {
        FrameLayout wrap = new FrameLayout(act);
        wrap.addView(btn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.END | Gravity.CENTER_VERTICAL);
        spLp.setMarginEnd(dp(14));
        wrap.addView(spin, spLp);
        return wrap;
    }

    private TextView feedbackView() {
        TextView tv = new TextView(act);
        tv.setTextSize(12.5f);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setVisibility(View.GONE);
        return tv;
    }

    private void showFeedback(TextView tv, String msg, boolean isError) {
        if (msg == null || msg.isEmpty()) {
            tv.setVisibility(View.GONE);
            tv.setText("");
            return;
        }
        int color = isError ? ShadowTheme.RED2 : ShadowTheme.GREEN;
        int bg = isError ? ShadowTheme.ERR_SOFT : ShadowTheme.GREEN_SOFT;
        int bd = isError ? ShadowTheme.ERR_BORDER : ShadowTheme.GREEN_BORDER;
        tv.setText(msg);
        tv.setTextColor(color);
        tv.setBackground(ShadowTheme.roundRect(bg, bd, dp(1), dp(10)));
        tv.setVisibility(View.VISIBLE);
    }

    private TextView banner(String text, int fg, int bg, int border) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(12f);
        tv.setLineSpacing(dp(2), 1.15f);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setBackground(ShadowTheme.roundRect(bg, border, dp(1), dp(10)));
        return tv;
    }

    private void setBusy(Button btn, ProgressBar spin, boolean busy) {
        btn.setEnabled(!busy);
        btn.setAlpha(busy ? 0.65f : 1f);
        spin.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private static String txt(EditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private static String rawTxt(EditText et) {
        return et.getText() == null ? "" : et.getText().toString();
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams margins(LinearLayout.LayoutParams lp, int l, int t, int r, int b) {
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private int dp(float v) {
        return ShadowTheme.dp(act, v);
    }
}
