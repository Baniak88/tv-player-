package pl.tvplayer;

import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
@RunWith(AndroidJUnit4.class)
public class AndroidPlaybackDiagnosticsTest {
    @Test public void captureOmitsSourceDataAndStopsCollectingOnRequest() {
        android.app.Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        instrument.runOnMainSync(() -> {
            ExoPlayer player=new ExoPlayer.Builder(instrument.getTargetContext()).build();
            PlaybackDiagnostics diagnostics=new PlaybackDiagnostics(player,true);
            try {
                PlaybackDiagnostics.start();
                diagnostics.onVideoDecoderInitialized(null,"c2.android.avc.decoder",0,15);
                diagnostics.onVideoInputFormatChanged(null,new Format.Builder().setSampleMimeType("video/private-label")
                    .setCodecs("provider-secret").setLabel("private-channel").setWidth(1920).setHeight(1080).build(),null);
                diagnostics.onVideoInputFormatChanged(null,new Format.Builder().setSampleMimeType("video/avc")
                    .setCodecs("avc1.7A0028").setWidth(1920).setHeight(1080).build(),null);
                diagnostics.onPlayerError(null,new PlaybackException("https://host/user/password/1.ts",null,2001));
                diagnostics.sample();
                PlaybackDiagnostics.mark(PlaybackDiagnostics.Symptom.BLACK_WITH_AUDIO);
                PlaybackDiagnostics.stop();
                String report=PlaybackDiagnostics.snapshot();
                diagnostics.onPlayerError(null,new PlaybackException("later error",null,9999));
                assertEquals(report,PlaybackDiagnostics.snapshot());
                assertTrue(report.contains("c2.android.avc.decoder"));
                assertTrue(report.contains("width=1920 height=1080"));
                assertTrue(report.contains("codecs=avc1.7A0028"));
                assertTrue(report.contains("decoders="));
                assertTrue(report.contains("player_error code=2001"));
                assertTrue(report.contains("BLACK_WITH_AUDIO"));
                assertFalse(report.contains("provider-secret"));
                assertFalse(report.contains("private-label"));
                assertFalse(report.contains("private-channel"));
                assertFalse(report.contains("password"));
                assertFalse(report.contains("https://"));
            } finally {
                if(PlaybackDiagnostics.isCapturing()) PlaybackDiagnostics.stop();
                diagnostics.close();
                player.release();
            }
        });
    }

    @Test public void reportKeepsOnlyTheLatestEntries() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            PlaybackDiagnostics.start();
            try {
                PlaybackDiagnostics.mark(PlaybackDiagnostics.Symptom.FROZEN);
                for(int i=0;i<650;i++) PlaybackDiagnostics.mark(PlaybackDiagnostics.Symptom.SHAKING);
                String report=PlaybackDiagnostics.snapshot();
                assertTrue(report.contains("entries=600"));
                assertTrue(report.contains("SHAKING"));
                assertFalse(report.contains("FROZEN"));
            } finally {
                PlaybackDiagnostics.stop();
            }
        });
    }
}
