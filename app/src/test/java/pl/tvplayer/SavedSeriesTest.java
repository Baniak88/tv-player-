package pl.tvplayer;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SavedSeriesTest {
    private static final String SERIES="http://tv.example/player_api.php?username=u&password=p&action=get_series_info&series_id=9";
    private SavedSeries.Part part(int season,int id) { return new SavedSeries.Part(season,SavedSeries.key(SERIES,season,"http://tv.example/series/u/p/"+id+".mkv")); }
    private final SavedSeries series=new SavedSeries(SERIES,Arrays.asList(part(1,101),part(1,102),part(2,201),part(2,202),part(2,203)));
    private final Set<String> saved=new HashSet<>(Collections.singleton("http://tv.example/live/1.ts"));

    @Test public void wholeSeasonCoversItsEpisodesAndFindsTheSeriesTile() {
        assertTrue(series.toggleSeason(saved,2)); assertTrue(series.season(saved,2)); assertTrue(series.episode(saved,part(2,203))); assertFalse(series.episode(saved,part(1,101))); assertFalse(series.whole(saved)); assertTrue(series.any(saved));
        assertEquals(Collections.singleton(SERIES),SavedSeries.partly(saved)); assertEquals("Sezon 2",series.describe(saved));
        assertFalse(series.toggleSeason(saved,2)); assertEquals(Collections.singleton("http://tv.example/live/1.ts"),saved); assertFalse(series.any(saved));
    }
    @Test public void removingOneEpisodeKeepsTheRestOfTheSeries() {
        assertTrue(series.toggleSeries(saved)); assertTrue(series.episode(saved,part(1,102))); assertEquals("",series.describe(saved));
        assertFalse(series.toggleEpisode(saved,part(2,202)));
        assertFalse(series.whole(saved)); assertTrue(series.season(saved,1)); assertFalse(series.season(saved,2)); assertTrue(series.episode(saved,part(2,201))); assertFalse(series.episode(saved,part(2,202))); assertEquals("Sezon 1 · 2 odcinki",series.describe(saved));
        assertTrue(series.toggleEpisode(saved,part(2,202))); assertTrue("Every episode of a season is the season",series.season(saved,2)); assertEquals("Sezony 1, 2",series.describe(saved));
        assertTrue(series.toggleSeries(saved)); assertEquals("Parts are replaced by the series",2,saved.size()); series.remove(saved); assertEquals(1,saved.size());
    }
    @Test public void playlistEpisodesKeepTheirOwnAddress() {
        List<Channel> episodes=Arrays.asList(new Channel("Serial S01E01","http://a/1.mp4","G","","episode"),new Channel("Serial S01E02","http://a/2.mp4","G","","episode"),new Channel("Serial S02E01","http://a/3.mp4","G","","episode"));
        SavedSeries local=SavedSeries.of("local-series:x",episodes); Set<String> list=new HashSet<>(); local.toggleEpisode(list,new SavedSeries.Part(1,"http://a/2.mp4"));
        assertEquals(Collections.singleton("http://a/2.mp4"),list); assertTrue(local.any(list)); assertEquals("1 odcinek",local.describe(list)); local.toggleSeason(list,2); assertTrue(local.season(list,2)); local.remove(list); assertTrue(list.isEmpty());
    }
    @Test public void similarSeriesNumbersAreDifferentSeries() {
        SavedSeries other=new SavedSeries(SERIES+"1",Collections.emptyList()); other.toggleSeason(saved,1);
        assertFalse(series.any(saved)); series.remove(saved); assertTrue(other.any(saved)); assertEquals(SERIES+"1",SavedSeries.base(SERIES+"1#sezon=1"));
    }
    @Test public void episodesMoveInOrderAndStopAtBothEnds() {
        List<Channel> list=new ArrayList<>(); for(int i=1;i<4;i++) list.add(new Channel("Serial · S1:E"+i+" · Tytuł "+i,"http://a/"+i,"","","episode"));
        EpisodeQueue queue=EpisodeQueue.restore(EpisodeQueue.remember(list),"http://a/2"); assertTrue(queue.has(-1)); assertEquals("http://a/3",queue.move(1).url()); assertFalse(queue.has(1)); assertNull(queue.move(1)); assertEquals("http://a/1",queue.move(-2).url()); assertFalse(queue.has(-1));
        assertEquals("S1:E2 · Tytuł 2",queue.names()[1]); assertNull(EpisodeQueue.restore("missing","http://a/2")); assertNull(EpisodeQueue.restore(EpisodeQueue.remember(list),"http://a/9"));
    }
    @Test public void rememberedTrackFallsBackToItsLanguageOnly() {
        List<String> keys=Arrays.asList("en#0","pl#0","pl#1"); assertEquals(2,PlaybackTracks.find(keys,"pl#1")); assertEquals(1,PlaybackTracks.find(keys,"pl#4")); assertEquals(-1,PlaybackTracks.find(keys,"de#0")); assertEquals(-1,PlaybackTracks.find(keys,"")); assertEquals(-1,PlaybackTracks.find(keys,"#0"));
    }
}
