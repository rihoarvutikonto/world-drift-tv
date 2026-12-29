package tv.worlddrift.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://world-drift-tv.netlify.app/?tv=1";
    private WebView webView;
    private long lastBackMs = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Keep TV screen awake and render edge-to-edge
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#02050c"));
        applyImmersiveMode();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#02050c"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#02050c"));
        // Rely on window hardware acceleration (no redundant full-screen offscreen FBO copy on TV GPUs)
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setVerticalScrollBarEnabled(false);
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setAllowContentAccess(true);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " WorldDriftTV/1.0");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Keep app navigation inside the TV shell
                String host = request.getUrl().getHost();
                if (host != null && (host.endsWith("world-drift-tv.netlify.app") || host.endsWith("netlify.app"))) {
                    return false;
                }
                return false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                return true;
            }
        });

        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(root);
        webView.requestFocus();
        webView.loadUrl(APP_URL);
    }

    private void applyImmersiveMode() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersiveMode();
            if (webView != null) webView.requestFocus();
        }
    }

    private void sendJsKey(String key) {
        if (webView == null) return;
        String js = "window.dispatchEvent(new KeyboardEvent('keydown',{key:'" + key + "',bubbles:true}));";
        webView.evaluateJavascript(js, null);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    sendJsKey("ArrowRight");
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    sendJsKey("ArrowLeft");
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    sendJsKey("ArrowUp");
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    sendJsKey("ArrowDown");
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    sendJsKey("Enter");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    sendJsKey(" ");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    sendJsKey("n");
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    // Let web app dismiss modal / Dispatch / dock first; double-Back only exits when idle
                    webView.evaluateJavascript("window.__wdHandleBack ? window.__wdHandleBack() : 'idle'", value -> {
                        if (value != null && value.contains("consumed")) {
                            return;
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastBackMs < 1800L) {
                            finish();
                        } else {
                            lastBackMs = now;
                            webView.evaluateJavascript(
                                    "document.getElementById('toast') && (function(){var t=document.getElementById('toast');t.textContent='Press Back again to exit';t.classList.remove('hidden');setTimeout(function(){t.classList.add('hidden');},1800);})()",
                                    null
                            );
                        }
                    });
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
            webView.resumeTimers();
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
