package pl.tvplayer;

import java.util.*;

/**
 * "Moja lista" for one series: the whole series, whole seasons or single episodes, kept in the same set as other favourites.
 * Parts of a provider's series are stored under the address of the series, so its tile can be found without its episodes.
 */
final class SavedSeries {
    private static final String SEASON="#sezon=",EPISODE="#odcinek=";
    record Part(int season,String key) {}
    private final String series;
    private final List<Part> episodes;
    SavedSeries(String series,List<Part> episodes) { this.series=series; this.episodes=episodes; }
    /** Series of the provider's panel. */
    static SavedSeries of(String series,SeriesDetails details) {
        List<Part> parts=new ArrayList<>(); if(details!=null) for(SeriesDetails.Season season:details.seasons()) for(SeriesDetails.Episode episode:season.episodes()) parts.add(new Part(season.number(),key(series,season.number(),episode.channel().url())));
        return new SavedSeries(series,parts);
    }
    /** Episodes of a playlist are ordinary entries of the list and keep their own address. */
    static SavedSeries of(String folder,List<Channel> channels) {
        List<Part> parts=new ArrayList<>(); if(channels!=null) for(Channel channel:channels) parts.add(new Part(TvCatalog.season(channel),channel.url()));
        return new SavedSeries(folder,parts);
    }
    static String key(String series,int season,String url) {
        String id=url.substring(url.lastIndexOf('/')+1); int dot=id.lastIndexOf('.'); return series+EPISODE+season+":"+(dot>0?id.substring(0,dot):id);
    }
    private String key(int season) { return series+SEASON+season; }
    private static int marker(String saved) { int season=saved.lastIndexOf(SEASON),episode=saved.lastIndexOf(EPISODE); return Math.max(season,episode); }
    /** Address of the series a saved season or episode belongs to; other favourites stay as they are. */
    static String base(String saved) { int at=marker(saved); return at<0?saved:saved.substring(0,at); }
    /** Series with a saved season or episode. */
    static Set<String> partly(Collection<String> saved) { Set<String> result=new HashSet<>(); for(String item:saved) { int at=marker(item); if(at>=0) result.add(item.substring(0,at)); } return result; }

    boolean whole(Set<String> saved) { return saved.contains(series); }
    boolean season(Set<String> saved,int season) { return whole(saved) || saved.contains(key(season)); }
    boolean episode(Set<String> saved,Part part) { return season(saved,part.season()) || saved.contains(part.key()); }
    boolean any(Set<String> saved) {
        if(whole(saved)) return true; for(Part part:episodes) if(episode(saved,part)) return true;
        for(String item:saved) if(item.startsWith(series) && marker(item)==series.length()) return true;
        return false;
    }
    /** What of the series is on the list: "Sezon 2 · 3 odcinki"; empty for the whole series or nothing. */
    String describe(Set<String> saved) {
        if(whole(saved)) return ""; Set<Integer> seasons=new TreeSet<>(); Set<String> single=new HashSet<>(); for(Part part:episodes) if(saved.contains(part.key())) single.add(part.key());
        for(String item:saved) { if(!item.startsWith(series) || marker(item)!=series.length()) continue; if(item.startsWith(SEASON,series.length())) try { seasons.add(Integer.parseInt(item.substring(series.length()+SEASON.length()))); } catch(NumberFormatException ignored) {} else single.add(item); }
        List<String> parts=new ArrayList<>(); if(seasons.size()==1) parts.add("Sezon "+seasons.iterator().next()); else if(seasons.size()>1) { List<String> numbers=new ArrayList<>(); for(int season:seasons) numbers.add(String.valueOf(season)); parts.add("Sezony "+String.join(", ",numbers)); }
        if(!single.isEmpty()) parts.add(Ui.counted(single.size(),"odcinek","odcinki","odcinków")); return String.join(" · ",parts);
    }
    void remove(Set<String> saved) {
        saved.remove(series); saved.removeIf(item -> item.startsWith(series) && marker(item)==series.length()); for(Part part:episodes) saved.remove(part.key());
    }
    private Set<Integer> seasons() { Set<Integer> result=new LinkedHashSet<>(); for(Part part:episodes) result.add(part.season()); return result; }
    /** All three return whether the item is on the list afterwards. */
    boolean toggleSeries(Set<String> saved) { boolean on=!whole(saved); remove(saved); if(on) saved.add(series); return on; }
    boolean toggleSeason(Set<String> saved,int season) {
        boolean on=!season(saved,season); split(saved); saved.remove(key(season)); for(Part part:episodes) if(part.season()==season) saved.remove(part.key());
        if(on) saved.add(key(season)); return on;
    }
    boolean toggleEpisode(Set<String> saved,Part part) {
        if(!episode(saved,part)) {
            saved.add(part.key()); int left=0,all=0; for(Part other:episodes) if(other.season()==part.season()) { all++; if(!saved.contains(other.key())) left++; }
            if(left==0 && all>1) toggleSeason(saved,part.season()); // every episode chosen one by one is the season
            return true;
        }
        split(saved);
        if(saved.remove(key(part.season()))) for(Part other:episodes) if(other.season()==part.season()) saved.add(other.key());
        saved.remove(part.key()); return false;
    }
    /** Taking one part out of a saved series leaves its other seasons on the list. */
    private void split(Set<String> saved) { if(saved.remove(series)) for(int season:seasons()) saved.add(key(season)); }
}
