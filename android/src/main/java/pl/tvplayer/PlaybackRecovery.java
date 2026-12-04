package pl.tvplayer;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.*;
import androidx.media3.common.util.Size;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.function.Consumer;

/** Recovers playback on the Android port using the player owned by the current screen. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class PlaybackRecovery implements Player.Listener {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExoPlayer player;
    private final boolean live;
    private final Consumer<String> notice;
    private final PlaybackDiagnostics diagnostics;
    private int attempts;
    private boolean pending,closed,stallScheduled;
    private final Runnable stable;
    private final Runnable retry=this::retry;
    /** Restarts a stream that stays in buffering or stops advancing without the player reporting an error. */
    private final Runnable stall=this::checkStall;
    private long lastPosition=-1,lastBufferedPosition=C.TIME_UNSET,lastMoved;
    private boolean playbackStarted;
    private long lastFrames=-1,framesMoved,positionAtFrames,videoHealthySince=C.TIME_UNSET;
    private int inputAtFrames;
    private DecoderCounters sampledDecoder;
    private boolean videoFlowing,firstFrameRendered,videoFailureShown;
    private int videoRestarts;
    /** Called on every silent reconnection attempt (tests and diagnostics; the viewer sees nothing). */
    private Runnable retrying=() -> { };
    void onRetry(Runnable listener) { retrying=listener==null?() -> { }:listener; }
    /**
     * Rebuilds the player so the codec selector can pick another decoder. Set by the full-screen player; without it
     * a decoder that swallows video keeps the old behaviour (reopen the stream).
     */
    private Runnable switchDecoder;
    void onDecoderFailed(Runnable listener) { switchDecoder=listener; }
    private static final long STALL_MS=12000,LIVE_STALL_MS=8000,VIDEO_FROZEN_MS=5000,CHECK_MS=2000;
    private static final long LIVE_CHECK_MS=1000,LIVE_START_STALL_MS=15000,FIRST_FRAME_TIMEOUT_MS=8000,STABLE_PLAYBACK_MS=30000;
    private static final int MAX_ATTEMPTS=6,MAX_VIDEO_RESTARTS=2;
    private static final int VIDEO_INPUTS_WITHOUT_OUTPUT=30;
    PlaybackRecovery(ExoPlayer player,boolean live,Consumer<String> notice) {
        this.player=player; this.live=live; this.notice=notice;
        stable=() -> { attempts=0; if(!live) videoRestarts=0; };
        diagnostics=new PlaybackDiagnostics(player,live);
        player.addListener(this);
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
        return !closed && player.getPlayWhenReady() && attempts<MAX_ATTEMPTS && (live?recoverableLive(error):recoverable(error));
    }
    @Override public void onPlayerError(PlaybackException error) {
        ui.removeCallbacks(stable);
        if(live?recoverableLive(error):recoverable(error)) schedule();
    }
    @Override public void onPlaybackStateChanged(int state) {
        if(state==Player.STATE_IDLE) {
            playbackStarted=false;
            resetPicture();
        }
        // Live sampling must survive rapid READY/BUFFERING transitions from a stalled renderer.
        ui.removeCallbacks(stable);
        if(!live || state==Player.STATE_IDLE) watch();
        else if(state==Player.STATE_READY || state==Player.STATE_BUFFERING) scheduleStallCheck();
        if(state==Player.STATE_READY) { pending=false; ui.removeCallbacks(retry); if(!videoFailureShown) notice.accept(""); if(player.isPlaying()) ui.postDelayed(stable,STABLE_PLAYBACK_MS); }
        else if(state==Player.STATE_ENDED && live) schedule();
    }
    @Override public void onIsPlayingChanged(boolean playing) {
        ui.removeCallbacks(stable);
        if(!live) watch();
        if(playing) {
            playbackStarted=true;
            ui.postDelayed(stable,STABLE_PLAYBACK_MS);
        }
    }
    @Override public void onPlayWhenReadyChanged(boolean ready,int reason) {
        watch();
        if(!ready) { ui.removeCallbacks(retry); pending=false; }
        else if(player.getPlayerError()!=null) onPlayerError(player.getPlayerError());
        else if(live && player.getPlaybackState()==Player.STATE_ENDED) schedule();
    }
    private void schedule() {
        if(closed || pending || !player.getPlayWhenReady()) return;
        if(attempts>=MAX_ATTEMPTS) { notice.accept("Nie udało się wznowić. Ponów odtwarzanie lub wybierz inny kanał."); return; }
        // A live stream the server simply closed is not a failure: reconnect at once; real errors back off 1 s, 2 s, 4 s…
        long delay=live && attempts==0 && player.getPlaybackState()==Player.STATE_ENDED?0:Math.min(8000,1000L<<attempts); attempts++; pending=true;
        diagnostics.recovery("retry_scheduled");
        retrying.run(); ui.postDelayed(retry,delay); // retries stay silent; only a final failure is shown
    }
    private void retry() {
        pending=false;
        if(closed || !player.getPlayWhenReady()) return;
        // Rejoin live TV at the live edge; VOD keeps its current playback position.
        if(live) player.seekToDefaultPosition();
        player.prepare();
        watch();
    }
    /**
     * The viewer asked to reload: reopen the same stream even if the player believes it is still playing
     * (a frozen picture has no error, so prepare() alone would do nothing).
     */
    void retryNow() {
        diagnostics.recovery("manual_refresh");
        attempts=0; videoRestarts=0; ui.removeCallbacks(retry); pending=false;
        reopen();
    }
    /** Resets the sampling window for a new playback session or playback intent. */
    private void watch() {
        ui.removeCallbacks(stall);
        stallScheduled=false;
        lastPosition=-1;
        lastBufferedPosition=C.TIME_UNSET;
        lastMoved=SystemClock.elapsedRealtime();
        resetVideoSample();
        // A short live buffer or pause must not make a previously moving picture look like a slide.
        if(!live) videoFlowing=false;
        scheduleStallCheck();
    }

    private void scheduleStallCheck() {
        if(closed || stallScheduled || !player.getPlayWhenReady()) return;
        stallScheduled=true;
        ui.postDelayed(stall,live?LIVE_CHECK_MS:CHECK_MS);
    }
    void diagnosticSample() { diagnostics.sample(); }

    private void checkStall() {
        stallScheduled=false;
        diagnostics.sample();
        if(closed || !player.getPlayWhenReady() || pending || player.getPlayerError()!=null) return;
        if(player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE) { watch(); return; } // e.g. audio focus taken by another app
        int state=player.getPlaybackState(); long now=SystemClock.elapsedRealtime();
        if(state==Player.STATE_READY || state==Player.STATE_BUFFERING) {
            long position=player.getCurrentPosition();
            boolean bufferAdvanced=live && state==Player.STATE_BUFFERING && liveBufferAdvanced();
            if(position!=lastPosition || bufferAdvanced) {
                lastPosition=position;
                lastMoved=now;
            } else {
                long stallTimeout=live?(playbackStarted?LIVE_STALL_MS:LIVE_START_STALL_MS):STALL_MS;
                if(now-lastMoved>=stallTimeout) { restart("playback_stall"); return; }
            }
            boolean playing=state==Player.STATE_READY && player.isPlaying();
            if(playing) playbackStarted=true;
            boolean bufferingLiveVideo=live && state==Player.STATE_BUFFERING;
            if((playing || bufferingLiveVideo) && videoFrozen(now,position,playing)) {
                restart("video_stall");
                return;
            }
        }
        scheduleStallCheck();
    }

    private boolean liveBufferAdvanced() {
        long bufferedPosition=player.getBufferedPosition();
        boolean advanced=lastBufferedPosition!=C.TIME_UNSET && bufferedPosition>lastBufferedPosition;
        lastBufferedPosition=bufferedPosition;
        return advanced;
    }

    @Override public void onRenderedFirstFrame() {
        firstFrameRendered=true;
    }

    @Override public void onSurfaceSizeChanged(int width,int height) {
        if(width==0 || height==0) resetPicture();
    }

    private void resetVideoSample() {
        lastFrames=-1;
        sampledDecoder=null;
        videoHealthySince=C.TIME_UNSET;
    }

    private void resetPicture() {
        resetVideoSample();
        firstFrameRendered=false;
        videoFlowing=false;
    }

    /** Detects a stalled video output while the media clock advances or the first frame is being prepared. */
    private boolean videoFrozen(long now,long position,boolean playing) {
        DecoderCounters counters=player.getVideoDecoderCounters();
        Size surface=player.getSurfaceSize();
        if(surface.getWidth()==0 || surface.getHeight()==0) {
            resetPicture();
            return false;
        }
        if(live ? !player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO)
                : counters==null || player.getVideoFormat()==null) {
            resetPicture();
            return false;
        }
        if(counters!=null) counters.ensureUpdated();
        long frames=counters==null?0:counters.renderedOutputBufferCount;
        int queued=counters==null?0:counters.queuedInputBufferCount;
        boolean missingFirstFrame=live && frames==0 && !firstFrameRendered;
        if(!playing && queued==0) {
            resetVideoSample();
            return false;
        }
        if(sampledDecoder!=counters || lastFrames<0 || frames<lastFrames || position<positionAtFrames) {
            resetVideoSample();
            sampledDecoder=counters;
            lastFrames=frames;
            inputAtFrames=queued;
            framesMoved=now;
            positionAtFrames=position;
            return false;
        }
        if(frames>lastFrames) {
            if(frames-lastFrames>=(live?5:10)) videoFlowing=true;
            if(videoHealthySince==C.TIME_UNSET) videoHealthySince=now;
            if(live && now-videoHealthySince>=STABLE_PLAYBACK_MS) videoRestarts=0;
            if(videoFailureShown) {
                videoFailureShown=false;
                notice.accept("");
            }
            lastFrames=frames;
            inputAtFrames=queued;
            framesMoved=now;
            positionAtFrames=position;
            return false;
        }
        videoHealthySince=C.TIME_UNSET;
        boolean stillReceivingVideo=live && queued-inputAtFrames>=VIDEO_INPUTS_WITHOUT_OUTPUT;
        if(!videoFlowing && !missingFirstFrame && !stillReceivingVideo) return false;
        if(!playing && !missingFirstFrame && !stillReceivingVideo) return false;
        long timeout=FIRST_FRAME_TIMEOUT_MS;
        if(!playing && missingFirstFrame) timeout=LIVE_START_STALL_MS;
        else if(videoFlowing && !missingFirstFrame) timeout=VIDEO_FROZEN_MS;
        boolean clockMustAdvance=playing && !stillReceivingVideo;
        if(now-framesMoved<timeout || clockMustAdvance && position-positionAtFrames<timeout-1000) return false;
        if(live && stillReceivingVideo && switchDecoder!=null && !videoFailureShown) {
            // The decoder takes in the stream but shows nothing (seen with H.264 4:2:2 / 10-bit channels on new phones).
            // Reopening the same stream with the same decoder only froze again and made panels answer HTTP 458.
            Format format=player.getVideoFormat();
            String decoder=diagnostics.decoderName();
            boolean another=PlaybackVideo.markFailed(format,decoder);
            diagnostics.decoderSwitch(decoder,another);
            if(another) { closed=true; ui.removeCallbacksAndMessages(null); ui.post(switchDecoder); return false; }
            videoFailureShown=true; videoRestarts=MAX_VIDEO_RESTARTS;
            String kind=PlaybackVideo.describe(format);
            notice.accept("Ten telefon nie potrafi wyświetlić obrazu tego kanału"+(kind.isEmpty()?"":" ("+kind+")")
                +". Dźwięk może grać dalej — wybierz wersję HD/SD tego kanału albo inny kanał.");
            return false;
        }
        if(videoRestarts>=MAX_VIDEO_RESTARTS) {
            if(live && !videoFailureShown) {
                videoFailureShown=true;
                notice.accept("Obraz nie wrócił po ponowieniu. Wybierz „Odśwież obraz” lub inny kanał.");
            }
            return false;
        }
        diagnostics.recovery(missingFirstFrame?"missing_first_frame":"frozen_frames");
        videoRestarts++;
        return true;
    }
    /** A silent stall (no error, no progress): reopen the same stream, at the live edge or at the current film position. */
    private void restart(String reason) {
        diagnostics.recovery(reason);
        if(attempts>=MAX_ATTEMPTS) { notice.accept("Nie udało się wznowić. Ponów odtwarzanie lub wybierz inny kanał."); return; }
        attempts++; retrying.run(); // silent: the viewer only sees the picture continue
        reopen();
    }
    private void reopen() {
        resetPicture();
        videoFailureShown=false;
        long position=player.getCurrentPosition(); player.stop();
        if(live) player.seekToDefaultPosition(); else player.seekTo(position);
        player.prepare(); player.play(); watch();
    }
    void close() { closed=true; ui.removeCallbacksAndMessages(null); player.removeListener(this); diagnostics.close(); }
}
