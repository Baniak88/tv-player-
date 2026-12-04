package pl.tvplayer;

import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.datasource.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Proxy;
import java.util.*;
import static org.junit.Assert.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
@RunWith(AndroidJUnit4.class)
public class PlaybackRecoveryTest {
    private static final class Session {
        int prepares,seeks; boolean playing=true; long position=45000;
        final ExoPlayer player=(ExoPlayer)Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),new Class[]{ExoPlayer.class},(proxy,method,args) -> {
            switch(method.getName()) {
                case "getPlayWhenReady": case "isPlaying": return playing;
                case "getPlaybackState": return Player.STATE_IDLE;
                case "getPlayerError": return null;
                case "getApplicationLooper": return Looper.getMainLooper();
                case "getCurrentPosition": return position;
                case "seekToDefaultPosition": seeks++; position=0; return null;
                case "prepare": prepares++; return null;
                case "play": playing=true; return null;
                case "equals": return proxy==args[0];
                case "hashCode": return System.identityHashCode(proxy);
                default: return null;
            }
        });
    }
    private void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private PlaybackException networkError() { return new PlaybackException("offline",null,PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED); }
    @Test public void reconnectsExistingLivePlayerAtLiveEdge() throws Exception {
        Session session=new Session(); PlaybackRecovery[] recovery=new PlaybackRecovery[1];
        main(() -> { recovery[0]=new PlaybackRecovery(session.player,true,text -> {}); recovery[0].onPlayerError(networkError()); recovery[0].onPlayerError(networkError()); });
        try { Thread.sleep(1400); main(() -> { assertEquals(1,session.prepares); assertEquals(1,session.seeks); }); }
        finally { main(recovery[0]::close); }
    }
    @Test public void vodReconnectKeepsPosition() throws Exception {
        Session session=new Session(); PlaybackRecovery[] recovery=new PlaybackRecovery[1];
        main(() -> { recovery[0]=new PlaybackRecovery(session.player,false,text -> {}); recovery[0].onPlayerError(networkError()); });
        try { Thread.sleep(1400); main(() -> { assertEquals(1,session.prepares); assertEquals(0,session.seeks); assertEquals(45000,session.position); }); }
        finally { main(recovery[0]::close); }
    }
    @Test public void closingOrPausingCancelsPendingRetry() throws Exception {
        Session closed=new Session(),paused=new Session(); PlaybackRecovery[] recovery=new PlaybackRecovery[2];
        main(() -> {
            recovery[0]=new PlaybackRecovery(closed.player,true,text -> {}); recovery[0].onPlayerError(networkError()); recovery[0].close();
            recovery[1]=new PlaybackRecovery(paused.player,true,text -> {}); recovery[1].onPlayerError(networkError());
            paused.playing=false; recovery[1].onPlayWhenReadyChanged(false,Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST);
        });
        try { Thread.sleep(1400); main(() -> { assertEquals(0,closed.prepares); assertEquals(0,paused.prepares); }); }
        finally { main(recovery[1]::close); }
    }
    @Test public void codecAndAccountErrorsAreNotRetried() {
        main(() -> {
            assertFalse(PlaybackRecovery.recoverable(new PlaybackException("codec",null,PlaybackException.ERROR_CODE_DECODING_FAILED)));
            for(int status:new int[]{401,403,404,458}) {
                HttpDataSource.InvalidResponseCodeException cause=new HttpDataSource.InvalidResponseCodeException(status,"error",null,Collections.emptyMap(),new DataSpec(android.net.Uri.parse("https://example.com/live.ts")),new byte[0]);
                assertFalse(PlaybackRecovery.recoverable(new PlaybackException("http",cause,PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)));
            }
        });
    }
    /** A player that keeps its audio clock running while the renderer stops producing frames after {@code freezeAfterMs}. */
    private static final class Playing {
        final long started=android.os.SystemClock.elapsedRealtime(); long freezeAfterMs; final androidx.media3.exoplayer.DecoderCounters counters=new androidx.media3.exoplayer.DecoderCounters();
        final Format format=new Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build();
        final Tracks tracks=new Tracks(Collections.singletonList(new Tracks.Group(new TrackGroup("live-video",format),false,new int[]{C.FORMAT_HANDLED},new boolean[]{true})));
        int prepares,stops; boolean slide;
        Playing(long freezeAfterMs) { this.freezeAfterMs=freezeAfterMs; }
        long elapsed() { return android.os.SystemClock.elapsedRealtime()-started; }
        final ExoPlayer player=(ExoPlayer)Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),new Class[]{ExoPlayer.class},(proxy,method,args) -> {
            switch(method.getName()) {
                case "getPlayWhenReady": case "isPlaying": return true;
                case "getPlaybackState": return Player.STATE_READY;
                case "getPlaybackSuppressionReason": return Player.PLAYBACK_SUPPRESSION_REASON_NONE;
                case "getPlayerError": return null;
                case "getApplicationLooper": return Looper.getMainLooper();
                case "getCurrentPosition": return elapsed();
                case "getVideoFormat": return format;
                case "getCurrentTracks": return tracks;
                case "getSurfaceSize": return new androidx.media3.common.util.Size(1920,1080);
                case "getVideoDecoderCounters":
                    // 25 frames per second until the freeze; a radio slide only shows a new frame every few seconds.
                    long time=Math.min(elapsed(),freezeAfterMs); counters.renderedOutputBufferCount=(int)(slide?time/3000:time*25/1000); return counters;
                case "stop": stops++; return null;
                case "prepare": prepares++; return null;
                case "equals": return proxy==args[0];
                case "hashCode": return System.identityHashCode(proxy);
                default: return null;
            }
        });
    }
    @Test public void frozenPictureWithRunningSoundReopensTheStream() throws Exception {
        Playing frozen=new Playing(4000),healthy=new Playing(Long.MAX_VALUE); PlaybackRecovery[] recovery=new PlaybackRecovery[2];
        main(() -> { recovery[0]=new PlaybackRecovery(frozen.player,true,text -> {}); recovery[1]=new PlaybackRecovery(healthy.player,true,text -> {}); });
        try { Thread.sleep(13000); main(() -> {
            assertTrue("A frozen picture must be reopened without changing the channel",frozen.prepares>=1 && frozen.stops>=1);
            assertEquals("A moving picture must not be restarted",0,healthy.prepares);
        }); }
        finally { main(() -> { recovery[0].close(); recovery[1].close(); }); }
    }
    @Test public void radioSlideIsNotRestarted() throws Exception {
        Playing radio=new Playing(Long.MAX_VALUE); radio.slide=true; PlaybackRecovery[] recovery=new PlaybackRecovery[1];
        main(() -> recovery[0]=new PlaybackRecovery(radio.player,true,text -> {}));
        try { Thread.sleep(13000); main(() -> assertEquals(0,radio.prepares)); }
        finally { main(recovery[0]::close); }
    }
    @Test public void liveRetriesStreamGlitchesButNotWrongCredentials() {
        main(() -> {
            assertTrue(PlaybackRecovery.recoverableLive(new PlaybackException("codec",null,PlaybackException.ERROR_CODE_DECODING_FAILED)));
            assertTrue(PlaybackRecovery.recoverableLive(new PlaybackException("ts",null,PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)));
            for(int status:new int[]{401,403,404,458}) {
                HttpDataSource.InvalidResponseCodeException cause=new HttpDataSource.InvalidResponseCodeException(status,"error",null,Collections.emptyMap(),new DataSpec(android.net.Uri.parse("https://example.com/live.ts")),new byte[0]);
                assertEquals("HTTP "+status,status!=401,PlaybackRecovery.recoverableLive(new PlaybackException("http",cause,PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)));
            }
            assertFalse(PlaybackRecovery.recoverableLive(new PlaybackException("drm",null,PlaybackException.ERROR_CODE_DRM_UNSPECIFIED)));
        });
    }
}
