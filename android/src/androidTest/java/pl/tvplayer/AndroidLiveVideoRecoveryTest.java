package pl.tvplayer;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.Size;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
@RunWith(AndroidJUnit4.class)
public class AndroidLiveVideoRecoveryTest {
    @Test public void softwarePreferenceOnlyReordersClearAvcAndKeepsHardwareFallback() throws Exception {
        String avc=MimeTypes.VIDEO_H264;
        MediaCodecInfo hardware=MediaCodecInfo.newInstance("c2.test.avc.decoder",avc,avc,null,true,false,true,false,false);
        MediaCodecInfo software=MediaCodecInfo.newInstance("c2.android.avc.decoder",avc,avc,null,false,true,false,false,false);
        List<MediaCodecInfo> platform=Arrays.asList(hardware,software);
        MediaCodecSelector selector=PlaybackVideo.preferSoftwareAvc((mime,secure,tunneling) -> platform);
        assertEquals(Arrays.asList(software,hardware),selector.getDecoderInfos(avc,false,false));
        assertEquals(Arrays.asList(hardware,software),platform);
        assertEquals(platform,selector.getDecoderInfos(MimeTypes.VIDEO_H265,false,false));
        assertEquals(platform,selector.getDecoderInfos(avc,true,false));
        assertEquals(platform,selector.getDecoderInfos(avc,false,true));
        MediaCodecSelector hardwareOnly=PlaybackVideo.preferSoftwareAvc((mime,secure,tunneling) -> Collections.singletonList(hardware));
        assertEquals(Collections.singletonList(hardware),hardwareOnly.getDecoderInfos(avc,false,false));
    }

    @Test public void reopensLiveVideoWithNoFirstFrameButLeavesAudioOnlyAlone() throws Exception {
        LivePlayer black=new LivePlayer(true,new Size(1920,1080));
        LivePlayer audio=new LivePlayer(false,new Size(1920,1080));
        LivePlayer detached=new LivePlayer(true,Size.ZERO);
        main(() -> {
            black.start();
            audio.start();
            detached.start();
        });
        try {
            assertTrue("Selected video must recover even without decoder counters",
                black.reopened.await(13,TimeUnit.SECONDS));
            main(() -> {
                assertEquals(1,black.stops);
                assertEquals(1,black.seeks);
                assertEquals(0,audio.stops);
                assertEquals(0,detached.stops);
            });
        } finally {
            main(() -> {
                black.recovery.close();
                audio.recovery.close();
                detached.recovery.close();
            });
        }
    }

    @Test public void remembersMovingPictureAcrossBuffering() throws Exception {
        LivePlayer video=new LivePlayer(true,new Size(1920,1080));
        main(() -> {
            video.counters=new DecoderCounters();
            video.moving=true;
            video.start();
        });
        try {
            assertTrue(video.sampledMovingVideo.await(8,TimeUnit.SECONDS));
            main(() -> {
                video.moving=false;
                video.recovery.onPlaybackStateChanged(Player.STATE_BUFFERING);
                video.recovery.onPlaybackStateChanged(Player.STATE_READY);
            });
            assertTrue("The freeze must still be detected after buffering",
                video.reopened.await(10,TimeUnit.SECONDS));
            main(() -> assertEquals(1,video.stops));
        } finally {
            main(video.recovery::close);
        }
    }

    @Test public void keepsConnectionWhileLiveBufferIsFilling() throws Exception {
        LivePlayer channel=new LivePlayer(true,new Size(1920,1080));
        main(() -> {
            channel.start();
            channel.recovery.onIsPlayingChanged(true);
            channel.buffering=true;
            channel.recovery.onPlaybackStateChanged(Player.STATE_BUFFERING);
        });
        try {
            assertTrue("Stall checks must observe the buffer beyond the normal stall timeout",
                channel.sampledBuffer.await(16,TimeUnit.SECONDS));
            main(() -> assertEquals(0,channel.stops));
        } finally {
            main(channel.recovery::close);
        }
    }

