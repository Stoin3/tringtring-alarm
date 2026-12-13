package com.tringtring.alarm.ui.ringing

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.tringtring.alarm.data.SoundSource
import com.tringtring.alarm.data.YouTubeUtils
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val TAG = "YouTubeAlarmPlayer"
private const val BASE_URL = "https://com.tringtring.alarm/"
private const val START_TIMEOUT_MS = 15_000L

/**
 * Speelt een YouTube-video/playlist af als wekkergeluid via de IFrame Player API in een (verborgen) WebView.
 *
 * - Zet STREAM_MUSIC op maximaal zolang de speler leeft (en herstelt daarna het oude volume);
 *   het eigenlijke volume loopt in de speler op van 0 naar [volumePct] in [fadeInSeconds].
 * - [onPlaying] wordt één keer aangeroepen zodra de speler echt speelt.
 * - [onFailed] wordt één keer aangeroepen bij een spelerfout, geen netwerk, of als er na 15 s nog
 *   niets speelt. Daarna wordt de speler stilgezet.
 * - Met [active] = false wordt het afspelen direct gestopt.
 *
 * De WebView moet een redelijke afmeting hebben (YouTube weigert spelers kleiner dan 200x200);
 * leg hem dus achter de achtergrond in plaats van hem 0x0 te maken.
 */
@Composable
fun YouTubeAlarmPlayer(
    sound: SoundSource.YouTube,
    volumePct: Int,
    fadeInSeconds: Int,
    active: Boolean,
    onPlaying: () -> Unit,
    onFailed: (reason: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnPlaying by rememberUpdatedState(onPlaying)
    val currentOnFailed by rememberUpdatedState(onFailed)
    var playing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    val videoId = remember(sound.url) { YouTubeUtils.extractVideoId(sound.url) }
    val listId = remember(sound.url) { YouTubeUtils.extractPlaylistId(sound.url) }

    fun fail(reason: String) {
        if (failed) return
        failed = true
        Log.w(TAG, "YouTube afspelen mislukt: $reason")
        webView?.evaluateJavascript("stopAll()", null)
        currentOnFailed(reason)
    }

    // Systeemvolume voor media op maximaal; het fade-volume regelt de speler zelf.
    DisposableEffect(Unit) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val original = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        } catch (e: Exception) {
            Log.w(TAG, "Kon mediavolume niet aanpassen", e)
        }
        onDispose {
            try {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, original, 0)
            } catch (_: Exception) {
            }
        }
    }

    // Startcontrole: geen link, geen netwerk, of na 15 s nog niets -> reservegeluid.
    LaunchedEffect(Unit) {
        if (videoId == null && listId == null) {
            fail("ongeldige YouTube-link")
            return@LaunchedEffect
        }
        if (!hasNetwork(context)) {
            fail("geen netwerk")
            return@LaunchedEffect
        }
        delay(START_TIMEOUT_MS)
        if (!playing) fail("geen PLAYING binnen 15 s")
    }

    LaunchedEffect(active, webView) {
        if (!active) webView?.evaluateJavascript("stopAll()", null)
    }

    if (failed || (videoId == null && listId == null)) return

    val bridge = remember {
        object {
            private val main = Handler(Looper.getMainLooper())

            @JavascriptInterface
            fun onState(state: Int) {
                main.post {
                    if (state == 1 && !playing && !failed) {
                        playing = true
                        currentOnPlaying()
                    }
                }
            }

            @JavascriptInterface
            fun onError(code: Int) {
                main.post { fail("spelerfout $code") }
            }
        }
    }

    val html = remember(videoId, listId, volumePct, fadeInSeconds) {
        playerHtml(videoId, listId, volumePct.coerceIn(1, 100), fadeInSeconds.coerceAtLeast(0) * 1000L)
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
            val wv = WebView(ctx).apply {
                setBackgroundColor(AndroidColor.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                addJavascriptInterface(bridge, "TringBridge")
                // Basis-URL met https-origin zodat YouTube een referrer krijgt (voorkomt embedfout 153).
                loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null)
            }
            webView = wv
            wv
        },
        onRelease = { wv ->
            webView = null
            try {
                wv.evaluateJavascript("stopAll()", null)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.removeJavascriptInterface("TringBridge")
                wv.destroy()
            } catch (_: Exception) {
            }
        },
    )
}

