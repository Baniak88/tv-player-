package pl.tvplayer;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.function.Consumer;

/** Retries the existing player, never opening a second stream. Owned by its current screen. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackRecovery implements Player.Listener {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExoPlayer player;
    private final boolean live;
    private final Consumer<String> notice;
    private int attempts;
    private boolean pending,closed;
    private final Runnable stable=() -> { attempts=0; videoRestarts=0; };
    private final Runnable retry=this::retry;
    /** Restarts a stream that stays in buffering or stops advancing without the player reporting an error. */
    private final Runnable stall=this::checkStall;
    private long lastPosition=-1,lastMoved,lastBuffered;
    /** Video watchdog: rendered frames must keep coming while the audio clock (position) advances. */
    private long lastFrames=-1,framesMoved,positionAtFrames;
    /** Only a picture that was really moving (not a radio slide) can freeze; and a stream gets at most two such restarts. */
    private boolean videoFlowing; private int videoRestarts;
    /** Called on every silent reconnection attempt (tests and diagnostics; the viewer sees nothing). */
    private Runnable retrying=() -> { };
    void onRetry(Runnable listener) { retrying=listener==null?() -> { }:listener; }
    private static final long STALL_MS=12000,LIVE_STALL_MS=8000,VIDEO_FROZEN_MS=5000,CHECK_MS=2000;
    private static final int MAX_ATTEMPTS=6;
    PlaybackRecovery(ExoPlayer player,boolean live,Consumer<String> notice) {
        this.player=player; this.live=live; this.notice=notice; player.addListener(this);
        // A player transferred from another screen may already have failed.
        if(player.getPlayerError()!=null) onPlayerError(player.getPlayerError());
        else if(live && player.getPlaybackState()==Player.STATE_ENDED) schedule();
        watch();
    }
    static boolean recoverable(PlaybackException error) {
        for(Throwable cause=error;cause!=null;cause=cause.getCause()) {
            if(cause instanceof HttpDataSource.InvalidResponseCodeException response)
                return SourceClient.transientStatus(response.responseCode);
        }
        return error.errorCode==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            || error.errorCode==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            || error.errorCode==PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            || error.errorCode==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW;
    }
    /**
     * Live TV: a broken packet, a decoder hiccup or a short refusal from the panel usually disappears when the same
     * channel is opened again (that is why switching channels "fixed" it). Only wrong credentials are final.
     */
    static boolean recoverableLive(PlaybackException error) {
        if(recoverable(error)) return true;
        for(Throwable cause=error;cause!=null;cause=cause.getCause())
            if(cause instanceof HttpDataSource.InvalidResponseCodeException response) return response.responseCode!=401;
        switch(error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE:
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED: // an empty or text answer while the panel is busy
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED:
            case PlaybackException.ERROR_CODE_TIMEOUT:
            case PlaybackException.ERROR_CODE_UNSPECIFIED:
                return true;
            default: return false;
        }
    }
    /** True when this error will be retried silently, so the screen should not show a failure yet. */
    boolean handles(PlaybackException error) {
        return !closed && player.getPlayWhenReady() && attempts<MAX_ATTEMPTS && retryable(error);
    }
    private boolean retryable(PlaybackException error) {
        if(live) return recoverableLive(error);
        if(!StreamStart.unsupported(error)) return recoverable(error);
        // A film in an unknown format stays unknown; a playlist or a panel message in its place deserves two more tries.
        Uri uri=address(); StreamStart.Kind kind=uri==null?StreamStart.Kind.UNKNOWN:StreamStart.kind(uri);
        return attempts<2 && kind!=StreamStart.Kind.UNKNOWN && kind!=StreamStart.Kind.MEDIA;
    }
    private Uri address() { MediaItem item=player.getCurrentMediaItem(); return item==null || item.localConfiguration==null?null:item.localConfiguration.uri; }
    /** After an unrecognised answer: forget its cached copy, and open the address as HLS when it turned out to be a playlist. */
    private void discardAnswer(PlaybackException error) {
        Uri uri=StreamStart.unsupported(error)?address():null; if(uri==null) return;
        VodStreamBuffer.release(uri);
        if(StreamStart.kind(uri)!=StreamStart.Kind.PLAYLIST) return;
        player.setMediaItem(player.getCurrentMediaItem().buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build(),player.getCurrentPosition());
    }
    @Override public void onPlayerError(PlaybackException error) {
        ui.removeCallbacks(stable);
        if(retryable(error)) schedule();
    }
    @Override public void onPlaybackStateChanged(int state) {
        ui.removeCallbacks(stable); watch();
        if(state==Player.STATE_READY) { pending=false; ui.removeCallbacks(retry); notice.accept(""); if(player.isPlaying()) ui.postDelayed(stable,30000); }
        else if(state==Player.STATE_ENDED && live) schedule();
    }
    @Override public void onIsPlayingChanged(boolean playing) {
        ui.removeCallbacks(stable); watch();
        if(playing) ui.postDelayed(stable,30000);
    }
    @Override public void onPlayWhenReadyChanged(boolean ready,int reason) {
        if(!ready) { ui.removeCallbacks(retry); pending=false; }
        else if(player.getPlayerError()!=null) onPlayerError(player.getPlayerError());
        else if(live && player.getPlaybackState()==Player.STATE_ENDED) schedule();
    }
    private String failure() { Uri uri=StreamStart.unsupported(player.getPlayerError())?address():null; return uri==null?"Nie udało się wznowić. Ponów odtwarzanie lub wybierz inny kanał.":StreamStart.explain(uri); }
    private void schedule() {
        if(closed || pending || !player.getPlayWhenReady()) return;
        if(attempts>=MAX_ATTEMPTS) { notice.accept(failure()); return; }
        // A live stream the server simply closed is not a failure: reconnect at once; real errors back off 1 s, 2 s, 4 s…
        long delay=live && attempts==0 && player.getPlaybackState()==Player.STATE_ENDED?0:Math.min(8000,1000L<<attempts); attempts++; pending=true;
        retrying.run(); ui.postDelayed(retry,delay); // retries stay silent; only a final failure is shown
    }
    private void retry() {
        pending=false;
        if(closed || !player.getPlayWhenReady()) return;
        discardAnswer(player.getPlayerError());
        // Rejoin live TV at the live edge; VOD keeps its current playback position.
        if(live) player.seekToDefaultPosition();
        player.prepare();
    }
    /**
     * The viewer asked to reload: reopen the same stream even if the player believes it is still playing
     * (a frozen picture has no error, so prepare() alone would do nothing).
     */
    void retryNow() {
        attempts=0; videoRestarts=0; ui.removeCallbacks(retry); pending=false;
        long position=player.getCurrentPosition(); PlaybackException failed=player.getPlayerError(); player.stop(); discardAnswer(failed);
        if(live) player.seekToDefaultPosition(); else player.seekTo(position);
        player.prepare(); player.play(); watch();
    }
    /** Re-arms the stall check whenever playback state changes; it runs every few seconds while the user expects playback. */
    private void watch() {
        ui.removeCallbacks(stall); lastPosition=-1; lastBuffered=0; lastFrames=-1; videoFlowing=false; lastMoved=framesMoved=android.os.SystemClock.elapsedRealtime();
        if(!closed && player.getPlayWhenReady()) ui.postDelayed(stall,CHECK_MS);
    }
    private void checkStall() {
        if(closed || !player.getPlayWhenReady() || pending || player.getPlayerError()!=null) return;
        if(player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE) { watch(); return; } // e.g. audio focus taken by another app
        int state=player.getPlaybackState(); long now=android.os.SystemClock.elapsedRealtime();
        if(state==Player.STATE_READY || state==Player.STATE_BUFFERING) {
            long position=player.getCurrentPosition();
            if(position!=lastPosition) { lastPosition=position; lastMoved=now; }
            else if(state==Player.STATE_BUFFERING && player.getTotalBufferedDuration()>lastBuffered+200) lastMoved=now; // still filling the reserve
            if(state==Player.STATE_BUFFERING) lastBuffered=player.getTotalBufferedDuration();
            if(now-lastMoved>=(live?LIVE_STALL_MS:STALL_MS)) { restart(); return; }
            if(state==Player.STATE_READY && player.isPlaying() && videoFrozen(now,position)) { restart(); return; }
        }
        ui.postDelayed(stall,CHECK_MS);
    }
    /**
     * The picture stops while the sound goes on: the position (audio clock) advances, but the video renderer has not
     * shown a new frame for several seconds. Typical after a timestamp jump or a stuck hardware decoder in IPTV streams.
     */
    private boolean videoFrozen(long now,long position) {
        androidx.media3.exoplayer.DecoderCounters counters=player.getVideoDecoderCounters();
        androidx.media3.common.util.Size surface=player.getSurfaceSize();
        if(counters==null || player.getVideoFormat()==null || surface.getWidth()==0 || surface.getHeight()==0) { lastFrames=-1; return false; }
        counters.ensureUpdated();
        long frames=counters.renderedOutputBufferCount;
        if(frames!=lastFrames) {
            if(lastFrames>=0 && frames-lastFrames>=10) videoFlowing=true; // at least ~5 frames per second
            lastFrames=frames; framesMoved=now; positionAtFrames=position; return false;
        }
        if(!videoFlowing || videoRestarts>=2 || now-framesMoved<VIDEO_FROZEN_MS || position-positionAtFrames<VIDEO_FROZEN_MS-1000) return false;
        videoRestarts++; return true;
    }
    /** A silent stall (no error, no progress): reopen the same stream, at the live edge or at the current film position. */
    private void restart() {
        if(attempts>=MAX_ATTEMPTS) { notice.accept("Nie udało się wznowić. Ponów odtwarzanie lub wybierz inny kanał."); return; }
        attempts++; retrying.run(); // silent: the viewer only sees the picture continue
        long position=player.getCurrentPosition(); player.stop();
        if(live) player.seekToDefaultPosition(); else player.seekTo(position);
        player.prepare(); player.play(); watch();
    }
    void close() { closed=true; ui.removeCallbacksAndMessages(null); player.removeListener(this); }
}
