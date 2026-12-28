package pl.tvplayer;

import android.view.KeyEvent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Panels over the picture and what the start page remembers. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="pl-w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TvPlayerScreensTest {
    private static final int LEFT=KeyEvent.KEYCODE_DPAD_LEFT,RIGHT=KeyEvent.KEYCODE_DPAD_RIGHT,UP=KeyEvent.KEYCODE_DPAD_UP,DOWN=KeyEvent.KEYCODE_DPAD_DOWN,OK=KeyEvent.KEYCODE_DPAD_CENTER,BACK=KeyEvent.KEYCODE_BACK;
    private Stage stage; private ActivityController<PlayerActivity> control;
    @Before public void open() throws Exception { stage=new Stage(); }
    @After public void close() throws Exception { if(control!=null) control.pause().stop().destroy(); Stage.run(100); stage.close(); }
    private PlayerActivity play(Channel c) {
        android.content.Intent intent=new android.content.Intent(Stage.context(),PlayerActivity.class).putExtra("television",true).putExtra("url",c.url()).putExtra("name",c.name()).putExtra("kind",c.kind()).putExtra("group",c.group()).putExtra("epg",c.epgId()).putExtra("guide",c.guideUrl()).putExtra("archiveDays",c.archiveDays()).putExtra("timezone",c.timezone()).putExtra("logo",c.logo()).putExtra("navigation_scope",true).putExtra("navigation_group",c.group()).putExtra("navigation_query","").putExtra("navigation_favorites",false);
        control=Robolectric.buildActivity(PlayerActivity.class,intent).setup(); control.windowFocusChanged(true); return control.get();
    }
    /** Something behind the panels, because the build machine has no video. */
    private static void scene(PlayerActivity player) throws Exception { java.io.File file=new java.io.File(System.getProperty("pictures",""),"scene.jpg"); if(!file.exists()) return; android.view.View video=(android.view.View)field(player,"view"); video.setVisibility(android.view.View.INVISIBLE); ((android.view.View)video.getParent()).setBackground(new android.graphics.drawable.BitmapDrawable(player.getResources(),file.getPath())); }
    @Test public void panels() throws Exception {
        stage.library(); PlayerActivity player=play(stage.station(1)); scene(player); Stage.run(2500); Stage.picture(player,"player-bar");
        Stage.press(player,LEFT); Stage.until("Channels",() -> Stage.shown(player,"Kanał Pierwszy")); Stage.run(1500); Stage.picture(player,"player-channels");
        Stage.press(player,LEFT,DOWN); Stage.run(1200); assertTrue(Stage.shown(player,"Filmowe")); Stage.picture(player,"player-bouquet");
        Stage.press(player,RIGHT,DOWN,RIGHT); Stage.until("Guide",() -> Stage.shown(player,"TERAZ")); Stage.run(700); Stage.picture(player,"player-both");
        Stage.press(player,LEFT); assertFalse(Stage.shown(player,"TERAZ")); Stage.press(player,OK); Stage.run(300); assertEquals(stage.station(9).url(),player.getIntent().getStringExtra("url")); assertFalse(Stage.shown(player,"Cała oferta"));
        Stage.press(player,RIGHT); Stage.until("Guide",() -> Stage.shown(player,"TERAZ")); Stage.run(700); Stage.picture(player,"player-guide"); Stage.press(player,BACK); assertFalse(Stage.shown(player,"TERAZ")); assertFalse(player.isFinishing());
        Stage.press(player,LEFT); Stage.until("Channels",() -> Stage.shown(player,"Cała oferta")); Stage.run(9000); assertFalse("The panel leaves by itself",Stage.shown(player,"Cała oferta"));
    }
    @Test public void unfinishedTitlesReturnToTheStartPage() throws Exception {
        stage.library(); LibraryStore store=new LibraryStore(Stage.context()); Channel film=stage.film(4),episode=new Channel("2. Mgła",stage.base+"series/u/p/72.mp4","Sezon 1","","episode"); store.watched(new LibraryStore.Watched(film,"","","")); store.watched(new LibraryStore.Watched(episode,"Morze i cień",stage.series(0).url(),stage.series(0).logo()));
        WatchProgress.save(Stage.context(),film.url(),2400000,6900000,false); WatchProgress.save(Stage.context(),episode.url(),900000,2700000,false);
        ActivityController<TvActivity> home=Robolectric.buildActivity(TvActivity.class).setup(); home.windowFocusChanged(true); TvActivity tv=home.get(); Stage.until("Resume tab",() -> Stage.shown(tv,"Oglądaj dalej") && Stage.shown(tv,"Nowe seriale")); Stage.run(500);
        Stage.press(tv,UP,RIGHT,RIGHT); Stage.run(400); Stage.press(tv,DOWN); Stage.run(1200); assertEquals("Morze i cień",Stage.focused(tv)); Stage.picture(tv,"home-resume"); home.pause().stop().destroy();
    }
    @Test public void returningFromThePlayerFollowsTheChannelChosenThere() throws Exception {
        stage.library(); ActivityController<TvActivity> home=Robolectric.buildActivity(TvActivity.class).setup(); home.windowFocusChanged(true); TvActivity tv=home.get(); Stage.until("Home",() -> Stage.shown(tv,"Teraz na żywo")); Stage.run(300);
        Stage.press(tv,LEFT,DOWN,OK); Stage.until("Channels",() -> Stage.shown(tv,"Kanał Pierwszy")); Stage.run(600); Stage.press(tv,DOWN); Stage.run(800); assertTrue(Stage.shown(tv,"Telewizja na żywo · Ogólne"));
        Channel chosen=stage.station(45); android.content.Intent data=new android.content.Intent().putExtra("url",chosen.url()).putExtra("navigation_group",chosen.group()).putExtra("navigation_favorites",false);
        java.lang.reflect.Field code=TvActivity.class.getDeclaredField("LIVE_FULLSCREEN"); code.setAccessible(true); tv.onActivityResult(code.getInt(null),android.app.Activity.RESULT_OK,data); Stage.run(500);
        assertTrue(Stage.shown(tv,"Telewizja na żywo · Sportowe HD/4K")); android.widget.ListView list=(android.widget.ListView)field(tv,"list"); assertEquals(5,list.getSelectedItemPosition()); assertTrue(list.hasFocus()); home.pause().stop().destroy();
    }
    private static Object field(Object target,String name) throws Exception { java.lang.reflect.Field field=target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target); }
}
