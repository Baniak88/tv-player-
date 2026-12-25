package pl.tvplayer;

import android.app.Instrumentation;
import android.content.Context;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Answers that used to end in ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
@RunWith(AndroidJUnit4.class)
public class TvProviderAnswerTest {
    @Test public void liveAddressAnsweringWithAPlaylistPlaysAsHls() throws Exception { play(true,"/live/1.ts",playlist()); }
    @Test public void filmAddressAnsweringWithAPlaylistPlaysAsHls() throws Exception { play(false,"/movie/1.mp4",playlist()); }
    @Test public void emptyLiveAnswerIsTriedAgain() throws Exception { play(true,"/live/2.ts",""); }
    @Test public void panelMessageInPlaceOfAFilmIsNotKeptInTheCache() throws Exception { play(false,"/movie/2.ts","Too many connections"); }

    @Test public void liveReserveGrowsAfterEachInterruption() {
        LiveLoadControl control=new LiveLoadControl(30000,60000,1500,3500,72*1024*1024,10000); androidx.media3.exoplayer.analytics.PlayerId id=androidx.media3.exoplayer.analytics.PlayerId.UNSET; control.onPrepared(id);
        assertTrue("Channels must still start fast",control.shouldStartPlayback(state(id,1600,false)));
        assertFalse(control.shouldStartPlayback(state(id,4000,true))); assertTrue(control.shouldStartPlayback(state(id,5000,true))); assertEquals(1,LiveLoadControl.interruptions);
        assertFalse(control.shouldStartPlayback(state(id,5000,true))); assertTrue(control.shouldStartPlayback(state(id,7600,true))); assertEquals(2,LiveLoadControl.interruptions);
    }
    private static androidx.media3.exoplayer.LoadControl.Parameters state(androidx.media3.exoplayer.analytics.PlayerId id,long bufferedMs,boolean rebuffering) {
        return new androidx.media3.exoplayer.LoadControl.Parameters(id,Timeline.EMPTY,new androidx.media3.exoplayer.source.MediaSource.MediaPeriodId(0),0,bufferedMs*1000,1f,true,rebuffering,C.TIME_UNSET);
    }

    private static String playlist() { return "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:60\n#EXT-X-MEDIA-SEQUENCE:0\n#EXTINF:10.0,\n/segment.ts\n#EXT-X-ENDLIST\n"; }

    private void play(boolean live,String path,String answer) throws Exception {
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation(); Context context=instrument.getTargetContext(); byte[] stream;
        try(InputStream input=instrument.getContext().getAssets().open("live-controls.ts");ByteArrayOutputStream output=new ByteArrayOutputStream()) { byte[] buffer=new byte[8192]; for(int n;(n=input.read(buffer))!=-1;) output.write(buffer,0,n); stream=output.toByteArray(); }
        boolean hls=answer.startsWith("#EXTM3U"); AtomicInteger requests=new AtomicInteger(); CountDownLatch ready=new CountDownLatch(1);
        try(MockWebServer server=new MockWebServer()) {
            server.setDispatcher(new Dispatcher() { @Override public MockResponse dispatch(RecordedRequest request) {
                boolean opening=!request.getPath().equals("/segment.ts"); int number=opening?requests.incrementAndGet():0;
                if(opening && (hls || number==1)) return new MockResponse().setBody(answer);
                return new MockResponse().setHeader("Content-Type","video/mp2t").setBody(new okio.Buffer().write(stream));
            }}); server.start(); String address=server.url(path).toString(); ExoPlayer[] player={null}; PlaybackRecovery[] recovery={null};
            Channel channel=new Channel("Test",address,"Test","","tv");
            instrument.runOnMainSync(() -> {
                player[0]=new ExoPlayer.Builder(context).setMediaSourceFactory(PlaybackNetwork.sources(context,live?channel:null)).build();
                player[0].addListener(new Player.Listener() { @Override public void onPlaybackStateChanged(int state) { if(state==Player.STATE_READY) ready.countDown(); } });
                recovery[0]=new PlaybackRecovery(player[0],live,text -> { });
                player[0].setMediaItem(new MediaItem.Builder().setUri(address).build()); player[0].prepare(); player[0].play();
            });
            try {
                boolean played=ready.await(40,TimeUnit.SECONDS); String[] state={""}; instrument.runOnMainSync(() -> state[0]="state="+player[0].getPlaybackState()+" error="+player[0].getPlayerError());
                assertTrue(path+" did not start: requests="+requests.get()+" "+state[0],played); assertTrue("The address must be opened again",requests.get()>=2);
            } finally { instrument.runOnMainSync(() -> { recovery[0].close(); player[0].release(); }); }
        }
    }
}
