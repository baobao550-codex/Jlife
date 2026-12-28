package vn.jlife.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * JLife cho Android: mở JLife web (app.jlifevn.com) toàn màn hình.
 * Giao diện và tính năng cập nhật theo bản web, không phải cài lại APK.
 * Mất mạng: service worker của bản web mở khung app đã lưu; lần đầu chưa có gì thì hiện nút Thử lại.
 */
public class MainActivity extends Activity {
    static final String HOST = "app.jlifevn.com";
    static final String HOME = "https://" + HOST + "/";
    private static final int PICK_FILE = 1;
    private static final int BG = Color.rgb(11, 18, 21);

    /** Nút Quay lại: đóng bảng đang mở, về Tổng quan, rồi mới ra màn hình chính. Trả về "exit" khi hết việc. */
    private static final String BACK_JS = "(function(){var d=document,q=function(s){return d.querySelector(s)};"
            + "if(q('.jl-mmore.on')){q('.jl-mmore-bg').click();return 'ok'}"
            + "if(q('.jl-bk-dim')){window.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));return 'ok'}"
            + "if(q('.jl-bk-back')){q('.jl-bk-back').click();return 'ok'}"
            + "var h=q('.jl-mbar button')||q('.jl-side .jl-side-item');"
            + "if(h&&!h.classList.contains('on')){h.click();return 'ok'}return 'exit'})()";

    private FrameLayout root;
    private WebView web;
    private View offline;
    private View video;
    private WebChromeClient.CustomViewCallback videoDone;
    private ValueCallback<Uri[]> picking;
    private boolean failed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        // Chừa thanh trạng thái, thanh điều hướng, tai thỏ và bàn phím
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (video != null) { v.setPadding(0, 0, 0, 0); return in; }
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
        addWeb();
        if (state == null || web.restoreState(state) == null) web.loadUrl(urlOf(getIntent()));
    }

    private static String urlOf(Intent in) {
        String p = in == null ? null : in.getStringExtra("p");
        return "daily".equals(p) || "ask".equals(p) ? HOME + "?p=" + p : HOME;
    }

    private void addWeb() {
        web = new WebView(this);
        web.setBackgroundColor(BG);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " JLifeAndroid/" + BuildConfig.VERSION_NAME);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        root.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Link ngoài JLife (trang thanh toán, báo, YouTube…) mở bằng trình duyệt hoặc app tương ứng. */
    private void openOutside(Uri u) {
        String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
        if (sc.equals("file") || sc.equals("content") || sc.equals("javascript") || sc.equals("intent") || sc.equals("data") || sc.equals("about")) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Máy chưa có ứng dụng để mở link này", Toast.LENGTH_SHORT).show();
        }
    }

    private class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (!r.isForMainFrame()) return false;
            if ("https".equals(u.getScheme()) && HOST.equals(u.getHost())) return false;
            openOutside(u);
            return true;
        }

        @Override
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) { failed = false; }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) { failed = true; showOffline(true); }
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            if (!failed) { showOffline(false); CookieManager.getInstance().flush(); }
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            // Máy thiếu bộ nhớ, Android tắt phần hiển thị: dựng lại thay vì để app văng
            if (v != web) return true;
            root.removeView(web);
            web.destroy();
            addWeb();
            web.loadUrl(HOME);
            return true;
        }
    }

    private class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (picking != null) picking.onReceiveValue(null);
            picking = cb;
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = p.getAcceptTypes();
                boolean image = types.length > 0;
                for (String t : types) image &= t.startsWith("image/");
                i.setType(image ? "image/*" : "*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                startActivityForResult(i, PICK_FILE);
                return true;
            } catch (ActivityNotFoundException e) {
                picking = null;
                return false;
            }
        }

        @Override
        public void onShowCustomView(View v, CustomViewCallback cb) {
            if (video != null) { cb.onCustomViewHidden(); return; }
            video = v;
            videoDone = cb;
            v.setBackgroundColor(Color.BLACK);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
            bars(false);
        }

        @Override
        public void onHideCustomView() { closeVideo(); }
    }

    private void closeVideo() {
        if (video == null) return;
        root.removeView(video);
        video = null;
        videoDone.onCustomViewHidden();
        videoDone = null;
        bars(true);
    }

    @SuppressWarnings("deprecation")
    private void bars(boolean show) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (show) c.show(WindowInsets.Type.systemBars()); else c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(show ? 0
                    : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        root.requestApplyInsets();
    }

    private void showOffline(boolean on) {
        if (!on) {
            if (offline != null) { root.removeView(offline); offline = null; }
            return;
        }
        if (offline != null) return;
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(BG);
        box.setClickable(true);
        TextView t = new TextView(this);
        t.setText("Chưa có mạng\nJLife cần Internet cho lần mở đầu tiên.");
        t.setTextSize(17);
        t.setLineSpacing(0, 1.35f);
        t.setTextColor(Color.rgb(222, 232, 229));
        t.setGravity(Gravity.CENTER);
        Button b = new Button(this);
        b.setText("Thử lại");
        b.setAllCaps(false);
        b.setOnClickListener(x -> web.loadUrl(HOME));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(20 * dp);
        box.addView(t);
        box.addView(b, lp);
        offline = box;
        root.addView(box, new FrameLayout.LayoutParams(-1, -1));
    }

    private void back() {
        if (video != null) { closeVideo(); return; }
        if (offline != null) { moveTaskToBack(true); return; }
        web.evaluateJavascript(BACK_JS, r -> { if (!"\"ok\"".equals(r)) moveTaskToBack(true); });
    }

    // Android 12 trở xuống; từ Android 13 đã đăng ký OnBackInvokedCallback ở onCreate
    @Override
    @SuppressWarnings("deprecation")
    @SuppressLint("GestureBackNavigation")
    public void onBackPressed() { back(); }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != PICK_FILE || picking == null) return;
        Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                out = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < out.length; i++) out[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) out = new Uri[]{data.getData()};
        }
        picking.onReceiveValue(out);
        picking = null;
    }

    @Override
    protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        if (in.getStringExtra("p") != null) web.loadUrl(urlOf(in));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        root.removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
