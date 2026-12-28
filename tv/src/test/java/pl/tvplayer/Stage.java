package pl.tvplayer;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import okhttp3.mockwebserver.*;
import org.robolectric.Shadows;
import static org.junit.Assert.*;

/** A television with a remote and a provider, for tests on the build machine. */
final class Stage {
    static Context context() { return org.robolectric.RuntimeEnvironment.getApplication(); }
    final MockWebServer server=new MockWebServer(); final List<String> requests=Collections.synchronizedList(new ArrayList<>()); final String base;
    private static final String[] FILMS={"PL - Cisza nad Zatoką","PL - Ostatni pociąg na północ","PL - Złodzieje czasu","EN - The Long Winter Road","PL - Dom pod kasztanami","PL - Północne światło","PL - Ptaki wracają jesienią","PL - Druga strona rzeki","PL - Szlak bursztynowy","PL - Nocny dyżur"};
    private static final String[] SERIES={"PL - Morze i cień","PL - Komisariat Wschód","PL - Dziewiąta fala","PL - Rodzina Zawadzkich","PL - Granica ciszy","PL - Dom na wzgórzu","PL - Szpital miejski","PL - Zimowe śledztwo","PL - Czwarta zmiana","PL - Lato w Gdyni"};
    private static final String[] STATIONS={"PL| Kanał Pierwszy FHD","PL| Kanał Drugi FHD","PL| Wiadomości 24 HD","PL| Sport Extra 4K","PL| Filmowy HD","PL| Dokument HD","PL| Dzieci TV HD","PL| Muzyka Live HD"};
    private static final String[] SHOWS={"Wieczorne wydarzenia","Mecz tygodnia: Lech – Legia","Na ratunek przyrodzie","Kuchnia pełna smaków","Studio poranek","Tajemnice Bałtyku","Kabaret na żywo","Prognoza pogody","Film: Droga do domu"};