    @Test public void recoversVideoStuckOnTheFirstFrameOrBeforeIt() throws Exception {
        LivePlayer frozen=new LivePlayer(true,new Size(1920,1080));
        LivePlayer waiting=new LivePlayer(true,new Size(1920,1080));
        LivePlayer slide=new LivePlayer(true,new Size(1920,1080));
        main(() -> {
            frozen.counters=new DecoderCounters();
            frozen.counters.renderedOutputBufferCount=1;
            frozen.feedingVideo=true;
            frozen.start();
            frozen.recovery.onRenderedFirstFrame();

            waiting.counters=new DecoderCounters();
            waiting.counters.queuedInputBufferCount=138;
            waiting.buffering=true;
            waiting.start();

            slide.counters=new DecoderCounters();
            slide.counters.renderedOutputBufferCount=1;
            slide.counters.queuedInputBufferCount=1;
            slide.start();
        });
        try {
            assertTrue("Video receiving input should recover after its only frame",
                frozen.reopened.await(13,TimeUnit.SECONDS));
            assertTrue("Video with queued input should recover if the first frame never appears",
                waiting.reopened.await(12,TimeUnit.SECONDS));
            main(() -> assertEquals("A still slide should keep playing",0,slide.stops));
        } finally {
            main(() -> {
                frozen.recovery.close();
                waiting.recovery.close();
                slide.recovery.close();
            });
        }
    }

    @Test public void frequentBufferTransitionsDoNotHideAStalledVideoOutput() throws Exception {
        LivePlayer frozen=new LivePlayer(true,new Size(1920,1080));
        LivePlayer healthy=new LivePlayer(true,new Size(1920,1080));
        Handler mainHandler=new Handler(Looper.getMainLooper());
        Runnable transitions=new Runnable() {
            @Override public void run() {
                frozen.reportBufferTransition();
                healthy.reportBufferTransition();
                mainHandler.postDelayed(this,120);
            }
        };
        main(() -> {
            for(LivePlayer session:Arrays.asList(frozen,healthy)) {
                session.counters=new DecoderCounters();
                session.counters.renderedOutputBufferCount=1;
                session.feedingVideo=true;
                session.buffering=true;
                session.start();
                session.recovery.onRenderedFirstFrame();
            }
            healthy.moving=true;
            transitions.run();
        });
        try {
            assertTrue("The stuck picture must be detected while the player switches states",
                frozen.reopened.await(13,TimeUnit.SECONDS));
            main(() -> {
                assertEquals(1,frozen.stops);
                assertEquals(0,healthy.stops);
            });
        } finally {
            main(() -> {
                mainHandler.removeCallbacks(transitions);
                frozen.recovery.close();
                healthy.recovery.close();
            });
        }
    }

    private static void main(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }

    private static final class LivePlayer {
        final ExoPlayer player;
        final CountDownLatch reopened=new CountDownLatch(1);
        final CountDownLatch sampledMovingVideo=new CountDownLatch(2);
        final CountDownLatch sampledBuffer=new CountDownLatch(11);
        int stops,seeks;
        long startTime,bufferedPosition;
        boolean moving,buffering,feedingVideo;
        DecoderCounters counters;
        PlaybackRecovery recovery;

        LivePlayer(boolean hasVideo,Size surface) {
            Format format=new Format.Builder().setSampleMimeType(hasVideo?MimeTypes.VIDEO_H264:MimeTypes.AUDIO_AAC).build();
            Tracks tracks=new Tracks(Collections.singletonList(new Tracks.Group(
                new TrackGroup("live",format),false,new int[]{C.FORMAT_HANDLED},new boolean[]{true})));
            player=(ExoPlayer)Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),
                new Class<?>[]{ExoPlayer.class},(proxy,method,args) -> {
                    switch(method.getName()) {
                        case "getPlayWhenReady": return true;
                        case "isPlaying": return !buffering;
                        case "getPlaybackState": return buffering?Player.STATE_BUFFERING:Player.STATE_READY;
                        case "getPlaybackSuppressionReason": return Player.PLAYBACK_SUPPRESSION_REASON_NONE;
                        case "getCurrentPosition": return buffering?0L:SystemClock.elapsedRealtime()-startTime;
                        case "getBufferedPosition":
                            bufferedPosition+=300;
                            sampledBuffer.countDown();
                            return bufferedPosition;
                        case "getCurrentTracks": return tracks;
                        case "getSurfaceSize": return surface;
                        case "getVideoDecoderCounters":
                            if(feedingVideo) counters.queuedInputBufferCount+=100;
                            if(moving) {
                                counters.renderedOutputBufferCount+=30;
                                sampledMovingVideo.countDown();
                            }
                            return counters;
                        case "stop": stops++; return null;
                        case "seekToDefaultPosition": seeks++; return null;
                        case "prepare": reopened.countDown(); return null;
                        default: return null;
                    }
                });
        }

        void start() {
            startTime=SystemClock.elapsedRealtime();
            recovery=new PlaybackRecovery(player,true,message -> {});
        }

        void reportBufferTransition() {
            buffering=false;
            recovery.onPlaybackStateChanged(Player.STATE_READY);
            recovery.onIsPlayingChanged(true);
            buffering=true;
            recovery.onPlaybackStateChanged(Player.STATE_BUFFERING);
            recovery.onIsPlayingChanged(false);
        }
    }
}
