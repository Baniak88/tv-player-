package pl.tvplayer;

import android.media.MediaCodec;
import android.os.Build;
import android.os.SystemClock;
import androidx.annotation.OptIn;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.regex.Pattern;

/** Opt-in in-memory report. Only explicitly selected diagnostic fields can reach the report. */
@OptIn(markerClass=UnstableApi.class)
final class PlaybackDiagnostics implements AnalyticsListener {
    private static final int MAX_LINES=600;
    private static final long SAMPLE_INTERVAL_MS=2000;
    private static final ArrayDeque<String> lines=new ArrayDeque<>();
    private static final Pattern TOKEN=Pattern.compile("[a-zA-Z0-9._+-]{1,96}");
    /** Only standard codec strings ("avc1.7A0028", "hvc1.2.4.L120.B0"); anything else could be provider text. */
    private static final Pattern CODECS=Pattern.compile("(?:avc[1-4]|hvc1|hev1|av01|vp0[89]|dv[ah][e1v]|mp4v|mp4a)(?:\\.[0-9A-Za-z]{1,8}){0,6}");
    private static long startedAt;
    private static int nextPlayerId,captureId;
    private static boolean capturing;

    private final int playerId=++nextPlayerId;
    private final ExoPlayer player;
    private final boolean live;
    private long lastSample=-SAMPLE_INTERVAL_MS;
    private int sampledCapture=-1;
    private String decoder="unknown";

    PlaybackDiagnostics(ExoPlayer player,boolean live) {
        this.player=player;
        this.live=live;
        player.addAnalyticsListener(this);
    }

    static boolean isCapturing() { return capturing; }
    /** The video decoder this player uses now ("unknown" before the first one starts). */
    String decoderName() { return decoder; }
    void decoderSwitch(String from,boolean another) { if(capturing) event("video_decoder_failed name="+from+" next="+(another?"another_decoder":"none_left")); }
    static void vodBuffer(String event) { add(event); }
    static void vodPauseRelease() { add("vod_pause_connection_released"); }
    static void vodSessionRetry(int attempt,long waitMs) { add("vod_session_retry attempt="+attempt+" wait_ms="+waitMs); }
    static void softwareAvcRequested() { add("video_decoder_preference=software_avc"); }

    static void tsReading(boolean delimiters) {
        if(capturing) add("progressive_ts_reading="+(delimiters?"delimiters":"slice_headers_and_delimiters"));
    }

    static boolean hasReport() { return !lines.isEmpty(); }

    static void start() {
        lines.clear();
        captureId++;
        startedAt=SystemClock.elapsedRealtime();
        capturing=true;
        add("capture_started");
    }

    static void stop() {
        add("capture_stopped");
        capturing=false;
    }

    enum Symptom { SHAKING, FROZEN, BLACK_WITH_AUDIO }

    static void mark(Symptom symptom) { add("user_marker symptom="+symptom.name()); }

    static void display(float refreshHz,int rotation,boolean weakNetworkMode) {
        if(capturing) add("display refresh_hz="+refreshHz+" rotation="+rotation+" weak_buffer_mode="+weakNetworkMode);
    }

    static String snapshot() {
        return "OKTV playback diagnostics v1\napp="+BuildConfig.VERSION_NAME
            +" media3="+androidx.media3.common.MediaLibraryInfo.VERSION
            +" manufacturer="+deviceLabel(Build.MANUFACTURER)+" model="+deviceLabel(Build.MODEL)
            +" android="+deviceLabel(Build.VERSION.RELEASE)+" sdk="+Build.VERSION.SDK_INT
            +"\ntimestamps=milliseconds_since_capture_start entries="+lines.size()
            +"\n"+String.join("\n",lines)+"\n";
    }

    private static String deviceLabel(String value) {
        return value.replaceAll("[^a-zA-Z0-9 ._+-]","_");
    }

    private static void add(String event) {
        if(!capturing) return;
        if(lines.size()==MAX_LINES) lines.removeFirst();
        lines.addLast("+"+(SystemClock.elapsedRealtime()-startedAt)+"ms "+event);
    }

    private void event(String event) { add("player="+playerId+" live="+live+" "+event); }

    void sample() {
        if(!capturing) return;
        long now=SystemClock.elapsedRealtime();
        boolean firstSample=sampledCapture!=captureId;
        if(!firstSample && now-lastSample<SAMPLE_INTERVAL_MS) return;
        sampledCapture=captureId;
        lastSample=now;

        Size surface=player.getSurfaceSize();
        DecoderCounters counters=player.getVideoDecoderCounters();
        String video=firstSample?" decoder="+decoder+" "+formatFields(player.getVideoFormat()):"";
        if(counters!=null) {
            counters.ensureUpdated();
            video+=" queued="+counters.queuedInputBufferCount+" rendered="+counters.renderedOutputBufferCount
                +" dropped="+counters.droppedBufferCount+" skipped="+counters.skippedOutputBufferCount
                +" dropped_input="+counters.droppedInputBufferCount+" max_drop_run="+counters.maxConsecutiveDroppedBufferCount
                +" timing_frames="+counters.videoFrameProcessingOffsetCount
                +" timing_offset_total_us="+counters.totalVideoFrameProcessingOffsetUs;
        }
        event("sample state="+stateName(player.getPlaybackState())+" playing="+player.isPlaying()
            +" suppression="+player.getPlaybackSuppressionReason()+" position_ms="+player.getCurrentPosition()
            +" buffered_ms="+player.getTotalBufferedDuration()+" surface="+surface.getWidth()+"x"+surface.getHeight()+video);
    }

