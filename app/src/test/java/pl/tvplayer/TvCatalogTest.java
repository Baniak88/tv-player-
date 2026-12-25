package pl.tvplayer;
import org.junit.Test;
import static org.junit.Assert.*;
import okhttp3.mockwebserver.*;
import java.util.*;

public class TvCatalogTest {
    private static Dispatcher panel(List<String> actions) {
        return new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                String action=request.getRequestUrl().queryParameter("action"); synchronized(actions) { actions.add(String.valueOf(action)); }
                if(action==null) return new MockResponse().setBody("{\"user_info\":{\"auth\":1,\"status\":\"Active\"},\"server_info\":{\"timezone\":\"Europe/Warsaw\"}}");
                if(action.endsWith("_categories")) return new MockResponse().setBody("[{\"category_id\":1,\"category_name\":\"Sport\"}]");
                if(action.equals("get_live_streams")) return new MockResponse().setBody("[{\"stream_id\":7,\"name\":\"Sport 1\",\"category_id\":1,\"epg_channel_id\":\"sport1\"}]");
                if(action.equals("get_vod_streams")) return new MockResponse().setBody("[{\"stream_id\":8,\"name\":\"Film\",\"category_id\":1,\"container_extension\":\"mkv\"}]");
                if(action.equals("get_series")) return new MockResponse().setBody("[{\"series_id\":9,\"name\":\"Serial\",\"category_id\":1}]");
                return new MockResponse().setResponseCode(404);
            }
        };
    }
    @Test public void liveTvDoesNotWaitForMoviesOrSeries() throws Exception {
        try(MockWebServer server=new MockWebServer()) {
            List<String> actions=new ArrayList<>(); server.setDispatcher(panel(actions));
            List<Channel> channels=new SourceClient().xtreamSection(server.url("/").toString(),"u","p","tv",message -> {});
            assertEquals("Europe/Warsaw",channels.get(0).timezone()); assertEquals("Sport",channels.get(0).group()); assertEquals(3,server.getRequestCount());
            assertEquals(new HashSet<>(Arrays.asList("null","get_live_categories","get_live_streams")),new HashSet<>(actions));
            assertEquals("Streams are requested after the account check","get_live_streams",actions.get(2));
        }
    }
    @Test public void fullImportLoadsAllSectionsInParallelAndKeepsOrder() throws Exception {
        try(MockWebServer server=new MockWebServer()) {
            List<String> actions=new ArrayList<>(); server.setDispatcher(panel(actions));
            List<Channel> all=new SourceClient().xtream(server.url("/").toString(),"u","p");
            assertEquals(Arrays.asList("tv","movie","series"),Arrays.asList(all.get(0).kind(),all.get(1).kind(),all.get(2).kind()));
            assertEquals("Europe/Warsaw",all.get(0).timezone()); assertEquals(7,server.getRequestCount());
        }
    }
    @Test public void rejectedLoginStopsBeforeCatalogues() throws Exception {
        try(MockWebServer server=new MockWebServer()) {
            List<String> actions=new ArrayList<>();
            server.setDispatcher(new Dispatcher() {
                @Override public MockResponse dispatch(RecordedRequest request) {
                    String action=request.getRequestUrl().queryParameter("action"); synchronized(actions) { actions.add(String.valueOf(action)); }
                    return action==null?new MockResponse().setBody("{\"user_info\":{\"auth\":0}}"):new MockResponse().setBody("[]");
                }
            });
            try { new SourceClient().xtream(server.url("/").toString(),"u","p"); fail("Login was accepted"); }
            catch(java.io.IOException expected) { assertTrue(expected.getMessage().startsWith("Logowanie odrzucone")); }
            synchronized(actions) { assertFalse(actions.contains("get_live_streams")); assertFalse(actions.contains("get_vod_streams")); }
        }
    }
}
