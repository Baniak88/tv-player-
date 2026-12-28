package pl.tvplayer;

import android.view.KeyEvent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** TV, films, series, options and the first run, with the remote only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="pl-w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TvCatalogScreensTest {
    private static final int LEFT=KeyEvent.KEYCODE_DPAD_LEFT,RIGHT=KeyEvent.KEYCODE_DPAD_RIGHT,UP=KeyEvent.KEYCODE_DPAD_UP,DOWN=KeyEvent.KEYCODE_DPAD_DOWN,OK=KeyEvent.KEYCODE_DPAD_CENTER,BACK=KeyEvent.KEYCODE_BACK,MENU=KeyEvent.KEYCODE_MENU;
    private Stage stage; private ActivityController<TvActivity> home;
    @Before public void open() throws Exception { stage=new Stage(); }
    @After public void close() throws Exception { if(home!=null) home.pause().stop().destroy(); Stage.run(100); stage.close(); }
    private TvActivity start() { home=Robolectric.buildActivity(TvActivity.class).setup(); home.windowFocusChanged(true); return home.get(); }

    private TvActivity section(int down) throws Exception {
        stage.library(); TvActivity tv=start(); Stage.until("Home",() -> Stage.shown(tv,"Nowe filmy") && Stage.shown(tv,"Teraz na żywo")); Stage.run(600); Stage.press(tv,LEFT); assertEquals("Główna",Stage.focused(tv)); for(int i=0;i<down;i++) Stage.press(tv,DOWN); Stage.press(tv,OK); return tv;
    }
    @Test public void television() throws Exception {
        TvActivity tv=section(1); Stage.until("Channels",() -> Stage.shown(tv,"Kanał Pierwszy")); Stage.run(2500); Stage.picture(tv,"tv"); System.out.println("tv focus "+Stage.focused(tv));
        Stage.press(tv,DOWN,DOWN); Stage.run(1200); Stage.picture(tv,"tv-bouquet"); System.out.println("bouquet focus "+Stage.focused(tv));
        Stage.press(tv,RIGHT,DOWN); Stage.run(1500); Stage.picture(tv,"tv-channel"); System.out.println("channel focus "+Stage.focused(tv));
        Stage.press(tv,LEFT,LEFT); assertEquals("TV",Stage.focused(tv)); Stage.press(tv,RIGHT); assertNotEquals("TV",Stage.focused(tv));
        Stage.press(tv,BACK); assertEquals("TV",Stage.focused(tv)); Stage.press(tv,BACK); Stage.run(300); assertTrue(Stage.shown(tv,"Nowe filmy"));
    }
    @Test public void films() throws Exception {
        TvActivity tv=section(2); Stage.until("Films",() -> Stage.shown(tv,"Złodzieje czasu")); Stage.run(2500); Stage.picture(tv,"films"); System.out.println("films focus "+Stage.focused(tv));
        Stage.press(tv,RIGHT,DOWN,RIGHT); Stage.run(1500); Stage.picture(tv,"films-2"); System.out.println("films focus "+Stage.focused(tv));
        Stage.press(tv,MENU); Stage.run(300); System.out.println("menu "+Stage.focused(tv)); Stage.press(tv,BACK);
        Stage.press(tv,LEFT,LEFT,LEFT,LEFT); assertEquals("Filmy",Stage.focused(tv)); Stage.picture(tv,"films-menu");
    }
    @Test public void series() throws Exception { TvActivity tv=section(3); Stage.until("Series",() -> Stage.shown(tv,"Morze i cień")); Stage.run(2500); Stage.picture(tv,"series"); System.out.println("series focus "+Stage.focused(tv)); }
    @Test public void details() throws Exception {
        stage.library(); for(int i=0;i<2;i++) { final Channel film=stage.film(4+i); ActivityController<MovieActivity> page=Robolectric.buildActivity(MovieActivity.class,new android.content.Intent(Stage.context(),MovieActivity.class).putExtra("television",true).putExtra("url",film.url()).putExtra("name",film.name()).putExtra("group",film.group()).putExtra("logo",film.logo()).putExtra("guide",film.guideUrl()).putExtra("timezone",film.timezone())); page.setup(); page.windowFocusChanged(true); Stage.run(2000); Stage.picture(page.get(),"movie-"+i); System.out.println("movie focus "+Stage.focused(page.get())); page.pause().stop().destroy(); }
        ActivityController<SeriesActivity> page=Robolectric.buildActivity(SeriesActivity.class,SeriesActivity.intent(Stage.context(),stage.series(1),true)); page.setup(); page.windowFocusChanged(true); Stage.run(2500); Stage.picture(page.get(),"series-page"); System.out.println("series focus "+Stage.focused(page.get())); page.pause().stop().destroy();
    }
    @Test public void options() throws Exception { TvActivity tv=section(5); Stage.run(500); Stage.dialog(tv,"options"); System.out.println("options "+Stage.focused(tv)); Stage.press(tv,BACK); assertEquals("Opcje",Stage.focused(tv)); Stage.press(tv,BACK); }
    @Test public void firstRun() throws Exception { TvActivity tv=start(); Stage.until("Welcome",() -> Stage.shown(tv,"Dodaj swoje źródło")); Stage.picture(tv,"welcome"); Stage.press(tv,OK); Stage.run(500); Stage.dialog(tv,"welcome-source"); assertTrue(Stage.shown(tv,"Dodaj przez telefon")); }
}
