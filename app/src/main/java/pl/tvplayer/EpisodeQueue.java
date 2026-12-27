package pl.tvplayer;

import android.content.Context;
import java.util.*;

/** Order of episodes for the previous/next buttons of the player. Lists stay in memory; Intents carry only a key. */
final class EpisodeQueue {
    private static final Map<String,List<Channel>> SESSIONS=new LinkedHashMap<>();
    private final List<Channel> episodes;
    private int selected=-1;
    EpisodeQueue(List<Channel> episodes,String current) { this.episodes=episodes; for(int i=0;i<episodes.size();i++) if(episodes.get(i).url().equals(current)) { selected=i; break; } }
    static String remember(List<Channel> episodes) {
        synchronized(SESSIONS) { String token=UUID.randomUUID().toString(); SESSIONS.put(token,Collections.unmodifiableList(new ArrayList<>(episodes))); while(SESSIONS.size()>3) SESSIONS.remove(SESSIONS.keySet().iterator().next()); return token; }
    }
    static List<Channel> channels(List<SeriesDetails.Episode> episodes) { List<Channel> result=new ArrayList<>(episodes.size()); for(SeriesDetails.Episode episode:episodes) result.add(episode.channel()); return result; }
    static EpisodeQueue restore(String token,String current) {
        List<Channel> saved; synchronized(SESSIONS) { saved=token==null?null:SESSIONS.get(token); }
        if(saved==null) return null; EpisodeQueue queue=new EpisodeQueue(saved,current); return queue.selected<0?null:queue;
    }
    /** After the system closed the app in the background: read the episodes again from the panel or the saved playlist. */
    static EpisodeQueue rebuild(Context context,String series,String current) throws Exception {
        List<Channel> episodes=null;
        if(series!=null && !series.isEmpty() && !series.startsWith("local-series:")) episodes=channels(new SourceClient().seriesDetails(new Channel("",series,"","","series")).allEpisodes());
        else {
            Map<String,List<Channel>> folders=TvCatalog.series(new LibraryStore(context).loadSection("series",new HashSet<>())).folders();
            if(series!=null && !series.isEmpty()) episodes=folders.get(series);
            else for(List<Channel> folder:folders.values()) if(new EpisodeQueue(folder,current).selected>=0) { episodes=folder; break; }
        }
        if(episodes==null) return null; EpisodeQueue queue=new EpisodeQueue(episodes,current); return queue.selected<0?null:queue;
    }
    boolean has(int offset) { int target=selected+offset; return selected>=0 && target>=0 && target<episodes.size(); }
    Channel move(int offset) { if(!has(offset)) return null; selected+=offset; return episodes.get(selected); }
    int index() { return selected; }
    String[] names() { String[] names=new String[episodes.size()]; for(int i=0;i<names.length;i++) names[i]=label(episodes.get(i).name()); return names; }
    /** The list sits under the name of the series already: "Serial · S1:E2 · Tytuł" → "S1:E2 · Tytuł". */
    static String label(String name) { java.util.regex.Matcher match=java.util.regex.Pattern.compile("(?i)\\bS\\s*\\d{1,3}\\s*[:._ -]*E\\s*\\d{1,4}\\b.*").matcher(name); return match.find()?match.group():name; }
}