    Stage() throws Exception {
        FakeKeyStore.install(); touch(); SystemClock.setCurrentTimeMillis(System.currentTimeMillis()); reset(ImageLoader.class,"instance"); reset(GuideRepository.class,"instance");
        server.setDispatcher(new Dispatcher() { @Override public MockResponse dispatch(RecordedRequest request) { requests.add(request.getPath()); return answer(request.getRequestUrl()); } }); server.start(); base=server.url("/").toString();
    }
    /** A remote, not a finger: lists keep their selection. */
    private static void touch() { try { java.lang.reflect.Method mode=org.robolectric.shadows.ShadowWindowManagerGlobal.class.getDeclaredMethod("setInTouchMode",boolean.class); mode.setAccessible(true); mode.invoke(null,false); } catch(ReflectiveOperationException changed) { throw new AssertionError(changed); } }
    private static void reset(Class<?> type,String name) { try { java.lang.reflect.Field field=type.getDeclaredField(name); field.setAccessible(true); field.set(null,null); } catch(ReflectiveOperationException none) { } }
    void close() throws Exception { server.shutdown(); }
    private MockResponse answer(okhttp3.HttpUrl url) {
        String path=url.encodedPath();
        if(path.startsWith("/img/")) { File file=new File(System.getProperty("pictures",""),path.substring(5)); try { return new MockResponse().setHeader("Content-Type","image/jpeg").setBody(new okio.Buffer().write(Files.readAllBytes(file.toPath()))); } catch(IOException none) { return new MockResponse().setResponseCode(404); } }
        if(!path.endsWith("player_api.php")) return new MockResponse().setResponseCode(404); String action=String.valueOf(url.queryParameter("action"));
        if(action.equals("get_vod_info")) return json("{\"info\":{\"plot\":\"Latarnik odkrywa w sztormową noc łódź bez załogi. Śledztwo prowadzi do tajemnicy, którą miasteczko ukrywa od czterdziestu lat, i do człowieka, którego wszyscy uznali za zmarłego.\",\"releasedate\":\"2026-10-02\",\"rating\":\"7.8\",\"genre\":\"Dramat, Thriller\",\"duration_secs\":6900"+(Long.parseLong(String.valueOf(url.queryParameter("vod_id")))%2==0?",\"backdrop_path\":[\""+base+"img/wide.jpg\"]":"")+"},\"movie_data\":{\"stream_id\":1,\"container_extension\":\"mp4\"}}");
        if(action.equals("get_series_info")) return json("{\"info\":{\"plot\":\"Komisarz wraca do rodzinnego miasta, gdzie fale wyrzucają na brzeg coraz więcej pytań niż odpowiedzi.\",\"releaseDate\":\"2025-03-01\",\"rating\":\"8.1\",\"genre\":\"Kryminał\"},\"seasons\":[],\"episodes\":{\"1\":[{\"id\":\"71\",\"episode_num\":1,\"title\":\"Pierwszy sztorm\",\"container_extension\":\"mp4\"},{\"id\":\"72\",\"episode_num\":2,\"title\":\"Mgła\",\"container_extension\":\"mp4\"}]}}");
        if(action.equals("get_simple_data_table") || action.equals("get_short_epg")) {
            long now=System.currentTimeMillis()/1000,start=now-now%1800-7200; StringBuilder rows=new StringBuilder("{\"epg_listings\":["); int seed=Integer.parseInt(url.queryParameter("stream_id"));
            for(int i=0;i<16;i++) { if(i>0) rows.append(','); long from=start+i*3000L; rows.append("{\"title\":\"").append(code(SHOWS[(i+seed)%SHOWS.length])).append("\",\"description\":\"").append(code("Najważniejsze wydarzenia dnia z kraju i ze świata. Rozmowy z gośćmi i relacje reporterów na żywo.")).append("\",\"start_timestamp\":\"").append(from).append("\",\"stop_timestamp\":\"").append(from+3000).append("\",\"has_archive\":").append(from+3000<now?1:0).append('}'); }
            return json(rows.append("]}").toString());
        }
        return json("[]");
    }
    private static String code(String text) { return Base64.getEncoder().encodeToString(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    private static MockResponse json(String body) { return new MockResponse().setHeader("Content-Type","application/json").setBody(body); }
    Channel station(int i) { return new Channel(STATIONS[i%STATIONS.length]+(i<STATIONS.length?"":" "+i),base+"live/u/p/"+(100+i)+".ts",i<8?"PL| OGÓLNE":i<40?"PL| FILMOWE":i<90?"PL| SPORTOWE HD/4K":"UK| ENTERTAINMENT","c"+i,"tv",base+"player_api.php?username=u&password=p&action=get_simple_data_table&stream_id="+(100+i),3,"UTC",i<8?0:i<40?1:i<90?2:3); }
    Channel film(int i) { return new Channel(FILMS[i%FILMS.length]+(i<FILMS.length?"":" "+i),base+"movie/u/p/"+(5000+i)+".mp4",i%3==0?"PL| DRAMAT":"PL| NOWOŚCI 2026","","movie","",0,"UTC",i%3).withLogo(base+"img/p"+i%9+".jpg").withAdded(1790000000L-i*1000); }
    Channel series(int i) { return new Channel(SERIES[i%SERIES.length]+(i<SERIES.length?"":" "+i),base+"player_api.php?username=u&password=p&action=get_series_info&series_id="+(900+i),"PL| SERIALE","","series","",0,"UTC",0).withLogo(base+"img/p"+(i+4)%9+".jpg").withAdded(1790000000L-i*1000); }
    /** A library as it looks after adding a provider. */
    void library() throws Exception {
        List<Channel> all=new ArrayList<>(); for(int i=0;i<140;i++) all.add(station(i)); for(int i=0;i<60;i++) all.add(film(i)); for(int i=0;i<40;i++) all.add(series(i));
        new TvAccountStore(context()).save(new TvAccountStore.Account("xtream",base,"u","p")); new LibraryStore(context()).save(all,new HashSet<>(Arrays.asList(station(3).url(),station(5).url())));
    }

    static void run(long millis) { long until=System.currentTimeMillis()+millis; do { Shadows.shadowOf(Looper.getMainLooper()).idleFor(25,TimeUnit.MILLISECONDS); try { Thread.sleep(15); } catch(InterruptedException stop) { throw new AssertionError(stop); } } while(System.currentTimeMillis()<until); }
    static void until(String message,BooleanSupplier condition) { long end=System.currentTimeMillis()+12000; while(!condition.getAsBoolean()) { if(System.currentTimeMillis()>end) fail(message); run(50); } }
    static void press(Activity activity,int... codes) { for(int code:codes) { hold(activity,code,0); run(60); } }
    private static void hold(Activity activity,int code,int repeats) {
        View target=top(activity); long now=SystemClock.uptimeMillis(); for(int i=0;i<=repeats;i++) if(!target.dispatchKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,i))) travel(target,code); target=top(activity); target.dispatchKeyEvent(new KeyEvent(now,now+20,KeyEvent.ACTION_UP,code,0));
    }
    /** What the window does with an arrow nobody used. */
    private static void travel(View root,int code) {
        int direction=code==KeyEvent.KEYCODE_DPAD_LEFT?View.FOCUS_LEFT:code==KeyEvent.KEYCODE_DPAD_RIGHT?View.FOCUS_RIGHT:code==KeyEvent.KEYCODE_DPAD_UP?View.FOCUS_UP:code==KeyEvent.KEYCODE_DPAD_DOWN?View.FOCUS_DOWN:0; View from=root.findFocus(); if(direction==0 || from==null) return;
        View next=from.focusSearch(direction); if(next==null || next==from) return; Rect area=new Rect(); from.getFocusedRect(area); if(root instanceof ViewGroup group) { group.offsetDescendantRectToMyCoords(from,area); group.offsetRectIntoDescendantCoords(next,area); } next.requestFocus(direction,area);
    }
    /** The window on top: a dialog when one is open. */
    static View top(Activity activity) { Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog(); return dialog!=null && dialog.isShowing()?dialog.getWindow().getDecorView():activity.getWindow().getDecorView(); }
    static String focused(Activity activity) { View view=top(activity).findFocus(); if(view==null) return "(nothing)"; if(view.getContentDescription()!=null) return view.getContentDescription().toString(); return view instanceof TextView text?text.getText().toString():view.getClass().getSimpleName(); }
    static TextView find(View root,String text) { if(root.getVisibility()!=View.VISIBLE) return null; if(root instanceof TextView view && view.getText().toString().contains(text)) return view; if(root instanceof ViewGroup group) for(int i=0;i<group.getChildCount();i++) { TextView found=find(group.getChildAt(i),text); if(found!=null) return found; } return null; }
    static boolean shown(Activity activity,String text) { return find(top(activity),text)!=null; }
    static void dialog(Activity activity,String name) throws Exception { Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog(); assertTrue("No dialog",dialog!=null && dialog.isShowing()); copy(dialog.getWindow(),name); }
    /** Writes a picture of the screen when the build asks for pictures. */
    static void picture(Activity activity,String name) throws Exception { copy(activity.getWindow(),name); }
    private static void copy(Window window,String name) throws Exception {
        String folder=System.getProperty("shots",""); if(folder.isEmpty()) return; run(500); View view=window.getDecorView(); Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
        int[] result={-1}; PixelCopy.request(window,bitmap,code -> result[0]=code,new Handler(Looper.getMainLooper())); until("No picture",() -> result[0]>=0); try(OutputStream out=new FileOutputStream(new File(folder,name+".png"))) { bitmap.compress(Bitmap.CompressFormat.PNG,100,out); }
    }
}
