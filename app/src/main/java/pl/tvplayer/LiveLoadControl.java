package pl.tvplayer;

import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.upstream.DefaultAllocator;

/**
 * Live TV arrives in real time, so whatever is buffered when playback starts is all the reserve a channel ever has.
 * Channels still start fast; each time one runs dry it waits for a bigger reserve, so the same dips stop interrupting it.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class LiveLoadControl extends DefaultLoadControl {
    /** Never wait longer than this for the bigger reserve once the ordinary one is there. */
    private static final long MAX_WAIT_MS=12000;
    /** Times the current channel ran dry, for the playback information screen. */
    static volatile int interruptions;
    private int dry; private boolean waiting; private long since;
    LiveLoadControl(int minMs,int maxMs,int startMs,int resumeMs,int bytes,int backMs) {
        super(new DefaultAllocator(true,C.DEFAULT_BUFFER_SEGMENT_SIZE),minMs,maxMs,startMs,resumeMs,bytes,false,backMs,true); interruptions=0;
    }
    static long reserveMs(int interruptions) { return interruptions<=1?5000:interruptions==2?7500:10000; }
    @Override public void onPrepared(PlayerId player) { waiting=false; super.onPrepared(player); }
    @Override public boolean shouldStartPlayback(Parameters state) {
        boolean ready=super.shouldStartPlayback(state); if(!state.rebuffering) { waiting=false; return ready; }
        if(!waiting) { waiting=true; since=SystemClock.elapsedRealtime(); interruptions=++dry; }
        boolean start=ready && (state.bufferedDurationUs/1000>=reserveMs(dry) || SystemClock.elapsedRealtime()-since>=MAX_WAIT_MS || !shouldContinueLoading(state));
        if(start) waiting=false; return start;
    }
}
