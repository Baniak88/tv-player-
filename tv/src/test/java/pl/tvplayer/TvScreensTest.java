package pl.tvplayer;

import android.view.KeyEvent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Whole screens driven with the keys of a Fire TV remote. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="pl-w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TvScreensTest {
    private static final int LEFT=KeyEvent.KEYCODE_DPAD_LEFT,RIGHT=KeyEvent.KEYCODE_DPAD_RIGHT,UP=KeyEvent.KEYCODE_DPAD_UP,DOWN=KeyEvent.KEYCODE_DPAD_DOWN,OK=KeyEvent.KEYCODE_DPAD_CENTER,BACK=KeyEvent.KEYCODE_BACK;
    private Stage stage; private ActivityController<TvActivity> home;
    @Before public void open() throws Exception { stage=new Stage(); }
    @After public void close() throws Exception { if(home!=null) home.pause().stop().destroy(); Stage.run(100); stage.close(); }
    private TvActivity start() { home=Robolectric.buildActivity(TvActivity.class).setup(); home.windowFocusChanged(true); return home.get(); }

    @Test public void showcaseAndMenu() throws Exception {
        stage.library(); TvActivity tv=start(); Stage.until("New films",() -> Stage.shown(tv,"Nowe filmy") && Stage.shown(tv,"Teraz na żywo")); Stage.run(1500);
        assertEquals("Cisza nad Zatoką",Stage.focused(tv)); Stage.picture(tv,"home-movies");
        Stage.press(tv,RIGHT,RIGHT); Stage.run(1500); Stage.picture(tv,"home-movies-3");
        Stage.press(tv,LEFT,LEFT); assertEquals("Cisza nad Zatoką",Stage.focused(tv));
        Stage.press(tv,DOWN); Stage.run(800); Stage.picture(tv,"home-low");
        Stage.press(tv,UP,UP,RIGHT); Stage.run(1500); Stage.picture(tv,"home-series");
        Stage.press(tv,RIGHT); Stage.run(500); Stage.press(tv,DOWN); Stage.run(1500); Stage.picture(tv,"home-live");
        Stage.press(tv,LEFT); assertEquals("Główna",Stage.focused(tv)); Stage.picture(tv,"home-menu");
    }
}
