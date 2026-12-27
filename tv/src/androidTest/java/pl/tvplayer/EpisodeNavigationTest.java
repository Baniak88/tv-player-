package pl.tvplayer;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.view.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import okhttp3.mockwebserver.*;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static pl.tvplayer.TvTestUi.*;

/** Runs on Fire TV and on the phone: arrows between episodes, remembered tracks, seasons and episodes on "Moja lista". */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
@RunWith(AndroidJUnit4.class)
public class EpisodeNavigationTest {
    private MockWebServer server;
    private Activity page,player;
    @Before public void setup() throws Exception {
        systemReady(); for(String name:new String[]{"watch-progress","playback-tracks"}) context().getSharedPreferences(name,0).edit().clear().commit();
        new LibraryStore(context()).save(Collections.emptyList(),Collections.emptySet()); byte[] media=asset("multitrack.mkv");
        server=new MockWebServer(); server.setDispatcher(new Dispatcher() { @Override public MockResponse dispatch(RecordedRequest request) {
            if(request.getPath().contains("player_api.php")) return new MockResponse().setHeader("Content-Type","application/json").setBody("{\"info\":{\"name\":\"Serial próbny\",\"plot\":\"Opis serialu.\"},\"episodes\":{\"1\":["+episode(101,1,1)+","+episode(102,1,2)+"],\"2\":["+episode(201,2,1)+"]}}");
            if(!request.getPath().contains("/series/")) return new MockResponse().setResponseCode(404);
            int from=0; String range=request.getHeader("Range"); if(range!=null) from=Integer.parseInt(range.substring(6).split("-")[0]); if(from>=media.length) return new MockResponse().setResponseCode(416);
            MockResponse response=new MockResponse().setHeader("Content-Type","video/x-matroska").setHeader("Accept-Ranges","bytes").setBody(new okio.Buffer().write(media,from,media.length-from));
            if(range!=null) response.setResponseCode(206).setHeader("Content-Range","bytes "+from+"-"+(media.length-1)+"/"+media.length); return response;
        }}); server.start();
    }
    @After public void cleanup() throws Exception { close(player); close(page); server.shutdown(); context().getSharedPreferences("playback-tracks",0).edit().clear().commit(); new LibraryStore(context()).save(Collections.emptyList(),Collections.emptySet()); }
    private String episode(int id,int season,int number) { return "{\"id\":"+id+",\"season\":"+season+",\"episode_num\":"+number+",\"title\":\"Część "+id+"\",\"container_extension\":\"mkv\",\"info\":{\"duration_secs\":2400}}"; }
    private byte[] asset(String name) throws Exception { try(InputStream input=instrument().getContext().getAssets().open(name);ByteArrayOutputStream output=new ByteArrayOutputStream()) { byte[] buffer=new byte[8192]; for(int n;(n=input.read(buffer))!=-1;) output.write(buffer,0,n); return output.toByteArray(); } }
    private String series() { return server.url("/player_api.php?username=test&password=test&action=get_series_info&series_id=9").toString(); }
    private void ui(Runnable action) { instrument().runOnMainSync(action); instrument().waitForIdleSync(); }
    private void uiWait(String message,BooleanSupplier condition) throws Exception { waitFor(message,() -> { boolean[] result={false}; instrument().runOnMainSync(() -> result[0]=condition.getAsBoolean()); return result[0]; }); }
    private View root() { return page.getWindow().getDecorView(); }
    private void openSeries() throws Exception {
        page=instrument().startActivitySync(SeriesActivity.intent(context(),new Channel("Serial próbny",series(),"Seriale","","series"),true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        uiWait("Episodes or favourites not read",() -> { try { View star=(View)field(page,"seasonStar"); return star!=null && star.isEnabled(); } catch(Exception e) { return false; } }); show("1. Część 101");
    }
    private Set<String> saved() { try { return new LibraryStore(context()).loadFavorites(); } catch(Exception e) { throw new AssertionError(e); } }
    /** Rows below the edge of a small screen do not exist until the list is scrolled to them. */
    private void show(String title) throws Exception {
        android.widget.ListView list=(android.widget.ListView)field(page,"list"); int position=list.getHeaderViewsCount()+(title.startsWith("1.")?0:1); ui(() -> list.setSelection(position)); uiWait("Episode missing: "+title,() -> find(root(),title)!=null);
    }
    private View row(String title) { View view=find(root(),title); while(view!=null && !view.isLongClickable()) view=(View)view.getParent(); assertNotNull("Row missing: "+title,view); return view; }
    private void screenshot(String name) throws Exception { Thread.sleep(600); Bitmap image=instrument().getUiAutomation().takeScreenshot(); if(image==null) return; try(OutputStream out=context().openFileOutput(name+".png",0)) { image.compress(Bitmap.CompressFormat.PNG,100,out); } }

    @Test public void seasonsAndEpisodesGoToTheList() throws Exception {
        openSeries(); screenshot("series-star-off"); View star=(View)field(page,"seasonStar");
        ui(star::performClick); waitFor("Season not saved",() -> saved().contains(series()+"#sezon=1")); assertEquals("Usuń sezon z Mojej listy",star.getContentDescription().toString()); uiWait("Episode of a saved season has no star",() -> find(row("1. Część 101"),"★")!=null); screenshot("series-star-on"); 
        ui(() -> row("1. Część 101").performLongClick()); click("Usuń odcinek z Mojej listy"); waitFor("One episode not taken out",() -> saved().equals(Collections.singleton(SavedSeries.key(series(),1,"/102.mkv"))));
        ui(() -> find(row("1. Część 101"),"☆").performClick()); waitFor("Full season not joined again",() -> saved().equals(Collections.singleton(series()+"#sezon=1")));
        show("2. Część 102"); ui(() -> row("2. Część 102").performLongClick()); click("Dodaj cały serial do Mojej listy"); waitFor("Series not saved",() -> saved().equals(Collections.singleton(series())));
        close(page); openSeries(); show("2. Część 102"); uiWait("Stars lost after reopening",() -> find(row("2. Część 102"),"★")!=null); assertEquals("✓  Moja lista",((android.widget.TextView)field(page,"star")).getText().toString());
    }
    private ExoPlayer exo() { try { return (ExoPlayer)field(player,"player"); } catch(Exception e) { return null; } }
    private boolean selected(int type,String language) {
        ExoPlayer current=exo(); if(current==null) return false; for(Tracks.Group group:current.getCurrentTracks().getGroups()) if(group.getType()==type) for(int i=0;i<group.length;i++) if(group.isTrackSelected(i) && (language==null || language.equals(group.getTrackFormat(i).language))) return true; return false;
    }
    private void press(int id) throws Exception { ui(() -> { try { ((PlayerView)field(player,"view")).showController(); } catch(Exception e) { throw new AssertionError(e); } }); View[] button={null}; ui(() -> button[0]=player.findViewById(id)); uiWait("Arrow is off",() -> button[0].isShown() && button[0].isEnabled()); ui(button[0]::performClick); }
    private void playing(String id) throws Exception { uiWait("Not playing "+id,() -> player.getIntent().getStringExtra("url").endsWith("/"+id+".mkv") && exo()!=null && exo().getPlaybackState()==Player.STATE_READY); }
    @Test public void arrowsChangeEpisodesAndKeepTheChosenTracks() throws Exception {
        openSeries(); Instrumentation.ActivityMonitor monitor=instrument().addMonitor(PlayerActivity.class.getName(),null,false);
        try { ui(() -> row("1. Część 101").performClick()); player=monitor.waitForActivityWithTimeout(10000); } finally { instrument().removeMonitor(monitor); } assertNotNull("Player missing",player); playing("101");
        uiWait("Audio missing",() -> selected(C.TRACK_TYPE_AUDIO,null)); ui(() -> assertFalse("Subtitles shown without being chosen",selected(C.TRACK_TYPE_TEXT,null)));
        View previous=player.findViewById(androidx.media3.ui.R.id.exo_prev); ui(() -> assertFalse("Nothing before the first episode",previous.isEnabled()));
        for(int type:new int[]{C.TRACK_TYPE_AUDIO,C.TRACK_TYPE_TEXT}) { ui(() -> { try { java.lang.reflect.Method choose=PlayerActivity.class.getDeclaredMethod("chooseTrack",int.class); choose.setAccessible(true); choose.invoke(player,type); } catch(Exception e) { throw new AssertionError(e); } }); click("English"); uiWait("English not selected",() -> selected(type,"en")); }
        press(androidx.media3.ui.R.id.exo_next); playing("102"); uiWait("Chosen tracks lost in the next episode",() -> selected(C.TRACK_TYPE_AUDIO,"en") && selected(C.TRACK_TYPE_TEXT,"en"));
        press(androidx.media3.ui.R.id.exo_next); playing("201"); View next=player.findViewById(androidx.media3.ui.R.id.exo_next); ui(() -> assertFalse("Nothing after the last episode",next.isEnabled()));
        ui(() -> { try { java.lang.reflect.Method choose=PlayerActivity.class.getDeclaredMethod("chooseTrack",int.class); choose.setAccessible(true); choose.invoke(player,C.TRACK_TYPE_TEXT); } catch(Exception e) { throw new AssertionError(e); } }); click("Wyłącz napisy"); uiWait("Subtitles stay on",() -> !selected(C.TRACK_TYPE_TEXT,null));
        press(androidx.media3.ui.R.id.exo_prev); playing("102"); uiWait("Audio missing",() -> selected(C.TRACK_TYPE_AUDIO,"en")); Thread.sleep(1000); ui(() -> assertFalse("Subtitles came back in another episode",selected(C.TRACK_TYPE_TEXT,null)));
    }
}