private fun hasNetwork(context: Context): Boolean = try {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    cm.activeNetwork != null
} catch (e: Exception) {
    true // bij twijfel gewoon proberen; de time-out vangt het op
}

private fun playerHtml(videoId: String?, listId: String?, targetVolume: Int, fadeMs: Long): String {
    val v = if (videoId != null) JSONObject.quote(videoId) else "null"
    val l = if (listId != null) JSONObject.quote(listId) else "null"
    val origin = JSONObject.quote(BASE_URL.trimEnd('/'))
    return """
<!DOCTYPE html>
<html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}#player{width:100%;height:100%}</style>
</head><body>
<div id="player"></div>
<script>
var VIDEO = $v, LIST = $l, TARGET = $targetVolume, FADE_MS = $fadeMs;
var player = null, fadeStarted = false, stopped = false, fadeTimer = null;
function bridgeState(s){ try { TringBridge.onState(s); } catch(e){} }
function bridgeError(c){ try { TringBridge.onError(c); } catch(e){} }
function stopAll(){
  stopped = true;
  if (fadeTimer) { clearInterval(fadeTimer); fadeTimer = null; }
  try { if (player) { player.stopVideo(); } } catch(e){}
}
function startFade(){
  if (FADE_MS <= 0) { player.setVolume(TARGET); return; }
  var t0 = Date.now();
  // Kwadratische (perceptuele) curve: klinkt als een gelijkmatige toename in luidheid.
  fadeTimer = setInterval(function(){
    var p = Math.min(1, (Date.now() - t0) / FADE_MS);
    var vol = Math.max(1, Math.round(TARGET * p * p));
    try { player.setVolume(vol); } catch(e){}
    if (p >= 1) { clearInterval(fadeTimer); fadeTimer = null; }
  }, 250);
}
function onReady(e){
  if (stopped) return;
  e.target.unMute();
  e.target.setVolume(FADE_MS > 0 ? 1 : TARGET);
  e.target.playVideo();
}
function onStateChange(e){
  if (stopped) { try { e.target.stopVideo(); } catch(x){} return; }
  bridgeState(e.data);
  if (e.data === 1 && !fadeStarted) { fadeStarted = true; startFade(); }
  if (e.data === 0) {
    // Einde: opnieuw beginnen (extra zekerheid naast loop=1).
    if (LIST && !VIDEO) { e.target.playVideoAt(0); } else { e.target.seekTo(0, true); e.target.playVideo(); }
  }
  if (e.data === 2 && !stopped) { e.target.playVideo(); }
}
function onError(e){ bridgeError(e.data); }
function onYouTubeIframeAPIReady(){
  var vars = { autoplay: 1, playsinline: 1, controls: 0, disablekb: 1, fs: 0, rel: 0, iv_load_policy: 3,
               loop: 1, origin: $origin, widget_referrer: $origin };
  if (LIST) { vars.listType = 'playlist'; vars.list = LIST; } else { vars.playlist = VIDEO; }
  var opts = { width: '100%', height: '100%', playerVars: vars,
               events: { onReady: onReady, onStateChange: onStateChange, onError: onError } };
  if (VIDEO) opts.videoId = VIDEO;
  player = new YT.Player('player', opts);
}
var tag = document.createElement('script');
tag.src = 'https://www.youtube.com/iframe_api';
tag.onerror = function(){ bridgeError(-1); };
document.head.appendChild(tag);
</script>
</body></html>
""".trimIndent()
}
