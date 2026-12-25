package org.lynkiv.viewer;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String HOST = "lynkivxwav.duckdns.org";
    private static final String HOME = "https://" + HOST + "/";
    private static final String SHARED = "/__lynkiv_shared/";
    private static final int BG = 0xFF0B1220, CARD = 0xFF151E31, TEAL = 0xFF2DD4BF, GOLD = 0xFFE8C47A;

    private WebView web;
    private ProgressBar progress;
    private LinearLayout offline;
    private ValueCallback<Uri[]> picker;
    private final ArrayList<Uri> shared = new ArrayList<>();
    private boolean pending, ready, failed;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        configureWeb();
        if (state == null) takeFiles(getIntent());
        web.loadUrl(HOME);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        takeFiles(intent);
        if (!pending) return;
        if (ready) deliver(); else web.loadUrl(HOME);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private Button button(String text, boolean primary, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(primary ? BG : Color.WHITE);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), round(primary ? TEAL : CARD, 16), null));
        b.setOnClickListener(click);
        return b;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(4), dp(12), dp(4));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        top.addView(logo, dp(48), dp(48));
        TextView title = new TextView(this);
        title.setText("LynKiv");
        title.setTextColor(GOLD);
        title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        title.setPadding(dp(8), 0, dp(8), 0);
        top.addView(title);
        root.addView(top);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(TEAL));
        root.addView(progress, -1, dp(3));

        FrameLayout body = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(BG);
        body.addView(web, -1, -1);

        offline = new LinearLayout(this);
        offline.setOrientation(LinearLayout.VERTICAL);
        offline.setGravity(Gravity.CENTER);
        offline.setBackgroundColor(BG);
        offline.setPadding(dp(32), dp(32), dp(32), dp(32));
        offline.setClickable(true);
        TextView msg = new TextView(this);
        msg.setText("مفيش اتصال بالموقع\nتأكد من الإنترنت وجرب تاني");
        msg.setTextColor(Color.WHITE);
        msg.setTextSize(17);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, 0, 0, dp(20));
        offline.addView(msg);
        offline.addView(button("إعادة المحاولة", true, v -> web.loadUrl(HOME)), dp(200), dp(52));
        offline.setVisibility(View.GONE);
        body.addView(offline, -1, -1);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        addBarButton(bar, button("الرئيسية", false, v -> web.loadUrl(HOME)), 1);
        addBarButton(bar, button("فتح ملف", true, v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, 2); } catch (ActivityNotFoundException ignored) { }
        }), 1.4f);
        addBarButton(bar, button("تحديث", false, v -> web.reload()), 1);
        root.addView(bar);
        setContentView(root);
    }

    private void addBarButton(LinearLayout bar, Button b, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), weight);
        p.setMargins(dp(4), 0, dp(4), 0);
        bar.addView(b, p);
    }

    private void configureWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); }
                catch (ActivityNotFoundException ignored) { }
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String path = r.getUrl().getPath();
                if (!HOST.equals(r.getUrl().getHost()) || path == null || !path.startsWith(SHARED)) return null;
                try {
                    Uri uri = shared.get(Integer.parseInt(path.substring(SHARED.length())));
                    return new WebResourceResponse("application/octet-stream", null, getContentResolver().openInputStream(uri));
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                ready = false;
                failed = false;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) failed = true;
            }
            @Override public void onPageFinished(WebView v, String url) {
                offline.setVisibility(failed ? View.VISIBLE : View.GONE);
                if (failed || !HOST.equals(Uri.parse(url).getHost())) return;
                ready = true;
                style();
                if (pending) deliver();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try { startActivityForResult(i, 1); }
                catch (ActivityNotFoundException e) { picker = null; return false; }
                return true;
            }
        });
    }

    /* Cairo font and rounded buttons on top of the site. */
    private void style() {
        web.evaluateJavascript("(function(){var l=document.createElement('link');l.rel='stylesheet';"
            + "l.href='https://fonts.googleapis.com/css2?family=Cairo:wght@400;600;700&display=swap';"
            + "document.head.appendChild(l);var s=document.createElement('style');"
            + "s.textContent=\"body,button,input,select,textarea,h1,h2,h3,p{font-family:'Cairo',sans-serif!important}"
            + "button{border-radius:14px!important;min-height:44px}\";document.head.appendChild(s);})()", null);
    }

    @SuppressWarnings("deprecation")
    private void takeFiles(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        ArrayList<Uri> found = new ArrayList<>();
        if (Intent.ACTION_VIEW.equals(i.getAction())) found.add(i.getData());
        else if (Intent.ACTION_SEND.equals(i.getAction())) found.add(i.getParcelableExtra(Intent.EXTRA_STREAM));
        else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            ArrayList<Uri> list = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) found.addAll(list);
        }
        setShared(found);
    }

    /* Only content:// files handed over by another app; never this app's own private files. */
    private void setShared(ArrayList<Uri> found) {
        ArrayList<Uri> ok = new ArrayList<>();
        for (Uri u : found) if (u != null && "content".equals(u.getScheme())) ok.add(u);
        if (ok.isEmpty()) return;
        shared.clear();
        shared.addAll(ok);
        pending = true;
    }

    private String nameOf(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (Exception ignored) { }
        return "text/plain".equals(getContentResolver().getType(uri)) ? "chat.txt" : "chat.zip";
    }

    /* Puts the shared files into the site's own file input. */
    private void deliver() {
        pending = false;
        JSONArray files = new JSONArray();
        try {
            for (int i = 0; i < shared.size(); i++)
                files.put(new JSONObject().put("url", SHARED + i).put("name", nameOf(shared.get(i))));
        } catch (org.json.JSONException e) { return; }
        web.evaluateJavascript("(function(list){var tries=0;function go(){"
            + "var input=document.querySelector('input[type=file]');"
            + "if(!input){if(++tries<20){setTimeout(go,500);}else{alert('مقدرتش افتح الملف تلقائي، اختاره من داخل الصفحة');}return;}"
            + "Promise.all(list.map(function(f){return fetch(f.url).then(function(r){if(!r.ok)throw 0;return r.blob();})"
            + ".then(function(b){var n=f.name.toLowerCase();return new File([b],f.name,{type:n.endsWith('.zip')?'application/zip':n.endsWith('.txt')?'text/plain':''});});}))"
            + ".then(function(all){var d=new DataTransfer();var main=all.filter(function(f){return /\\.(zip|txt)$/i.test(f.name);});"
            + "(input.multiple?all:(main.length?main:all).slice(0,1)).forEach(function(f){d.items.add(f);});"
            + "input.files=d.files;input.dispatchEvent(new Event('input',{bubbles:true}));input.dispatchEvent(new Event('change',{bubbles:true}));})"
            + ".catch(function(){alert('حصلت مشكلة في قراءة الملف');});}go();})(" + files + ")", null);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && picker != null) {
            Uri[] result = null;
            if (res == RESULT_OK && data != null && data.getClipData() != null) {
                result = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < result.length; i++) result[i] = data.getClipData().getItemAt(i).getUri();
            } else result = WebChromeClient.FileChooserParams.parseResult(res, data);
            picker.onReceiveValue(result);
            picker = null;
        } else if (req == 2 && res == RESULT_OK && data != null) {
            ArrayList<Uri> found = new ArrayList<>();
            if (data.getClipData() != null)
                for (int i = 0; i < data.getClipData().getItemCount(); i++) found.add(data.getClipData().getItemAt(i).getUri());
            else found.add(data.getData());
            setShared(found);
            if (pending && ready) deliver();
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