    @Override public void onPlaybackStateChanged(EventTime time,int state) {
        if(capturing) event("state="+stateName(state));
    }

    private static String stateName(int state) {
        switch(state) {
            case Player.STATE_IDLE: return "idle";
            case Player.STATE_BUFFERING: return "buffering";
            case Player.STATE_READY: return "ready";
            case Player.STATE_ENDED: return "ended";
            default: return "unknown";
        }
    }

    @Override public void onVideoDecoderInitialized(EventTime time,String name,long initializedAt,long durationMs) {
        decoder=TOKEN.matcher(name).matches()?name:"unknown";
        if(capturing) event("video_decoder name="+decoder+" init_ms="+durationMs);
    }

    @Override public void onVideoInputFormatChanged(EventTime time,Format format,DecoderReuseEvaluation reuse) {
        if(capturing) event("video_format "+formatFields(format)+" "+decoderSupport(format));
    }

    private static String formatFields(Format format) {
        if(format==null) return "format=unknown";
        String mime=diagnosticMime(format.sampleMimeType);
        String color=format.colorInfo==null?"":" color_space="+format.colorInfo.colorSpace
            +" color_range="+format.colorInfo.colorRange+" color_transfer="+format.colorInfo.colorTransfer;
        String codecs=format.codecs!=null && CODECS.matcher(format.codecs).matches()?" codecs="+format.codecs:"";
        return "mime="+mime+codecs+" width="+format.width+" height="+format.height
            +" fps="+format.frameRate+" bitrate="+format.bitrate+" rotation="+format.rotationDegrees+color;
    }

    /** Which decoders of the device say they handle this exact stream (profile, size, frame rate). */
    private static String decoderSupport(Format format) {
        if(format==null || format.sampleMimeType==null) return "";
        try {
            StringBuilder out=new StringBuilder("decoders=");
            int n=0;
            for(MediaCodecInfo codec:MediaCodecUtil.getDecoderInfos(format.sampleMimeType,false,false)) {
                if(!TOKEN.matcher(codec.name).matches()) continue;
                if(n++>0) out.append(',');
                out.append(codec.name).append(codec.hardwareAccelerated?":hw":":sw")
                    .append(codec.isFormatSupported(format)?":supported":":unsupported");
            }
            return n==0?"decoders=none":out.toString();
        } catch(MediaCodecUtil.DecoderQueryException|RuntimeException e) { return "decoders=query_failed"; }
    }

    private static String diagnosticMime(String mime) {
        if(mime==null) return "unknown";
        switch(mime) {
            case MimeTypes.VIDEO_H264: case MimeTypes.VIDEO_H265: case MimeTypes.VIDEO_AV1:
            case MimeTypes.VIDEO_MPEG2: case MimeTypes.VIDEO_MP4V: case MimeTypes.VIDEO_DOLBY_VISION:
            case MimeTypes.VIDEO_VP8: case MimeTypes.VIDEO_VP9:
                return mime;
            default: return "other";
        }
    }

    @Override public void onSurfaceSizeChanged(EventTime time,int width,int height) {
        if(capturing) event("surface="+width+"x"+height);
    }

    @Override public void onRenderedFirstFrame(EventTime time,Object output,long renderTimeMs) {
        if(capturing) event("first_frame");
    }

    @Override public void onDroppedVideoFrames(EventTime time,int dropped,long elapsedMs) {
        if(capturing) event("video_dropped count="+dropped+" window_ms="+elapsedMs);
    }

    @Override public void onVideoFrameProcessingOffset(EventTime time,long totalOffsetUs,int frameCount) {
        if(capturing && frameCount>0)
            event("video_timing frames="+frameCount+" mean_offset_us="+(totalOffsetUs/frameCount));
    }

    @Override public void onAudioUnderrun(EventTime time,int size,long sizeMs,long elapsedMs) {
        if(capturing) event("audio_underrun buffer_ms="+sizeMs+" since_write_ms="+elapsedMs);
    }

    @Override public void onVideoCodecError(EventTime time,Exception error) {
        if(capturing) event("video_codec_error code="+(error instanceof MediaCodec.CodecException codec?codec.getErrorCode():0));
    }

    @Override public void onPlayerError(EventTime time,PlaybackException error) {
        if(capturing) event("player_error code="+error.errorCode+" http="+AndroidPlaybackErrors.status(error));
    }

    @Override public void onLoadError(EventTime time,LoadEventInfo load,MediaLoadData media,IOException error,boolean canceled) {
        if(capturing) event("load_error http="+AndroidPlaybackErrors.status(error)+" type="+media.dataType
            +" bytes="+load.bytesLoaded+" duration_ms="+load.loadDurationMs+" canceled="+canceled);
    }

    void recovery(String reason) {
        if(capturing) event("recovery reason="+reason);
    }

    void close() {
        if(capturing) event("player_detached");
        player.removeAnalyticsListener(this);
    }
}
